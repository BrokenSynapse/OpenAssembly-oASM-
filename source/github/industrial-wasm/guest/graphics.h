#ifndef IOC_GRAPHICS_H
#define IOC_GRAPHICS_H
#include "industrial.h"
enum ioc_pixel_format { IOC_INDEX8=1, IOC_RGB565, IOC_BGR888, IOC_BGRX8888 };
static inline unsigned gfx_vram(void){return ioc_request(13,0,0,0);}
static inline int gfx_mode(unsigned w,unsigned h,unsigned format){
    return w<=65535 && h<=65535 && ioc_request(13,1,(w<<16)|h,format);
}
static inline int gfx_default(void){return ioc_request(13,1,0,0);}
static inline unsigned gfx_preferred(void){return ioc_request(13,15,0,0);}
static inline unsigned gfx_dimensions(void){return ioc_request(13,16,0,0);}
static inline unsigned gfx_pitch(void){return ioc_request(13,2,0,0);}
static inline int gfx_palette(unsigned index,unsigned rgb){return ioc_request(13,4,index,rgb);}
static inline int gfx_upload(unsigned offset,const void *data,unsigned bytes){
    if(!ioc_request(13,3,offset,0))return 0;
    const unsigned char *p=data;
    while(bytes>4096){
        unsigned n=bytes>65536?65536:bytes;
        if(ioc_request(13,45,(uintptr_t)p,n)!=n)break;
        p+=n;bytes-=n;
    }
    while(bytes){unsigned n=bytes>4096?4096:bytes;
        if(ioc_request(13,7,(uintptr_t)p,n)!=n)return 0;
        p+=n;bytes-=n;
    }
    return 1;
}
static inline int gfx_present(void){return ioc_request(13,5,0,0);}
static inline void gfx_close(void){ioc_request(13,6,0,0);}
static inline int gfx_rect(unsigned x,unsigned y,unsigned w,unsigned h){
    if((x|y|w|h)>65535)return 0;return ioc_request(13,12,(x<<16)|y,(w<<16)|h);
}
static inline int gfx_fill(unsigned color){return ioc_request(13,13,color,0);}
static inline int gfx_copy(unsigned x,unsigned y){return (x|y)<=65535 && ioc_request(13,14,(x<<16)|y,0);}
/* Packed vertices have signed 16-bit x in the high half and y in the low half. */
static inline unsigned gfx_raster_samples(void){return ioc_request(13,24,0,0);}
static inline int gfx_triangle(unsigned a,unsigned b,unsigned c,unsigned color){
    return ioc_request(13,22,a,b) && ioc_request(13,23,c,color);
}
#endif
