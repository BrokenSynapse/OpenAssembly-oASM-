/* Distribution software: ISO-9660 catalog -> MBR with one ustar volume per OS. */
#include "cd_media.h"
static void octal(uint8_t *field, unsigned len, uint32_t n) {
    field[len-1]=0;
    for (unsigned i=len-1;i>0;) { field[--i]='0'+(n&7); n>>=3; }
}
static void sector(uint32_t dst, const uint8_t *data) {
    for (unsigned i=0;i<512;i+=4) {
        uint32_t v=(uint32_t)data[i]|((uint32_t)data[i+1]<<8)|((uint32_t)data[i+2]<<16)|((uint32_t)data[i+3]<<24);
        IO(5,dst+i,v);
    }
}
static void le(uint8_t *p,uint32_t n) {for(unsigned i=0;i<4;i++)p[i]=n>>(8*i);}
#ifdef DATA_PARTITION
static uint32_t disk(uint32_t at) { return IO(11,at,0); }
static int version(const uint8_t *label, unsigned out[3]) {
    if(label[0]!='L'||label[1]!='u'||label[2]!='a'||label[3]!=' ') return 0;
    unsigned i=4;
    for(unsigned k=0;k<3;k++) {
        if(i>=31 || label[i]<'0' || label[i]>'9') return 0;
        unsigned v=0;
        do {
            if(v>9999) return 0;
            v=v*10+label[i++]-'0';
        } while(i<31 && label[i]>='0' && label[i]<='9');
        out[k]=v;
        if(i>=32 || label[i++]!=(k==2?0:'.')) return 0;
    }
    return 1;
}
static int prepare_upgrade(uint32_t record,uint32_t needed,uint32_t *blocks) {
    // This distribution owns exactly one boot archive followed by its data partition.
    uint32_t start=disk(470), size=disk(474);
    if((disk(508)>>16)!=0xaa55 || (disk(450)&255)!=0xda || disk(454)!=1 ||
       (disk(466)&255)!=0xdb || start<5 || start>=(IO(18,0,0)/512) || disk(458)!=start-1 ||
       size!=(IO(18,0,0)/512)-start) return 0;
    for(unsigned p=478;p<510;p+=4) if(disk(p)) return 0;
    uint8_t header[512];
    for(unsigned i=0;i<512;i+=4) le(header+i,disk(512+i));
    if(!equal((char*)header,"boot.wasm") || header[156]!='0' ||
       header[257]!='u'||header[258]!='s'||header[259]!='t'||header[260]!='a'||header[261]!='r') return 0;
    unsigned sum=0,stored=0,length=0;
    for(unsigned i=0;i<512;i++) sum+=(i>=148 && i<156)?32:header[i];
    for(unsigned i=148;i<154;i++) {
        if(header[i]<'0'||header[i]>'7') return 0;
        stored=8*stored+header[i]-'0';
    }
    for(unsigned i=124;i<135;i++) {
        if(header[i]<'0'||header[i]>'7'||length>(8u << 20)) return 0;
        length=8*length+header[i]-'0';
    }
    if(sum!=stored || !length || length>(8u << 20) ||
       (length+511)/512+3>start-1 || disk(1024)!=0x6d736100 || disk(1028)!=1) return 0;
    uint8_t newlabel[32];
    for(unsigned i=0;i<32;i++) newlabel[i]=cdbyte(record+8+i);
    unsigned old[3],next[3];
    if(!version(header+265,old) || !version(newlabel,next)) return 0;
    for(unsigned i=0;i<3;i++) {
        if(next[i]<old[i]) { message("Older Lua runtime; upgrade refused."); return -1; }
        if(next[i]>old[i]) break;
    }
    // Reject nonstandard archives containing additional entries after boot.wasm.
    unsigned end=1024+((length+511)/512)*512;
    for(unsigned p=end;p<end+1024;p+=4) if(disk(p)) return 0;
    *blocks=needed>start-1?needed:start-1;
    unsigned shift=(*blocks+1-start)*512, used=IO(15,0,0);
    if(used>16777216-shift) { message("Insufficient HDD space to grow runtime."); return -1; }
    if(shift) {
        // Move from high to low so overlapping source sectors survive.
        unsigned first=start*512, top=(used+511)/512*512;
        while(top>first) { top-=512; IO(16,top,top+shift); }
    }
    return 1;
}
#endif
static int install(int upgrade) {
    uint32_t src=catalog();
    if(!src) return 0;
    unsigned count=cdword(src);
    if (!count || count>4) return 0;
    uint8_t mbr[512]={0};
    uint32_t lba=1;
    for(unsigned i=0;i<count;i++) {
        uint32_t record=src+4+i*40;
        uint32_t length=cdword(record), payload=src+cdword(record+4);
        if (!length || length>(8u << 20)) return 0;
        uint32_t blocks=(length+511)/512+3;
#ifdef DATA_PARTITION
        if(upgrade) {
            if(count!=1) return 0;
            int status=prepare_upgrade(record,blocks,&blocks);
            if(status<=0) {
                if(!status) message("Unrecognized Lua HDD layout; drive unchanged.");
                return -1;
            }
        }
#endif
        uint8_t *part=mbr+446+i*16;
        part[0]=i==0?128:0; part[4]=0xda;
        le(part+8,lba); le(part+12,blocks);
        uint8_t tar[512]={0};
        const char *path="boot.wasm";
        for(unsigned j=0;path[j];j++)tar[j]=path[j];
        octal(tar+100,8,0644); octal(tar+108,8,0); octal(tar+116,8,0);
        octal(tar+124,12,length); octal(tar+136,12,0);
        for(unsigned j=148;j<156;j++)tar[j]=' ';
        tar[156]='0';
        const char *magic="ustar";
        for(unsigned j=0;magic[j];j++)tar[257+j]=magic[j];
        tar[263]='0';tar[264]='0';
        /* The archive owner field holds the distribution's display label. */
        for(unsigned j=0;j<31;j++)tar[265+j]=cdbyte(record+8+j);
        unsigned sum=0;
        for(unsigned j=0;j<512;j++)sum+=tar[j];
        octal(tar+148,7,sum);tar[155]=' ';
        sector(lba*512,tar);
        for(unsigned j=0;j<length;j+=512) IO(6,payload+j,(lba+1)*512+j);
        if(upgrade) {
            uint8_t zero[512]={0};
            uint32_t end=(lba+1+(length+511)/512)*512;
            sector(end,zero); sector(end+512,zero);
        }
        lba+=blocks;
    }
#ifdef DATA_PARTITION
    if (count>=4 || lba>=(IO(18,0,0)/512)) return 0;
    uint8_t *data=mbr+446+count*16;
    data[4]=0xdb;
    le(data+8,lba); le(data+12,(IO(18,0,0)/512)-lba);
#endif
    if(upgrade) {
        IO(5,458,lba-1); IO(5,470,lba); IO(5,474,(IO(18,0,0)/512)-lba);
        return 1;
    }
    mbr[510]=0x55;mbr[511]=0xaa;sector(0,mbr);
    return 1;
}
uint32_t industrial_main(void) {
    char cmd[16]; unsigned i;
    for(i=0;i<15;i++) {cmd[i]=IO(0,i,0);if(!cmd[i])break;} cmd[i]=0;
    unsigned mask=IO(2,0,0), target=IO(3,0,0);
    if(equal(cmd,"boot") || equal(cmd,"drives")) {
        message("Select HDD: ");
        for(unsigned j=0;j<4;j++)if(mask&(1u<<j))IO(9,'A'+j,0);
        return 0;
    }
    if(cmd[0]>='a' && cmd[0]<='d' && !cmd[1]) {
        if(IO(8,cmd[0]-'a',0)) {
#if defined(DATA_PARTITION) && !defined(BLANK_ONLY)
            message("Selected. Type upgrade for an existing Lua HDD, install for a blank HDD.");
#else
            message("Destination selected. Type install to confirm.");
#endif
        }
        else message("That bay is empty.");
        return 0;
    }
    int upgrade=0;
#if defined(DATA_PARTITION) && !defined(BLANK_ONLY)
    upgrade=equal(cmd,"upgrade");
#endif
    if(!upgrade && !equal(cmd,"install")) {message("Enter a drive letter, then install.");return 0;}
    if(target>=4 || !(mask&(1u<<target))) {message("Select a destination first.");return 0;}
    if(!upgrade && IO(10,0,0)) {
#if defined(DATA_PARTITION) && !defined(BLANK_ONLY)
        upgrade=1; // Validate the existing Lua layout before touching any sector.
#else
        message("Destination already contains native disk data.");return 0;
#endif
    }
    int result=install(upgrade);
    if(result<0)return 0;
    if(!result)return 1;
    if(upgrade) { message("Lua runtime upgraded. Ctrl+1: boot the same HDD."); return 0; }
    message("Installation complete. Ctrl+1: select the boot HDD.");return 0;
}
