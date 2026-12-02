#ifndef INDUSTRIAL_ABI_H
#define INDUSTRIAL_ABI_H
#include <stdint.h>
#define IOC_IMPORT(name) __attribute__((import_module("industrial_v1"), import_name(name)))
extern uint32_t ioc_read(uint32_t reg) IOC_IMPORT("read");
extern uint32_t ioc_submit(uint32_t device, uint32_t command, uint32_t a, uint32_t b) IOC_IMPORT("submit");
static inline uint32_t ioc_request(uint32_t device, uint32_t command, uint32_t a, uint32_t b) {
    if (!ioc_submit(device, command, a, b)) __builtin_trap();
    while (!ioc_read(2)) {}
    return ioc_read(3);
}
/* The shell passes a packed list of NUL-terminated UTF-8 arguments, excluding
 * the executable path. Read the required size before supplying a buffer. */
static inline uint32_t ioc_argument_size(void){return ioc_request(14,3,0,0);}
static inline uint32_t ioc_read_arguments(char *buffer,uint32_t size){
    return ioc_request(14,4,(uintptr_t)buffer,size);
}
/* Stable for the duration of a dispatch, measured in 1/20-second simulation ticks. */
static inline uint64_t ioc_system_ticks(void) {
    return ((uint64_t)ioc_read(5) << 32) | ioc_read(4);
}
static inline uint64_t ioc_powered_ticks(void) {
    return ((uint64_t)ioc_read(7) << 32) | ioc_read(6);
}
/* Hardware identification bytes from the current epoch. */
static inline void ioc_hardware_report(unsigned op,char *buffer,unsigned capacity){
    unsigned i=0;
    for(;i+1<capacity;i++){
        unsigned c=ioc_request(8,op,i,0);
        if(!c)break;
        buffer[i]=c;
    }
    if(capacity)buffer[i]=0;
}
/* Export industrial_secondary alongside industrial_main to accept dispatched work.
   Start is one-shot; the second entry runs at the next hardware slice boundary. */
static inline uint32_t ioc_cpu_count(void) { return ioc_request(8, 0, 0, 0); }
static inline uint32_t ioc_cpu_start(void) { return ioc_request(8, 3, 0, 0); }
static inline uint32_t ioc_cpu_id(void) { return ioc_request(8, 4, 0, 0); }
/* A fork returns zero in the worker, its ID in the caller, or -1 on failure.
 * lane is zero-based; -1 asks the scheduler to pick an available lane. */
static inline int32_t ioc_task_fork(int foreground,int lane){
    return (int32_t)ioc_request(8,44,foreground,(uint32_t)(lane+1));
}
static inline void ioc_task_finish(int32_t value){ioc_request(8,45,(uint32_t)value,0);}
static inline int32_t ioc_task_join(unsigned id){
    int32_t state;
    while((state=(int32_t)ioc_request(8,46,id,0))==0)ioc_request(8,20,0,0);
    return state<0?-1:(int32_t)ioc_request(8,47,id,0);
}
#endif
