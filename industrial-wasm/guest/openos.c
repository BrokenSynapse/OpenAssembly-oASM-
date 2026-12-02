/* Boot the installed OpenOS tree under the reference Lua runtime. */
#include "peripheral.h"
#include "fetch_view.h"
#include "lua.h"
#include "lauxlib.h"
#include "lualib.h"
#include "openos_image.h"

// This is a Lua allocation quota. WASI and allocator metadata also occupy RAM.
extern unsigned char __heap_base;
static size_t heap_limit, heap_used;
static lua_Alloc original_alloc;
static void *original_ud;
static void *metered_alloc(void *ud, void *ptr, size_t old, size_t size) {
    (void)ud;
    if (!ptr) old=0; // Lua passes a type tag for fresh allocations.
    if (size>old && size-old>heap_limit-heap_used) return NULL;
    void *result=original_alloc(original_ud,ptr,old,size);
    if (result || !size) heap_used=heap_used-old+size;
    return result;
}
static int memory_info(lua_State *L) {
    lua_pushinteger(L,lua_toboolean(L,1)?heap_limit-heap_used:heap_limit);
    return 1;
}
static int peripheral(lua_State *L) {
    size_t n; const unsigned char *s=(const unsigned char*)luaL_checklstring(L,1,&n);
    unsigned count=0;
    if(n && n<=32768 && ioc_request(12,5,(uintptr_t)s,n)){
        while(!(count=ioc_request(12,3,0,0))) {}
    }
    if(!count)return luaL_error(L,"invalid peripheral request or response");
    luaL_Buffer b;char *data=luaL_buffinitsize(L,&b,count);
    if(ioc_request(12,6,(uintptr_t)data,count)!=count)
        return luaL_error(L,"invalid bulk peripheral reply");
    luaL_pushresultsize(&b,count);return 1;
}
static int console_cells(lua_State *L) {
    size_t count;
    const char *packet=luaL_checklstring(L,1,&count);
    lua_pushboolean(L,count>0 && count<=24000 && count%12==0 &&
        ioc_request(8,37,(uintptr_t)packet,count)==1);
    return 1;
}
static int request(lua_State *L) {
    unsigned reply = ioc_request(8, luaL_checkinteger(L,1), luaL_optinteger(L,2,0), luaL_optinteger(L,3,0));
    lua_pushinteger(L, reply);
    return 1;
}
static int show_fetch(lua_State *L) {
    const char *art=luaL_checkstring(L,1);
    unsigned row=(unsigned)luaL_checkinteger(L,2);
    unsigned palette[10];
    luaL_checktype(L,3,LUA_TTABLE);
    for(int i=0;i<10;i++){
        lua_geti(L,3,i+1);
        palette[i]=(unsigned)luaL_checkinteger(L,-1);
        lua_pop(L,1);
    }
    lua_pushboolean(L,ioc_fetch_inline(art,row,palette));
    return 1;
}
static int graphics(lua_State *L) {
    lua_pushinteger(L,ioc_request(13,luaL_checkinteger(L,1),
                                  luaL_optinteger(L,2,0),luaL_optinteger(L,3,0)));
    return 1;
}
static int storage(lua_State *L) {
    unsigned op=luaL_checkinteger(L,1);
    luaL_argcheck(L, op<=2, 1, "invalid storage operation");
    lua_pushinteger(L,ioc_request(9,op,luaL_optinteger(L,2,0),luaL_optinteger(L,3,0)));
    return 1;
}
static int blockread(lua_State *L) {
    uint8_t buf[1024];
    unsigned dev=luaL_checkinteger(L,1);
    luaL_argcheck(L,dev==9 || dev==10,1,"invalid device");
    unsigned n=ioc_request(dev,15,luaL_checkinteger(L,2),(uintptr_t)buf);
    if(n>sizeof(buf)) return luaL_error(L,"invalid block length");
    lua_pushlstring(L,(char *)buf,n);
    return 1;
}
static int floppy(lua_State *L) {
    unsigned op=luaL_checkinteger(L,1);
    luaL_argcheck(L,op<=10,1,"invalid operation");
    lua_pushinteger(L,ioc_request(10,op,luaL_optinteger(L,2,0),luaL_optinteger(L,3,0)));
    return 1;
}
static int optical(lua_State *L) {
    unsigned op=luaL_checkinteger(L,1);
    luaL_argcheck(L,op<=10,1,"invalid operation");
    lua_pushinteger(L,ioc_request(11,op,luaL_optinteger(L,2,0),luaL_optinteger(L,3,0)));
    return 1;
}
static int uptime(lua_State *L) {
    lua_pushnumber(L, ioc_read(1) / 800.0);
    return 1;
}
#ifdef IOC_DASHBOARD
static int read_file(lua_State *L);
static int write_file(lua_State *L);
static int load_dashboard(lua_State *L);
static int program_arguments(lua_State *L);
#endif
int industrial_main(void) {
    lua_State *L = luaL_newstate();
    if (!L) return 1;
    unsigned physical=ioc_read(8);
    size_t reserved=(uintptr_t)&__heap_base+65536u;
    if(physical<=reserved) { lua_close(L); return 1; }
    heap_limit=physical-reserved;
    heap_used=(size_t)lua_gc(L,LUA_GCCOUNT)*1024+lua_gc(L,LUA_GCCOUNTB);
    if(heap_used>=heap_limit) { lua_close(L); return 1; }
    original_alloc=lua_getallocf(L,&original_ud);
    lua_setallocf(L,metered_alloc,NULL);
    luaL_openlibs(L);
    lua_pushliteral(L,LUA_RELEASE); lua_setglobal(L,"ioc_lua_release");
    lua_register(L,"ioc_heap",memory_info);
    lua_register(L,"ioc_peripheral",peripheral);
    lua_register(L,"blockread",blockread);
    lua_register(L,"floppy",floppy);
    lua_register(L,"optical",optical);
    lua_register(L, "storage", storage);
    lua_register(L, "gpu", graphics);
    lua_register(L, "ioc_show_fetch", show_fetch);
    lua_register(L, "console", request);
    lua_register(L, "console_cells", console_cells);
    lua_register(L, "uptime", uptime);
#ifdef IOC_DASHBOARD
    lua_register(L, "dashboard_read", read_file);
    lua_register(L, "dashboard_write", write_file);
    lua_register(L, "dashboard_args", program_arguments);
#endif
    lua_newtable(L);
    for (unsigned i=0; i<sizeof(files)/sizeof(files[0]); ++i) {
        if (!files[i].path) continue;
        lua_pushlstring(L, (const char *)image+files[i].start, files[i].size);
        lua_setfield(L,-2,files[i].path);
    }
    lua_setglobal(L,"volume");
#ifdef IOC_DASHBOARD
    int failed = load_dashboard(L) || lua_pcall(L,0,0,0);
#else
    int failed = luaL_loadbuffer(L, (const char *)profile, sizeof(profile), "@ioc/boot.lua")
        || lua_pcall(L,0,0,0);
#endif
    if (failed) {
        const char *s=lua_tostring(L,-1);
        ioc_request(8,1,10,0);
        while (s && *s) ioc_request(8,1,(unsigned char)*s++,0);
    }
    lua_close(L);
    return failed;
}
