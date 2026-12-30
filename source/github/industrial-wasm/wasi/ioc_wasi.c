#include <stdio.h>
/* WASI preview1 disk and terminal descriptors. All mutable descriptor state lives
 * in guest RAM so an oASM checkpoint retains the offsets and pending input. */
#include "../guest/industrial.h"
#include <wasi/api.h>
#include <string.h>
#include <stdlib.h>
#define W(name) __wrap___imported_wasi_snapshot_preview1_##name
typedef uint32_t u32;
typedef uint64_t u64;
typedef struct { u32 start, size; char path[101]; } Entry;
static Entry files[1024];
static unsigned file_count;
/* Keep archive offsets stable for open descriptors. Sort only the lookup index. */
static unsigned short sorted_files[1024];
static int compare_entries(const void *left,const void *right){
    unsigned a=*(const unsigned short *)left,b=*(const unsigned short *)right;
    int order=strcmp(files[a].path,files[b].path);
    if(order)return order;
    return (int)a-(int)b;
}
static void sort_index(void){
    for(unsigned i=0;i<file_count;i++)sorted_files[i]=i;
    qsort(sorted_files,file_count,sizeof(sorted_files[0]),compare_entries);
}
static unsigned lower_bound_path(const char *path){
    unsigned lo=0,hi=file_count;
    while(lo<hi){
        unsigned mid=lo+(hi-lo)/2;
        if(strcmp(files[sorted_files[mid]].path,path)<0)lo=mid+1;
        else hi=mid;
    }
    return lo;
}
static int indexed;
#include "t4_terminal.h"
unsigned ioc_fetch_row(void){
#ifdef CERBERUS
    if(capture)return ROWS;
#endif
#ifdef K9_DESKTOP
    return 0; /* K9 anchors the graphic to its own scrollback. */
#else
    return row;
#endif
}
#include "boot_banner.h"
typedef struct { unsigned kind, file, offset; } Handle;
static Handle handles[48];
static unsigned char cache[1024];
static u32 cache_at=UINT32_MAX, cache_size;
static int diskread(u32 at, void *dst, u32 n) {
    while(n) {
#if defined(OASM_APC) || defined(CERBERUS)
        if(n>=16384){
            if(ioc_request(9,21,at,(uintptr_t)dst)!=16384)return 0;
            n-=16384;at+=16384;dst=(char*)dst+16384;continue;
        }
#endif
        u32 base=at & ~1023u, skip=at-base;
        if(base!=cache_at) {
            cache_size=ioc_request(9,15,base,(uintptr_t)cache);
            cache_at=base;
        }
        if(cache_size>1024 || skip>=cache_size)return 0;
        u32 part=cache_size-skip;
        if(part>n)part=n;
        memcpy(dst,cache+skip,part);
        dst=(char *)dst+part;at+=part;n-=part;
    }
    return 1;
}
static u32 le(const unsigned char *p) {u32 n;memcpy(&n,p,4);return n;}
static unsigned indexed_bytes;
#ifdef CERBERUS
void apc_invalidate_volume(void){
    indexed=0;file_count=0;cache_at=UINT32_MAX;cache_size=0;
}
#endif
static int index_disk(void) {
    unsigned length=ioc_request(9,18,0,0);
    if(indexed && indexed_bytes==length)return indexed>0;
    file_count=0;cache_at=UINT32_MAX;indexed_bytes=length;
    indexed=-1;
    unsigned char h[512];
    if(!diskread(0,h,512)||h[510]!=85||h[511]!=170)return 0;
    /* The Burmese system filesystem is a ustar partition of type DB. */
    unsigned i;
    for(i=446;i<510;i+=16)if(h[i+4]==0xdb)break;
    if(i==510)return 0;
    u32 lba=le(h+i+8), sectors=le(h+i+12);
    u32 capacity=ioc_request(9,0,0,0)/512;
    if(!lba||lba>=capacity||sectors>capacity-lba)return 0;
    u32 end=(lba+sectors)*512;
    for(u32 at=lba*512;at+512<=end;) {
        if(!diskread(at,h,512))return 0;
        if(!h[0]){sort_index();indexed=1;return 1;}
        if(memcmp(h+257,"ustar",5)||file_count==1024)return 0;
        unsigned long n=strtoul((char *)h+124,NULL,8);
        if(n>end-at-512)return 0;
        Entry *e=&files[file_count++];
        e->path[0]=0;if(h[156]!='D')memcpy(e->path,h,100);e->start=at+512;e->size=n;
        at+=512+((n+511)&~511u);
    }
    return 0;
}
static unsigned kind(int fd){return fd>=0 && fd<3?2:fd==3?3:fd>=4&&fd<48?handles[fd].kind:0;}
static int lookup(const char *path,u32 n,Handle *result) {
    if(!index_disk())return 29;
    while(n && *path=='/'){path++;n--;}
    if(!n || (n==1 && *path=='.')){*result=(Handle){3};return 0;}
    if(n>100)return 44;
    char key[102];memcpy(key,path,n);key[n]=0;
    unsigned i=lower_bound_path(key);
    if(i<file_count && !strcmp(files[sorted_files[i]].path,key)){
        *result=(Handle){4,sorted_files[i],0};return 0;
    }
    key[n]='/';key[n+1]=0;
    i=lower_bound_path(key);
    if(i<file_count && !strncmp(files[sorted_files[i]].path,key,n+1)){
        *result=(Handle){3,sorted_files[i],n};return 0;
    }
    return 44;
}
#include "../guest/usage_scan.h"
static unsigned usage_entries(unsigned first,unsigned last,const char *prefix){
    unsigned bytes=0;
    size_t len=strlen(prefix);
    for(unsigned i=first;i<last;i++){
        Entry *entry=&files[sorted_files[i]];
        if(!entry->path[0] || (i && !strcmp(files[sorted_files[i-1]].path,entry->path)))continue;
        if(!strncmp(entry->path,prefix,len))bytes+=entry->size;
    }
    return bytes;
}
int ioc_disk_usage(const char *path,unsigned *bytes){
    while(*path=='/')path++;
    Handle h;
    if(lookup(path,strlen(path),&h))return 0;
    if(h.kind==4){*bytes=files[h.file].size;return 1;}
    char prefix[103]="";
    if(*path && strcmp(path,"."))snprintf(prefix,sizeof(prefix),"%s/",path);
    unsigned first=0,last=file_count;
    if(*prefix){
        first=lower_bound_path(prefix);
        /* All descendants sort between "dir/" and "dir0". */
        prefix[strlen(prefix)-1]='0';
        last=lower_bound_path(prefix);
        prefix[strlen(prefix)-1]='/';
    }
    *bytes=usage_scan(first,last,prefix,usage_entries);
    return 1;
}
int W(fd_prestat_get)(int fd,__wasi_prestat_t *p) {
    if(fd!=3)return 8;memset(p,0,sizeof(*p));p->u.dir.pr_name_len=1;return 0;
}
int W(fd_prestat_dir_name)(int fd,char *p,u32 n){if(fd!=3||!n)return 8;*p='/';return 0;}
int W(fd_fdstat_get)(int fd,__wasi_fdstat_t *p){
    unsigned k=kind(fd);if(!k)return 8;memset(p,0,sizeof(*p));p->fs_filetype=k;
    p->fs_rights_base=p->fs_rights_inheriting=UINT64_MAX;return 0;
}
static void statfile(Handle h,__wasi_filestat_t *p){
    memset(p,0,sizeof(*p));p->filetype=h.kind;p->nlink=1;p->ino=h.file+2;
    p->size=h.kind==4?files[h.file].size:0;
}
int W(fd_filestat_get)(int fd,__wasi_filestat_t *p){
    if(!kind(fd))return 8;statfile(fd<4?(Handle){kind(fd)}:handles[fd],p);return 0;
}
int W(path_filestat_get)(int fd,int flags,const char *path,u32 n,__wasi_filestat_t *p){
    if(fd!=3)return 8;Handle h;int err=lookup(path,n,&h);if(!err)statfile(h,p);return err;
}
int W(path_open)(int fd,int flags,const char *path,u32 n,int of,u64 rights,u64 inherit,int fflags,u32 *out){
    if(fd!=3)return 8;if(of&13)return 69;
    Handle h;int err=lookup(path,n,&h);if(err)return err;
    if((of&2)&&h.kind!=3)return 54;
    for(unsigned i=4;i<48;i++)if(!handles[i].kind){handles[i]=h;*out=i;return 0;}
    return 33;
}
int W(fd_close)(int fd){if(fd<4||!kind(fd))return 8;handles[fd]=(Handle){0};return 0;}
int W(fd_seek)(int fd,int64_t delta,int whence,u64 *out){
    if(kind(fd)!=4)return 70;Handle *h=&handles[fd];
    int64_t base=whence==0?0:whence==1?h->offset:files[h->file].size;
    if(whence>2||delta< -base||delta>UINT32_MAX-base)return 28;
    *out=h->offset=base+delta;return 0;
}
int W(fd_tell)(int fd,u64 *out){return W(fd_seek)(fd,0,1,out);}
int W(fd_write)(int fd,const __wasi_ciovec_t *v,u32 count,u32 *out){
    if(fd!=1&&fd!=2)return 69;
    *out=0;for(unsigned i=0;i<count;i++)for(unsigned j=0;j<v[i].buf_len;j++){
        put(v[i].buf[j]);(*out)++;
    }return 0;
}
int W(fd_read)(int fd,const __wasi_iovec_t *v,u32 count,u32 *out){
    *out=0;
    if(fd==0){
        for(unsigned i=0;i<count;i++){
            if(!v[i].buf_len)continue;
            if(pending_at==pending_end && (*out || !read_line()))break;
            unsigned n=pending_end-pending_at;
            if(n>v[i].buf_len)n=v[i].buf_len;
            memcpy(v[i].buf,line+pending_at,n);pending_at+=n;*out+=n;
        }
        return 0;
    }
    if(kind(fd)!=4)return 8;
    Handle *h=&handles[fd];Entry *e=&files[h->file];
    for(unsigned i=0;i<count && h->offset<e->size;i++){
        u32 n=e->size-h->offset;if(n>v[i].buf_len)n=v[i].buf_len;
        if(!diskread(e->start+h->offset,v[i].buf,n))return 29;
        h->offset+=n;*out+=n;
    }
    return 0;
}

