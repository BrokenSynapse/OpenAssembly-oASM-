#include "cd_media.h"
uint32_t industrial_main(void){
    char cmd[16]={0};for(unsigned i=0;i<15;i++)if(!(cmd[i]=IO(0,i,0)))break;
    if(cmd[0]>='a' && cmd[0]<='d' && !cmd[1]){message("Selected. Type install.");return 0;}
    if(!equal(cmd,"install")){message("Cerberus installer. Select a blank HDD.");return 0;}
    unsigned bay=IO(3,0,0),src=catalog();
    if(bay>=4 || !(IO(2,0,0)&(1u<<bay)) || IO(10,0,0) || !src){message("Select a blank HDD.");return 1;}
    unsigned size=cdword(src);
    if(!size || size%512 || size>IO(18,0,0))return 1;
    for(unsigned at=0;at<size;at+=512)if(!IO(6,src+512+at,at))return 1;
    message("Cerberus installed. Boot the selected HDD.");return 0;
}
