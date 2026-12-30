#ifndef IOC_CHECKPOINT_H
#define IOC_CHECKPOINT_H
#include <io.h>
#include <fcntl.h>
// Signed byte counts on the Java wire. Actual capacity comes from the board.
#define MAX_RAM_BYTES 0x7ffff000u
#define IMAGE_LIMIT (64u<<20) /* metadata only in page mode */
static uint32_t installed_bytes(const char *kib){
    char *end;
    if(!kib || *kib<'1' || *kib>'9')return 0;
    unsigned long n=strtoul(kib,&end,10);
    return *end || n>MAX_RAM_BYTES/1024 ? 0 : (uint32_t)n*1024;
}
static uint32_t frame_crc(const unsigned char *p,size_t n){
    static uint32_t table[256]; static int initialized;
    if(!initialized){
        for(unsigned i=0;i<256;i++){uint32_t x=i;for(int j=0;j<8;j++)x=(x>>1)^((0u-(x&1))&0xedb88320u);table[i]=x;}
        initialized=1;
    }
    uint32_t x=~0u;
    while(n--)x=table[(x^*p++)&255]^(x>>8);
    return ~x;
}
static int send_image(const unsigned char *p,size_t n){
    if(!n || n>IMAGE_LIMIT)return 0;
    printf("IMAGE %u\n",(unsigned)n);
    uint32_t crc=frame_crc(p,n);
    return fwrite(p,1,n,stdout)==n && fwrite(&crc,4,1,stdout)==1 && fflush(stdout)==0;
}

#define PAGE_BYTES 4096u
#ifdef IOC_PAGE_WATCH
#include "page-watch.h"
#endif
int ioc_split_snapshot;
static unsigned char *prior_ram;
static size_t prior_size;
static const unsigned char zero_page[PAGE_BYTES];
static int remember_ram(const unsigned char *ram,size_t size){
    if(size==0)return 1;
    unsigned char *p=realloc(prior_ram,size);
    if(!p)return 0;
    prior_ram=p;memcpy(p,ram,size);prior_size=size;return 1;
}
/* Compare paused RAM, including writes made by DMA and native imports.
 * Unchanged pages are never serialized. Reuse is tied to this worker's last epoch. */
static int send_pages(const unsigned char *metadata,size_t n,const unsigned char *ram,size_t size){
    if(!n || n>IMAGE_LIMIT || size>MAX_RAM_BYTES || size%PAGE_BYTES)return 0;
    if(size>prior_size){
        unsigned char *p=realloc(prior_ram,size);if(!p)return 0;
        prior_ram=p;memset(p+prior_size,0,size-prior_size);
    }
    prior_size=size;
    printf("PAGES %u %u\n",(unsigned)n,(unsigned)size);
    uint32_t crc=frame_crc(metadata,n);
    if(fwrite(metadata,1,n,stdout)!=n || fwrite(&crc,4,1,stdout)!=1)return 0;
#ifdef IOC_PAGE_WATCH
    int watched=written_pages(ram,size);
#endif
    for(uint32_t at=0;at<size;at+=PAGE_BYTES){
#ifdef IOC_PAGE_WATCH
        if(watched && !dirty[at/PAGE_BYTES])continue;
#endif
        if(!memcmp(ram+at,prior_ram+at,PAGE_BYTES))continue;
        uint32_t index=at/PAGE_BYTES;
        if(!memcmp(ram+at,zero_page,PAGE_BYTES))index|=0x80000000u;
        if(fwrite(&index,4,1,stdout)!=1)return 0;
        if(!(index&0x80000000u)){
            crc=frame_crc(ram+at,PAGE_BYTES);
            if(fwrite(ram+at,1,PAGE_BYTES,stdout)!=PAGE_BYTES || fwrite(&crc,4,1,stdout)!=1)return 0;
        }
        memcpy(prior_ram+at,ram+at,PAGE_BYTES);
    }
    uint32_t end=0xffffffffu;
    return fwrite(&end,4,1,stdout)==1 && fflush(stdout)==0;
}
#endif
