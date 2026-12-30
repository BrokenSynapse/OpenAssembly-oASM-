// OpenAssembly platform for the uploaded Linux Doom source. GPL v2.
#include <stdio.h>
#include <stdarg.h>
#include <stdlib.h>
#include <string.h>
#include "doomdef.h"
#include "doomstat.h"
#include "d_main.h"
#include "i_system.h"
#include "i_video.h"
#include "m_argv.h"
#include "v_video.h"
#include "z_zone.h"
#include "s_sound.h"
#include "graphics.h"
#include "g_game.h"
extern boolean timingdemo,advancedemo;
static unsigned phase,lastFrame,carry,held,heldAt;
static int motion;
extern boolean OASM_Strafe(void);
angle_t oasm_mouse_turn;
// Fixed-tic gameplay will consume this displacement once, in OASM_Command.
// Until then, draw it immediately, without touching the player's angle.
static angle_t mouse_turn(int dx){return 0u - (unsigned)dx * (24u << 16);}
angle_t OASM_LateTurn(void){
    if(timingdemo || demoplayback || automapactive || displayplayer!=consoleplayer ||
       players[consoleplayer].playerstate!=PST_LIVE)return 0;
    unsigned packet=ioc_request(13,50,0,0x56494557);
    if((packet>>16)==0x40fe)motion+=(short)packet;
    return OASM_Strafe()?0:mouse_turn(motion);
}
static int benchDone,benchAbort;
static unsigned benchStart,benchFrames,benchMs;
void OASM_Rebase(void){
    lastFrame=0;carry=0;phase=0;
}


