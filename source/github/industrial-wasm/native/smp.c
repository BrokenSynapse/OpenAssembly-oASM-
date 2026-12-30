/* Windows x64, trusted fixed-memory firmware. One machine owns the image,
   physical RAM and barrier; interpreter execution state is private per CPU. */
#include <windows.h>
#include <process.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "m3_env.h"
#include "wasm3.h"
#include "checkpoint.h"


#ifdef __clang__
_Thread_local uint8_t *industrial_ram;
#else
__declspec(thread) uint8_t *industrial_ram;
#endif
static uint8_t *ram;
static uint32_t ram_bytes;
static unsigned sockets = 2;
static int disk_boot;
static LONG secondary_requested;
static unsigned ram_limit=16u<<20;
static int start_next(void) {
    LONG n=InterlockedCompareExchange(&secondary_requested,0,0);
    return n<(LONG)sockets-1 && InterlockedCompareExchange(&secondary_requested,n+1,n)==n;
}
static uint32_t tick;
static uint64_t system_ticks,uptime_ticks;
static unsigned slice_fuel[MAXIMUM_WAIT_OBJECTS]={1000000,1000000,1000000,1000000,1000000,1000000,1000000,1000000};

static m3ApiRawFunction(cpu_count) {
    m3ApiReturnType(uint32_t)
    m3ApiReturn(sockets);
}
static m3ApiRawFunction(start_secondary) {
    m3ApiReturnType(uint32_t)
    m3ApiReturn(start_next());
}

typedef struct {
    IM3Runtime rt;
    IM3Function entry;
    HANDLE go, done, thread;
    unsigned started, stop, yielded;
    uint32_t sequence, result, id, reply, ready, pending, device, op, address, value, halted;
    M3Result fault;
} Processor;

static void fail(const char *message) {
    fprintf(stderr, "SMP: %s\n", message);
    exit(1);
}
static void check(M3Result err) { if (err) fail(err); }