int W(fd_readdir)(int fd, char *buf, u32 len, u64 cookie,u32 *out){
    if(kind(fd)!=3)return 54;
    if(!index_disk())return 29;
    u32 prefix=fd==3?0:handles[fd].offset;
    const char *parent=fd==3?"":files[handles[fd].file].path;
    *out=0;
    for(u64 i=cookie;i<file_count;i++){
        const char *path=files[sorted_files[i]].path;
        if(prefix && (strncmp(path,parent,prefix)||path[prefix]!='/'))continue;
        const char *name=path+prefix+(prefix!=0);
        size_t n=strcspn(name,"/");
        if(!n)continue;
        /* A directory occupies one contiguous range of descendant paths in the
         * sorted index. The next cookie must skip that entire range. */
        u64 last=i;
        size_t child=(size_t)(name-path)+n;
        while(last+1<file_count){
            const char *next=files[sorted_files[last+1]].path;
            if(strncmp(path,next,child) || next[child]!=path[child])break;
            last++;
        }
        __wasi_dirent_t e={0};
        e.d_next=last+1;e.d_ino=i+2;e.d_namlen=n;e.d_type=name[n]?3:4;
        u32 left=len-*out, a=left<sizeof(e)?left:sizeof(e);
        memcpy(buf+*out,&e,a);*out+=a;
        if(a<sizeof(e))break;
        left=len-*out;a=left<n?left:n;
        memcpy(buf+*out,name,a);*out+=a;
        if(a<n)break;
        i=last;
    }
    return 0;
}