static unsigned discStart,guestBytes;
byte *shaderData;
unsigned shaderBytes;
unsigned disc_size;
// Private launcher hints. Game mode itself comes from the IWAD directory.
unsigned oasm_mission,oasm_episode,oasm_map,oasm_modded;
#ifdef OASM_APC
extern int ioc_disk_usage(const char *,unsigned *);
extern int cerberus_read(const char *,unsigned,unsigned char *,unsigned);
#endif
int oasm_quit;
static unsigned origin;
static int keys[256],mx,my,buttons;
static unsigned char fb[320*240];
static void status(const char *s){
    ioc_request(8,12,~0u,0);
    ioc_request(8,14,0xffb640,0x100a12);
    ioc_request(8,6,(80u<<16)|(25u<<24),' ');
    for(int i=0;s[i] && i<78;i++)ioc_request(8,5,80*11+i+1,s[i]);
}
void I_Error(char *format,...){
    char msg[80];va_list ap;va_start(ap,format);vsnprintf(msg,sizeof msg,format,ap);va_end(ap);
    gfx_close();status(msg);
    for(;;)ioc_request(8,20,0,0);
}
void I_Quit(void){oasm_quit=1;}
void I_Init(void){}
void I_ShutdownGraphics(void){gfx_close();}
void I_BeginRead(void){}
void I_EndRead(void){}
void I_UpdateNoBlit(void){}
void I_Tactile(int a,int b,int c){}
#define PAGE 16384u
#define MAXPAGES 682
static byte *pages;
static unsigned slots,stamp;
static unsigned age[MAXPAGES],tag[MAXPAGES];
byte *I_ZoneBase(int *size){
    // V_Init has allocated four VGA pages. Leave room for malloc metadata,
    // the lump directory, libc and the WASM 64 KiB growth granularity.
    extern byte __heap_base;
    unsigned fixed=(uintptr_t)&__heap_base+4*64000+160*1024;
    if(guestBytes<=fixed+128*1024)I_Error("Insufficient engine memory");
    unsigned avail=(guestBytes-fixed)&~4095u;
    unsigned extra=guestBytes-(4u<<20);
    shaderBytes=extra>=2*1024*1024?262144:184320;
    unsigned maxPages=(disc_size+PAGE-1)/PAGE;
    if(maxPages>MAXPAGES)maxPages=MAXPAGES;
    slots=8+extra/(PAGE*2);
    if(slots>maxPages)slots=maxPages;
    unsigned zone=avail-shaderBytes-slots*PAGE;
    if(zone>6u<<20){
        slots+=(zone-(6u<<20))/PAGE;
        if(slots>maxPages)slots=maxPages;
        zone=avail-shaderBytes-slots*PAGE;
        if(zone>6u<<20)zone=6u<<20;
    }
    byte *pool=malloc(zone+slots*PAGE+shaderBytes);
    if(!pool)I_Error("Cannot reserve DOOM memory");
    pages=pool+zone;shaderData=pages+slots*PAGE;
    *size=zone;
    char label[78];
    snprintf(label,sizeof label,"DOOM   /   Zone %u KiB   /   WAD cache %u KiB",zone/1024,slots*16);
    status(label);
    return pool;
}
byte *I_AllocLow(int n){
    byte *p=calloc(1,n);
    if(!p)I_Error("Cannot allocate VGA screens");
    return p;
}
// Independent of the zone allocator. A miss cannot evict the lump being filled.
void OASM_Read(unsigned pos,void *dst,unsigned len){
    if(pos>disc_size || len>disc_size-pos)I_Error("IWAD read outside disc");
    byte *out=dst;
    while(len){
        unsigned page=pos/PAGE,off=pos%PAGE,victim=0;
        for(unsigned i=0;i<slots;i++){
            if(tag[i]==page+1){victim=i;break;}
            if(age[i]<age[victim])victim=i;
        }
        byte *p=pages+victim*PAGE;
        if(tag[victim]!=page+1){
#ifdef OASM_APC
            unsigned at=page*PAGE,n=disc_size-at;
            if(n>PAGE)n=PAGE;
            if(cerberus_read("home/.apc-doom-1.0.dat",at,p,n)!=(int)n){
                char file[64];
                snprintf(file,sizeof file,"home/.apc-doom-1.0-%02u",at>>20);
                if(cerberus_read(file,at&1048575,p,n)!=(int)n)I_Error("Missing DOOM data. Run apc -if doom");
            }
#else
            unsigned got=ioc_request(11,21,discStart+page*PAGE,(uintptr_t)p);
            if(got<PAGE && got<disc_size-page*PAGE)I_Error("Cannot read DOOM M-Disc");
#endif
            tag[victim]=page+1;
        }
        age[victim]=++stamp;
        unsigned n=PAGE-off;if(n>len)n=len;
        memcpy(out,p+off,n);
        pos+=n;out+=n;len-=n;
    }
}
ticcmd_t *I_BaseTiccmd(void){static ticcmd_t cmd;return &cmd;}
static unsigned millis(void){return ioc_request(13,21,0,0);}
int I_GetTime(void){return (unsigned long long)(millis()-origin)*35/1000;}
void I_WaitVBL(int n){for(int i=0;i<n;i+=4)ioc_request(8,20,0,0);}
void I_InitGraphics(void){
    if(!gfx_mode(320,240,IOC_INDEX8))I_Error("DOOM needs a display with 160 KiB of free video RAM");
    extern void OASM_ShaderInit(void);
    OASM_ShaderInit();
    ioc_request(13,47,1,0x494e5054);
    origin=millis();phase=0;
}
void I_StartFrame(void){
    unsigned now=I_GetTime();
    while(now<phase){ioc_request(8,20,0,0);now=I_GetTime();}
    phase=now>phase+3?now+1:phase+1;
}
int OASM_Due(void){
    if(timingdemo)return 1;
    if(gamestate!=GS_LEVEL || menuactive || paused || automapactive){
        lastFrame=carry=0;
        I_StartFrame();
        return 1;
    }
    phase=0;
    unsigned now=millis();
    if(!lastFrame){lastFrame=now;carry=0;return 1;}
    unsigned elapsed=now-lastFrame;
    lastFrame=now;
    // Do not replay minutes of simulation after a checkpoint or a long load.
    if(elapsed>250)elapsed=29;
    carry+=35*elapsed;
    int n=carry/1000;carry%=1000;
    return n;
}
unsigned OASM_Fraction(void){return carry*65536u/1000;}
void I_ReadScreen(byte *dst){memcpy(dst,screens[0],64000);}
static byte activePalette[768];
static int havePalette;
void I_SetPalette(byte *p){
    if(p!=activePalette)memcpy(activePalette,p,sizeof activePalette);
    havePalette=1;
    for(int i=0;i<256;i++,p+=3)
        ioc_request(13,4,i,(p[0]<<16)|(p[1]<<8)|p[2]);
}
// Time completed guest presentations. Leave the engine screens untouched so
// the overlay never becomes part of a wipe or a cached status bar.
static unsigned fpsOn,fpsStart,fpsCount,fpsTenths;
void OASM_ToggleFPS(void){
    fpsOn=!fpsOn;
    fpsStart=fpsCount=fpsTenths=0;
}
static void presented(void){
    unsigned now=millis(),elapsed=now-fpsStart;
    if(!fpsStart){fpsStart=now;return;}
    ++fpsCount;
    if(elapsed>=1000){
        fpsTenths=(fpsCount*10000u+elapsed/2)/elapsed;
        fpsCount=0;fpsStart=now;
    }
}
static void drawFPS(void){
    static const byte glyph[][7]={
        {14,17,19,21,25,17,14},{4,12,4,4,4,4,14},{14,17,1,2,4,8,31},
        {30,1,1,14,1,1,30},{2,6,10,18,31,2,2},{31,16,16,30,1,1,30},
        {14,16,16,30,17,17,14},{31,1,2,4,8,8,8},{14,17,17,14,17,17,14},
        {14,17,17,15,1,1,14},{31,16,16,30,16,16,16},{30,17,17,30,16,16,16},
        {15,16,16,14,1,1,30},{0,0,0,0,0,6,6},{0,0,0,31,0,0,0},{0}
    };
    unsigned v=fpsTenths>9999?9999:fpsTenths;
    int text[]={10,11,12,15,v>=1000?v/1000:15,v>=100?(v/100)%10:15,
                v?(v/10)%10:14,13,v?v%10:14};
    for(int y=0;y<11;y++)memset(fb+(3+y)*320+259,0,58);
    for(int i=0;i<9;i++)for(int y=0;y<7;y++)for(int x=0;x<5;x++)
        if(glyph[text[i]][y]&(16>>x))fb[(5+y)*320+262+i*6+x]=i<3?112:4;
}
void I_FinishUpdate(void){
    // Correct the original non-square VGA pixels to 4:3.
    for(int y=0;y<240;y++)memcpy(fb+y*320,screens[0]+(y*5/6)*320,320);
    if(fpsOn)drawFPS();
    // A restored guest can outlive its VRAM pages. Rebind on mode loss,
    // preserving the current damage/bonus tint as well as the base colors.
    for(int attempt=0;attempt<2;attempt++){
        if(gfx_dimensions()==((320u<<16)|240u) && ioc_request(13,17,0,0)==IOC_INDEX8){
            if(gfx_upload(0,fb,sizeof fb) && gfx_present()){
                if(timingdemo)benchFrames++;
                if(fpsOn)presented();
                return;
            }
        }
        if(attempt || !gfx_mode(320,240,IOC_INDEX8))break;
        if(havePalette)I_SetPalette(activePalette);
    }
    status("DOOM   /   Waiting for video memory...");
    ioc_request(8,20,0,0);
}
static int mapkey(int sc,int c){
    extern int saveStringEnter;
    if(saveStringEnter && c>=32 && c<=126 && sc!=41)return c;
    switch(sc){
    case 1:case 41:return KEY_ESCAPE;
    case 12:return c=='_'?'_':KEY_MINUS;
    case 74:return '_';
    case 17:case 200:return KEY_UPARROW;
    case 31:case 208:return KEY_DOWNARROW;
    case 203:return KEY_LEFTARROW;
    case 205:return KEY_RIGHTARROW;
    case 29:case 157:case 33:return KEY_RCTRL;
    case 42:case 54:return KEY_RSHIFT;
    case 56:case 184:return KEY_RALT;
    case 14:return KEY_BACKSPACE;
    case 28:case 156:return KEY_ENTER;
    case 57:case 18:return ' ';
    case 15:return KEY_TAB;
    case 87:return KEY_F11;
    case 88:return KEY_F12;
    }
    if(sc>=59 && sc<=68)return 128+sc;
    return c>='A' && c<='Z'?c+32:c;
}
void OASM_TimeDemo(void){
    extern int W_CheckNumForName(char *);
    if(oasm_modded||W_CheckNumForName("DEMO1")<0)return;
    if(demoplayback)G_CheckDemoStatus();
    advancedemo=false;
    benchDone=benchAbort=0;
    G_TimeDemo("demo1");
}
void OASM_DemoBegin(void){benchFrames=0;benchStart=millis();}
void OASM_DemoEnd(void){
    benchMs=millis()-benchStart;benchDone=1;
}
int OASM_Results(void){
    if(!benchDone)return 0;
    extern void M_WriteText(int,int,char*);
    char buf[64];
    if(!benchAbort){
        unsigned rate=benchMs?(unsigned)((10000ULL*benchFrames+benchMs/2)/benchMs):0;
        memset(screens[0],0,64000);
        for(int y=45;y<150;y++)memset(screens[0]+320*y+27,109,266);
        memset(screens[0]+320*45+27,176,266);
        M_WriteText(43,58,"TIMEDEMO DEMO1");
        snprintf(buf,sizeof buf,"%u FRAMES  /  %u.%03u SEC",benchFrames,benchMs/1000,benchMs%1000);
        M_WriteText(43,83,buf);
        snprintf(buf,sizeof buf,"%u.%u FPS AVERAGE",rate/10,rate%10);
        M_WriteText(43,102,buf);
        M_WriteText(43,129,"ENTER  /  RETURN TO TITLE");
        for(int y=53;y<146;y++)for(int x=33;x<286;x++){
            byte *p=screens[0]+320*y+x;
            byte *rgb=&activePalette[3*(*p)];
            if(rgb[0]>96 && rgb[0]>rgb[1]*2)*p=y>=100 && y<115?112:y>=123?91:4;
        }
        // Keep a readable result on the text plane too. A monitor can fall
        // back to it if a checkpoint loses its graphics pages while idle.
        snprintf(buf,sizeof buf,"DEMO1   %u frames   %u.%03u s   %u.%u FPS   Enter: title",
                 benchFrames,benchMs/1000,benchMs%1000,rate/10,rate%10);
        status(buf);
        I_FinishUpdate();
        for(;;){
            unsigned e=ioc_request(8,17,0,0),sc=(e>>16)&255;
            if((e&0x70000000)==0x40000000 && (sc==28 || sc==156))break;
            if(!e){
                ioc_request(8,20,0,0);
                if(gfx_dimensions()!=((320u<<16)|240u) || ioc_request(13,17,0,0)!=IOC_INDEX8){
                    I_FinishUpdate();
                    status(buf);
                }
            }
        }
        status("DOOM   /   Returning to title...");
    }
    benchDone=benchAbort=0;held=0;motion=0;
    fpsStart=fpsCount=fpsTenths=0;
    D_StartTitle();OASM_Rebase();return 1;
}
// Key packets from legacy monitors contain both edges in a single tic.
// Keep taps through one command and merge continuous state only for gameplay.

