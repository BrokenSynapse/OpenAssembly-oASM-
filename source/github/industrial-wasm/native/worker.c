/* Isolated execution process. Guest imports only touch this core's registers. */
#include "wasm3.h"
#include "m3_env.h"
#include <inttypes.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "checkpoint.h"

uint64_t ioc_gas_per_kib;
static int nibble(unsigned c){
    if(c>='0' && c<='9')return c-'0';
    c|=32;
    return c>='a' && c<='f'?(int)(c-'a'+10):-1;
}
static uint64_t system_ticks, uptime_ticks;
static int clocked, batch_console;
static uint32_t memory_limit=16u<<20;
static unsigned write_count;
static struct { uint32_t op, cell, value; } writes[256];
typedef struct {
    uint32_t id, tick, reply, ready;
    uint32_t pending, device, command, a, b;
} Core;

static m3ApiRawFunction(read_reg) {
    m3ApiReturnType(uint32_t)
    m3ApiGetArg(uint32_t, reg)
    Core *c = m3_GetUserData(runtime);
    switch (reg) {
        case 0: m3ApiReturn(c->id);
        case 1: m3ApiReturn(clocked ? (uint32_t)(uptime_ticks*40) : c->tick);
        case 2: m3ApiReturn(c->ready);
        case 3: m3ApiReturn(c->reply);
        case 4: m3ApiReturn((uint32_t)system_ticks);
        case 5: m3ApiReturn((uint32_t)(system_ticks>>32));
        case 6: m3ApiReturn((uint32_t)uptime_ticks);
        case 7: m3ApiReturn((uint32_t)(uptime_ticks>>32));
        case 8: m3ApiReturn(memory_limit);
        default: m3ApiTrap("unknown register");
    }
}

static m3ApiRawFunction(submit) {
    m3ApiReturnType(uint32_t)
    m3ApiGetArg(uint32_t, device)
    m3ApiGetArg(uint32_t, command)
    m3ApiGetArg(uint32_t, a)
    m3ApiGetArg(uint32_t, b)
    Core *c = m3_GetUserData(runtime);
    if (c->pending) m3ApiReturn(0);
    // A valid cell write has a known reply. Flush its ordered effect before the
    // next suspension, so dependent reads and checkpoints see every write.
    if (batch_console && device==8 && ((command==5 && a<80*25) || command==12 || command==14) && write_count<256) {
        writes[write_count].op=command;
        writes[write_count].cell=a;
        writes[write_count++].value=b;
        c->reply=(command==5); c->ready=1;
        m3ApiReturn(1);
    }
    c->pending = 1; c->device = device; c->command = command; c->a = a; c->b = b;
    c->ready = 0;
    m3_RequestSuspend(runtime);
    m3ApiReturn(1);
}

static void require_ok(M3Result error) {
    if (error) { fprintf(stderr, "WASM: %s\n", error); exit(1); }
}

#include "wasi_profile.h"

static unsigned char *read_blob(const char *path, size_t limit, size_t *size) {
    FILE *file = fopen(path, "rb");
    if (!file || fseek(file, 0, SEEK_END)) exit(2);
    long length = ftell(file);
    if (length <= 0 || (unsigned long)length > limit || fseek(file, 0, SEEK_SET)) exit(2);
    unsigned char *bytes = malloc((size_t)length);
    if (!bytes || fread(bytes, 1, length, file) != (size_t)length) exit(2);
    fclose(file); *size = (size_t)length; return bytes;
}

static void optional_import(IM3Module m, const char *name, const char *type, M3RawCall fn) {
    M3Result err = m3_LinkRawFunction(m, "industrial_v1", name, type, fn);
    if (err != m3Err_functionLookupFailed) require_ok(err);
}

/* Usage: worker module.wasm core-number fresh-snapshot-path [restore-path].
   Parent owns all paths and publishes checkpoints atomically at a tick barrier. */
