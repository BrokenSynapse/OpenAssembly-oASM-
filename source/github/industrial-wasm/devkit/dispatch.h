/* Child tools execute inside a WASM guest. Dispatch each ordinary instruction
 * from a loop so the host need not optimize indirect WASM tail calls. Nested
 * WASM calls get their own loop. The shell runs one child at a time. */
typedef struct {
    pc_t pc;
    m3stack_t sp;
    M3MemoryHeader *mem;
    m3reg_t r;
    f64 fp;
} DevkitDispatch;
extern DevkitDispatch devkit_dispatch;

static inline m3ret_t devkitContinue(d_m3OpSig) {
    devkit_dispatch = (DevkitDispatch){_pc, _sp, _mem, _r0, _fp0};
    return (m3ret_t)&devkit_dispatch;
}
d_m3RetSig RunCode(d_m3OpSig) {
    m3ret_t result;
    do {
        result = ((IM3Operation)*_pc)(_pc+1, d_m3OpArgs);
        if (result != (m3ret_t)&devkit_dispatch) return result;
        _pc=devkit_dispatch.pc;
        _sp=devkit_dispatch.sp;
        _mem=devkit_dispatch.mem;
        _r0=devkit_dispatch.r;
        _fp0=devkit_dispatch.fp;
    } while (1);
}
#undef nextOpImpl
#undef jumpOpImpl
#define nextOpImpl() RunCode(_pc, d_m3OpArgs)
#define jumpOpImpl(PC) RunCode((PC), d_m3OpArgs)
#define nextOpDirect() return devkitContinue(_pc, d_m3OpArgs)
#define jumpOpDirect(PC) return devkitContinue((pc_t)(PC), d_m3OpArgs)
