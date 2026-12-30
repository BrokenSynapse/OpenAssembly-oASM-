/* OASM private DOOM launcher. No IWAD or filesystem access on the server. */
#include "industrial.h"
static void line(unsigned y,const char *text){
    for(unsigned i=0;text[i]&&i<76;i++)ioc_request(8,5,80*y+i+3,(unsigned char)text[i]);
}
unsigned industrial_main(void){
    ioc_request(8,12,~0u,0);
    ioc_request(8,14,0xffb640,0x100a12);
    ioc_request(8,6,(80u<<16)|(25u<<24),' ');
    line(6,"DOOM   /   Private game");
    line(9,"Place your selected IWAD in this Minecraft profile");
    line(11,"config/OpenAssembly/media/import/doom/DOOM.WAD");
    line(12,"doom.wasm -DOOM, -DOOM2, -PLUTONIA or -TNT");
    line(14,"Open the connected monitor and run doom.wasm from Cerberus.");
    line(15,"The OpenAssembly client and server must both support private games.");
    line(17,"Esc       Return to Cerberus");
    for(;;){
        unsigned event=ioc_request(8,17,1,0);
        if(((event>>16)&255)==1)return 0;
    }
}