int main(int argc, char **argv) {
    if (argc != 4 && argc != 5) return 2;
    int pipe_image=getenv("IOC_CHECKPOINT_PIPE")!=NULL;
    int pages=pipe_image && getenv("IOC_CHECKPOINT_PAGES")!=NULL;
    if(pipe_image)_setmode(_fileno(stdout),_O_BINARY);
    clocked=getenv("IOC_WORLD_TICKS")!=NULL;
    if(clocked){system_ticks=strtoull(getenv("IOC_WORLD_TICKS"),NULL,10);uptime_ticks=strtoull(getenv("IOC_UPTIME_TICKS"),NULL,10);}
    batch_console=getenv("IOC_BATCH_CONSOLE")!=NULL;
    Core core = {0};
    core.id = (uint32_t)strtoul(argv[2], NULL, 10);
    IM3Environment env = m3_NewEnvironment();
    IM3Runtime rt = env ? m3_NewRuntime(env, 1024 * 1024, &core) : NULL;
    if (!rt) return 1;
    m3_SetSuspendable(rt, true);
    if (getenv("IOC_MEMORY_KIB")) {
        memory_limit=installed_bytes(getenv("IOC_MEMORY_KIB"));
        if(!memory_limit)return 2;
    }
    require_ok(m3_SetResourceLimit(rt, c_m3Limit_MemoryBytes, memory_limit));
    require_ok(m3_SetResourceLimit(rt, c_m3Limit_TableElements, 8192));
    require_ok(m3_SetResourceLimit(rt, c_m3Limit_GasUnits, 1000000));
    size_t length;
    unsigned char *code = read_blob(argv[1], 8u << 20, &length);
    IM3Module module;
    require_ok(m3_ParseModule(env, &module, code, (uint32_t)length));
    require_ok(m3_LoadModule(rt, module));
    optional_import(module, "read", "i(i)", read_reg);
    optional_import(module, "submit", "i(iiii)", submit);
    link_wasi(module);
    bool started = argc == 5;
    if (started) {
        unsigned char *image = read_blob(argv[4], IMAGE_LIMIT, &length);
        require_ok(m3_LoadSnapshotFromBuffer(rt, module, image, length));
        size_t restored=0;m3_GetMemory(module,&restored,0);if(restored>memory_limit)return 2;
        free(image);
        const char *ram_path=getenv("IOC_RESTORE_RAM");
        if(ram_path){
            size_t size=0;unsigned char *mem=m3_GetMemory(module,&size,0);
            FILE *r=fopen(ram_path,"rb");
            if(!r || (size && fread(mem,1,size,r)!=size) || fgetc(r)!=EOF)return 2;
            fclose(r);if(!remember_ram(mem,size))return 2;
        }
    }
    IM3Function entry;
    require_ok(m3_FindFunction(&entry, rt, "industrial_main"));
    if (m3_GetArgCount(entry) || m3_GetRetCount(entry) != 1 || m3_GetRetType(entry, 0) != c_m3Type_i32)
        return 2;
    static char line[32832];
    if(getenv("IOC_RAM_COST"))ioc_gas_per_kib=strtoull(getenv("IOC_RAM_COST"),NULL,10);
    while (fgets(line, sizeof(line), stdin)) {
        if (clocked && strncmp(line,"CLOCK ",6)==0) {
            if (sscanf(line+6,"%" SCNu64 " %" SCNu64,&system_ticks,&uptime_ticks)!=2) return 2;
            continue;
        }
        if (strncmp(line,"GETB ",5)==0) {
            uint32_t at,n;size_t size;uint8_t *mem=m3_GetMemory(module,&size,0);
            if(!pipe_image || !m3_IsSuspended(rt) || sscanf(line+5,"%u %u",&at,&n)!=2 ||
                !mem || !n || n>65536 || at>size || n>size-at)puts("INVALID");
            else {puts("BYTES");if(fwrite(mem+at,1,n,stdout)!=n)return 2;}
            fflush(stdout);continue;
        }
        if (strncmp(line,"DUMP ",5)==0) {
            uint32_t at,n;size_t size;uint8_t *mem=m3_GetMemory(module,&size,0);
            if(!m3_IsSuspended(rt) || sscanf(line+5,"%" SCNu32 " %" SCNu32,&at,&n)!=2 ||
                    !mem || n>4096 || at>size || n>size-at)puts("INVALID");
            else {
                const char *digits="0123456789abcdef";
                for(uint32_t i=0;i<n;i++){line[2*i]=digits[mem[at+i]>>4];line[2*i+1]=digits[mem[at+i]&15];}
                line[2*n]=0;puts(line);
            }
            fflush(stdout);continue;
        }
        if (strncmp(line,"DATA ",5)==0) {
            char *hex; unsigned long at=strtoul(line+5,&hex,10);
            if (*hex++!=' ' || !m3_IsSuspended(rt)) {fputs("Unexpected memory transfer\n",stderr);return 2;}
            size_t chars=strcspn(hex,"\r\n"), count=chars/2;
            size_t size; uint8_t *mem=m3_GetMemory(module,&size,0);
            if (!mem || chars%2 || count>16384 || at>size || count>size-at) {fprintf(stderr,"Invalid memory transfer %lu %zu %zu %zu\n",at,size,count,chars);return 2;}
            for(size_t i=0;i<count;i++) {
                int hi=nibble(hex[2*i]),lo=nibble(hex[2*i+1]);
                if(hi<0 || lo<0)return 2;
                mem[at+i]=(uint8_t)((hi<<4)|lo);
            }
            puts("OK"); fflush(stdout); continue;
        }
        if (strcmp(line, "SAVE\n") == 0) {
            if (!m3_IsSuspended(rt)) return 2;
            void *bytes = NULL; size_t count = 0;
            size_t ram_size=0;
            unsigned char *ram=pages?m3_GetMemory(module,&ram_size,0):NULL;
            ioc_split_snapshot=pages && ram!=NULL && module->numMemories==1 && ram_size%PAGE_BYTES==0;
            require_ok(m3_SaveSnapshotToBuffer(rt, &bytes, &count));
            if(pipe_image){int ok=ioc_split_snapshot?send_pages(bytes,count,ram,ram_size):send_image(bytes,count);free(bytes);if(!ok)return 2;continue;}
            FILE *file = fopen(argv[3], "wb");
            if (!file || fwrite(bytes, 1, count, file) != count || fclose(file)) return 2;
            free(bytes); puts("SAVED"); fflush(stdout); continue;
        }
        unsigned fuel=1000000;
        if (sscanf(line, "STEP %" SCNu32 " %" SCNu32 " %" SCNu32 " %u", &core.tick, &core.ready, &core.reply, &fuel) < 3)
            return 2;
        core.pending = 0;
        require_ok(m3_SetResourceLimit(rt, c_m3Limit_GasUnits, fuel));
        M3Result err = started ? m3_ResumeRuntime(rt) : m3_CallV(entry);
        started = true;
        if (write_count) {
            fputs("CONSOLE",stdout);
            for (unsigned i=0;i<write_count;i++)
                printf(" %" PRIu32 " %" PRIu32 " %" PRIu32,writes[i].op,writes[i].cell,writes[i].value);
            putchar('\n');
            write_count=0;
            // Preserve the last completed device reply across fuel-only pauses.
            if (!core.pending) printf("REPLY %" PRIu32 "\n",core.reply);
        }
        if (err != m3Err_continuationSuspended) {
            require_ok(err);
            uint32_t result;
            require_ok(m3_GetResultsV(entry, &result));
            printf("DONE %" PRIu32 "\n", result); fflush(stdout); break;
        }
        printf("PAUSED %" PRIu32 " %" PRIu32 " %" PRIu32 " %" PRIu32 " %" PRIu32,
               core.pending, core.device, core.command, core.a, core.b);
        if(clocked)printf(" %" PRIu64,m3_GetResourceUsage(rt,c_m3Limit_GasUnits));
        putchar('\n');
        fflush(stdout);
    }
    m3_FreeRuntime(rt); m3_FreeEnvironment(env); free(code);
    return 0;
}



