/* Startup box shared by the WASI text consoles. put() accepts a cell code point. */
void ioc_banner(const char *title,const char *tip){
    char name[76];
    snprintf(name,sizeof(name),"%s (%uk RAM)",title,ioc_read(8)/1024);
    const char *rows[]={name,tip};
    unsigned width=strlen(name)>strlen(tip)?strlen(name):strlen(tip);
    put(0x2552);for(unsigned i=0;i<width+2;i++)put(0x2550);put(0x2555);put(10);
    for(unsigned r=0;r<2;r++){
        put(0x2502);put(32);
        for(const char *p=rows[r];*p;p++)put(*p);
        for(unsigned i=strlen(rows[r]);i<=width;i++)put(32);
        put(0x2502);put(10);
    }
    put(0x2514);for(unsigned i=0;i<width+2;i++)put(0x2500);put(0x2518);put(10);
}
