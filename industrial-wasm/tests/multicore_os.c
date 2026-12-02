/* Standalone freestanding OS using only the public oASM header. */
#include "industrial.h"

static volatile uint32_t payload[3] = {5, 11, 23};
static volatile uint32_t *volatile work;
static __attribute__((noinline)) uint32_t calculate(uint32_t core) {
    volatile uint32_t local[3] = {work[0], work[1], work[2]};
    for (uint32_t i = 0; i < 70; ++i) {
        if (ioc_cpu_id() != core) return 99;
        local[0] += local[1];
    }
    if (core) {
        while (!ioc_request(9,1,32772,0)) ioc_cpu_id();
    } else {
        while (ioc_request(8,2,0,0) != 10) ioc_cpu_id();
    }
    uint32_t result = local[0] + local[2];
    ioc_request(9, 2, 32768, result);
    ioc_request(8, 1, core ? 'B' : 'A', 0);
    return result;
}
uint32_t industrial_main(void) {
    uint32_t count = ioc_cpu_count();
    ioc_request(9,2,32768,0);
    ioc_request(9,2,32772,0);
    ioc_request(8,1,'P',0);
    /* Delay startup across a saved epoch where B is present but still idle. */
    for (uint32_t i=0; i<25; ++i) ioc_cpu_id();
    payload[0] += 2;
    work = payload;
    if (count == 1) return calculate(0) == 800 ? 42 : 1;
    if (!ioc_cpu_start() || ioc_cpu_start()) return 2;
    /* A also keeps a live call stack across the reload. */
    uint32_t sum=13;
    for(uint32_t i=0; i<90; ++i) { sum+=ioc_cpu_id()+1; }
    while (ioc_request(8,2,0,0) != 10) ioc_cpu_id();
    ioc_request(9,2,32772,1);
    while (!ioc_request(9,1,32768,0)) ioc_cpu_id();
    return sum==103 && ioc_request(9,1,32768,0)==800 ? 42 : 3;
}
uint32_t industrial_secondary(void) {
    ioc_request(8,1,'S',0);
    return calculate(1);
}
