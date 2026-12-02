#include "graphics.h"

/* Standalone BIOS optical benchmark. All state and measured work belong to the guest. */
static unsigned row, column, seed=1234567, working[65536];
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
/* 3 x 5 glyphs expanded into RGB565 scanlines in the rendered frame. */
static void fps_overlay(unsigned tenths){
    static const unsigned glyphs[]={31599,11415,29671,29647,23497,31183,31215,29257,31727,31695,2,31140,31716,31183};
    unsigned label[16],n=0,value=tenths/10,digits=0;
    do{label[digits++]=value%10;value/=10;}while(value && digits<8);
    for(unsigned i=0;i<digits/2;i++){unsigned tmp=label[i];label[i]=label[digits-1-i];label[digits-1-i]=tmp;}
    n=digits;label[n++]=10;label[n++]=tenths%10;label[n++]=11;label[n++]=12;label[n++]=13;
    unsigned short pixels[16*12];
    for(unsigned y=0;y<15;y++){
        for(unsigned i=0;i<n;i++)for(unsigned x=0;x<12;x++)
            pixels[i*12+x]=x<9 && (glyphs[label[i]] & (1u<<(14-(y/3)*3-x/3)))?0xffff:0;
        while(!gfx_upload(((8+y)*frame_width+8)*2,pixels,n*24))barrier();
    }
}
static unsigned finish(void){
    text("Press Enter to close RedBench and boot the selected HDD.");
    unsigned key;
    do{key=ioc_request(8,9,1,0);}while(key!=13 && key!=10);
    return 82; /* Optical firmware handoff to the configured boot drive. */
}
static struct timing render(int combined){
    unsigned start=now(),frames=0,ms;
    do {
        if(combined){
            cpu_block();
            for(unsigned i=0;i<32768;i++){
                unsigned k=seed&65535;
                seed=mix(seed+working[k]);working[k]=seed;
            }
        }
        gfx_rect(0,0,frame_width,frame_height);
        while(!gfx_fill(0x114a))barrier();
        for(unsigned layer=0;layer<4;layer++)for(int i=0;i<7;i++){
            int x=i*240-(int)((frames*(layer+1)*5)%240);
            int w=(int)frame_width,h=(int)frame_height;
            unsigned a=point((x-150)*w/1280,650*h/720),b=point((x+90)*w/1280,(75+layer*70)*h/720),c=point((x+280)*w/1280,650*h/720);
            while(!gfx_triangle(a,b,c,0x7335-layer*0x1061))barrier();
        }
        ms=now()-start;
        fps_overlay(ms?(unsigned)((uint64_t)frames*10000/ms):0);
        while(!gfx_present())barrier();
        frames++;ms=now()-start;
    }while(ms<5000);
    return (struct timing){frames,ms};
}
static void report(const char *label,struct timing t){
    text(label);number(t.frames);text(" frames / ");number(t.ms);text(" ms = ");
    unsigned tenths=t.frames*10000/t.ms;number(tenths/10);put('.');number(tenths%10);text(" FPS\n");
}
/* Fixed payloads make the units independent of the installed card profile. */
static volatile unsigned ram[65536];
static unsigned dma[1024];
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
#include "redbench_storage.h"
enum task {RASTER, COPY, UPLOAD, VECTOR};
static unsigned measure(enum task task){
    unsigned start=now(),ms;
    uint64_t units=0;
    if(task==VECTOR && !ioc_request(13,30,65536,0))return 0;
    unsigned copy_width=frame_width<1024?frame_width:1024,copy_height=frame_height<512?frame_height/2:256;
    if(task==COPY)gfx_rect(0,0,copy_width,copy_height);
    do{
        unsigned done=0;
        switch(task){
        case RASTER:
            // Two complementary triangles cover exactly 256 x 256 pixels.
            while(!gfx_triangle(point(0,0),point(256,0),point(256,256),0x1234))barrier();
            while(!gfx_triangle(point(0,0),point(256,256),point(0,256),0x4321))barrier();
            done=65536;break;
        case COPY:
            // Register 20 performs actual VRAM copies and returns successful blits.
            done=ioc_request(13,20,copy_height,64)*copy_width*copy_height*2u;break;
        case UPLOAD:
            if(gfx_upload(0,dma,sizeof(dma)))done=sizeof(dma);
            break;
        case VECTOR:
            if(ioc_request(13,33,0,65536))done=65536;
            break;
        }
        if(!done)barrier();
        units+=done;ms=now()-start;
    }while(ms<1200);
    if(task==VECTOR)ioc_request(13,30,0,0);
    return rate(units,ms,task==RASTER || task==VECTOR?1000000:1048576);
}
static void metric(const char *label,unsigned value,const char *unit){
    text(label);decimal(value);text(unit);put('\n');
}
unsigned industrial_main(void){
    ioc_request(8,18,1,0);text("RedBench | CPU test running...\n");
    unsigned start=now(),blocks=0,ms;
    do {cpu_block();blocks++;ms=now()-start;}while(ms<2000);
    unsigned cpu_rate=(unsigned)((uint64_t)blocks*65536*1000/ms);
    unsigned ramSpeed=ram_rate();rb_test();
    unsigned linked=ioc_request(13,18,0,0),clock=ioc_request(13,25,0,0);
    if(gfx_vram()<2u*1280*720*2+2048){frame_width=480;frame_height=270;}
    if(!linked || !gfx_mode(frame_width,frame_height,IOC_RGB565)){
        text("CPU iterations/s: ");number(cpu_rate);put('\n');rb_report();text("GPU tests unavailable.\n");return finish();
    }
    unsigned raster=measure(RASTER),copy=measure(COPY),upload=measure(UPLOAD),vector=measure(VECTOR);
    struct timing gpu=render(0),system=render(1);
    gfx_close();ioc_request(8,18,1,0);
    row=column=0;text("RedBench | bare WASM                  \n");
    text("Logical CPUs: ");number(ioc_cpu_count());text("   CPU iterations/s (one core): ");number(cpu_rate);
    text("\nLinked GPUs: ");number(linked);text("   GPU clock: ");number(clock);text("%   VRAM: ");if(gfx_vram()<(1u<<20)){number(gfx_vram()>>10);text(" KiB\n");}else{number(gfx_vram()>>20);text(" MiB\n");}
    text("Display: ");unsigned route=ioc_request(13,27,0,0);
    text(route==1?"CPU integrated graphics":route==2?"discrete GPU":"none");
    text(" ");number(frame_width);put('x');number(frame_height);
    if(ioc_request(13,29,0,0))text(" (accelerator frame transfer)");
    put('\n');
    metric("Guest RAM read + write: ",ramSpeed," MiB/s");
    rb_report();
    metric("Raster: ",raster," Mpixels/s");
    metric("VRAM copy payload: ",copy," MiB/s");
    metric("Guest to GPU upload: ",upload," MiB/s");
    metric("GPU xorshift32: ",vector," Mlanes/s");
    report("GPU: ",gpu);report("CPU + RAM + GPU: ",system);
    text("Work checksum: ");number(seed);text("\nBenchmark complete.\n");
    return finish();
}
