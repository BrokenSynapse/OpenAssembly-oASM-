/* M-Disc guest installer for Lua record volumes. Compare every replacement
   against the distribution and its upstream original before publishing writes. */
#include "cd_media.h"
#ifndef PACKAGE_NAME
#define PACKAGE_NAME "OpenOS LTS 1.9.0"
#endif
#define MAX_FILES 512
#define MAX_NAME 255

typedef struct {
    char name[MAX_NAME+1];
    uint32_t archive, recordBytes, source, size, original, oldSize, current, currentSize;
    int write;
} File;
static File files[MAX_FILES];
static uint32_t hdd(uint32_t p) {return IO(11,p,0);}
static void read_name(uint32_t addr,unsigned len,char *out,int optical) {
    for(unsigned i=0;i<len;i+=4) {
        uint32_t v=optical?cdword(addr+i):hdd(addr+i);
        for(unsigned j=0;j<4 && i+j<len;j++) out[i+j]=(char)(v>>(j*8));
    }
    out[len]=0;
}
static int matches(uint32_t hd,uint32_t cd,uint32_t bytes) {
    while(bytes>=512) {
        if(!IO(17,hd,cd)) return 0;
        hd+=512; cd+=512; bytes-=512;
    }
    while(bytes>=4) {
        if(hdd(hd)!=cdword(cd)) return 0;
        hd+=4; cd+=4; bytes-=4;
    }
    if(!bytes) return 1;
    uint32_t mask=(1u<<(8*bytes))-1;
    return ((hdd(hd)^cdword(cd))&mask)==0;
}
static int install_package(int remove) {
    const unsigned CAPACITY=IO(18,0,0);
    if(CAPACITY<512)return 0;
    uint32_t base=catalog(),count=cdword(base+4);
    if(!base || cdword(base)!=0x3153544c || !count || count>MAX_FILES) return 1;
    uint32_t first=hdd(470),blocks=hdd(474);
    if((hdd(508)>>16)!=0xaa55 || (hdd(450)&255)!=0xda || hdd(454)!=1 ||
       (hdd(466)&255)!=0xdb || first<5 || first>=(CAPACITY/512) || hdd(458)!=first-1 ||
       blocks!=(CAPACITY/512)-first || hdd(777)!=0x2061754c) {
        message("Select an HDD installed from the Lua Runtime M-Disc.");return 0;
    }
    for(unsigned i=0;i<count;i++) {
        File *f=&files[i]; unsigned rec=base+8+16*i;
        f->archive=base+cdword(rec); f->original=base+cdword(rec+4);
        f->oldSize=cdword(rec+8);
        unsigned n=cdword(f->archive+4)&65535;
        if(!n || n>MAX_NAME) return 1;
        read_name(f->archive+6,n,f->name,1);
        f->size=cdword(f->archive+6+n);f->source=f->archive+10+n;
        if(f->size>CAPACITY || cdword(f->archive)!=6+n+f->size) return 1;
        f->recordBytes=(10+n+f->size+3)&~3u;
    }
    uint32_t tail=first*512;
    while(tail<=CAPACITY-4) {
        unsigned size=hdd(tail);
        if(!size)break;
        if(size<6 || size>CAPACITY-tail-4) return 1;
        unsigned n=hdd(tail+4)&65535;
        if(n>size-6 || hdd(tail+6+n)!=size-n-6)return 1;
        if(n<=MAX_NAME) {
            char path[MAX_NAME+1];read_name(tail+6,n,path,0);
            for(unsigned i=0;i<count;i++) if(equal(path,files[i].name)) {
                files[i].current=tail+10+n; files[i].currentSize=size-n-6;break;
            }
        }
        tail+=4+((size+3)&~3u);
    }
#ifdef STITCH_PACKAGE
    if(remove) {
        // Validate ownership before compacting. The optical controller commits
        // the guest's staged HDD image only when the installer returns.
        unsigned installed=0;
        for(unsigned i=0;i<count;i++) if(files[i].current) {
            File *f=&files[i];
            if(f->currentSize!=f->size || !matches(f->current,f->source,f->size)){
                message("Preserving modified file: ");message(f->name);return 0;
            }
            if(equal(f->name,"/usr/share/stitch/stitch.wasm"))installed=1;
        }
        if(!installed){message("Stitch installation not found.");return 0;}
        uint32_t dest=first*512;
        for(uint32_t src=dest;src<tail;){
            unsigned len=(hdd(src)+7)&~3u,n=hdd(src+4)&65535;
            char name[MAX_NAME+1];int owned=0;
            if(n<=MAX_NAME){read_name(src+6,n,name,0);for(unsigned i=0;i<count;i++) if(equal(name,files[i].name)){owned=1;break;}}
            if(!owned){if(dest!=src)for(unsigned j=0;j<len;j+=4)IO(5,dest+j,hdd(src+j));dest+=len;}
            src+=len;
        }
        IO(5,dest,0);message("Stitch removed. Boot the HDD.");return 0;
    }
#endif
#ifdef STITCH_PACKAGE
    int ours=0;
    for(unsigned i=0;i<count;i++)if(equal(files[i].name,"/usr/share/stitch/stitch.wasm") && files[i].current && files[i].size==files[i].currentSize && matches(files[i].current,files[i].source,files[i].size))ours=1;
    if(!ours)for(unsigned i=0;i<count;i++)if(files[i].current){
        message("Preserving existing file: ");message(files[i].name);return 0;
    }
#endif
    uint32_t end=tail;
    for(unsigned i=0;i<count;i++) {
        File *f=&files[i];
        if(f->current) {
            if(f->size==f->currentSize && matches(f->current,f->source,f->size)) continue;
            // Preserve local edits to files this release does not change.
            if(f->original==f->source) continue;
            if(f->oldSize!=f->currentSize || !matches(f->current,f->original,f->oldSize)) {
                message("Local file conflict: ");message(f->name);return 0;
            }
        }
        if(end>CAPACITY-4 || f->recordBytes>CAPACITY-4-end) {message("Insufficient space.");return 0;}
        end+=f->recordBytes; f->write=1;
    }
    if(end==tail){message(PACKAGE_NAME " is already installed.");return 0;}
    for(unsigned i=0;i<count;i++) if(files[i].write) {
        File *f=&files[i];unsigned j=0;
        for(;j+512<=f->recordBytes;j+=512) IO(6,f->archive+j,tail+j);
        for(;j<f->recordBytes;j+=4) IO(5,tail+j,cdword(f->archive+j));
        tail+=f->recordBytes;
    }
    IO(5,tail,0);
    message(PACKAGE_NAME " installed. Boot the selected HDD.");return 0;
}
uint32_t industrial_main(void) {
    char cmd[16];unsigned i;
    for(i=0;i<15;i++) {cmd[i]=IO(0,i,0);if(!cmd[i])break;} cmd[i]=0;
    if(cmd[0]>='a' && cmd[0]<='d' && !cmd[1]) {
        message(IO(8,cmd[0]-'a',0)?"HDD selected. Type install.":"That bay is empty.");return 0;
    }
    if(equal(cmd,"install") && IO(3,0,0)<4)return install_package(0);
#ifdef STITCH_PACKAGE
    if(equal(cmd,"remove") && IO(3,0,0)<4)return install_package(1);
#endif
    message(PACKAGE_NAME ". Select Lua HDD: ");
    unsigned mask=IO(2,0,0);
    for(i=0;i<4;i++) if(mask&(1u<<i)) IO(9,'A'+i,0);
    return 0;
}
