#include "graphics.h"
/* Render one row at a time so the CPU needs only 2560 bytes of scratch. */
static unsigned short line[1280];
unsigned industrial_main(void){
    if(!gfx_default())return 1;
    unsigned mode=gfx_dimensions(),w=mode>>16,h=mode&65535;
    if(w>1280 || w<2 || h<2){gfx_close();return 2;}
    unsigned pitch=gfx_pitch();
    for(unsigned y=0;y<h;y++){
        for(unsigned x=0;x<w;x++){
            unsigned rgb=((x*31/(w-1))<<11)|((y*63/(h-1))<<5)|((x/8^y/8)&31);
            if(x==0 || y==0 || x+1==w || y+1==h)rgb=65535;
            line[x]=(unsigned short)rgb;
        }
        if(!gfx_upload(y*pitch,line,w*2)){gfx_close();return 3;}
    }
    gfx_present();
    while(!ioc_request(8,13,0,0)){}
    gfx_close();return 0;
}
