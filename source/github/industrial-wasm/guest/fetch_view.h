#ifndef IOC_FETCH_VIEW_H
#define IOC_FETCH_VIEW_H

#include "industrial.h"
#include <string.h>

enum { FETCH_BLOCK_ROWS=18 };
static int ioc_fetch_inline(const char *art,unsigned row,const unsigned *palette){
#ifdef K9_DESKTOP
    extern int k9_inline(const char *,unsigned,const unsigned *);
    return k9_inline(art,row,palette);
#else
    unsigned char packet[4096];
    size_t size=strlen(art);
    if(row>=25 || !size || size>sizeof(packet)-32)return 0;
    packet[0]=row;packet[1]=FETCH_BLOCK_ROWS;
    for(unsigned i=0;i<10;i++){
        packet[2+3*i]=palette[i]>>16;
        packet[3+3*i]=palette[i]>>8;
        packet[4+3*i]=palette[i];
    }
    memcpy(packet+32,art,size);
    return ioc_request(13,36,(uintptr_t)packet,32+size)!=0;
#endif
}
#endif
