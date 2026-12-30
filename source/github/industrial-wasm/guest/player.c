/* HOWL / independent music-disc player. The host owns playback for both original discs and copied tracks.
 * The VGA palette indexes 48..239 are a 16 x 12 client-side level meter.
 * No decoded audio, spectrum or music resources pass over the computer bus. */
#include <stdlib.h>
#include <string.h>
#include "graphics.h"
#define PLAYER_STANDALONE
#include "k9/paint.h"

typedef struct {char path[103];unsigned bay,state,at,end,token;} Track;
static Track tracks[96];
static int count,selected;
static char playing[103];
static const char *notice;
static unsigned last_refresh;
static byte picture[480][640],old_picture[480][640];
static char reply[16385];
static unsigned digits(char **p){
    unsigned n=0;
    while(**p>='0'&&**p<='9')n=n*10+*(*p)++-'0';
    if(**p)(*p)++;
    return n;
}
static int request(byte action,int index){
    byte q[110]={11,0,action};
    if(action){
        if(!count)return 0;
        Track *t=tracks+index;
        q[1]=t->bay;
        strcpy((char*)q+6,strchr(t->path+1,'/')+1);
    }
    int n=ioc_request(9,26,(uintptr_t)q,7+strlen((char*)q+6));
    if(n>0&&(n>16384||ioc_request(9,27,(uintptr_t)reply,n)!=(unsigned)n))return -4;
    if(n>=0)reply[n]=0;
    return n;
}
static void refresh(void){
    char current[103]="";
    if(count)strcpy(current,tracks[selected].path);
    int n=request(0,0);
    selected=count=0;
    if(n<0)notice="Storage unavailable";
    for(char *p=reply;n>0&&p<reply+n&&*p=='/'&&count<96;){
        char *end=strchr(p,' ');
        if(!end||end-p>100||!strchr(p+1,'/'))break;
        Track *t=tracks+count;
        memcpy(t->path,p,end-p);t->path[end-p]=0;
        p++;t->bay=digits(&p);
        if(!strcmp(t->path,current))selected=count;
        p=end+1;
        t->state=!strncmp(p,"playing ",8)?1:!strncmp(p,"paused ",7)?2:0;
        end=strchr(p,' ');if(!end)break;
        p=end+1;t->at=digits(&p);t->end=digits(&p);t->token=digits(&p);count++;
    }
    last_refresh=ioc_powered_ticks();
}
static void clock_text(char *s,unsigned ticks){
    unsigned v=ticks/20;
    s[0]='0'+v/600%10;s[1]='0'+v/60%10;s[2]=':';s[3]='0'+v/10%6;s[4]='0'+v%10;s[5]=0;
}
static void control(int x,int w,int action,const char *text,int lit){
    chrome(x,339,w,48,lit);
    int color=lit?SEA:LIGHT;
    int a=x+w/2-9,y=347;
    if(action==2){rect(a+1,y,6,13,color);rect(a+11,y,6,13,color);}
    else if(action==3)rect(a+3,y,13,13,color);
    else{
        for(int i=0;i<12;i++)rect(a+(action==0?14-i:3+i),y+i/2,1,13-i,color);
        if(action!=1)rect(a+(action==0?0:16),y,3,13,color);
    }
    label(x+(w-strlen(text)*6)/2,370,text,color);
}
static void paint(int first){
    Track t=count?tracks[selected]:(Track){0};
    unsigned elapsed=t.at+(t.state==1?(unsigned)ioc_powered_ticks()-last_refresh:0);
    if(t.end&&elapsed>t.end)elapsed=t.end;
    char time[6];clock_text(time,elapsed);
    if(first){
        for(int i=0;i<480;i++)rect(0,i,640,1,i%2?PRESSED:INK);
        chrome(38,28,564,424,0);
        for(int i=0;i<3;i++)bevel(58,50+6*i,74,3,EDGE,BLACK);
        for(int i=0;i<3;i++)bevel(508,50+6*i,74,3,EDGE,BLACK);
        print_at(151,47,"H O W L",SEA,3,1,7);
        strong(294,51,"DIGITAL DISC PLAYER   /   1.1",LIGHT);
        panel(57,84,526,240,1,BLACK);
        for(int i=0;i<16;i++)for(int j=0;j<12;j++)
            rect(78+i*30,276-j*8,26,6,48+i*12+j);
        for(int i=0;i<16;i++)rect(90+i*30,287,2,3,EDGE);
        label(78,297,"63",SHADOW);label(196,297,"250",SHADOW);label(318,297,"1K",SHADOW);
        label(438,297,"4K",SHADOW);label(518,297,"11K",SHADOW);
        bevel(58,401,524,2,BLACK,EDGE);
    }
    static unsigned previous_token;
    unsigned token=t.state==1?t.token:0;
    if(first||token!=previous_token){gfx_palette(254,token);previous_token=token;}
    rect(67,95,505,83,BLACK);
    print_at(77,106,time,t.state==2?GOLD:SEA,4,1,5);
    strong(78,147,!count?"NO DISC":t.state==1?"PLAYING":t.state==2?"PAUSED":"STOPPED",t.state==1?SEA:GOLD);
    clock_text(time,t.end);
    label(163,147,time,SHADOW);
    if(count){
        char name[30]={0};const char *start=strrchr(t.path,'/')+1;
        for(int i=0;i<24&&start[i]&&strcmp(start+i,".mdk");i++){
            char c=start[i];name[i]=c=='_'?' ':c>='a'&&c<='z'?c-32:c;
        }
        print_at(239,110,name,LIGHT,2,1,24);
        print_at(240,139,t.path,SEA,1,0,52);
    }else{
        strong(240,111,"NO MUSIC FOUND",LIGHT);
        label(240,137,"Insert a disc or copy .mdk files to a drive.",SHADOW);
    }
    rect(78,167,480,4,EDGE);
    if(t.end)rect(78,167,(uint64_t)480*elapsed/t.end,4,SEA);
    control(58,88,0,"PREVIOUS",0);control(149,112,1,"PLAY",t.state==1);
    control(264,112,2,"PAUSE",t.state==2);control(379,112,3,"STOP",0);
    control(494,88,4,"NEXT",0);
    rect(58,412,525,23,GRAPHITE);
    label(60,418,notice?notice:"Left / Right   Track     Space   Play / Pause     S   Stop",notice?GOLD:LIGHT);
    button(503,411,79,"Esc  Close");
}
unsigned industrial_main(void){
    W=output_w=stride=640;H=output_h=rows_px=480;
    canvas=picture[0];previous=old_picture[0];
    if(!gfx_mode(W,H,IOC_INDEX8))return 1;
    for(unsigned i=0;i<sizeof palette/sizeof *palette;i++)gfx_palette(i,palette[i]);
    gfx_palette(47,0x0c211e);
    for(int i=0;i<12;i++)gfx_palette(240+i,i>=10?0xff5948:i>=8?0xffbb29:i>=5?0xc2f635:0x39eea5);
    gfx_palette(255,0x4d444b);
    refresh();
    int first=1;
    for(;;){
        paint(first);
        if(!present(first))break;
        first=0;
        unsigned ev=ioc_request(8,17,0,0);
        int action=-1;
        if((ev&0x70000000)==0x40000000){
            int scan=(ev>>16)&255,c=ev&65535;
            if(scan==1||c==27)break;
            if(scan==28||c==13)action=1;
            if(c==' '||scan==57)action=count&&tracks[selected].state==1?2:1;
            if(c=='s'||c=='S')action=3;
            if(scan==203||scan==208)action=0;
            if(scan==205||scan==200)action=4;
        }else if((ev&0x7f300000)==0x20000000){
            int x=ev&1023,y=(ev>>10)&1023;
            if(y>=411&&y<431&&x>=503&&x<582)break;
            if(y>=339&&y<387&&x>=58&&x<582)action=x<149?0:x<264?1:x<379?2:x<494?3:4;
        }
        if(action>=0){
            notice=NULL;
            if(count&&(action==0||action==4))selected=(selected+count+(action==4?1:-1))%count;
            else if(count){
                // Browsing should never interrupt playback. On Play, stop only
                // the track started by this window if the selection changed.
                if(action==1 && *playing && strcmp(playing,tracks[selected].path)){
                    for(int i=0;i<count;i++)if(tracks[i].state && !strcmp(tracks[i].path,playing)){
                        request(3,i);
                        break;
                    }
                    *playing=0;
                }
                int n=request(action,selected);
                if(n>0&&action==1)strcpy(playing,tracks[selected].path);
                if(n>0&&action==3&&!strcmp(playing,tracks[selected].path))*playing=0;
                if(n<0)notice=n==-6?"Connect a speaker to the sound card.":n==-7?"Disc is not playing.":"Check the disc and drive.";
            }
        }
        if(action>=0||(unsigned)ioc_powered_ticks()-last_refresh>=20)refresh();
        if(!ev)ioc_request(8,20,0,0);
    }
    gfx_close();
    return 0;
}
