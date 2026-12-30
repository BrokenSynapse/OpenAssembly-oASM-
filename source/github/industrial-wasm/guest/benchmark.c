#include "graphics.h"

/* Standalone BIOS optical benchmark. All state and measured work belong to the guest. */
static unsigned row, column, seed=1234567;
static unsigned now(void){return ioc_request(13,21,0,0);}
static void barrier(void){ioc_request(8,20,0,0);}
static void put(char c){
    if(c=='\n'){row++;column=0;}
    else ioc_request(8,5,row*80+column++,(unsigned)c);
}
static void text(const char *s){while(*s)put(*s++);}
static void number(unsigned x){if(x>=10)number(x/10);put('0'+x%10);}
static unsigned mix(unsigned x){x^=x<<13;x^=x>>17;return x^(x<<5);}
static void cpu_block(void){unsigned x=seed;for(unsigned n=0;n<65536;n++)x=mix(x);seed=x;}
static unsigned point(int x,int y){return ((unsigned)x<<16)|(y&65535);}
static unsigned frame_width=1280,frame_height=720;
struct timing {unsigned frames,ms;};
#include "redbench_ray.h"
static int ray_call(unsigned command){return (int)ioc_request(13,40,command,0x52425932);}
#include "redbench_scenes.h"
static void report(const char *label,struct timing t){
    text(label);number(t.frames);text(" frames / ");number(t.ms);text(" ms = ");
    unsigned tenths=t.frames*10000/t.ms;number(tenths/10);put('.');number(tenths%10);text(" FPS\n");
}
/* Fixed payloads make the units independent of the installed card profile. */
static volatile unsigned ram[65536];
static unsigned dma[16384];
static void decimal(unsigned tenths){number(tenths/10);put('.');number(tenths%10);}
static unsigned rate(uint64_t units,unsigned ms,unsigned divisor){
    return (unsigned)(units*10000/((uint64_t)ms*divisor));
}
static unsigned ram_rate(void){
    unsigned start=now(),loops=0,ms;
    do {
        for(unsigned i=0;i<65536;i++)ram[i]=mix(ram[i]+i+1);
        loops++;ms=now()-start;
    }while(ms<1000);
    return rate((uint64_t)loops*sizeof(ram)*2,ms,1048576);
}
// Isolate bulk transfers from integer work and serialized loads. Reuse
// the existing 256 KiB scratch space even on the smallest machines.
static unsigned bulk,chase,stream,probe;
static void memory_probes(void){
    unsigned *data=(unsigned *)ram;
    unsigned start=now(),ms,iterations=0;
    do{
        for(int k=0;k<8;k++){
            __builtin_memcpy(data+32768,data,131072);
            __asm__ volatile("":::"memory");
            __builtin_memcpy(data,data+32768,131072);
            __asm__ volatile("":::"memory");
        }
        iterations++;ms=now()-start;
    }while(ms<1000);
    bulk=rate((uint64_t)iterations*8*262144,ms,1048576);
    // Separate sequential scalar traffic from the xorshift integer workload.
    start=now();iterations=0;
    do{
        for(unsigned i=0;i<32768;i+=8){
            #pragma clang loop unroll(full)
            for(unsigned j=0;j<8;j++)ram[32768+i+j]=ram[i+j];
        }
        iterations++;ms=now()-start;
    }while(ms<1000);
    stream=rate((uint64_t)iterations*262144,ms,1048576);
    // Full-period permutation modulo 2^16. Each load needs the previous result.
    for(unsigned i=0;i<65536;i++)ram[i]=(i*1664525+1013904223)&65535;
    unsigned pos=0;
    start=now();iterations=0;
    do{
        for(int k=0;k<32768;k++)pos=ram[pos];
        iterations++;ms=now()-start;
    }while(ms<1000);
    chase=rate((uint64_t)iterations*32768,ms,1000000);
    probe=pos;
}
#include "redbench_storage.h"
enum task {RASTER, COPY, UPLOAD, VECTOR, SMALL, DMA};
static unsigned measure(enum task task){
    barrier();
    unsigned start=now(),ms;
    uint64_t units=0;
    if(task==VECTOR && !ioc_request(13,30,65536,0))return 0;
    unsigned copy_width=frame_width<1024?frame_width:1024,copy_height=frame_height<512?frame_height/2:256;
    unsigned bytes=task==SMALL?256:task==DMA?sizeof(dma):4096,cursor=0;
    if((task==SMALL || task==UPLOAD || task==DMA) && !ioc_request(13,3,0,0))return 0;
    if(task==COPY)gfx_rect(0,0,copy_width,copy_height);
    do{
        unsigned done=0;
        switch(task){
        case RASTER:
            // Two complementary triangles cover exactly 256 x 256 pixels.
            for(unsigned half=0;half<2;half++){
                unsigned b=half?point(256,256):point(256,0),c=half?point(0,256):point(256,256);
                while(!gfx_triangle(point(0,0),b,c,half?0x4321:0x1234)){
                    barrier();if(now()-start>=1200)goto complete;
                }
                units+=32768;
            }
            ms=now()-start;continue;
        case COPY:
            // Register 20 performs actual VRAM copies and returns successful blits.
            done=ioc_request(13,20,copy_height,64)*copy_width*copy_height*2u;break;
        case DMA:
        case SMALL:
        case UPLOAD:
            // The device advances its offset. Rewind only when the next packet won't fit.
            for(unsigned i=0;i<8;i++){
                if(cursor+bytes>frame_width*frame_height*2){
                    if(!ioc_request(13,3,0,0))break;
                    cursor=0;
                }
                if(ioc_request(13,task==DMA?45:7,(uintptr_t)dma,bytes)!=bytes)break;
                cursor+=bytes;done+=bytes;
            }
            break;
        case VECTOR:
            if(ioc_request(13,33,0,65536))done=65536;
            break;
        }
        if(!done)barrier();
        units+=done;ms=now()-start;
    }while(ms<1200);
complete:
    ms=now()-start;
    if(task==VECTOR)ioc_request(13,30,0,0);
    return rate(units,ms,task==RASTER || task==VECTOR?1000000:1048576);
}
static void metric(const char *label,unsigned value,const char *unit){
    text(label);decimal(value);text(unit);put('\n');
}
#include "redbench_ui.h"
