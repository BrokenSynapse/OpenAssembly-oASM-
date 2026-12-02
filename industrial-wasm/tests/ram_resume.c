/* A writes six ASCII digits before dispatch. B owns the console after dispatch. */
#include "industrial.h"

static volatile unsigned char digits[6];
static volatile uint32_t finished;

static void print(const char *s) {
    while (*s) ioc_request(8, 1, *s++, 0);
}

static uint32_t key(void) {
    return ioc_request(8, 2, 0, 0);
}

static uint32_t finish(uint32_t core) {
    if (ioc_cpu_id() != core) return 1;
    print(core ? "\nB READY: save and quit now" : "\nA READY: save and quit now");
    while (key() != 10) {}
    print(core ? "\nCPU B: " : "\nCPU A: ");
    for (unsigned i = 0; i < sizeof digits; ++i)
        ioc_request(8, 1, digits[i], 0);
    finished = 1;
    return 42;
}

uint32_t industrial_main(void) {
    uint32_t cores = ioc_cpu_count();
    print("Type 6 digits without Enter: ");
    for (unsigned i = 0; i < sizeof digits;) {
        uint32_t c = key();
        if (c >= '0' && c <= '9') digits[i++] = c;
    }
    if (cores == 1) return finish(0);
    if (!ioc_cpu_start()) return 2;
    while (!finished) ioc_cpu_id();
    return 42;
}

uint32_t industrial_secondary(void) {
    return finish(1);
}