static void link_optional(IM3Module m,const char *name,const char *signature,M3RawCall call) {
    M3Result err=m3_LinkRawFunction(m,"industrial_v1",name,signature,call);
    if(err!=m3Err_functionLookupFailed)check(err);
}
static m3ApiRawFunction(read_reg) {
    m3ApiReturnType(uint32_t)
    m3ApiGetArg(uint32_t,reg)
    Processor *c=m3_GetUserData(runtime);
    switch(reg){
        case 0:m3ApiReturn(c->id);
        case 1:m3ApiReturn(tick);
        case 2:m3ApiReturn(c->ready);
        case 3:m3ApiReturn(c->reply);
        case 4:m3ApiReturn((uint32_t)system_ticks);
        case 5:m3ApiReturn((uint32_t)(system_ticks>>32));
        case 6:m3ApiReturn((uint32_t)uptime_ticks);
        case 7:m3ApiReturn((uint32_t)(uptime_ticks>>32));
        default:m3ApiTrap("unknown CPU register");
    }
}
static m3ApiRawFunction(submit) {
    m3ApiReturnType(uint32_t)
    m3ApiGetArg(uint32_t,dev)
    m3ApiGetArg(uint32_t,op)
    m3ApiGetArg(uint32_t,a)
    m3ApiGetArg(uint32_t,b)
    Processor *c=m3_GetUserData(runtime);
    if(c->pending)m3ApiReturn(0);
    c->pending=1;c->ready=0;c->device=dev;c->op=op;c->address=a;c->value=b;
    m3_RequestSuspend(runtime);
    m3ApiReturn(1);
}
static void commit_io(Processor *c) {
    if(!c->pending)return;
    if(c->device==8 && c->op==0)c->reply=sockets;
    else if(c->device==8 && c->op==3)
        c->reply=c->id==0 && start_next();
    else if(c->device==8 && c->op==4)c->reply=c->id;
    else {
        printf("IO %u %u %u %u %u",c->id,c->device,c->op,c->address,c->value);
        if(c->device==13 && c->op==7 && c->value>0 && c->value<=4096 && c->address<=ram_bytes && c->value<=ram_bytes-c->address){
            char text[8192];const char *digits="0123456789abcdef";
            for(unsigned i=0;i<c->value;i++){
                unsigned byte=ram[c->address+i];text[2*i]=digits[byte>>4];text[2*i+1]=digits[byte&15];
            }
            putchar(' ');fwrite(text,1,2*c->value,stdout);
        }
        putchar('\n');
        fflush(stdout);
        char line[64];
        if(!fgets(line,sizeof(line),stdin)||sscanf(line,"REPLY %u",&c->reply)!=1)fail("invalid device reply");
    }
    c->ready=1;c->pending=0;
}
static m3ApiRawFunction(barrier) {
    m3ApiGetArg(uint32_t, seq)
    m3ApiGetArg(uint32_t, result)
    Processor *c = m3_GetUserData(runtime);
    c->sequence = seq;
    c->result = result;
    c->yielded++;
    m3_RequestSuspend(runtime);
    m3ApiSuccess();
}
static unsigned __stdcall execute(void *arg) {
    Processor *c = arg;
    industrial_ram = ram;
    for (;;) {
        if (WaitForSingleObject(c->go, INFINITE) != WAIT_OBJECT_0) fail("dispatch wait");
        if (c->stop) return 0;
        c->yielded = 0;
        check(m3_SetResourceLimit(c->rt, c_m3Limit_GasUnits, slice_fuel[c->id]));
        c->fault = c->started ? m3_ResumeRuntime(c->rt) : m3_CallV(c->entry);
        c->started = 1;
        SetEvent(c->done);
    }
}
static void read_exact(FILE *f, void *p, size_t n) {
    if (fread(p, 1, n, f) != n) fail("incomplete image");
}
static unsigned char *group_image; static size_t used,reserved;
static void write_exact(FILE *f, const void *p, size_t n) {
    if(!f){
        if(n>IMAGE_LIMIT-used)fail("group checkpoint too large");
        if(used+n>reserved){
            reserved=(used+n)*2;if(reserved>IMAGE_LIMIT)reserved=IMAGE_LIMIT;
            group_image=realloc(group_image,reserved);if(!group_image)fail("group image allocation");
        }
        memcpy(group_image+used,p,n);used+=n;return;
    }

    if (fwrite(p, 1, n, f) != n) fail("checkpoint write");
}
static void setup(Processor *c, unsigned index, uint8_t *program, uint32_t length, FILE *restore, int modern) {
    IM3Environment env = m3_NewEnvironment();
    c->rt = m3_NewRuntime(env, 65536, c);
    if (!c->rt) fail("execution context allocation");
    m3_SetSuspendable(c->rt, true);
    check(m3_SetResourceLimit(c->rt, c_m3Limit_MemoryBytes, ram_limit));
    IM3Module m;
    check(m3_ParseModule(env, &m, program, length));
    if (m->numTables || m->numMemories != 1 || m->startFunction >= 0) fail("unsupported SMP firmware profile");
    check(m3_LoadModule(c->rt, m));
    size_t bytes=m3_GetMemorySize(m,0);
    if(!bytes || bytes>ram_limit || m->memory0->maxPages!=m->memory0->numPages)
        fail("SMP requires fixed linear memory within installed RAM");
    if(!ram){
        ram_bytes=(uint32_t)bytes;
        ram=calloc(1,ram_bytes);
        if(!ram)fail("physical RAM allocation");
    }
    if(bytes!=ram_bytes)fail("checkpoint memory size mismatch");
    c->id=index;
    IM3Global stack=m3_FindGlobal(m,"__stack_pointer");
    if(stack && !restore) {
        M3TaggedValue value;check(m3_GetGlobal(stack,&value));
        if(value.type!=c_m3Type_i32 || value.value.i32>ram_bytes/sockets)fail("C stack exceeds core region");
        if(index){value.value.i32+=index*(ram_bytes/sockets);check(m3_SetGlobal(stack,&value));}
    }
    if(index==0 && !restore)memcpy(ram,m3_GetMemory(m,NULL,0),ram_bytes);
    memset(m3_GetMemory(m,NULL,0),0,ram_bytes);
    link_optional(m,"barrier","v(ii)",barrier);
    link_optional(m,"read","i(i)",read_reg);
    link_optional(m,"submit","i(iiii)",submit);
    if (disk_boot) {
        link_optional(m,"cpu_count","i()",cpu_count);
        link_optional(m,"start_secondary","i()",start_secondary);
    }
    check(m3_FindFunction(&c->entry, c->rt, index ? "industrial_secondary" : "industrial_main"));
    if (restore) {
        if(modern) {
            read_exact(restore,&c->ready,4);read_exact(restore,&c->reply,4);
            read_exact(restore,&c->sequence,4);read_exact(restore,&c->result,4);
            read_exact(restore,&c->halted,4);
        }
        uint32_t size;
        read_exact(restore, &size, 4);
        if ((!size && !modern) || size > 2*1024*1024) fail("invalid CPU image size");
        if(size) {
            void *buffer = malloc(size);
            if (!buffer) fail("CPU image allocation");
            read_exact(restore, buffer, size);
            check(m3_LoadSnapshotFromBuffer(c->rt, m, buffer, size));
            c->started = 1;
            free(buffer);
        }
    }
    c->go = CreateEvent(NULL, FALSE, FALSE, NULL);
    c->done = CreateEvent(NULL, FALSE, FALSE, NULL);
    if (!c->go || !c->done) fail("barrier allocation");
    c->thread = (HANDLE)_beginthreadex(NULL, 0, execute, c, 0, NULL);
    if (!c->thread) fail("CPU thread allocation");
}