static unsigned append_offset(unsigned base){
    return file_count?(files[file_count-1].start+files[file_count-1].size+511)&~511u:base*512;
}
static void file_header(unsigned char *h,const char *name,unsigned size){
    memset(h,0,512);strcpy((char*)h,name);
    memcpy(h+100,"0000644",7);snprintf((char*)h+124,12,"%011o",size);
    memset(h+148,' ',8);h[156]='0';memcpy(h+257,"ustar",5);memcpy(h+263,"00",2);
    unsigned sum=0;for(unsigned i=0;i<512;i++)sum+=h[i];
    snprintf((char*)h+148,7,"%06o",sum);
}
#ifdef CERBERUS
/* Disk op 25 remaps whole sectors in one commit. The guest owns all filesystem
 * decisions. Keep at most two replacement sectors and one extent per member
 * in RAM, even when a game is much larger than the machine's memory. */
typedef struct {
    unsigned char mbr[512],header[512];
    u32 old_size,size;
    struct {int from;u32 bytes;} ranges[1029];
} PackPlan;
static void extent(PackPlan *p,unsigned *used,int from,u32 bytes){
    if(!bytes)return;
    p->ranges[*used].from=from;
    p->ranges[(*used)++].bytes=bytes;
    p->size+=bytes;
}
/* Keep a consistent directory even on interruption or a rejected operation.
 * Skip only exact members named by the receipt, plus prior tombstones. */
