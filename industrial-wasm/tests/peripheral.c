#include "../guest/peripheral.h"
/* Independent OS-style probe. Take the first discovered endpoint in the fixture. */
static unsigned char reply[1024], packet[256];
static unsigned exchange(unsigned size) {
    unsigned n=ioc_peripheral_submit(packet,size);
    if(n>sizeof(reply) || !n)return 0;
    ioc_peripheral_read(reply,n);return n;
}
int industrial_main(void) {
    if(exchange(1)<9 || reply[0]!=1 || reply[2]!=6 || reply[5]!=5)return 1;
    unsigned len=reply[6]*256+reply[7];
    if(len==0 || len>120)return 2;
    packet[0]=1;packet[1]=0;packet[2]=len;
    for(unsigned i=0;i<len;i++)packet[3+i]=reply[8+i];
    if(!exchange(3+len) || reply[0]!=1 || reply[2]!=6)return 3;
    static const char method[]="getSignalLowFlow";
    packet[0]=2;unsigned at=3+len;packet[at++]=0;packet[at++]=sizeof(method)-1;
    for(unsigned j=0;j<sizeof(method)-1;j++)packet[at++]=method[j];
    packet[at++]=0;
    if(exchange(at)!=11 || reply[0]!=1 || reply[2]!=3 || reply[10]!=42)return 4;
    return 0;
}
