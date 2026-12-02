#include "industrial.h"
uint32_t industrial_main(void) {
    if(ioc_request(8,0,0,0)!=2)return 1;
    ioc_request(9,2,32768,123456);
    if(ioc_request(9,1,32768,0)!=123456)return 2;
    ioc_request(8,1,'O',0);
    ioc_request(8,1,'K',0);
    return 42;
}