int ioc_pack(const char *prefix,unsigned bytes,const char *const *remove,unsigned count){
    PackPlan p;
    unsigned char parts[1024]={0};
    unsigned used=0;
    if(!index_disk()||!diskread(0,p.mbr,512)||p.mbr[466]!=0xdb||p.mbr[482]||p.mbr[498])return 0;
    u32 start=le(p.mbr+470)*512;
    p.old_size=ioc_request(9,18,0,0);
    if(start<1024||start>p.old_size||le(p.mbr+474)>(p.old_size-start)/512)return 0;
    /* Refuse unrelated trailing data outside the filesystem. A partially
     * reserved write can be resumed by the installer before compaction. */
    if(p.old_size-start!=le(p.mbr+474)*512)return 0;
    p.size=0;
    extent(&p,&used,-1,512);
    extent(&p,&used,512,start-512);
    for(unsigned i=0;i<count;i++){
        Handle h;
        const char *name=remove[i];
        if(lookup(name,strlen(name),&h))continue;
        unsigned next=lower_bound_path(name)+1;
        if(h.kind!=4||(next<file_count&&!strcmp(files[sorted_files[next]].path,name)))return 0;
        parts[h.file]=1;
    }
    u32 offsets[48];
    if(prefix){
        char name[100];
        Handle h;
        if(!bytes||bytes>48u*1048576||strlen(prefix)>94)return 0;
        snprintf(name,sizeof name,"%s.dat",prefix);
        if(!lookup(name,strlen(name),&h))return 0;
        file_header(p.header,name,bytes);
        for(unsigned offset=0;offset<bytes;offset+=1048576){
            snprintf(name,sizeof name,"%s-%02u",prefix,offset>>20);
            if(lookup(name,strlen(name),&h)||h.kind!=4)return 0;
            unsigned next=lower_bound_path(name)+1;
            if(next<file_count&&!strcmp(name,files[sorted_files[next]].path))return 0;
            Entry *e=&files[h.file];
            if(e->size!=(bytes-offset<1048576?bytes-offset:1048576))return 0;
            parts[h.file]=1;
            offsets[offset>>20]=e->start;
        }
    }else memset(p.header,0,512);
    for(unsigned i=0;i<file_count;i++){
        Entry *e=&files[i];
        if(parts[i])continue;
        if(!*e->path){
            unsigned char old[512];
            if(!diskread(e->start-512,old,512))return 0;
            if(old[156]=='D'&&!memcmp(old,".deleted",9))continue;
        }
        extent(&p,&used,e->start-512,512+((e->size+511)&~511u));
    }
    if(prefix){
        extent(&p,&used,-2,512);
        for(unsigned at=0;at<bytes;at+=1048576){
            unsigned n=bytes-at<1048576?bytes-at:1048576;
            extent(&p,&used,offsets[at>>20],(n+511)&~511u);
        }
    }
    extent(&p,&used,-3,1024);
    if(p.size>p.old_size)return 0;
    u32 sectors=(p.size-start)/512;
    memcpy(p.mbr+474,&sectors,4);
    if(ioc_request(9,25,1032+used*8,(uintptr_t)&p)!=1)return 0;
    apc_invalidate_volume();
    return 1;
}
unsigned ioc_stage_start(void){
    unsigned char m[512];
    if(!index_disk()||!diskread(0,m,512)||m[466]!=0xdb||m[482]||m[498])return 0;
    return append_offset(le(m+470))+512;
}
#endif
#ifdef K9_DESKTOP
extern void k9_file_changed(void);
#else
#define k9_file_changed() ((void)0)
#endif
/* Guest package storage. Append a regular ustar member, publishing its header last. */
const char *ioc_addstaged(const char *name,const unsigned char *data,unsigned size,unsigned staged,
                          void (*progress)(unsigned,unsigned,int)){
    unsigned char m[512],h[512]={0};
    if(!index_disk() || !diskread(0,m,512) || m[466]!=0xdb || m[482] || m[498])
        return "Unsupported system partition";
    if(!*name || strlen(name)>=100 || size>1048576 || file_count==1024)
        return "Package exceeds filesystem limits";
    Handle existing;
    if(!lookup(name,strlen(name),&existing)){
        if(existing.kind!=4)return "Package path already exists";
        int same=files[existing.file].size==size;
        for(unsigned i=0;same && i<size;i+=sizeof(h)){
            unsigned n=size-i<sizeof(h)?size-i:sizeof(h);
            if(!diskread(files[existing.file].start+i,h,n))return "Cannot read installed file";
            same=!memcmp(h,data+i,n);
        }
        if(same)return NULL;
        return "Installed file differs";
    }
    unsigned base=le(m+470),old=le(m+474);
    unsigned at=append_offset(base);
    unsigned end=at+512+((size+511)&~511u)+1024;
    if(end>ioc_request(9,0,0,0) || !diskread(at,h,512) || h[0])return "No free package space";
    file_header(h,name,size);
    ioc_request(9,2,end-4,0);
    unsigned char block[1024];
    unsigned start=at+512;
    /* A concurrent append or cache eviction can change the target. Fall back
     * to normal writes from the same verified buffer in that case. */
    if(staged>size|| (staged&&ioc_request(9,24,start,staged)!=staged))staged=0;
    if(progress)progress(staged,size,0);
    for(unsigned pos=start+staged;pos<end;){
        /* A final half block overlaps the preceding block, entirely inside this member. */
        unsigned dest=end-pos<sizeof(block)?end-sizeof(block):pos;
        unsigned offset=dest-start;
        memset(block,0,sizeof(block));
        if(offset<size){
            unsigned count=size-offset;
            memcpy(block,data+offset,count<sizeof(block)?count:sizeof(block));
        }
        if(ioc_request(9,19,dest,(uintptr_t)block)!=sizeof(block))return "Package write failed";
        pos=dest+sizeof(block);
        if(progress && pos-start<size && !((pos-start)%65536))progress(pos-start,size,0);
    }
    /* Read the actual destination, including streamed extents, before publishing
     * the ustar header. A failed replacement leaves the prior executable intact. */
    if(progress){
        cache_at=UINT32_MAX;
        unsigned char check[4096];
        for(unsigned off=0;off<size;off+=sizeof check){
            if(!(off%65536))progress(off,size,1);
            unsigned n=size-off<sizeof check?size-off:sizeof check;
            if(!diskread(start+off,check,n)||memcmp(check,data+off,n))
                return "Package disk verification failed";
        }
    }
    unsigned sectors=end/512-base;
    if(sectors>old){
        /* The unaligned 32-bit count crosses two words. Publish both in a
         * single block and preserve the adjoining partition and boot bytes. */
        if(!diskread(0,block,sizeof block))return "Partition read failed";
        memcpy(block+474,&sectors,4);
        if(ioc_request(9,19,0,(uintptr_t)block)!=sizeof block)return "Partition update failed";
    }
    /* Publish the header and the first payload sector in one block write. */
    memcpy(block,h,512);memset(block+512,0,512);
    if(size)memcpy(block+512,data,size<512?size:512);
    if(ioc_request(9,19,at,(uintptr_t)block)!=sizeof(block))return "Package header write failed";
    Entry *e=&files[file_count++];strcpy(e->path,name);e->start=at+512;e->size=size;
    sort_index();cache_at=UINT32_MAX;indexed_bytes=ioc_request(9,18,0,0);
    k9_file_changed();
    return NULL;
}
const char *ioc_addfile(const char *name,const unsigned char *data,unsigned size){
    return ioc_addstaged(name,data,size,0,NULL);
}
/* Rename one member in a single disk request. Deleted members retain their
 * extents so an open file descriptor keeps reading its original bytes. */
