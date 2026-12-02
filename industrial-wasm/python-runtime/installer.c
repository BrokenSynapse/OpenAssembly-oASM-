#include "../guest/cd_media.h"

/* CATALOG.BIN stores a four-byte length, padding to a sector, then a disk image. */
static unsigned diskword(unsigned p){return IO(11,p,0);}
static int owner_is(const char *name){
    unsigned p=512+265;
    while(*name)if((diskword(p++)&255)!=(unsigned char)*name++)return 0;
    return !(diskword(p)&255);
}
static int upgrade(unsigned src,unsigned bytes){
    unsigned first=diskword(454), old=diskword(458), data=diskword(470), count=diskword(474);
    unsigned fresh=cdword(src+458);
    if((diskword(508)>>16)!=0xaa55 || (diskword(450)&255)!=0xda ||
       first!=1 || !old || old>=(IO(18,0,0)/512) || data!=first+old ||
       (diskword(466)&255)!=0xdb || !count || count>(IO(18,0,0)/512)-data ||
       diskword(482)||diskword(498)||!fresh || fresh>=(IO(18,0,0)/512) || count>(IO(18,0,0)/512-1)-fresh ||
       (fresh+1)*512>bytes || IO(15,0,0)<(data+count)*512)return 0;
    if(!owner_is("Burmese") && !owner_is("Python 3.15.2"))return 0;
    unsigned dest=1+fresh;
    if(dest!=data)for(unsigned n=0;n<count;n++){
        unsigned i=dest>data?count-1-n:n;
        if(!IO(16,(data+i)*512,(dest+i)*512))return 0;
    }
    for(unsigned i=1;i<=fresh;i++)if(!IO(6,src+i*512,i*512))return 0;
    return IO(5,458,fresh) && IO(5,470,dest);
}
uint32_t industrial_main(void) {
    char cmd[16]={0};
    for(unsigned i=0;i<15;i++)if(!(cmd[i]=IO(0,i,0)))break;
    unsigned mask=IO(2,0,0);
    if(cmd[0]>='a'&&cmd[0]<='d'&&!cmd[1]){
        message(IO(8,cmd[0]-'a',0)?"Selected. Type install or upgrade.":"Empty bay.");return 0;
    }
    int updating=equal(cmd,"upgrade");
    if(!updating && !equal(cmd,"install")){
        message("Burmese installer. Select a blank HDD: ");
        for(unsigned i=0;i<4;i++)if(mask&(1u<<i))IO(9,'A'+i,0);
        return 0;
    }
    unsigned bay=IO(3,0,0);
    if(bay>=4||!(mask&(1u<<bay))||(!updating && IO(10,0,0))){
        message("Installation requires a selected blank HDD.");return 0;
    }
    unsigned src=catalog();if(!src)return 1;
    unsigned size=cdword(src);
    if(!size||(size&511))return 1;
    if(size>IO(18,0,0)){message("This HDD is too small for Burmese.");return 1;}
    if(updating){
        if(!upgrade(src+512,size)){message("Unsupported Python disk layout.");return 1;}
        message("Runtime upgraded. Boot the same HDD.");return 0;
    }
    for(unsigned i=0;i<size;i+=512)if(!IO(6,src+512+i,i))return 1;
    message("Burmese installed. Boot the selected HDD.");return 0;
}
