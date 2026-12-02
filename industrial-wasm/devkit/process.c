#include "devkit.h"
#include "industrial.h"
#include "wasm3.h"
#include <stdlib.h>
#include <stdio.h>
#include <string.h>

typedef struct {const Buffer *input;Buffer *output; unsigned cursor;int status;Buffer file;unsigned filepos;} IO;
static m3ApiRawFunction(writev_guest){
    m3ApiReturnType(uint32_t);m3ApiGetArg(uint32_t,fd);m3ApiGetArgMem(uint32_t*,vec);m3ApiGetArg(uint32_t,n);m3ApiGetArgMem(uint32_t*,done);
    IO *io=m3_GetUserData(runtime);if(fd!=1 && fd!=2)m3ApiReturn(8);
    if(n>1024)m3ApiReturn(28);m3ApiCheckMem(vec,n*8);m3ApiCheckMem(done,4);*done=0;
    for(unsigned i=0;i<n;i++){unsigned len=vec[2*i+1];char *p=m3ApiOffsetToPtr(vec[2*i]);m3ApiCheckMem(p,len);
        if(!append(io->output,p,len))m3ApiReturn(51);*done+=len;}
    m3ApiReturn(0);
}
static m3ApiRawFunction(readv_guest){
    m3ApiReturnType(uint32_t);m3ApiGetArg(uint32_t,fd);m3ApiGetArgMem(uint32_t*,vec);m3ApiGetArg(uint32_t,n);m3ApiGetArgMem(uint32_t*,done);
    IO *io=m3_GetUserData(runtime);if(fd!=0 && fd!=4)m3ApiReturn(8);
    const Buffer *in=fd?&io->file:io->input;unsigned *pos=fd?&io->filepos:&io->cursor;
    if(n>1024)m3ApiReturn(28);m3ApiCheckMem(vec,n*8);m3ApiCheckMem(done,4);*done=0;
    for(unsigned i=0;i<n;i++){unsigned len=vec[2*i+1];char *p=m3ApiOffsetToPtr(vec[2*i]);m3ApiCheckMem(p,len);
        if(len>in->size-*pos)len=in->size-*pos;if(len)memcpy(p,in->data+*pos,len);*pos+=len;*done+=len;}
    m3ApiReturn(0);
}
static m3ApiRawFunction(fdstat){
    m3ApiReturnType(uint32_t);m3ApiGetArg(uint32_t,fd);m3ApiGetArgMem(uint8_t*,p);m3ApiCheckMem(p,24);memset(p,0,24);p[0]=fd<=2?2:fd==3?3:4;m3ApiReturn(fd<=4?0:8);
}
static m3ApiRawFunction(prestat){
    m3ApiReturnType(uint32_t);m3ApiGetArg(uint32_t,fd);m3ApiGetArgMem(uint32_t*,p);if(fd!=3)m3ApiReturn(8);m3ApiCheckMem(p,8);p[0]=0;p[1]=1;m3ApiReturn(0);
}
static m3ApiRawFunction(dirname_guest){
    m3ApiReturnType(uint32_t);m3ApiGetArg(uint32_t,fd);m3ApiGetArgMem(char*,p);m3ApiGetArg(uint32_t,len);
    if(fd!=3 || !len)m3ApiReturn(8);m3ApiCheckMem(p,1);*p='.';m3ApiReturn(0);
}
static m3ApiRawFunction(open_guest){
    m3ApiReturnType(uint32_t);m3ApiGetArg(uint32_t,fd);m3ApiGetArg(uint32_t,flags);m3ApiGetArgMem(char*,p);m3ApiGetArg(uint32_t,n);m3ApiGetArg(uint32_t,of);
    m3ApiGetArg(uint64_t,r1);m3ApiGetArg(uint64_t,r2);m3ApiGetArg(uint32_t,f);m3ApiGetArgMem(uint32_t*,result);
    if(fd!=3 || of || n>95)m3ApiReturn(44);m3ApiCheckMem(p,n);m3ApiCheckMem(result,4);
    char path[96];memcpy(path,p,n);path[n]=0;IO *io=m3_GetUserData(runtime);if(io->file.data)m3ApiReturn(33);
    if(!load_file(path,&io->file))m3ApiReturn(44);io->filepos=0;*result=4;m3ApiReturn(0);
}
static m3ApiRawFunction(close_guest){m3ApiReturnType(uint32_t);m3ApiGetArg(uint32_t,fd);IO *io=m3_GetUserData(runtime);if(fd==4){free(io->file.data);io->file=(Buffer){0};}m3ApiReturn(0);}
static m3ApiRawFunction(unsupported){m3ApiReturnType(uint32_t);m3ApiReturn(58);}
static m3ApiRawFunction(random_guest){m3ApiReturnType(uint32_t);m3ApiGetArgMem(uint8_t*,p);m3ApiGetArg(uint32_t,n);m3ApiCheckMem(p,n);uint32_t v=ioc_read(1);for(unsigned i=0;i<n;i++){v=v*1664525u+1013904223u;p[i]=v>>24;}m3ApiReturn(0);}
static m3ApiRawFunction(exit_guest){m3ApiGetArg(uint32_t,code);((IO*)m3_GetUserData(runtime))->status=code;return "guest exited";}
static m3ApiRawFunction(ioc_read_guest){m3ApiReturnType(uint32_t);m3ApiGetArg(uint32_t,reg);m3ApiReturn(ioc_read(reg));}
static m3ApiRawFunction(ioc_submit_guest){m3ApiReturnType(uint32_t);m3ApiGetArg(uint32_t,dev);m3ApiGetArg(uint32_t,op);m3ApiGetArg(uint32_t,a);m3ApiGetArg(uint32_t,b);
    if(dev==13 && op==7){
        if(b>4096)m3ApiReturn(0);
        uint8_t *pixels=m3ApiOffsetToPtr(a);m3ApiCheckMem(pixels,b);
        m3ApiReturn(ioc_submit(dev,op,(uintptr_t)pixels,b));
    }
    if((dev==9 || dev==10 || dev==11) && op==15)return "DMA into a child module is unsupported";
    m3ApiReturn(ioc_submit(dev,op,a,b));}