const char *ioc_movefile(const char *src,const char *dst){
    Handle h,other;
    if(!*src || lookup(src,strlen(src),&h) || h.kind!=4)return "Expected an existing regular file";
    Entry *e=&files[h.file];
    unsigned next=lower_bound_path(src)+1;
    if(next<file_count && !strcmp(files[sorted_files[next]].path,src))
        return "Cannot modify a layered system file";
    if(dst){
        if(!strcmp(src,dst))return NULL;
        if(!*dst || strlen(dst)>=100)return "Invalid destination";
        if(!lookup(dst,strlen(dst),&other))return "Destination already exists";
        const char *slash=strrchr(dst,'/');
        if(slash && (lookup(dst,slash-dst,&other) || other.kind!=3))return "Destination directory unavailable";
    }
    unsigned char block[1024];
    unsigned at=e->start-512;
    if(!diskread(at,block,sizeof(block)))return "Disk read failed";
    memset(block,0,100);
    strcpy((char*)block,dst?dst:".deleted");
    if(!dst)block[156]='D';
    memset(block+148,' ',8);
    unsigned sum=0;
    for(unsigned i=0;i<512;i++)sum+=block[i];
    snprintf((char*)block+148,7,"%06o",sum);
    if(ioc_request(9,19,at,(uintptr_t)block)!=sizeof(block))return "Disk write failed";
    strcpy(e->path,dst?dst:"");
    k9_file_changed();
    sort_index();
    cache_at=UINT32_MAX;
    return NULL;
}
#ifdef OASM_QUAKE
/* Only the inactive half of a Quake slot may be overwritten. Keep existing
 * archive offsets and member sizes stable, and publish the first sector last. */
