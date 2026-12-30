/* File services shared by the native editor and its Cerberus installer. */
#include <string.h>
#include <stdio.h>
extern int cerberus_file(const char *);
extern int cerberus_read(const char *,unsigned,unsigned char *,unsigned);
extern int ioc_disk_usage(const char *,unsigned *);
extern const char *ioc_addfile(const char *,const unsigned char *,unsigned);
extern const char *ioc_movefile(const char *,const char *);

static const char *save_file(const char *path,const unsigned char *data,unsigned size){
    if(!cerberus_file(path))return ioc_addfile(path,data,size);
    char pending[100],backup[100];
    if(strlen(path)>92)return "File name too long";
    snprintf(pending,sizeof(pending),"%s.np-new",path);
    snprintf(backup,sizeof(backup),"%s.np-old",path);
    if(cerberus_file(pending)||cerberus_file(backup))return "Recover the .np-new or .np-old files first";
    const char *error=ioc_addfile(pending,data,size);
    if(error)return error;
    error=ioc_movefile(path,backup);
    if(error){ioc_movefile(pending,NULL);return error;}
    error=ioc_movefile(pending,path);
    if(error){
        if(ioc_movefile(backup,path))return "Restore the original from .np-old";
        ioc_movefile(pending,NULL);
        return error;
    }
    return ioc_movefile(backup,NULL);
}

#ifdef NOTEPAD_INSTALL
#include "notepad_image.h"
extern void cerberus_print(const char *);
unsigned industrial_main(void){
    const char *err=save_file("home/notepad.wasm",editor,sizeof(editor));
    cerberus_print(err?err:"Installed Notepad-- 1.1. Run notepad.wasm");
    cerberus_print("\n");
    return err!=NULL;
}
#else
#define IOC_DASHBOARD
#include "openos.c"

static const char *filename_arg(lua_State *L){
    size_t n;
    const char *s=luaL_checklstring(L,1,&n);
    if(strlen(s)!=n||n>=100)luaL_error(L,"Invalid path");
    while(*s=='/')s++;
    if(!*s||strstr(s,"../")||strstr(s,"//"))luaL_error(L,"Invalid file name");
    return s;
}
static int read_file(lua_State *L){
    const char *s=filename_arg(L);
    unsigned n;
    if(!cerberus_file(s)||!ioc_disk_usage(s,&n)||n>262144)return 0;
    luaL_Buffer buf;
    char *p=luaL_buffinitsize(L,&buf,n);
    if(cerberus_read(s,0,(unsigned char *)p,n)!=(int)n)return luaL_error(L,"Disk read failed");
    luaL_pushresultsize(&buf,n);
    return 1;
}
static int write_file(lua_State *L){
    const char *s=filename_arg(L);
    size_t size;
    const unsigned char *data=(const unsigned char *)luaL_checklstring(L,2,&size);
    const char *err=size>262144?"File too large":save_file(s,data,size);
    if(err)return luaL_error(L,"%s",err);
    lua_pushboolean(L,1);
    return 1;
}
static int program_arguments(lua_State *L){lua_newtable(L);return 1;}
static int load_dashboard(lua_State *L){
    return luaL_loadbuffer(L,(const char *)profile,sizeof(profile),"@notepad.lua");
}
#endif