static int releaseKeys[256];
void OASM_Command(ticcmd_t *cmd){
    extern boolean gamekeydown[256];
    extern int mousex;
    extern void G_BuildTiccmd(ticcmd_t *);
    static const int mapping[]={KEY_UPARROW,KEY_DOWNARROW,'a','d',KEY_LEFTARROW,KEY_RIGHTARROW,
        KEY_RSHIFT,KEY_RCTRL,' ',KEY_UPARROW,KEY_DOWNARROW,KEY_RSHIFT,KEY_RCTRL,' '};
    boolean old[256];
    memcpy(old,gamekeydown,sizeof old);
    oasm_mouse_turn=0;
    if(!menuactive && gamestate==GS_LEVEL && !demoplayback){
        if(millis()-heldAt<800)
            for(int i=0;i<14;i++)if(held&(1u<<i))gamekeydown[mapping[i]]=true;
        if(!OASM_Strafe() && !automapactive && !paused)oasm_mouse_turn=mouse_turn(motion);
        mousex+=motion*3;
    }
    motion=0;
    G_BuildTiccmd(cmd);
    memcpy(gamekeydown,old,sizeof old);
}
void I_StartTic(void){
    for(int i=0;i<256;i++)if(releaseKeys[i]){
        event_t up={ev_keyup,i,0,0};D_PostEvent(&up);releaseKeys[i]=0;
    }
    for(int i=0;i<32;i++){
        unsigned e=ioc_request(8,17,0,0);
        if(!e)break;
        if(timingdemo){
            if((e&0x60000000)==0x40000000 && (((e>>16)&255)==41 || ((e>>16)&255)==1) && demoplayback){
                benchAbort=1;G_CheckDemoStatus();
                break;
            }
            continue;
        }
        event_t event={0};
        if(e&0x10000000){
            int x=e&127,y=(e>>7)&127,k=(e>>16)&3,bit=1<<((e>>18)&3);
            if(k==0)buttons|=bit;
            if(k==2)buttons&=~bit;
            event.type=ev_mouse;event.data1=buttons;event.data2=(k==1 && mx)?(x-mx)*5:0;mx=x;my=y;
        }else{
            unsigned sc=(e>>16)&255,up=e&0x20000000;
            // Vertical motion is a signed displacement, never an ASCII key.
            if(sc==253)continue;
            if(sc==255 || sc==254){
                if(!up && sc==255){held=e&16383;heldAt=millis();}
                if(!up && sc==254)motion+=(short)e;
                continue;
            }
            int key=up?keys[sc]:mapkey(sc,e&65535);
            if(key<=0||key>=256)continue;
            keys[sc]=up?0:key;
            if(up){releaseKeys[key]=1;continue;}
            event.type=ev_keydown;event.data1=key;
        }
        D_PostEvent(&event);
    }
}
void I_InitNetwork(void){
    static doomcom_t state;
    doomcom=&state;state.id=DOOMCOM_ID;state.ticdup=state.numnodes=state.numplayers=1;
    netgame=false;
}
void I_NetCmd(void){}
#include "sounds.h"
#include "game_audio.h"
int snd_SfxVolume=8,snd_MusicVolume=0;
void I_UpdateSound(void){}void I_SubmitSound(void){}
void S_Init(int a,int b){}void S_Start(void){}
void S_StartSoundAtVolume(void *a,int b,int c){
    if(b<=0||b>=NUMSFX||timingdemo)return;
    mobj_t *p=gamestate==GS_LEVEL?players[consoleplayer].mo:NULL;
    mobj_t *src=(mobj_t*)a;
    float x=0,y=0,angle=0;
    if(src&&p&&src!=p){
        x=((double)src->x-p->x)/FRACUNIT;y=((double)src->y-p->y)/FRACUNIT;
        angle=p->angle*(6.283185307179586/4294967296.);
    }
    sfxinfo_t *fx=&S_sfx[b];
    game_effect('d',(fx->link?fx->link:fx)->name,x,y,angle,c/15.f,1200.f);
}
void S_StartSound(void *a,int b){S_StartSoundAtVolume(a,b,snd_SfxVolume);}
void S_StopSound(void *a){}void S_StartMusic(int a){}void S_ChangeMusic(int a,int b){}
void S_StopMusic(void){}void S_PauseSound(void){}void S_ResumeSound(void){}
void S_UpdateSounds(void *a){}void S_SetMusicVolume(int a){}void S_SetSfxVolume(int a){snd_SfxVolume=a;}
#include "oasm_save.h"