const char *quake_store_bank(const char *path, unsigned char *data, unsigned size, unsigned capacity){
    Handle h;
    unsigned rounded=(size+16383u)&~16383u;
    if(strncmp(path,"home/.iron-",11)||!size||rounded>capacity)return "Invalid save";
    if(!lookup(path,strlen(path),&h)){
        if(h.kind!=4)return "Save path occupied";
        const Entry *e=&files[h.file];
        if(e->size>=size&&e->size>=1024&&!(e->size%1024)){
            memset(data+size,0,((size+1023)&~1023u)-size);
            cache_at=UINT32_MAX;
            for(unsigned pos=(size-1)&~1023u;;pos-=1024){
                if(ioc_request(9,19,e->start+pos,(uintptr_t)(data+pos))!=1024)return "Save write failed";
                if(!pos)return NULL;
            }
        }
        const char *error=ioc_movefile(path,NULL);
        if(error)return error;
    }
    memset(data+size,0,rounded-size);
    return ioc_addfile(path,data,rounded);
}
#endif
int ioc_runfile_args(const char *path,unsigned argc,const char *const *argv){
    Handle h;
    if(lookup(path,strlen(path),&h)||h.kind!=4)return -1;
    Entry e=files[h.file];
    if(e.size<8||e.size>1048576)return -1;
    unsigned char request[4104];
    unsigned size=8;
    int code;
    if(argc){
        memcpy(request,&e.start,4);memcpy(request+4,&e.size,4);
        for(unsigned i=0;i<argc;i++){
            size_t n=strlen(argv[i])+1;
            if(n>sizeof(request)-size)return -2;
            memcpy(request+size,argv[i],n);size+=n;
        }
        code=(int)ioc_request(14,2,(uintptr_t)request,size);
    }else code=(int)ioc_request(14,0,e.start,e.size);
    indexed=0;file_count=0;cache_at=UINT32_MAX;
    return code;
}
int ioc_runfile(const char *path){
    return ioc_runfile_args(path,0,NULL);
}
int ioc_runpaste(const unsigned char *data,unsigned size){
    int code=(int)ioc_request(14,1,(uintptr_t)data,size);
    indexed=0;file_count=0;cache_at=UINT32_MAX;
    return code;
}
static unsigned editor_origin,previous_cells,editor_colors[COLS],editor_chars[COLS];
void ioc_prompt(const char *prompt,unsigned color){
    start_screen();console(14,color,0);while(*prompt)put((unsigned char)*prompt++);
    console(14,0xffffff,0);if(col>=COLS-1)newline();editor_origin=col;previous_cells=0;
}
unsigned ioc_edit_width(void){return COLS-editor_origin;}
void ioc_draw(const char *s,const unsigned *colors,unsigned n,unsigned cursor,int finish){
    unsigned occupied=!finish && cursor>=n?cursor+1:n;
    unsigned count=occupied>previous_cells?occupied:previous_cells;
    for(unsigned i=0;i<count;i++){
        unsigned c=i<n?(unsigned char)s[i]:' ',fg=i<n?colors[i]:0xffffff;
        unsigned glyph=c|(!finish && i==cursor?256:0);
        if(i>=previous_cells || editor_chars[i]!=glyph || editor_colors[i]!=fg){
            if(glyph>255)console(14,0,0xffffff);else console(14,fg,0);
            console(5,row*COLS+editor_origin+i,c);
            editor_chars[i]=glyph;editor_colors[i]=fg;
        }
    }
    previous_cells=occupied;col=editor_origin+cursor;console(14,0xffffff,0);
    console(12,finish?(unsigned)-1:row*COLS+col,0);if(finish)newline();
}
unsigned ioc_key(void){
    static unsigned paste;
    if(!paste){
        unsigned c;do{c=ioc_request(8,9,1,0);}while(!c);
        if(c<=0x10000)return c;
        paste=c-0x10000;
    }
    paste--;return ioc_request(8,2,0,0);
}