int main(int argc, char **argv) {
    if (argc != 3 && argc != 4) return 2;
    const char *topology = getenv("INDUSTRIALOC_DISK_CORES");
    disk_boot = topology != NULL;
    if(getenv("IOC_WORLD_TICKS")) {
        system_ticks=strtoull(getenv("IOC_WORLD_TICKS"),NULL,10); uptime_ticks=strtoull(getenv("IOC_UPTIME_TICKS"),NULL,10);
        slice_fuel[0]=strtoull(getenv("IOC_FUEL_A"),NULL,10)/20; slice_fuel[1]=strtoull(getenv("IOC_FUEL_B"),NULL,10)/20;
    }
    if(getenv("IOC_MEMORY_KIB"))ram_limit=installed_bytes(getenv("IOC_MEMORY_KIB"));
    if(!ram_limit)fail("invalid installed memory");
    if (topology) {
        char *end; unsigned long count=strtoul(topology,&end,10);
        if (*end || count<1 || count>MAXIMUM_WAIT_OBJECTS) fail("invalid socket count");

        sockets = (unsigned)count;
        const char *fuel=getenv("IOC_THREAD_FUEL");
        for(unsigned id=0;fuel && id<sockets;id++){
            char *end;
            slice_fuel[id]=strtoull(fuel,&end,10)/20;
            if(end==fuel || (id+1<sockets && *end!=','))fail("invalid logical CPU fuel");
            fuel=*end?end+1:NULL;
        }
    }
    FILE *module = fopen(argv[1], "rb");
    if (!module || fseek(module, 0, SEEK_END)) fail("missing firmware");
    long length = ftell(module);
    if (length <= 0 || length > (8u << 20)) fail("firmware length");
    rewind(module);
    uint8_t *program = malloc(length);
    if (!program) fail("firmware allocation");
    read_exact(module, program, length);
    fclose(module);
    const char magic[8] = "IOCSMP1";
    int modern=0;
    uint32_t enabled=(!disk_boot && sockets==2);
    FILE *restore = NULL;
    if (argc == 4) {
        restore = fopen(argv[3], "rb");
        char version[8];
        if (!restore) fail("missing restore image");
        read_exact(restore, version, 8);
        modern=memcmp(version,"IOCSMP3",8)==0 ? 3 : memcmp(version,"IOCSMP2",8)==0 ? 2 : 0;
        if (!modern && memcmp(version, magic, 8)) fail("unknown image version");
        read_exact(restore, &tick, 4);
        ram_bytes=65536;
        if(modern==3)read_exact(restore,&ram_bytes,4);
        if(!ram_bytes || ram_bytes>ram_limit)fail("invalid physical RAM size");
        ram=malloc(ram_bytes);
        if(!ram)fail("physical RAM allocation");
        read_exact(restore,ram,ram_bytes);
        if(modern){uint32_t count;read_exact(restore,&count,4);read_exact(restore,&enabled,4);
            if(count!=sockets || enabled>=sockets)fail("checkpoint socket mismatch");}
        else enabled=sockets==2;
    }
    Processor cores[MAXIMUM_WAIT_OBJECTS] = {0};
    setup(&cores[0], 0, program, length, restore, modern);
    for(unsigned i=1;i<sockets;i++)setup(&cores[i],i,program,length,restore,modern);
    secondary_requested=enabled;
    int page_mode=getenv("IOC_CHECKPOINT_PIPE") && getenv("IOC_CHECKPOINT_PAGES");
    if (restore && page_mode && getenv("IOC_PAGE_BASE") && !remember_ram(ram,ram_bytes))fail("restore RAM baseline");
    if (restore) {
        if (fgetc(restore) != EOF) fail("trailing checkpoint data");
        fclose(restore);
    }
    
    for (int i=0; i<20; ++i) {
        ++tick;
        unsigned online = 1+(unsigned)secondary_requested;
        HANDLE waiting[MAXIMUM_WAIT_OBJECTS]; DWORD dispatched=0;
        for(unsigned j=0;j<online;j++)if(!cores[j].halted){
            waiting[dispatched++]=cores[j].done; SetEvent(cores[j].go);
        }
        if(dispatched && WaitForMultipleObjects(dispatched,waiting,TRUE,3000)!=WAIT_OBJECT_0)fail("CPU barrier timeout");
        for(unsigned j=0;j<online;j++){
            Processor *c=&cores[j];
            if(c->halted)continue;
            if(!c->fault && disk_boot) {
                c->halted=1;
                if(m3_GetRetCount(c->entry)==1 && m3_GetRetType(c->entry,0)==c_m3Type_i32)
                    check(m3_GetResultsV(c->entry,&c->result));
            } else if(c->fault!=m3Err_continuationSuspended)fail(c->fault?c->fault:"unexpected halt");
            commit_io(c);
        }
        if (!disk_boot && (cores[0].sequence != tick || (online == 2 && (cores[1].sequence != tick-1 ||
            cores[1].result != (tick-1)*3u)))) fail("guest continuation mismatch");
    }
    int pipe_image=getenv("IOC_CHECKPOINT_PIPE")!=NULL;
    if(pipe_image)_setmode(_fileno(stdout),_O_BINARY);
    FILE *image = pipe_image?NULL:fopen(argv[2], "wb");
    if (!pipe_image && !image) fail("checkpoint open");
    write_exact(image, disk_boot?"IOCSMP3":magic, 8);
    write_exact(image, &tick, 4);
    if(disk_boot)write_exact(image,&ram_bytes,4);
    if(!page_mode)write_exact(image,ram,ram_bytes);
    ioc_split_snapshot=page_mode;
    if(disk_boot){uint32_t count=sockets,flag=secondary_requested;write_exact(image,&count,4);write_exact(image,&flag,4);}
    for (int i=0; i<(int)sockets; ++i) {
        if(disk_boot){
            write_exact(image,&cores[i].ready,4);write_exact(image,&cores[i].reply,4);
            write_exact(image,&cores[i].sequence,4);write_exact(image,&cores[i].result,4);
            write_exact(image,&cores[i].halted,4);
        }
        void *data=NULL; size_t size=0;
        if(cores[i].started && !cores[i].halted)
        check(m3_SaveSnapshotToBuffer(cores[i].rt, &data, &size));
        if (size > 2*1024*1024) fail("CPU image too large");
        uint32_t n = (uint32_t)size;
        write_exact(image, &n, 4);
        if(n)write_exact(image, data, n);
        free(data);
        cores[i].stop = 1;
        SetEvent(cores[i].go);
        WaitForSingleObject(cores[i].thread, INFINITE);
    }
    if(pipe_image){if(!(page_mode?send_pages(group_image,used,ram,ram_bytes):send_image(group_image,used)))fail("group transfer");free(group_image);}
    else if (fclose(image)) fail("checkpoint close");
    int all_halted=1;for(int i=0;i<=secondary_requested;i++)if(!cores[i].halted)all_halted=0;
    if(disk_boot && all_halted)printf("HALT %u\n",cores[0].result);
    printf("SMP %u %u %u\n", tick, cores[1].sequence, sockets == 2 ? cores[1].result : cores[0].result);
    return 0;
}



