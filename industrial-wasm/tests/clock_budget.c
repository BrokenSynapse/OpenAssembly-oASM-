#include "industrial.h"

uint32_t industrial_main(void) {
    volatile uint32_t sum = 0;
    if (ioc_system_ticks() != UINT64_C(0x100000007) || ioc_powered_ticks()!=45) return 1;
    for (uint32_t i=0; i<10000; ++i) sum+=i;
    return ioc_system_ticks()==UINT64_C(0x100000007) && ioc_powered_ticks()==45 && sum==49995000u ? 42 : 2;
}

