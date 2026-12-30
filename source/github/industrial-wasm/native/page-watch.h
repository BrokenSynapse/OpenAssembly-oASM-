/* Windows x64, single suspended worker only. The interpreter, bulk operations
 * and DMA all write the same linear allocation. Keep the wasm3 header in the
 * preceding page so reported addresses line up with the checkpoint format. */
#include <windows.h>
static int watch_disabled;
static void **written;
static unsigned char *dirty;
static size_t capacity_pages;

void ioc_release_linear(void *header){
    if(header)VirtualFree((unsigned char*)header+sizeof(M3MemoryHeader)-PAGE_BYTES,0,MEM_RELEASE);
}
void *ioc_resize_linear(void *old,size_t bytes,size_t previous){
    const size_t padding=PAGE_BYTES-sizeof(M3MemoryHeader);
    if(bytes>SIZE_MAX-padding)return NULL;
    if(old && previous==bytes)return old;
    DWORD flags=MEM_RESERVE|MEM_COMMIT;
    unsigned char *base=NULL;
    if(!watch_disabled)
        base=VirtualAlloc(NULL,bytes+padding,flags|MEM_WRITE_WATCH,PAGE_READWRITE);
    if(!base){
        watch_disabled=1;
        base=VirtualAlloc(NULL,bytes+padding,flags,PAGE_READWRITE);
        if(!base)return NULL;
    }
    if(old){
        memcpy(base+padding,old,previous<bytes?previous:bytes);
        ioc_release_linear(old);
    }
    return base+padding;
}

/* Collect while paused. Fold the OS results into page order and still
 * compare each candidate against prior_ram, including writes undone in
 * the same tick. On any failure use the original full scan from now on. */
static int written_pages(const unsigned char *ram,size_t size){
    if(watch_disabled || !size || ((uintptr_t)ram % PAGE_BYTES))return 0;
    size_t pages=size/PAGE_BYTES;
    if(pages>capacity_pages){
        free(written);free(dirty);
        written=malloc(pages*sizeof(*written));
        dirty=malloc(pages);
        if(!written || !dirty)goto fallback;
        capacity_pages=pages;
    }
    ULONG_PTR count=pages;
    ULONG granularity=0;
    if(GetWriteWatch(WRITE_WATCH_FLAG_RESET,(void*)ram,size,written,&count,&granularity)
        || granularity!=PAGE_BYTES || count>pages)goto fallback;
    memset(dirty,0,pages);
    for(ULONG_PTR i=0;i<count;i++){
        uintptr_t offset=(uintptr_t)written[i]-(uintptr_t)ram;
        if(offset>=size || offset%PAGE_BYTES)goto fallback;
        dirty[offset/PAGE_BYTES]=1;
    }
    return 1;
fallback:
    watch_disabled=1;
    return 0;
}
