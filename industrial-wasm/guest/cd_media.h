#include "industrial.h"
#include <stddef.h>
#define IO(op,a,b) ioc_request(7,op,a,b)
static uint32_t cdword(uint32_t p) { return IO(4,p,0); }
static uint8_t cdbyte(uint32_t p) { return (uint8_t)cdword(p); }
static void message(const char *s) { while (*s) IO(9,(uint8_t)*s++,0); }
static int equal(const char *a,const char *b) { while (*a && *a==*b) {a++;b++;} return *a==*b; }
static uint32_t catalog(void) {
    uint32_t root=cdword(16*2048+158)*2048, end=root+cdword(16*2048+166);
    for (uint32_t p=root;p<end;) {
        uint32_t n=cdbyte(p);
        if (!n) {p=(p/2048+1)*2048;continue;}
        const char *name="CATALOG.BIN;1";
        unsigned i=0;
        while(name[i] && cdbyte(p+33+i)==name[i]) ++i;
        if (!name[i] && i==cdbyte(p+32)) return cdword(p+2)*2048;
        p+=n;
    }
    return 0;
}
