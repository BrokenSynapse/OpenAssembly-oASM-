/* RedBench 2.9. All displayed numbers come from the last selected run. */
enum {NIGHT=0x0b1220,PANEL=0x162539,EDGE=0x233b52,INK=0xeff5ff,MUTED=0x98b6cf,
      CORAL=0xff655c,ICE=0x53dce5,GOLD=0xffc46a,GREEN=0x79e7ad};
static const char *names[]={"Sunset Ridge","Neon Gates","Tidal Mesh","Mixed / Game 1T","Prism 3D","Mixed / Multi","Redstone GPU RT"};
static unsigned widths[]={480,800,1280,480,960,480,480},heights[]={270,450,720,270,540,270,270};
static struct timing scene[7];
static unsigned wall[4],core_time,cores,cpu_hash,gpu_time,gpu_hash,gpu_failed;
static unsigned cpu,ramSpeed,single_time,multi_time,lanes,multi_score,raster,copy,upload,dmaRate,small,vector,linked,clock_pct,vram;
static unsigned cpu_score,gpu_score,combined,mode,tab,selected;
static const char *options[]={"Full suite","CPU + memory","Graphics suite","Prism 3D only","Storage only","Redstone GPU RT","Boot HDD"};
static void at(unsigned x,unsigned y){row=y;column=x;}
static void ink(unsigned fg,unsigned bg){ioc_request(8,14,fg,bg);}
static void paint(unsigned x,unsigned y,unsigned w,unsigned h,unsigned bg){
    ink(INK,bg);ioc_request(8,6,x|(y<<8)|(w<<16)|(h<<24),' ');
}
static void label(unsigned x,unsigned y,unsigned fg,unsigned bg,const char *s){
    at(x,y);ink(fg,bg);text(s);
}
static void screen(const char *title){
    ioc_request(8,18,1,0);ioc_request(8,12,~0u,0);
    paint(0,0,80,25,NIGHT);paint(0,0,80,3,PANEL);
    paint(0,0,2,3,CORAL);
    label(4,1,INK,PANEL,"RED");ink(CORAL,PANEL);text("BENCH");
    label(14,1,MUTED,PANEL,"2.9   /   ");ink(INK,PANEL);text(title);
    label(64,1,ICE,PANEL,"OPENASSEMBLY");
}
static void footer(const char *s){paint(0,23,80,2,EDGE);label(3,23,INK,EDGE,s);}
static void menu(void){
    screen("Performance lab");
    label(4,4,MUTED,NIGHT,"SELECT A TEST");
    for(int i=0;i<7;i++){
        unsigned y=6+2*i,bg=i==selected?CORAL:PANEL;
        paint(4,y,30,1,bg);label(5,y,i==selected?NIGHT:MUTED,bg," ");number(i+1);
        ink(i==selected?NIGHT:INK,bg);text("   ");text(options[i]);
    }
    paint(37,5,39,13,PANEL);
    label(40,6,ICE,PANEL,"HARDWARE");
    label(40,8,MUTED,PANEL,"Logical CPUs    ");ink(INK,PANEL);number(ioc_cpu_count());
    label(40,10,MUTED,PANEL,"Linked GPUs     ");ink(INK,PANEL);number(linked);
    label(40,12,MUTED,PANEL,"GPU clock       ");ink(INK,PANEL);number(clock_pct);put('%');
    label(40,14,MUTED,PANEL,"Video memory    ");ink(INK,PANEL);number(vram>>10);text(" KiB");
    label(40,16,MUTED,PANEL,"Display         ");unsigned res=gfx_preferred();
    ink(INK,PANEL);number(res>>16);put('x');number(res&65535);
    label(4,20,GOLD,NIGHT,rb_writes?"[W] Scratch writes enabled on supported disks":"[W] Read-only storage tests");
    label(4,21,MUTED,NIGHT,"Fixed scene sizes for comparable scores. Unsupported stages are skipped.");
    footer("Up / Down    Enter to start    1-7 or click to select    B to boot HDD");
}
static void progress(const char *name){
    screen(options[mode]);
    paint(4,9,72,6,PANEL);paint(4,9,1,6,CORAL);
    label(8,10,ICE,PANEL,"RUNNING");label(8,12,INK,PANEL,name);
    footer("Timed tests run automatically. Keep the game unpaused.");
    barrier();
}
static unsigned fps(struct timing t){return t.ms?(unsigned)((uint64_t)t.frames*10000/t.ms):0;}
static void dims(int i){number(widths[i]);put('x');number(heights[i]);}
static void run_scene(int i){
    if(!linked || 4*widths[i]*heights[i]+2048>vram)return;
    progress(names[i]);text("   /   ");dims(i);barrier();
    frame_width=widths[i];frame_height=heights[i];
    if(!gfx_mode(frame_width,frame_height,IOC_RGB565))return;
    scene[i]=render(i);
    gfx_close();
}
static unsigned trace_pass(int multi,unsigned *checksum){
    progress(multi==2?"Redstone   /   All threads":multi?"Redstone   /   Physical cores":"Redstone   /   Single thread");
    int preview=linked && gfx_mode(480,270,IOC_RGB565);
    unsigned start=now();
    int n=ray_call(multi==2?2:multi?8:1),elapsed=-1;
    if(n>0){
        do{barrier();elapsed=ray_call(3);}while(!elapsed);
        wall[multi]=now()-start;
        unsigned hash=ray_call(4);
        if(multi){
            if(multi==1)cores=n;else lanes=n;
            if(hash!=*checksum || !single_time)elapsed=-1;
        }else *checksum=hash;
        ray_call(6);
    }
    if(preview){
        for(int i=0;i<14;i++)barrier();
        gfx_close();
    }
    return elapsed>0?(unsigned)elapsed:0;
}
static void gpu_trace(void){
    if(!linked || vram<480*270*4+2048+960)return;
    progress("Redstone   /   GPU software ray tracing");
    if(!gfx_mode(480,270,IOC_RGB565))return;
    gpu_failed=1;
    if(ioc_request(13,30,240,0)){
        unsigned start=now();
        if(ray_call(7)>0){
            int result;
            do{barrier();result=ray_call(3);}while(!result);
            wall[3]=now()-start;
            gpu_hash=ray_call(4);
            ray_call(6);
            if(result>0 && (!single_time || cpu_hash==gpu_hash)){
                gpu_time=result;gpu_failed=0;
                for(int i=0;i<14;i++)barrier();
            }
        }
        ioc_request(13,30,0,0);
    }
    gfx_close();
}
static void gpu_line(unsigned y){
    label(4,y,ICE,NIGHT,"Redstone GPU RT   ");
    if(gpu_time){
        decimal(gpu_time);text(" virtual ms    ");decimal((wall[3]+50)/100);text(" s elapsed");
        if(single_time)text("    CPU match");
    }else text(gpu_failed?"Render failed or checksum mismatch":linked?"Not run or insufficient VRAM":"No graphics card");
}
static unsigned trace_score(unsigned ticks){
    if(!ticks)return 0;
    unsigned points=(unsigned)(.5+100000000.0/ticks);
    return points?points:1;
}
static void run(void){
    cores=core_time=cpu_score=gpu_score=combined=cpu=ramSpeed=single_time=multi_time=lanes=multi_score=raster=vector=copy=upload=dmaRate=small=triangles=0;
    for(int i=0;i<7;i++){scene[i]=(struct timing){0,0};stalls[i]=0;}
    mix_hash[0]=mix_hash[1]=mix_lanes=bank_a=bank_b=local_ns=remote_ns=cross_pct=service[0]=service[1]=0;
    cpu_hash=gpu_hash=gpu_time=gpu_failed=0;probe=0;seed=1234567;
    for(unsigned i=0;i<65536;i++){ram[i]=i;}
    if(mode<=1){
        single_time=trace_pass(0,&cpu_hash);
        core_time=trace_pass(1,&cpu_hash);
        multi_time=trace_pass(2,&cpu_hash);
        if(mode==0)gpu_trace();
        progress("CPU throughput and memory probes");
        cpu_score=trace_score(single_time);
        multi_score=trace_score(multi_time);
        unsigned start=now(),blocks=0,ms;
        do{cpu_block();blocks++;ms=now()-start;}while(ms<1200);
        cpu=(unsigned)((uint64_t)blocks*65536*1000/ms);
        ramSpeed=ram_rate();
        memory_probes();

    }
    if((mode==0 || mode==2) && linked){
        if(mode==2)gpu_trace();
        progress("Raster, VRAM, transfer and vector throughput");
        frame_width=480;frame_height=270;
        if(gfx_mode(480,270,IOC_RGB565)){
            raster=measure(RASTER);copy=measure(COPY);
            small=measure(SMALL);upload=measure(UPLOAD);dmaRate=measure(DMA);vector=measure(VECTOR);
            gfx_close();
        }
        run_scene(0);
        run_scene(3);run_scene(5);
        run_scene(1);run_scene(4);run_scene(2);
        if(fps(scene[0]) && raster && copy && vector)
            gpu_score=(unsigned)(.5+400.0*fps(scene[0])/400+300.0*raster/1000+
                                150.0*copy/10000+150.0*vector/2000);
        if(cpu_score && multi_score && gpu_score && fps(scene[3]) && fps(scene[5]) && mix_hash[0]==mix_hash[1])
            combined=(unsigned)(.5+1.0/(.175/cpu_score+.175/multi_score+.35/gpu_score+.15/(fps(scene[3])*2.5)+.15/(fps(scene[5])*2.5)));
    }
    if(mode==3)run_scene(4);
    if(mode==5)gpu_trace();
    if(mode==0 || mode==4){progress("Disk and M-Disc   /   1 KiB operations");rb_test();}
    tab=mode==4?2:(mode==3 || mode==5)?1:0;
}
static void card(int x,const char *name,unsigned score,unsigned color){
    paint(x,5,18,6,PANEL);paint(x,5,18,1,color);
    label(x+2,7,color,PANEL,name);
    label(x+2,9,INK,PANEL,"");
    if(score){number(score);text(" pts");}else text("--");
}
static void summary(void){
    card(3,"CPU SINGLE",cpu_score,CORAL);card(22,"CPU ALL THREADS",multi_score,GREEN);
    card(41,"GPU",gpu_score,ICE);card(60,"COMBINED",combined,GOLD);
    if(single_time && core_time && multi_time){
        label(4,11,MUTED,NIGHT,"Redstone ray trace       Score       Virtual ms       Elapsed s");
        unsigned times[]={single_time,core_time,multi_time};
        for(unsigned j=0;j<3;j++){
            label(4,12+j,j==0?CORAL:j==1?GOLD:GREEN,NIGHT,"");
            number(j==0?1:j==1?cores:lanes);text(j==0?" thread":j==1?" physical cores":" threads");
            ink(INK,NIGHT);at(29,12+j);number(trace_score(times[j]));
            at(41,12+j);decimal(times[j]);at(58,12+j);decimal((wall[j]+50)/100);
        }
        label(4,15,MUTED,NIGHT,"Image checksums matched    676 samples/pixel    Speedup ");
        decimal((uint64_t)single_time*10/multi_time);text("x");
    }else if(mode<=1)label(4,12,CORAL,NIGHT,"Redstone ray trace failed or image checksums differ.");
    if(mode==5)gpu_line(12);
    if(mode==0 || mode==2)gpu_line(18);
    if(scene[0].frames){
        label(4,16,ICE,NIGHT,"Sunset Ridge   ");decimal(fps(scene[0]));text(" FPS");
        if(scene[3].frames){
            text("    Game 1T   ");decimal(fps(scene[3]));text(" FPS");
            text("    Multi   ");decimal(fps(scene[5]));text(" FPS");
            label(4,17,MUTED,NIGHT,"Mixed   /   ");number(mix_lanes);text(" logical CPUs    ");
            if(!scene[5].frames || mix_hash[0]!=mix_hash[1])text("Incomplete or frame mismatch");
            else if(fps(scene[3])){decimal(10*fps(scene[5])/fps(scene[3]));text("x vs game    First frame matched");}
        }
    }else if(mode!=1 && mode!=5)label(4,16,GOLD,NIGHT,"See the scene list for availability.");
    label(4,19,INK,NIGHT,"CPU reference   1000 pts per trace in 10 virtual seconds.");
    label(4,20,MUTED,NIGHT,"Combined requires a full run. See Details for memory and NUMA.");
}
static void scenes(void){
    label(4,5,MUTED,NIGHT,"SCENE             MODE           FPS       FRAMES     TIME       RETRIES");
    for(int i=0;i<6;i++){
        int y=7+i*2;
        paint(3,y,74,1,PANEL);label(4,y,INK,PANEL,names[i]);at(22,y);dims(i);
        at(37,y);
        if(scene[i].frames){
            ink(ICE,PANEL);decimal(fps(scene[i]));ink(INK,PANEL);
            at(47,y);number(scene[i].frames);at(58,y);number(scene[i].ms);text(" ms");at(69,y);number(stalls[i]);
        }else{
            ink(GOLD,PANEL);
            if(scene[i].ms)text("No complete frame");
            else if(!linked)text("No graphics card");
            else if(4*widths[i]*heights[i]+2048>vram)text("Insufficient VRAM");
            else text("Not run");
        }
    }
    gpu_line(19);
    if(scene[4].frames){
        label(4,20,GREEN,NIGHT,"Prism 3D   /   400 mesh triangles   /   ");
        number((uint64_t)triangles*1000/scene[4].ms);text(" visible triangles/s");
    }
    label(4,21,MUTED,NIGHT,"Retries count rejected draw commands. FPS counts guest presentations.");
}
static void data(void){
    at(4,5);ink(ICE,NIGHT);text("RAW MEASUREMENTS");at(4,7);ink(INK,NIGHT);
    if(cpu){
        text("CPU iterations/s (one core): ");number(cpu);put('\n');
        metric("    Guest read + mix + write: ",ramSpeed," MiB/s");
    }
    if(mode==5){
        gpu_line(10);
        label(4,12,INK,NIGHT,"480x270   /   676 samples per pixel   /   540 tiles");
        if(gpu_time){label(4,14,MUTED,NIGHT,"Image checksum   ");number(gpu_hash);}
    }
    if(mode==3){label(4,10,ICE,NIGHT,"Prism 3D   /   ");dims(4);if(scene[4].frames)report("   ",scene[4]);else text("   Unavailable");}
    if(raster){
        at(4,10);metric("Raster: ",raster," Mpixels/s");
        metric("    VRAM copy payload: ",copy," MiB/s");
        metric("    Guest upload / 256 B: ",small," MiB/s");
        metric("    Guest upload / 4 KiB: ",upload," MiB/s");
        metric("    GPU xorshift32: ",vector," Mlanes/s");
        if(scene[0].frames)report("    GPU: ",scene[0]);
        if(scene[3].frames)report("    Game 1T: ",scene[3]);
        if(scene[5].frames)report("    Mixed MT: ",scene[5]);
        if(bank_a){
            label(4,18,ICE,NIGHT,"Model   A ");number(bank_a);text(" MB/s");
            if(bank_b){text("  B ");number(bank_b);text(" MB/s");}
            text("   Local ");number(local_ns);text(" ns");
            if(remote_ns){text("  Remote ");number(remote_ns);text(" ns");}
            label(4,19,MUTED,NIGHT,"Mixed RAM us/frame   1T ");number(service[0]);text("   MT ");number(service[1]);
            if(bank_b){text("   MT remote ");decimal(cross_pct);text("%");}
        }else label(4,18,MUTED,NIGHT,"No per-controller memory profile available.");
    }
    label(4,20,MUTED,NIGHT,"Work checksum   ");number(seed^probe);
}
static void bandwidth(void){
    label(4,5,ICE,NIGHT,"GUEST MEMORY");
    label(4,7,INK,NIGHT,"Addressable   ");number(ioc_read(8)/1024);text(" KiB");
    if(cpu){
        label(4,8,INK,NIGHT,"Bulk copy payload   ");decimal(bulk);text(" MiB/s");
        label(4,9,INK,NIGHT,"Read + mix + write   ");decimal(ramSpeed);text(" MiB/s");
        label(4,10,INK,NIGHT,"Dependent loads   ");decimal(chase);text(" million/s");
        label(4,11,INK,NIGHT,"Scalar read + write   ");decimal(stream);text(" MiB/s");
        label(4,12,MUTED,NIGHT,"Copy counts payload. Scalar tests count reads and writes.");
    }else label(4,9,MUTED,NIGHT,"Run CPU + memory or Full suite to measure guest throughput.");
    label(4,13,ICE,NIGHT,"GPU LINK   /   AVAILABLE PER TICK");
    if(linked){
        unsigned samples=ioc_request(13,24,0,0),bytes=ioc_request(13,26,0,0);
        label(4,15,INK,NIGHT,"Linked GPUs   ");number(linked);text("    Usable VRAM   ");number(vram/1024);text(" KiB");
        label(4,16,INK,NIGHT,"Raster samples   ");number(samples);text("    Transfer   ");number(bytes);text(" bytes");
        if(dmaRate){label(4,20,INK,NIGHT,"Guest upload / 64 KiB   ");decimal(dmaRate);text(" MiB/s");}
        if(ioc_request(13,43,1,0)){
            label(4,21,ICE,NIGHT,"Shaders   ");number(ioc_request(13,43,1,0));text(" per GPU    ");
            number(ioc_request(13,43,2,0));text(" MHz    Warp ");number(ioc_request(13,43,3,0));
        }
        if(raster && samples && bytes){
            label(4,18,INK,NIGHT,"Raster budget used   ");decimal((uint64_t)raster*10000000/samples);
            text("%    VRAM copy   ");decimal((uint64_t)copy*5242880/bytes);text("%");
            label(4,19,MUTED,NIGHT,"Approximate at 20 TPS. Two triangles cover each test square.");
        }
    }else label(4,15,MUTED,NIGHT,"No graphics card");
}
static void results(void){
    screen("Results");
    const char *tabs[]={"Scores","Scenes","Storage","Details","Bandwidth"};
    for(int i=0;i<5;i++){
        unsigned bg=i==tab?ICE:EDGE;
        paint(3+15*i,3,14,1,bg);label(5+15*i,3,i==tab?NIGHT:INK,bg,tabs[i]);
    }
    if(tab==0)summary();
    if(tab==1)scenes();
    if(tab==2){
        if(mode==0 || mode==4){
            label(3,6,ICE,NIGHT,"1 KiB unless marked    /    queue depth 1    /    includes transfer");
            label(0,8,INK,NIGHT,"");rb_report();
            label(3,17,MUTED,NIGHT,"Optical   1.5 MiB/s sustained   /   7 ms seek");
            label(3,19,MUTED,NIGHT,"Compare 1 and 16 KiB reads to see request overhead.");
        }else label(4,8,GOLD,NIGHT,"Select Full suite or Storage only to measure drives.");
    }
    if(tab==3)data();
    if(tab==4)bandwidth();
    footer("Left / Right tabs      [M] Menu      [R] Run again      [Enter] Boot HDD");
}
unsigned industrial_main(void){
    linked=ioc_request(13,18,0,0);clock_pct=ioc_request(13,25,0,0);vram=gfx_vram();
    if(vram<4*960*540+2048){widths[4]=480;heights[4]=270;}
    int done=0,draw=1;
    for(;;){
        if(draw){if(done)results();else menu();draw=0;}
        unsigned e=ioc_request(8,17,1,0);
        if(!e || (e&0x20000000))continue;
        unsigned k=e&65535,scan=(e>>16)&255;
        if(k>='A' && k<='Z')k+=32;
        if(e&0x10000000){
            if((e>>16)&15)continue;
            int x=(e&127)-1,y=((e>>7)&127)-1;
            if(done && y==3 && x>=3 && x<78){tab=(x-3)/15;draw=1;continue;}
            if(done && y==23)k=x<23?0:x<37?'m':x<54?'r':13;
            else if(!done && x>=4 && x<34 && y>=6 && y<=18 && !(y&1)){selected=(y-6)/2;k=13;}
            else if(!done && y==20)k='w';
            else continue;
            scan=0;
        }
        int enter=k==13 || k==10 || scan==28 || scan==156;
        if(k=='b' || (done && enter))return 82;
        if(done){
            if(k=='m' || scan==14){done=0;draw=1;continue;}
            if(scan==203 || scan==205 || scan==15){tab=(tab+(scan==203?4:1))%5;draw=1;continue;}
            if(k!='r')continue;
        }else{
            if(scan==200 || scan==208){selected=(selected+(scan==200?6:1))%7;draw=1;continue;}
            if(k=='w'){rb_writes=!rb_writes;draw=1;continue;}
            if(k>='1' && k<='7')selected=k-'1';
            else if(!enter)continue;
            if(selected==6)return 82;
            mode=selected;
        }
        run();done=draw=1;
    }
}
