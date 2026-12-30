/* Read-only filesystem accounting. Each worker returns a subtotal from its snapshot. */
#ifndef IOC_USAGE_SCAN_H
#define IOC_USAGE_SCAN_H
#include "industrial.h"
typedef unsigned (*usage_range)(unsigned, unsigned, const char *);
static unsigned usage_scan(unsigned begin,unsigned end, const char *path, usage_range scan) {
    /* Small directories cost less to scan locally than to fork and join. */
    unsigned count=end-begin,groups=count/64;
    if(groups<2)return scan(begin,end,path);
    unsigned lanes=ioc_cpu_count();
    if(groups>lanes)groups=lanes;
    if(groups<2)return scan(begin,end,path);
    /* Current guest directory indexes have at most 1024 entries. */
    int jobs[16];
    if(groups>16)groups=16;
    unsigned total=0;
    for(unsigned i=1;i<groups;i++){
        unsigned first=begin+count*i/groups,last=begin+count*(i+1)/groups;
        jobs[i]=ioc_task_fork(0,-1);
        if(jobs[i]==0){
            /* Negative encoding distinguishes a subtotal from a killed worker. */
            unsigned part=scan(first,last,path);
            ioc_task_finish(~part);
            __builtin_trap();
        }
    }
    total=scan(begin,begin+count/groups,path);
    for(unsigned i=1;i<groups;i++){
        int result=jobs[i]>0?ioc_task_join(jobs[i]):0;
        /* -1 may also mean an unknown task. Recomputing an empty range is harmless. */
        total+=result < -1 ? (unsigned)~result : scan(begin+count*i/groups,begin+count*(i+1)/groups,path);
    }
    return total;
}
#endif