unsigned industrial_main(void){
    static char *args[]={"doom",NULL};
    myargc=1;myargv=args;
#ifdef OASM_APC
    if(!ioc_disk_usage("home/.apc-doom-1.0.dat",&disc_size)){
        // Legacy multipart installs. Do not assume any particular IWAD size.
        for(unsigned i=0;i<48;i++){
            char path[64];unsigned bytes;
            snprintf(path,sizeof path,"home/.apc-doom-1.0-%02u",i);
            if(!ioc_disk_usage(path,&bytes)||bytes>1048576)break;
            disc_size+=bytes;
            if(bytes<1048576)break;
        }
    }
    if(disc_size<12)I_Error("Missing DOOM IWAD");
    char setup[6];
    if(ioc_argument_size()==sizeof setup&&ioc_read_arguments(setup,sizeof setup)==sizeof setup&&
       setup[0]=='O'&&setup[1]=='A'){
        oasm_mission=setup[2];oasm_episode=setup[3];oasm_map=setup[4];oasm_modded=setup[5];
    }
#else
    status("DOOM   /   OpenAssembly     Reading M-Disc...");
    unsigned size=ioc_request(11,18,0,0);
    unsigned char sector[16384];
    if(ioc_request(11,21,16*2048,(uintptr_t)sector)!=16384)I_Error("Cannot read the DOOM M-Disc");
    unsigned root;memcpy(&root,sector+158,4);root*=2048;
    if(ioc_request(11,15,root,(uintptr_t)sector)!=1024)I_Error("Cannot read disc directory");
    unsigned start=0;
    for(int j=0;j<980 && sector[j];j+=sector[j]){
        if(sector[j+32]==10 && !memcmp(sector+j+33,"DOOM.WAD;1",10)){
            memcpy(&start,sector+j+2,4);start*=2048;
            memcpy(&disc_size,sector+j+10,4);break;
        }
    }
    if(!start||disc_size<12||start>size||disc_size>size-start)I_Error("Insert a DOOM M-Disc with a valid IWAD");
    discStart=start;
#endif
    guestBytes=ioc_read(8);
    if(guestBytes<(4u<<20))I_Error("DOOM needs 4 MiB addressable guest RAM");
    status("DOOM   /   Initializing engine...");
    D_DoomMain();ioc_request(13,47,0,0x494e5054);gfx_close();
#ifdef OASM_APC
    return 0;
#else
    return 82;
#endif
}
int mb_used=6,numChannels=0; char *sndserver_filename;