#ifdef CERBERUS
int W(clock_time_get)(int clock_id,u64 precision,u64 *out){if(clock_id>1)return 28;*out=(u64)ioc_powered_ticks()*50000000ULL;return 0;}
void cerberus_ink(unsigned color){
#ifdef K9_DESKTOP
    extern void k9_ink(unsigned);
    if(!capture)k9_ink(color);
#else
    if(!capture)console(14,color,0);
#endif
}
void cerberus_print(const char *s){while(*s)put((unsigned char)*s++);}
char *cerberus_line(void){if(!read_line())return NULL;if(pending_end && line[pending_end-1]=='\n')pending_end--;line[pending_end]=0;return line;}
int cerberus_dir(const char *path){Handle h;return !lookup(path,strlen(path),&h) && h.kind==3;}
void cerberus_clear(void){
#ifdef K9_DESKTOP
    put(12);
    return;
#endif
    console(6,(ROWS<<24)|(COLS<<16),' ');
    col=row=0;
}
const char *cerberus_copy(const char *src,const char *dest){
    Handle h;
    if(lookup(src,strlen(src),&h) || h.kind!=4)return "Source file unavailable";
    Entry *e=&files[h.file];
    if(e->size>1048576)return "File exceeds the filesystem write limit";
    unsigned char *bytes=malloc(e->size?e->size:1);
    if(!bytes)return "Insufficient guest memory";
    const char *error="Disk read failed";
    if(diskread(e->start,bytes,e->size))error=ioc_addfile(dest,bytes,e->size);
    free(bytes);
    return error;
}
int cerberus_file(const char *path){
    Handle h;
    return !lookup(path,strlen(path),&h) && h.kind==4;
}
int cerberus_next_file(const char *prefix,const char *after,char out[100]){
    if(!index_disk())return 0;
    unsigned length=strlen(prefix),i=lower_bound_path(*after?after:prefix);
    for(;i<file_count;i++){
        const char *name=files[sorted_files[i]].path;
        if(strncmp(name,prefix,length))return 0;
        if(strcmp(name,after)>0){strcpy(out,name);return 1;}
    }
    return 0;
}
int cerberus_read(const char *path,unsigned at,unsigned char *buffer,unsigned capacity){
    Handle h;
    if(lookup(path,strlen(path),&h)||h.kind!=4)return -1;
    Entry *e=&files[h.file];
    if(at>=e->size)return 0;
    unsigned n=e->size-at;if(n>capacity)n=capacity;
    return diskread(e->start+at,buffer,n)?(int)n:-1;
}
int cerberus_cat(const char *path,unsigned lines){
    Handle h;unsigned char data[512];
    if(lookup(path,strlen(path),&h)||h.kind!=4)return 0;
    Entry *e=&files[h.file];
    for(unsigned i=0;i<e->size;i+=sizeof(data)){
        unsigned n=e->size-i;if(n>sizeof(data))n=sizeof(data);
        if(!diskread(e->start+i,data,n))return 0;
                for(unsigned j=0;j<n;j++){
            if(!lines)return 1;
            put(data[j]);
            if(data[j]=='\n')lines--;
        }
    }
    if(!e->size || data[(e->size-1)%sizeof(data)]!='\n')put('\n');return 1;
}
int cerberus_walk(const char *path,int show,unsigned *bytes){
    Handle h;
    if(lookup(path,strlen(path),&h))return 0;
    if(show){put('/');cerberus_print(path);put('\n');}
    if(h.kind==4){*bytes+=files[h.file].size;return 1;}
    u64 cookie=0;
    for(;;){
        unsigned fd,n;
        char buffer[256],child[102];
        if(W(path_open)(3,0,path,strlen(path),2,0,0,0,&fd))return 0;
        int error=W(fd_readdir)(fd,buffer,sizeof(buffer),cookie,&n);
        W(fd_close)(fd);
        if(error)return 0;
        if(!n)return 1;
        __wasi_dirent_t d;
        if(n<sizeof(d))return 0;
        memcpy(&d,buffer,sizeof(d));
        size_t len=strlen(path);
        if(d.d_namlen>n-sizeof(d)||len+(len!=0)+d.d_namlen>=sizeof(child))return 0;
        strcpy(child,path);
        if(len)child[len++]='/';
        memcpy(child+len,buffer+sizeof(d),d.d_namlen);
        child[len+d.d_namlen]=0;
        if(!cerberus_walk(child,show,bytes))return 0;
        cookie=d.d_next;
    }
}
static int list_directory(const char *path,int mark_dirs){
    unsigned fd;
    if(W(path_open)(3,0,path,strlen(path),2,0,0,0,&fd))return 0;
    u64 cookie=0;
    for(;;){
        char buf[256];unsigned n;
        if(W(fd_readdir)(fd,buf,sizeof(buf),cookie,&n)||n<sizeof(__wasi_dirent_t))break;
        __wasi_dirent_t d;memcpy(&d,buf,sizeof(d));
        if(d.d_namlen>n-sizeof(d))break;
        for(unsigned j=0;j<d.d_namlen;j++)put(buf[sizeof(d)+j]);
        if(mark_dirs&&d.d_type==3)put('/');
        put('\n');cookie=d.d_next;
    }
    W(fd_close)(fd);return 1;
}
int cerberus_ls(const char *path){return list_directory(path,0);}
#ifdef K9_DESKTOP
int k9_list(const char *path){return list_directory(path,1);}
#endif
/* The text console and K9 share token colors, completion candidates and Tab cycling.
 * Match points into commands, the package list, a static string or caller-owned drives. */