/* The optional shell is a guest process. Bind its imports only for the
 * explicit Stitch launch path and reuse the normal child WASM sandbox. */
#define STITCH_QUERY(name,index) static m3ApiRawFunction(name){m3ApiReturnType(uint32_t);m3ApiReturn(stitch_adapter(index,0,0));}
#define STITCH_WRITE(name,index) static m3ApiRawFunction(name){m3ApiGetArg(int32_t,a);stitch_adapter(index,a,0);m3ApiSuccess();}
STITCH_QUERY(st_read,0)
STITCH_QUERY(st_submit,3)
STITCH_QUERY(st_cursor,4)
STITCH_QUERY(st_size,5)
STITCH_WRITE(st_edit,1)
STITCH_WRITE(st_move,6)
static m3ApiRawFunction(st_draw){stitch_adapter(2,0,0);m3ApiSuccess();}
static m3ApiRawFunction(st_erase){m3ApiGetArg(int32_t,a);m3ApiGetArg(int32_t,b);stitch_adapter(7,a,b);m3ApiSuccess();}

int process(const Buffer *binary,const Buffer *input,Buffer *out,int inspect){
    IO io={input,out};IM3Environment env=m3_NewEnvironment();if(!env)return 1;
    IM3Runtime rt=m3_NewRuntime(env,262144,&io);IM3Module mod=NULL;IM3Function fn=NULL;
    M3Result e=rt?m3_ParseModule(env,&mod,binary->data,binary->size):"Insufficient RAM";
    if(!e){m3_SetResourceLimit(rt,c_m3Limit_MemoryBytes,ioc_read(8));e=m3_LoadModule(rt,mod);if(e)m3_FreeModule(mod);}
#define LINK(ns,name,sig,cb) if(!e){e=m3_LinkRawFunction(mod,ns,name,sig,cb);if(e==m3Err_functionLookupFailed)e=NULL;}
#define WASI(name,sig,cb) LINK("wasi_snapshot_preview1",name,sig,cb)
    WASI("fd_write","i(iiii)",writev_guest);WASI("fd_read","i(iiii)",readv_guest);WASI("fd_close","i(i)",close_guest);
    WASI("fd_fdstat_get","i(ii)",fdstat);WASI("fd_prestat_get","i(ii)",prestat);WASI("fd_prestat_dir_name","i(iii)",dirname_guest);
    WASI("path_open","i(iiiiiIIii)",open_guest);WASI("fd_seek","i(iIii)",unsupported);WASI("fd_fdstat_set_flags","i(ii)",unsupported);
    WASI("random_get","i(ii)",random_guest);WASI("clock_time_get","i(iIi)",unsupported);WASI("proc_exit","v(i)",exit_guest);
    LINK("industrial_v1","read","i(i)",ioc_read_guest);LINK("industrial_v1","submit","i(iiii)",ioc_submit_guest);
    if(inspect==2){
        LINK("stitch_v1","read","i()",st_read);LINK("stitch_v1","edit","v(i)",st_edit);
        LINK("stitch_v1","draw","v()",st_draw);LINK("stitch_v1","submit","i()",st_submit);
        LINK("stitch_v1","cursor","i()",st_cursor);LINK("stitch_v1","size","i()",st_size);
        LINK("stitch_v1","move","v(i)",st_move);LINK("stitch_v1","erase","v(ii)",st_erase);
        if(!e)e=m3_FindFunction(&fn,rt,"session");
    }else     if(!e){e=m3_FindFunction(&fn,rt,"industrial_main");if(e)e=m3_FindFunction(&fn,rt,"_start");}
    if(!e && inspect!=1){e=m3_CallV(fn);if(!e && m3_GetRetCount(fn)==1){uint32_t result=0;e=m3_GetResultsV(fn,&result);io.status=(int)result;}}
    if(e && !strcmp(e,"guest exited"))e=NULL;
    if(e){print_text(e);print_text("\n");io.status=1;}
    free(io.file.data);if(rt)m3_FreeRuntime(rt);m3_FreeEnvironment(env);return io.status;
}
