/* Lua is software on the disc. Firmware supplies a bounded boot script via device 3. */
#include "industrial.h"
#include "lua.h"
#include "lauxlib.h"
#include "lualib.h"
#include <stdlib.h>
static int request(lua_State *L) {
    uint32_t result = ioc_request(luaL_checkinteger(L, 1), luaL_checkinteger(L, 2),
                                  luaL_optinteger(L, 3, 0), luaL_optinteger(L, 4, 0));
    lua_pushinteger(L, result);
    return 1;
}
int industrial_main(void) {
    const uint32_t length = ioc_request(3, 0, 0, 0);
    if (!length || length > 65536) return 1;
    char *source = malloc(length);
    if (!source) return 2;
    for (uint32_t pos = 0; pos < length; pos += 4) {
        uint32_t word = ioc_request(3, 1, pos, 0);
        for (unsigned i = 0; i < 4 && pos+i < length; i++) source[pos+i] = word >> (8*i);
    }
    lua_State *L = luaL_newstate();
    if (!L) return 2;
    luaL_openlibs(L);
    lua_pushcfunction(L, request);
    lua_setglobal(L, "industrial_request");
    int err = luaL_loadbufferx(L, source, length, "@boot.lua", "t");
    free(source);
    if (!err) err = lua_pcall(L, 0, 1, 0);
    int result = err ? -err : (int)lua_tointeger(L, -1);
    lua_close(L);
    return result;
}