const char *cerberus_hint(const char *line,unsigned pos,unsigned len,unsigned width,unsigned offset,
    unsigned visible,unsigned limit,unsigned primary,const char *commands,const char *packages,
    char *drives,int cycling,unsigned stem,unsigned cycleIndex,char *shown,unsigned *colors,
    unsigned *length,unsigned *matches,unsigned *suffix,int *driveChoice){
    unsigned first=strcspn(line," ");

    memcpy(shown,line+offset,visible);
    char quote=0;
    for(unsigned i=0;i<offset+visible;i++){
        char c=line[i];
        unsigned color=i<first?primary:0xffead5;
        if(quote || c=='"' || c=='\''){
            color=0xb7d789;
            if(quote==c)quote=0;
            else if(!quote)quote=c;
        }else if(c>='0'&&c<='9')color=0xeac574;
        else if(c=='|'||c=='>'||c=='<')color=0xe6a0ba;
        if(i>=offset)colors[i-offset]=color;
    }
    const char *match=NULL;
    unsigned extra=0,count=0;
    const char *choices=NULL;
    unsigned start=!strncmp(line,"pkg install ",12)?12:!strncmp(line,"pkg update ",11)?11:0;
    if(!strncmp(line,"apc ",4)){
        extern const char *apc_prompt(const char *,const char *,char *,unsigned *,unsigned *,unsigned,unsigned);
        choices=apc_prompt(line,packages,drives,&start,colors,offset,visible);
        if(pos!=len || start>stem)choices=NULL;
    }else if(pos==len && start){
        if(line[start]=='"'||line[start]=='\'')start++;
        choices=packages;
    }
    else if(pos==len && !strncmp(line,"pkg ",4) && !strchr(line+4,' ')){
        start=4;choices="install list refresh update";
    }
    else if(pos && pos==len && first==len)choices=commands;
    if(choices){
        // Keep the original prefix while repeated Tab walks the matches.
        for(const char *name=choices;*name;){
            unsigned size=strcspn(name," ");
            if(stem>=start && size>stem-start && start+size<=limit &&
                !strncmp(name,line+start,stem-start)){
                if(count==0 || count==cycleIndex){match=name+stem-start;extra=size-(stem-start);}
                count++;
            }
            name+=size;if(*name)name++;
        }
    }
    unsigned display=visible;
    for(unsigned j=0;!cycling && j<extra && display<width;j++){shown[display]=match[j];colors[display++]=0x707780;}
    *length=display;*matches=count;*suffix=extra;*driveChoice=choices==drives;
    return match;
}
#include "../guest/cerberus_editor.h"
#ifdef STITCH_INLINE
#include "stitch_inline.h"
#endif
#endif
