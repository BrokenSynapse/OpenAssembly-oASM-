/* Cerberus uses the same checkpointable terminal and disk driver as the native runtime. */
#include "peripheral.h"
#include <string.h>
#include <stdlib.h>
#include <stdio.h>

extern void cerberus_print(const char *);
extern int cerberus_ls(const char *);
extern int cerberus_cat(const char *,unsigned);
extern void cerberus_clear(void);
extern int ioc_disk_usage(const char *,unsigned *);
extern int cerberus_walk(const char *,int,unsigned *);
extern int ioc_runfile_args(const char *,unsigned,const char *const *);
extern const char *ioc_movefile(const char *,const char *);
extern int cerberus_file(const char *);
extern const char *cerberus_copy(const char *,const char *);
extern int cerberus_dir(const char *);
extern const char *ioc_addfile(const char *,const unsigned char *,unsigned);
static char cwd[102]="/1/home";
static unsigned char packet[32768];
static char *word(char **rest){
    while(**rest==' ')(*rest)++;
    char *s=*rest;
    while(**rest && **rest!=' ')(*rest)++;
    if(**rest)*(*rest)++=0;
    return s;
}
static int arguments(char *text, const char **argv, unsigned cap){
    char *out=text;
    unsigned argc=0;
    while(*text){
        while(*text==' ')text++;
        if(!*text)break;
        if(argc==cap)return -1;
        argv[argc++]=out;
        char quote=0;
        while(*text && (quote || *text!=' ')){
            char c=*text++;
            if(c==92 && *text && quote!=39)*out++=*text++;
            else if(c==quote)quote=0;
            else if(!quote && (c=='"' || c==39))quote=c;
            else *out++=c;
        }
        if(quote)return -1;
        while(*text==' ')text++;
        *out++=0;
    }
    return (int)argc;
}
static int wasm_command(const char *line){
    while(*line==' ')line++;
    size_t n=strcspn(line," ");
    return n>5 && !strncmp(line+n-5,".wasm",5);
}
static int normalize(char out[102],const char *s){
    strcpy(out,*s=='/'?"/":cwd);
    while(*s){
        while(*s=='/')s++;
        unsigned n=strcspn(s,"/"),len=strlen(out);
        if(n==2 && !strncmp(s,"..",2)){char *last=strrchr(out,'/');if(last)last[last==out]=0;}
        else if(n && !(n==1 && *s=='.')){
            if(len+n+(len>1)>100)return 0;
            if(len>1)out[len++]='/';
            memcpy(out+len,s,n);out[len+n]=0;
        }
        s+=n;
    }
    return 1;
}
static void number(unsigned long long n){
    char s[22];unsigned i=sizeof(s)-1;s[i]=0;
    do{s[--i]='0'+n%10;n/=10;}while(n);cerberus_print(s+i);
}
// Numeric mounts are shell names. Keep on-disk APC manifests and WASM data paths stable.
extern void apc_invalidate_volume(void);
static unsigned active_volume=1;
static unsigned mount_id(const char *name,const char **tail){
    if(*name!='/'||name[1]<'1'||name[1]>'9')return 0;
    char *end;
    unsigned id=strtoul(name+1,&end,10);
    if(id>96||(*end&&*end!='/'))return 0;
    if(tail)*tail=end;
    return id;
}
static int select_volume(unsigned id,int init){
    if(id>32)return 0;
    if(id==active_volume)return 1;
    if(ioc_request(9,22,id==1?0:id,init)!=0x41504332u)return 0;
    active_volume=id;
    apc_invalidate_volume();
    return 1;
}
static int mount_exists(unsigned id){
    if(id==1)return 1;
    unsigned info=ioc_request(9,22,id,2);
    return info&&info<=0x1ffff;
}
static int resolve_mount(char *out,const char *absolute,int init){
    const char *tail;
    unsigned id=mount_id(absolute,&tail);
    if(!id)return 0;
    if(snprintf(out,102,"%s%s",id==1?"":"/home",tail)>=102)return 0;
    if(!*out)strcpy(out,"/");
    return select_volume(id,init);
}
static int path(char out[102],const char *s){
    char absolute[102];
    return normalize(absolute,s)&&resolve_mount(out,absolute,0);
}
static int same_volume(char out[102],const char *s){
    char absolute[102];
    return normalize(absolute,s)&&mount_id(absolute,NULL)==active_volume&&resolve_mount(out,absolute,0);
}
static void media_mounts(int detailed);
static void mounts(void){
    media_mounts(0);
}
static unsigned cursor,limit;
static unsigned take(void){return cursor<limit?packet[cursor++]:0;}
static int field(void){
    if(limit-cursor<2)return 0;
    unsigned n=take()<<8;n+=take();
    if(n>limit-cursor)return 0;
    for(unsigned i=0;i<n;i++){unsigned c=take();char s[2]={c>=32&&c<127?c:'.',0};cerberus_print(s);}
    return 1;
}
static int value(unsigned depth){
    if(cursor>=limit||depth>8)return 0;
    unsigned tag=take();
    if(tag<3){cerberus_print(tag==0?"nil":tag==1?"false":"true");return 1;}
    if(tag==5)return field();
    if(tag==3||tag==4){
        if(limit-cursor<8)return 0;
        unsigned long long v=0;for(unsigned i=0;i<8;i++)v=v*256+take();
        if(tag==3){if(v>>63){cerberus_print("-");v=0-v;}number(v);}
        else {double d;memcpy(&d,&v,8);char buf[40];snprintf(buf,sizeof(buf),"%.12g",d);cerberus_print(buf);}
        return 1;
    }
    if(tag!=6||limit-cursor<2)return 0;
    unsigned n=take()<<8;n+=take();
    for(unsigned i=0;i<n;i++){
        if(!value(depth+1))return 0;
        cerberus_print("  ");if(!value(depth+1))return 0;cerberus_print("\n");
    }
    return 1;
}
static void component(unsigned op,char *args){
    char *address=word(&args),*method=word(&args);
    if(op && !*address || op==2 && !*method){cerberus_print("Missing address or method\n");return;}
    unsigned len=0;packet[len++]=op;
    const char *fields[]={address,method};
    for(unsigned i=0;i<op;i++){unsigned n=strlen(fields[i]);packet[len++]=n>>8;packet[len++]=n;memcpy(packet+len,fields[i],n);len+=n;}
    if(op==2){
        unsigned argc=len++;packet[argc]=0;
        while(*args){
            char *arg=word(&args);if(!*arg)break;
            if(packet[argc]==255){cerberus_print("Too many arguments\n");return;}
            packet[argc]++;
            char *end;long long v=strtoll(arg,&end,10);
            if(!*end){packet[len++]=3;for(int shift=56;shift>=0;shift-=8)packet[len++]=(unsigned long long)v>>shift;}
            else if(!strcmp(arg,"true")||!strcmp(arg,"false"))packet[len++]=1+!strcmp(arg,"true");
            else {unsigned n=strlen(arg);packet[len++]=5;packet[len++]=n>>8;packet[len++]=n;memcpy(packet+len,arg,n);len+=n;}
        }
    }
    limit=ioc_peripheral_exchange(packet,len,sizeof(packet));cursor=0;
    if(!limit){cerberus_print("Component bus unavailable\n");return;}
    if(take()==0){field();}else{unsigned n=take();while(n-- && value(0))cerberus_print(" ");}
    cerberus_print("\n");
}
#include "cerberus_http.h"
#include "cerberus_packages.h"
#include "cerberus_apc.h"
// Both inline editors ask the same mount resolver for completions.
void mount_complete(char *line,unsigned *pos,unsigned *len,unsigned max){
    unsigned start=*pos;
    while(start&&line[start-1]!=' ')start--;
    if(start==*pos||*pos-start>100)return;
    char arg[102],absolute[102],file[102],key[102],common[102]={0};
    memcpy(arg,line+start,*pos-start);arg[*pos-start]=0;
    if(!normalize(absolute,arg))return;
    const char *tail;
    unsigned id=mount_id(absolute,&tail);
    if(!id)return;
    if(!*tail&&arg[strlen(arg)-1]!='/'){
        if(mount_exists(id))strcpy(common,"/");
    }else if(resolve_mount(key,absolute,0)){
        unsigned n=strlen(key);
        if(arg[strlen(arg)-1]=='/'&&n>1&&n<100)strcat(key,"/");
        unsigned prefix=strlen(key+1);
        file[0]=0;
        while(cerberus_next_file(key+1,file,file)){
            const char *rest=file+prefix;
            if(!*common){
                unsigned size=strcspn(rest,"/");
                if(rest[size])size++;
                memcpy(common,rest,size);
                if(!size)break;
            }else{
                unsigned i=0;while(common[i]&&common[i]==rest[i])i++;
                common[i]=0;if(!i)break;
            }
        }
        if(!select_volume(1,0))return;
    }
    unsigned n=strlen(common);
    if(n&&n+*len<=max){
        memmove(line+*pos+n,line+*pos,*len-*pos+1);memcpy(line+*pos,common,n);
        *len+=n;*pos+=n;
    }
}
#include "cerberus_media.h"
#include "cerberus_utilities.h"
extern char *cerberus_prompt_line(const char *, const char *, const char *);
static const char *commands=
#ifdef K9_HOST
    "k9 display play pause stop "
