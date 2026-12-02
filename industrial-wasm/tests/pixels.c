#include "graphics.h"
/* Generated inside the guest. Press a key to change the palette, then another to leave. */
static unsigned char image[320*200];
unsigned industrial_main(void){
    if(!gfx_mode(320,200,IOC_INDEX8))return 1;
    for(unsigned i=0;i<256;i++)gfx_palette(i,(i<<16)|((255-i)<<8)|i);
    for(unsigned y=0;y<200;y++)for(unsigned x=0;x<320;x++)image[y*320+x]=(x^y)&255;
    if(!gfx_upload(0,image,sizeof(image))||!gfx_present()){gfx_close();return 2;}
    while(!ioc_request(8,13,0,0)){}
    for(unsigned i=0;i<256;i++)gfx_palette(i,0xffffffu-i*0x010101u);
    gfx_present();
    while(!ioc_request(8,13,0,0)){}
    gfx_close();return 0;
}
