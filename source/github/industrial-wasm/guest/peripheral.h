#ifndef IOC_PERIPHERAL_H
#define IOC_PERIPHERAL_H
#include "industrial.h"
/* Disk guests support in-place packet exchange. Submission copies the
 * request before yielding, so its storage can be reused for the reply. */
static inline uint32_t ioc_peripheral_exchange(unsigned char *packet,uint32_t size,uint32_t capacity) {
    if(!size || size>capacity || size>32768 || !ioc_request(12,5,(uintptr_t)packet,size))return 0;
    uint32_t n;
    while(!(n=ioc_request(12,3,0,0))) {}
    if(n>capacity || n>32768 || ioc_request(12,6,(uintptr_t)packet,n)!=n)return 0;
    return n;
}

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
