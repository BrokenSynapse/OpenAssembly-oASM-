#include "fetch_view.h"
#include "cerberus_fetch_art.h"

extern void cerberus_ink(unsigned);
extern void ioc_banner(const char *,const char *);
/* Converted from art/fastfetch/cerberus.png using ASCII Magic. */
static const char *const art[]={
    "              .-        ::",
    "              -:::::::::--",
    "          .  -.:--+=:.:=-::",
    "         :-- :-:.:--..:=:-: :-:",
    "     :-::- :--+. :..--:..--:- -:.-.",
    "   .-===::...+=:::-=+++=.-+. .::-+=:",
    " .-==---::::-.-.  .-:.::.-.:-:.:--:==:",
    "::.-=-::. . --=:--.   .::-:+....:--==:::",
    " .-:-::.-...:.=-.:=. :--:=.-...::..---:",
    "   .-*=-:. . -+:-:.. . :*#:....:--*-",
    "   .---::. :::.=*::: :.-=:.:: ..:-==.",
    "       .-:. :==.:==.:....=+: :=:  .",
    "     .:++:-=-:.  ... -:. .:-=-:*:",
};
static const unsigned colors[]={
    0xa77493,0x97758d,0xa87798,0xb66b94,0xcb6684,
    0xe37783,0xfa9495,0xffb29c,0xffd6b3,0xffeed2
};
static void fetch_line(unsigned *n,const char *label,const char *value,int inlineArt){
    static const char shades[]=" .:-=+*#%@";
    const char *logo=!inlineArt && *n<sizeof(art)/sizeof(art[0])?art[*n]:"";
    unsigned length=0, previous=0;
    for(;length<40 && logo[length];length++){
        unsigned color=colors[strchr(shades,logo[length])-shades];
        if(color!=previous){
            cerberus_ink(color);
            previous=color;
        }
        const char glyph[]={logo[length],0};
        cerberus_print(glyph);
    }
    ++*n;
    char prefix[81];
    snprintf(prefix,sizeof(prefix),"%*s %-13s ",length<40?40-(int)length:0,"",label);
    cerberus_ink(0xef6c76);cerberus_print(prefix);
    cerberus_ink(0xffead5);cerberus_print(value);cerberus_print("\n");
}
/* The art and label occupy 55 of the 80 columns. Always advance the art
 * alongside continuations instead of letting the terminal wrap into it. */
static void fetch_row(unsigned *n,const char *label,const char *value,int inlineArt){
    while(strlen(value)>25){
        unsigned cut=25;
        while(cut && value[cut]!=' ')--cut;
        if(!cut)cut=25;
        char line[26];
        memcpy(line,value,cut);line[cut]=0;
        fetch_line(n,label,line,inlineArt);
        value+=cut;
        while(*value==' ')++value;
        label="";
    }
    fetch_line(n,label,value,inlineArt);
}
static void fetch_cpu(unsigned *n,char *cpu,int inlineArt){
    char *a=strstr(cpu,") A ");
    char *b=a?strstr(a," / B "):NULL;
    if(!b){fetch_row(n,"CPU:",*cpu?cpu:"Unknown",inlineArt);return;}
    a[1]=0;*b=0;
    fetch_row(n,"CPU:",cpu,inlineArt);
    fetch_row(n,"Socket A:",a+4,inlineArt);
    fetch_row(n,"Socket B:",b+5,inlineArt);
}
static void fastfetch(const char *args){
    unsigned memory=ioc_read(8)/1024;
    char cpu[96],gpu[96];
    ioc_hardware_report(22,cpu,sizeof(cpu));ioc_hardware_report(23,gpu,sizeof(gpu));
    unsigned disk=ioc_request(9,0,0,0);
    unsigned long long uptime=(unsigned long long)ioc_powered_ticks()/20;
    extern unsigned ioc_fetch_row(void);
    int inlineArt=(!*args || !strcmp(args,"--hd")) && ioc_fetch_inline(fetch_art,ioc_fetch_row(),colors);
    unsigned i=0;char buf[64];
#define report_row(n,label,value) fetch_row(n,label,value,inlineArt)
    if(inlineArt){
        report_row(&i,"Cerberus / OpenAssembly","");
        report_row(&i,"----------------------","");
    }
    report_row(&i,"OS:","Cerberus");report_row(&i,"Host:","OpenAssembly");
    report_row(&i,"Kernel:","WebAssembly / wasm32");
    snprintf(buf,sizeof(buf),"%llu s",uptime);report_row(&i,"Uptime:",buf);
    unsigned mode=ioc_request(13,16,0,0);
    snprintf(buf,sizeof(buf),"%ux%u",mode>>16,mode&65535);
    report_row(&i,"Shell:","Cerberus");report_row(&i,"Resolution:",mode?buf:"80x25 cells");
#ifdef K9_DESKTOP
    report_row(&i,"DE:","K9");report_row(&i,"Terminal:","K9 Terminal");
#else
    report_row(&i,"DE:","None");report_row(&i,"Terminal:","oASM");
#endif
    fetch_cpu(&i,cpu,inlineArt);report_row(&i,"GPU:",*gpu?gpu:"Unknown");
    snprintf(buf,sizeof(buf),"%u KiB (%u.%u MiB)",memory,memory/1024,memory%1024*10/1024);report_row(&i,"Memory:",buf);
    snprintf(buf,sizeof(buf),"%u bytes",disk);report_row(&i,"Disk:",buf);
    while(i<(inlineArt?FETCH_BLOCK_ROWS:sizeof(art)/sizeof(art[0])))report_row(&i,"","");
#undef report_row
}
