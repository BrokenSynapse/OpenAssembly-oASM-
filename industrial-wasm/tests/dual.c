#include <stdint.h>
#define IOC_IMPORT(name) __attribute__((import_module("industrial_v1"), import_name(name)))
extern uint32_t ioc_read(uint32_t reg) IOC_IMPORT("read");
extern uint32_t ioc_submit(uint32_t device, uint32_t op, uint32_t a, uint32_t b) IOC_IMPORT("submit");
static volatile uint32_t history[4];
static volatile uint32_t calls;
static __attribute__((noinline)) uint32_t request(uint32_t dev, uint32_t op, uint32_t a, uint32_t b) {
    if (!ioc_submit(dev, op, a, b)) __builtin_trap();
    while (!ioc_read(2)) {}
    return ioc_read(3);
}
static __attribute__((noinline)) uint32_t body(uint32_t core) {
    history[core] = 40 + core;
    calls++;
    uint32_t previous = request(1, 1, 0, 1);
    request(2, 1, core, history[core] + previous);
    return request(2, 0, core, 0) + calls;
}
uint32_t industrial_main(void) { return body(ioc_read(0)); }
