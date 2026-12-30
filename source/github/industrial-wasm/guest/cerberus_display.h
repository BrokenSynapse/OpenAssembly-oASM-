/* Hardware enumerates valid timings. Both interfaces use the same mode list.
 * Bit 8 means interlaced, with the low byte specifying fields per second. */
enum { INTERLACE=256, MODE_COUNT=16 };
static const unsigned rates[]={60,75,85,100,120,306,316,331,341,356,376};
enum { RATE_COUNT=sizeof rates/sizeof *rates };
typedef struct { unsigned dims,mask,totals; } Timing;
static Timing timings[MODE_COUNT];
static unsigned monitor,selected_mode,selected_rate;
static int display_changed;
static void display_query(void){
    monitor=ioc_request(13,64,0,0);
    unsigned current=ioc_request(13,15,0,0);
    selected_mode=selected_rate=0;
    for(unsigned i=1;i<MODE_COUNT;i++){
        unsigned dim=ioc_request(13,61,i,0);
        if(!dim)break;
        Timing t={dim,ioc_request(13,62,i,0),ioc_request(13,65,i,0)};
        timings[i]=t;
        if(!t.mask)continue;
        if(!selected_mode||dim==current){
            selected_mode=i;
            for(unsigned j=0;j<RATE_COUNT;j++)if(t.mask&(1u<<j)){
                selected_rate=j;break;
            }
            for(unsigned j=0;j<RATE_COUNT;j++)
                if((t.mask&(1u<<j))&&rates[j]==(monitor&65535))selected_rate=j;
        }
    }
}
static void timing_text(char *line,unsigned n,unsigned i,unsigned j){
    Timing t=timings[i];
    unsigned rate=rates[j],hz=rate&255;
    unsigned scan=(t.totals&65535)*hz/(rate&INTERLACE?2:1);
    unsigned clock=scan*(t.totals>>16);
    if(monitor&65536)snprintf(line,n,"%u.%u kHz    %u.%u MHz",scan/1000,scan/100%10,clock/1000000,clock/100000%10);
    else snprintf(line,n,"Flat panel     60 Hz");
}
static int display_apply(int reset){
    if(!ioc_request(13,63,reset?0:selected_mode,reset?0:rates[selected_rate]))return 0;
    display_changed=1;
    return 1;
}
static void display_help(void){
    cerberus_print("display  |  display list  |  display auto\n"
        "display WIDTHxHEIGHT[p|i] [Hz]   e.g. display 800x600 60\n"
        "Interlaced rates count fields per second. Settings stay on this monitor.\n");
}
static void display_command(char *args){
    display_query();
    if(!selected_mode){cerberus_print("No supported display modes.\n");return;}
    if(!strcmp(args,"list")){
        cerberus_print(monitor&65536?"CRT    30-70 kHz    135 MHz pixel clock    50-120 Hz\n":"Flat panel    native 1280x720\n");
        for(unsigned i=1;i<MODE_COUNT;i++)if(timings[i].mask){
            char text[48];unsigned d=timings[i].dims;
            snprintf(text,sizeof text,"%4ux%-4u ",d>>16,d&65535);cerberus_print(text);
            for(unsigned j=0;j<RATE_COUNT;j++)if(timings[i].mask&(1u<<j)){
                snprintf(text,sizeof text," %c%u",rates[j]&INTERLACE?'i':'p',rates[j]&255);cerberus_print(text);
            }
            cerberus_print("\n");
        }
        return;
    }
    if(*args){
        int reset=!strcmp(args,"auto");
        if(!reset){
            char *mode=word(&args),*end;
            unsigned w=strtoul(mode,&end,10);
            if(*end!='x'&&*end!='X'){display_help();return;}
            unsigned h=strtoul(end+1,&end,10);
            int inter=*end=='i'||*end=='I';
            if(inter||*end=='p'||*end=='P')end++;
            if(*end||w>2160||h>1440){display_help();return;}
            unsigned hz=*args?strtoul(args,&end,10):60;
            if(*end||hz>120){display_help();return;}
            int found=0;
            for(unsigned i=1;i<MODE_COUNT;i++)if(timings[i].dims==((w<<16)|h))
                for(unsigned j=0;j<RATE_COUNT;j++)if((timings[i].mask&(1u<<j))&&rates[j]==hz+INTERLACE*inter){
                    selected_mode=i;selected_rate=j;found=1;
                }
            if(!found){cerberus_print("Unsupported timing or insufficient VRAM. Run display list.\n");return;}
        }
        if(!display_apply(reset)){cerberus_print("Display unavailable. Use the connected desktop or shell.\n");return;}
        display_query();
    }
    char line[80],detail[48];
    unsigned d=timings[selected_mode].dims,rate=rates[selected_rate];
    timing_text(detail,sizeof detail,selected_mode,selected_rate);
    snprintf(line,sizeof line,"%s   %ux%u%c   %u Hz    %s\n",monitor&65536?"CRT":"LCD",d>>16,d&65535,
        rate&INTERLACE?'i':'p',rate&255,detail);
    cerberus_print(line);
}