#endif
    "fastfetch pwd cd ls cat head cp copy rename mv rm touch clear cls write echo components methods invoke uptime cpu lscpu lspci lsmem lsblk df taskset ip hexdump find du sleep list address exit wget pastebin apc pkg upgrade grep bg fg help";
#include "cerberus_fetch.h"
#ifdef K9_HOST
#include "cerberus_display.h"
#endif
extern void cerberus_capture(char *);
extern unsigned cerberus_captured(void);
static char pipes[2][65537];
static int execute_inner(char *args,char *input){
    do{
        char *cmd=word(&args),name[102];
        if(!*cmd)continue;
        if(media_command(cmd,args))continue;
#ifdef K9_HOST
        if(!strcmp(cmd,"display")){display_command(args);continue;}
#endif
        if(!strcmp(cmd,"fastfetch"))fastfetch(args);
        else if(!strcmp(cmd,"help")){
#ifdef K9_HOST
            if(!strcmp(args,"display"))display_help();
            else if(!strcmp(args,"play")||!strcmp(args,"pause")||!strcmp(args,"stop"))
                cerberus_print("play /3/cat.mdk   pause /3/cat.mdk   stop /3/cat.mdk\nPlay resumes a paused disc. Use ls / to find the optical drive.\n");
            else if(!strcmp(args,"k9"))cerberus_print("k9 starts the desktop. In its Terminal type k9 exit to unload it until next boot.\n");
            else
#endif
            if(!strcmp(args,"copy")||!strcmp(args,"cp"))apc_message("copy SOURCE DEST   Copy to a file or folder. Example: cp /3/cat.mdk /1/home/");
            else if(!strcmp(args,"rename"))apc_message("rename PATH NEW_NAME   Rename on the same drive. Example: rename /4/cat.mdk mix.mdk");
            else if(!strcmp(args,"apc"))apc_help();
            else if(!help_utility(args)){
                cerberus_print(commands);cerberus_print("\nUse help COMMAND or COMMAND --help for APC and system utility usage.\n");
            }
        }
        else if(!strcmp(cmd,"pwd")){cerberus_print(cwd);cerberus_print("\n");}
        else if(!strcmp(cmd,"echo")){cerberus_print(args);cerberus_print("\n");}
        else if(!strcmp(cmd,"uptime")){number(ioc_powered_ticks()/20);cerberus_print(" s\n");}
        else if(!strcmp(cmd,"cpu")){number(ioc_cpu_count());cerberus_print(" logical CPUs\n");}
        else if(!strcmp(cmd,"address"))cerberus_print("00000000-0000-4000-8000-000000000000\n");
        else if(!strcmp(cmd,"find")||!strcmp(cmd,"du")){
            unsigned bytes=0;
            if(!strcmp(cmd,"find")&&normalize(name,*args?args:".")&&!strcmp(name,"/")){mounts();continue;}
            if(!path(name,*args?args:".") || !( !strcmp(cmd,"du") ? ioc_disk_usage(name+1,&bytes) : cerberus_walk(name+1,1,&bytes)))
                cerberus_print("Path unavailable\n");
            else if(!strcmp(cmd,"du")){number(bytes);cerberus_print(" bytes\n");}
        }
        else if(!strcmp(cmd,"sleep")){
            char *end;
            unsigned long seconds=strtoul(args,&end,10);
            if(!*args||*args=='-'||*end)cerberus_print("Usage: sleep SECONDS\n");
            else{
                uint64_t start=ioc_powered_ticks();
                while(ioc_powered_ticks()-start<(uint64_t)seconds*20)ioc_request(8,20,0,0);
            }
        }
        else if(!strcmp(cmd,"clear") || !strcmp(cmd,"cls"))cerberus_clear();
        else if(!strcmp(cmd,"components"))component(0,args);
        else if(!strcmp(cmd,"methods"))component(1,args);
        else if(!strcmp(cmd,"invoke"))component(2,args);
        else if(!strcmp(cmd,"exit"))return 1;
        else if(!strcmp(cmd,"upgrade")){
#ifdef K9_DESKTOP
            cerberus_print("Run k9 exit before upgrading Cerberus.\n");
            continue;
#endif
            if(*args)cerberus_print("Usage: upgrade\n");
            else{
                cerberus_print("Upgrading from the OS disc...\n");
                ioc_request(13,39,0,0);
                cerberus_print("Upgrade refused or interrupted. Insert the matching disc and close other tasks.\n");
            }
        }
        else if(!strcmp(cmd,"pkg"))package_command(args);
        else if(!strcmp(cmd,"apc"))apc_command(args);
        else if(utility(cmd,args)){}
        else if(!strcmp(cmd,"wget")||!strcmp(cmd,"pastebin")){
            char url[256],*source=word(&args);
            int run=0;
            if(!strcmp(cmd,"pastebin")){
                char *id=word(&args);
                run=!strcmp(source,"run");
                if((!run && strcmp(source,"get"))||(run && *args)||!*id||strlen(id)>64||strspn(id,"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789")!=strlen(id)){
                    cerberus_print("Usage: pastebin get ID FILE or pastebin run ID\n");continue;
                }
                snprintf(url,sizeof(url),"https://pastebin.com/raw/%s",id);source=url;
            }
            char *dest=word(&args);
            if(!*dest && !strcmp(cmd,"wget")){
                char *base=strrchr(source,'/');if(base)dest=base+1;
            }
            if(!run && (!*dest||*args||!path(name,dest))){cerberus_print("Expected a destination file\n");continue;}
            const char *err=download(source,run?NULL:name+1);
            if(err || !run){cerberus_print(err?err:"Saved.");cerberus_print("\n");}
        }
        else if(!strcmp(cmd,"rm")||!strcmp(cmd,"mv")){
            char dst[102];
            char *src=word(&args),*target=word(&args);
            int moving=!strcmp(cmd,"mv");
            if(!*src||*args||moving!=(*target!=0)||!path(name,src)||(moving&&!same_volume(dst,target))){
                cerberus_print("Usage: rm FILE or mv SOURCE DEST\n");continue;
            }
            const char *err=ioc_movefile(name+1,moving?dst+1:NULL);
            if(err){cerberus_print(err);cerberus_print("\n");}
        }
        else if(!strcmp(cmd,"grep")&&!input){
            char *pattern=word(&args),*filename=word(&args);
            if(!*pattern||!*filename||*args||!path(name,filename)){cerberus_print("Usage: grep PATTERN FILE\n");continue;}
            unsigned char block[512];
            extern int cerberus_read(const char *,unsigned,unsigned char *,unsigned);
            unsigned at=0,used=0;char *text=NULL;
            for(;;){
                int n=cerberus_read(name+1,at,block,sizeof(block));
                if(n<0){cerberus_print("File unavailable\n");break;}
                unsigned from=0;
                for(unsigned i=0;i<=(unsigned)n;i++){
                    if(i<(unsigned)n && block[i]!='\n')continue;
                    if(i>from || used){
                        char *newtext=used+i-from>65536?NULL:realloc(text,used+i-from+1);
                        if(!newtext){cerberus_print("Line exceeds available buffer\n");goto grep_finished;}
                        text=newtext;
                        memcpy(text+used,block+from,i-from);used+=i-from;text[used]=0;
                    }
                    if(i<(unsigned)n || n==0){
                        if(text && strstr(text,pattern)){cerberus_print(text);cerberus_print("\n");}
                        used=0;
                    }
                    from=i+1;
                }
                at+=n;if(!n)break;
            }
            grep_finished: free(text);
        }
        else if(input && (!strcmp(cmd,"grep")||!strcmp(cmd,"head")||!strcmp(cmd,"cat"))){
            unsigned lines=~0u;
            if(!strcmp(cmd,"head")){
                if(!*args)lines=10;
                else{
                    if(strcmp(word(&args),"-n") || !*args || strspn(args,"0123456789")!=strlen(args)){
                        cerberus_print("Usage: head -n COUNT\n");continue;
                    }
                    lines=strtoul(args,NULL,10);
                }
            }
            while(*input && lines){
                char *next=strchr(input,'\n');
                if(next)*next=0;
                if(strcmp(cmd,"grep")||strstr(input,args)){
                    cerberus_print(input);if(next)cerberus_print("\n");lines--;
                }
                if(!next)break;
                input=next+1;
            }
        }
        else if(!strcmp(cmd,"head")||!strcmp(cmd,"touch")){
            char *first=word(&args);
            unsigned lines=10;
            if(!strcmp(cmd,"head")&&!strcmp(first,"-n")){
                char *count=word(&args),*end;
                lines=strtoul(count,&end,10);
                if(!*count||*end||*count=='-'){cerberus_print("Invalid line count\n");continue;}
                first=word(&args);
            }
            if(!*first||!path(name,first)){cerberus_print("Expected a file path\n");continue;}
            const char *error=NULL;
            if(!strcmp(cmd,"head")){
                if(!cerberus_cat(name+1,lines))error="File unavailable";
            }else if(!strcmp(cmd,"touch")){
                if(!cerberus_file(name+1))error=ioc_addfile(name+1,(const unsigned char*)"",0);
            }
            if(error){cerberus_print(error);cerberus_print("\n");}
        }
        else if(!strcmp(cmd,"list")||!strcmp(cmd,"ls")||!strcmp(cmd,"cat")||!strcmp(cmd,"cd")||!strcmp(cmd,"write")){
            char *arg=word(&args);
            char absname[102];
            int cd=!strcmp(cmd,"cd"),ls=!strcmp(cmd,"ls")||!strcmp(cmd,"list");
            if(!normalize(absname,*arg?arg:cd?"/1/home":".")){cerberus_print("Path too long\n");continue;}
            if(!strcmp(absname,"/")){
                if(cd)strcpy(cwd,"/");
                else if(ls)mounts();
                else cerberus_print("Expected a file\n");
                continue;
            }
            const char *tail=NULL;
            unsigned id=mount_id(absname,&tail);
            if(id&&!*tail){
                if(!mount_exists(id)){cerberus_print("Volume unavailable\n");continue;}
                if(cd){strcpy(cwd,absname);continue;}
                if(!ls){cerberus_print("Expected a file\n");continue;}
            }
            if(!resolve_mount(name,absname,0)){cerberus_print("Volume unavailable or unformatted\n");continue;}
            const char *rel=name+1;
            if(cd&&cerberus_dir(rel))strcpy(cwd,absname);
            else if(ls&&cerberus_ls(rel))continue;
            else if(!strcmp(cmd,"cat")&&cerberus_cat(rel,~0u))continue;
            else if(!strcmp(cmd,"write")){
                const char *err=ioc_addfile(rel,(unsigned char*)args,strlen(args));if(err){cerberus_print(err);cerberus_print("\n");}
            }else cerberus_print("Path unavailable\n");
        }else if(strlen(cmd)>5 && !strcmp(cmd+strlen(cmd)-5,".wasm")){
            const char *argv[128];
            int argc=arguments(args,argv,128);
            if(argc<0)cerberus_print("Invalid program arguments\n");
            else if(!path(name,cmd)||!cerberus_file(name+1))cerberus_print("File unavailable\n");
            else{
                int status=ioc_runfile_args(name+1,(unsigned)argc,argv);
                if(status<0)cerberus_print("Program failed\n");
                else{cerberus_print("Exit ");number(status);cerberus_print("\n");}
            }
        }else cerberus_print("Unknown command. Type help.\n");
    }while(0);
    return 0;
}
static int execute(char *line,char *input){
    int result=execute_inner(line,input);
    return select_volume(1,0)?result:1;
}
static int pipeline_inner(char *line){
    char *input=NULL;
    unsigned stage=0;
    while(*line){
        char *operator=strpbrk(line,"|<>");
        if(!operator)return execute(line,input);
        char op=*operator;*operator++=0;
        char *end=line+strlen(line);while(end>line && end[-1]==' ')*--end=0;
        while(*operator==' ')operator++;
        if(!*operator){cerberus_print("Missing redirection target or stage\n");return 0;}
        if(op=='<'){
            char name[102];char *file=word(&operator);
            if(input||!path(name,file)||!cerberus_file(name+1)){cerberus_print("Input file unavailable\n");return 0;}
            char *buffer=pipes[1];cerberus_capture(buffer);
            int ok=cerberus_cat(name+1,~0u);unsigned n=cerberus_captured();
            if(!ok||n>65536){cerberus_print("Input exceeds pipe capacity or read failed\n");return 0;}
            buffer[n]=0;input=buffer;if(!select_volume(1,0))return 1;
            if(*operator){
                while(*operator==' ')operator++;
                if(*operator!='|'&&*operator!='>'){cerberus_print("Unexpected input redirection\n");return 0;}
                memmove(line+strlen(line),operator,strlen(operator)+1);
                continue;
            }
            return execute(line,input);
        }
        char dest[102];unsigned destination=1;
        if(op=='>'){
            char *target=word(&operator);
            if(*operator||!path(dest,target)||cerberus_dir(dest+1)||cerberus_file(dest+1)){
                cerberus_print("Expected a new destination file\n");return 0;
            }
        }
        destination=active_volume;if(!select_volume(1,0))return 1;
        char *buffer=pipes[stage++%2];
        cerberus_capture(buffer);
        int quit=execute(line,input);
        unsigned n=cerberus_captured();
        if(n>65536){cerberus_print("Output exceeds 64 KiB pipe capacity\n");return 0;}
        if(quit)return quit;
        buffer[n]=0;
        if(op=='>'){
            if(!select_volume(destination,0))return 1;
            const char *err=ioc_addfile(dest+1,(unsigned char*)buffer,n);
            if(err){cerberus_print(err);cerberus_print("\n");}
            return 0;
        }
        line=operator;input=buffer;
    }
    return 0;
}
static int pipeline(char *line){
    int result=pipeline_inner(line);
    return select_volume(1,0)?result:1;
}
// Both front ends dispatch through the same parser, job manager and filesystem.
static int run_task(char *command){
#ifdef K9_DESKTOP
    ioc_request(13,6,0,0); // A fork inherits our display. Release its copy.
#endif
    pipeline(command);
    ioc_task_finish(0);
    return 1;
}
static int shell_dispatch(char *args){
    int affinity_command=!strncmp(args,"taskset -c ",11);
    if(affinity_command||!strncmp(args,"bg ",3)||!strncmp(args,"fg ",3)){
        char *command=args+(affinity_command?11:3);
        int lane=-1;
        if(affinity_command){
            lane=affinity(word(&command));
            if(lane<0||!*command){help_utility("taskset");return 0;}
        }else if(!strncmp(command,"-j ",3)){
            command+=3;char *end;
            long n=strtol(command,&end,10);
            if(end==command||*end!=' '||!end[1]||n<0||n>65535){cerberus_print("Usage: bg|fg [-j CPU] COMMAND\n");return 0;}
            lane=(int)n;command=end+1;
        }
        int id=ioc_task_fork(affinity_command||*args=='f',lane);
        if(id<0)cerberus_print("Task unavailable\n");
        else if(id==0){return run_task(command);}
        else{cerberus_print("Task ");number(id);cerberus_print("\n");}
    }else if(!strpbrk(args,"|<>") && wasm_command(args)){
        int id=ioc_task_fork(1,-1);
        if(id<0)cerberus_print("Task unavailable\n");
        else if(id==0){return run_task(args);}
    }else return pipeline(args);
    return 0;
}
#ifndef K9_DESKTOP
unsigned industrial_main(void){
#ifdef STITCH_INLINE
    extern char *stitch_prompt_line(const char *,const char *,const char *);
    int stitch=0, dismissed=0;
#endif
    ioc_banner("Cerberus | native wasm32 shell","Type help to list available commands.");
    unsigned catalog_size=0;
    unsigned char *catalog=apc_read(APC_INDEX,65535,&catalog_size);
    if(catalog){apc_completions(catalog,catalog_size);free(catalog);}
#ifdef K9_HOST
    if(!catalog)strcpy(package_names,"k9 ");
    ApcPackage desktop;
    start_desktop=apc_installed("k9",&desktop)&&!strcmp(desktop.target,"home/k9.wasm")
        &&cerberus_file(desktop.target);
#endif
    for(;;){
#ifdef K9_HOST
        if(start_desktop){
            start_desktop=0;
            if(!cerberus_file("home/k9.wasm"))cerberus_print("Install K9 with APC first. Type help apc.\n");
            else{
                cerberus_print("Starting K9...\n");
                int result=ioc_runfile_args("home/k9.wasm",0,NULL);
                cerberus_print(result==0?"Returned to Cerberus. Type k9 to restart the desktop.\n":
                    "K9 stopped. Check memory, try display auto, or reinstall K9.\n");
#ifdef STITCH_INLINE
                dismissed=1;stitch=0;
#endif
            }
        }
#endif
        char prompt[120];
#ifdef STITCH_INLINE
        /* Keep the child execution slot free for applications and installers. */
        unsigned char header[17];
        int installed=cerberus_read("home/stitch.wasm",0,header,sizeof(header))==sizeof(header)
            && !memcmp(header,"\0asm\1\0\0\0\0\7\6Stitch",sizeof(header));
        if(!installed)dismissed=0;
        if(installed&&!dismissed&&!stitch)cerberus_print("Stitch 1.0 / Cerberus\n");
        stitch=installed&&!dismissed;
        snprintf(prompt,sizeof(prompt),stitch?"stitch:%s # ":"%s # ",cwd);
        char *args=(stitch?stitch_prompt_line:cerberus_prompt_line)(prompt,commands,package_names);
        if(stitch&&(!args||!strcmp(args,"exit"))){
            dismissed=1;stitch=0;cerberus_print("Returned to Cerberus.\n");continue;
        }
#else
        snprintf(prompt,sizeof(prompt),"%s # ",cwd);
        char *args=cerberus_prompt_line(prompt,commands,package_names);
#endif
        if(!args)return 0;
#ifdef K9_HOST
        if(!strcmp(args,"k9")||!strcmp(args,"k9.wasm")||!strcmp(args,"/1/home/k9.wasm")){
            start_desktop=1;
            continue;
        }
#endif
        if(shell_dispatch(args))return 0;
    }
}

#endif
