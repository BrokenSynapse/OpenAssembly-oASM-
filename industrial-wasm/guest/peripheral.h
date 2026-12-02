#ifndef IOC_PERIPHERAL_H
#define IOC_PERIPHERAL_H
#include "industrial.h"
/* Submit a device-12 packet, leave the reply readable until the next begin. */
static inline uint32_t ioc_peripheral_submit(const unsigned char *s,uint32_t size) {
    if(!size || size>32768 || !ioc_request(12,0,size,0)) return 0;
    for(uint32_t i=0;i<size;i+=4) {
        uint32_t word=0;
        for(unsigned j=0;j<4 && i+j<size;j++) word|=(uint32_t)s[i+j]<<(8*j);
        if(!ioc_request(12,1,i,word))return 0;
    }
    if(!ioc_request(12,2,0,0))return 0;
    uint32_t n;
    while(!(n=ioc_request(12,3,0,0))) {}
    return n<=32768?n:0;
}
static inline void ioc_peripheral_read(unsigned char *data,uint32_t n) {
    for(uint32_t i=0;i<n;i+=4) {
        uint32_t word=ioc_request(12,4,i,0);
        for(unsigned j=0;j<4 && i+j<n;j++)data[i+j]=(unsigned char)(word>>(8*j));
    }
}
#endif
