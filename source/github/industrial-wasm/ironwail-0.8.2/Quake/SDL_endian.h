#define SDL_BYTEORDER 1234
#define SDL_BIG_ENDIAN 4321
#define SDL_SwapLE32(x) (x)
#define SDL_SwapLE16(x) (x)
#define SDL_SwapFloatLE(x) (x)
#define SDL_SwapBE32 __builtin_bswap32
#define SDL_SwapBE16 __builtin_bswap16
