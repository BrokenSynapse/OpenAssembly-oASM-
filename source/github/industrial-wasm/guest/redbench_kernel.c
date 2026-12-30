#ifdef NATIVE_TRACE
#include <stdint.h>
#include <stdio.h>
#include <io.h>
#include <fcntl.h>
#define GPU_TRACE
#else
#include "industrial.h"
#endif
#include "redbench_ray.h"

/* Each request returns a fully traced RGB565 tile. The tile index, not lane
   scheduling order, determines sampling so both CPU passes must match. */
#ifdef GPU_TRACE
static uint16_t pixels[16*15+2];
#else
static uint16_t pixels[16*15];
#endif
static unsigned hash(unsigned x){
    x^=x>>16;x*=0x7feb352du;x^=x>>15;x*=0x846ca68bu;return x^(x>>16);
}
static float sample(unsigned h){return (h&65535)/65536.f-.5f;}
static unsigned encode(float c,int levels,float noise){
    return (unsigned)(levels*sat(__builtin_sqrtf(sat(c)))+.5f+noise);
}
static void tile(unsigned id){
    vec f=unit((vec){-.55f,-.27f,-1}),r=unit((vec){1,0,-.55f});
    vec up=unit((vec){-.1485f,1.3025f,-.27f});
    vec eye=add((vec){0,6.9f,0},mul(f,-34));
    for(unsigned i=0;i<240;i++){
        unsigned x=id%30*16+i%16,y=id/30*15+i/16,h=hash(y*480+x);
        vec c={0,0,0};
        enum { SIDE=26, SPP=SIDE*SIDE };
        for(unsigned j=0;j<SPP;j++){
            unsigned z=hash(h+j),q=hash(z);
            float a=(j%SIDE+.5f+sample(z))/SIDE-.5f;
            float b=(j/SIDE+.5f+sample(z>>16))/SIDE-.5f;
            float u=sample(q),v=sample(q>>16);
            vec dir=unit(add(f,add(mul(r,(x-239.5f+a)/446),mul(up,(134.5f-y+b)/446))));
            vec lamp=unit((vec){-.48f+.55f*u,.75f,.51f+.55f*v});
            c=add(c,trace(eye,dir,lamp,z));
#ifdef GPU_TRACE
            if(((i*SPP+j+1)&(warp-1))==0)finish_warp();
#endif
        }
        c=mul(c,1.f/SPP);
        float d=sample(h);
        pixels[i]=encode(c.x,31,d)<<11|encode(c.y,63,d)<<5|encode(c.z,31,d);
    }
}
#ifdef NATIVE_TRACE
/* Fixed scene only. Each packet contains a warp width and a little-endian tile ID. */
int main(void){
    _setmode(_fileno(stdin),_O_BINARY);
    _setmode(_fileno(stdout),_O_BINARY);
    unsigned char packet[3];
    while(fread(packet,1,3,stdin)==3){
        warp=packet[0];
        unsigned id=packet[1]+256u*packet[2];
        if((warp!=8 && warp!=16 && warp!=32)||id>=540)return 1;
        slots=0;
        tile(id);
        pixels[240]=slots;pixels[241]=slots>>16;
        if(fwrite(pixels,1,sizeof pixels,stdout)!=sizeof pixels || fflush(stdout))return 2;
    }
    return 0;
}
#else
/* 256 independent simulation regions, each with persistent randomized state.
   Partition by region ID so both execution modes produce the same frame digest. */
static unsigned world[65536],state[256];
static unsigned step_rng(unsigned x){x^=x<<13;x^=x>>17;return x^(x<<5);}
static unsigned simulate(unsigned first,unsigned stride){
    unsigned digest=0;
    for(unsigned i=first;i<256;i+=stride){
        unsigned x=state[i];
        for(unsigned j=0;j<1024;j++)x=step_rng(x);
        for(unsigned j=0;j<256;j++){
            unsigned k=i+256*(x&255);
            x=step_rng(x+world[k]);world[k]=x;
        }
        state[i]=x;digest^=x;
    }
    return digest;
}
unsigned industrial_main(void){
    unsigned id=ioc_request(13,40,0,0);
#ifdef GPU_TRACE
    warp=id>>16;
    if(warp!=8 && warp!=16 && warp!=32)return 1;
    while((id&65535)<540){
        slots=0;
        tile(id&65535);
        pixels[240]=slots;pixels[241]=slots>>16;
        id=ioc_request(13,40,(uintptr_t)pixels,484);
    }
#else
    // Retain the legacy calibration entry so CPU benchmark codegen stays stable.
    if(id==0x20000){
        volatile unsigned *words=world;
        for(unsigned i=0;i<65536;i++)words[i]=step_rng(words[i]);
        id=ioc_request(13,40,65536,0);
    }
    if(id&0x10000){
        unsigned first=id&255,stride=(id>>8)&255;
        if(!stride)return 1;
        for(unsigned i=first;i<256;i+=stride){
            state[i]=1234567+i;
            for(unsigned j=0;j<256;j++)world[i+256*j]=i*256+j;
        }
        unsigned active=ioc_request(13,41,0,0);
        while(active){
            unsigned sum=simulate(first,stride);
            active=ioc_request(13,41,sum,1);
        }
        return 0;
    }
    while(id<540){
        tile(id);
        id=ioc_request(13,40,(uintptr_t)pixels,480);
    }
#endif
    return 0;
}
#endif
