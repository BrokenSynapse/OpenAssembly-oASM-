#include "../guest/cd_media.h"
static unsigned disk(unsigned p){return IO(11,p,0);}
static int matches(unsigned address,const char *s){
    while(*s)if((disk(address++)&255)!=(unsigned char)*s++)return 0;
    return !(disk(address)&255);
}
/* Replace only the package prefix. The remaining ustar sectors are copied intact. */
static int install(unsigned src,unsigned bytes){
    unsigned boot=disk(458),base=disk(470),length=disk(474);
    if((disk(508)>>16)!=0xaa55 || (disk(450)&255)!=0xda || disk(454)!=1 ||
       !boot || boot>=(IO(18,0,0)/512) || base!=1+boot || (disk(466)&255)!=0xdb ||
       disk(482)||disk(498)||!length||length>(IO(18,0,0)/512)-base||
       IO(15,0,0)<(base+length)*512 ||
       (!matches(512+265,"Python 3.15.2") && !matches(512+265,"Burmese")))return 0;
    unsigned old=0,newsize=bytes/512;
    if(matches(base*512,"boot/.burmese-package")){
        old=disk((base+1)*512);
        if(old<2 || old>=length)return 0;
    }
    unsigned tail=length-old;
    if(!newsize || bytes%512 || newsize>(IO(18,0,0)/512)-base-tail)return 0;
    if(newsize!=old)for(unsigned n=0;n<tail;n++){
        unsigned i=newsize>old?tail-1-n:n;
        if(!IO(16,(base+old+i)*512,(base+newsize+i)*512))return 0;
    }
    for(unsigned i=0;i<newsize;i++)if(!IO(6,src+i*512,(base+i)*512))return 0;
    return IO(5,474,newsize+tail);
}
uint32_t industrial_main(void){
    char cmd[16]={0};
    for(unsigned i=0;i<15;i++)if(!(cmd[i]=IO(0,i,0)))break;
    if(cmd[0]>='a' && cmd[0]<='d' && !cmd[1]){
        message(IO(8,cmd[0]-'a',0)?"Selected. Type install.":"Empty bay.");return 0;
    }
    if(!equal(cmd,"install") && !equal(cmd,"upgrade")){
        message("Burmese OS. Select a Python runtime HDD: ");
        unsigned mask=IO(2,0,0);for(unsigned i=0;i<4;i++)if(mask&(1u<<i))IO(9,'A'+i,0);
        return 0;
    }
    unsigned src=catalog(),bay=IO(3,0,0);
    if(bay>=4 || !(IO(2,0,0)&(1u<<bay)) || !src || !install(src+512,cdword(src))){
        message("Requires a compatible Python HDD with room for Burmese.");return 1;
    }
    if(matches(512+297,"IOC-T4-editor-2"))
        message("Burmese installed. Cold boot the same HDD.");
    else
        message("Burmese installed. For the T4 editor boot the Python Runtime disc, select this HDD, type upgrade, then cold boot.");
    return 0;
}
