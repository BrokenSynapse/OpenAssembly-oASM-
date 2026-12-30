/* OAsm offline libretro frontend. Only two read-only WADs, one generated
 * playlist and numbered saves on the player's private volume are visible.
 * No host paths, archive search, network, native plugins or host clocks. */
#include <libretro.h>
#include <streams/file_stream.h>
#include <file/file_path.h>
#include <retro_dirent.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include "graphics.h"
#include "game_audio.h"

extern int cerberus_read(const char *,unsigned,unsigned char *,unsigned);
extern int ioc_disk_usage(const char *,unsigned *);
extern int cerberus_file(const char *);
extern const char *ioc_addfile(const char *,const unsigned char *,unsigned);
extern const char *ioc_movefile(const char *,const char *);
#define MEDIA "home/.apc-doom-1.0.dat"
#define SAVE_LIMIT (2u<<20)
static unsigned sizes[3],ended,failed;
static char playlist[84],diagnostic[160];
static const char *names[3]={"launch.m3u"};
static unsigned int now(void){return ioc_request(13,21,0,0);}
static void message(const char *s){
    ioc_request(8,12,~0u,0);
    ioc_request(8,14,0xffb640,0x100a12);
    ioc_request(8,6,(80u<<16)|(25u<<24),' ');
    for(unsigned i=0;s[i] && i<156;i++)ioc_request(8,5,80*11+i+1,s[i]);
}
static void report(enum retro_log_level level,const char *fmt,...){
    char line[256];
    va_list ap;
    va_start(ap,fmt);vsnprintf(line,sizeof line,fmt,ap);va_end(ap);
#ifdef CAMPAIGN_TEST
    ioc_request(99,0,(uintptr_t)line,0);
#endif
    if(level>=RETRO_LOG_ERROR)snprintf(diagnostic,sizeof diagnostic,"%s",line);
}
static const char *leaf(const char *path){
    const char *p=path;
    for(;*path;path++)if(*path=='/'||*path=='\\')p=path+1;
    return p;
}
struct RFILE{
    int id,writing;
    unsigned offset,length,capacity;
    unsigned char *buf;
    char save[24];
};
static int asset(const char *p){
    for(int i=0;i<3;i++)if(names[i]&&!strcasecmp(leaf(p),names[i]))return i;
    return -1;
}
static int slotname(const char *path,char *save){
    const char *name=leaf(path);
    int n=strlen(name);
    if(n<5||strcasecmp(name+n-4,".dsg")||name[n-5]<'0'||name[n-5]>'9')return 0;
    snprintf(save,24,"mbfsave%c.dsg",name[n-5]);return 1;
}
bool path_is_directory(const char *p){return p&&(!strcmp(p,"/")||!strcmp(p,".")||!strcmp(p,"/saves"));}
bool path_mkdir(const char *p){return path_is_directory(p);}
bool path_is_valid(const char *p){
    char s[24];
    return p&&(asset(p)>=0||path_is_directory(p)||(slotname(p,s)&&cerberus_file(s)));
}
struct RDIR *retro_opendir(const char *p){return NULL;}
int retro_readdir(struct RDIR *r){return 0;}
const char *retro_dirent_get_name(struct RDIR *r){return NULL;}
void retro_closedir(struct RDIR *r){}
RFILE *filestream_open(const char *path,unsigned mode,unsigned hints){
    if(!path)return NULL;
    int id=asset(path),w=mode&RETRO_VFS_FILE_ACCESS_WRITE;
    char save[24]={0};unsigned len=0;
    if(id>=0){if(w)return NULL;len=sizes[id];}
    else if(!slotname(path,save)||(!w&&!ioc_disk_usage(save,&len))||len>SAVE_LIMIT)return NULL;
    RFILE *f=calloc(1,sizeof *f);
    if(!f)return NULL;
    f->id=id;f->length=len;f->writing=w;strcpy(f->save,save);
    return f;
}
int64_t filestream_tell(RFILE *f){return f?f->offset:-1LL;}
int64_t filestream_get_size(RFILE *f){return f?f->length:-1LL;}
int64_t filestream_seek(RFILE *f,int64_t offset,int from){
    if(!f)return -1;
    int64_t base=from==2?f->length:from==1?f->offset:0;
    if(offset < -base || offset > (int64_t)f->length-base)return -1;
    f->offset=base+offset;return 0;
}
int64_t filestream_read(RFILE *f,void *buf,int64_t n){
    if(!f||n<0||f->writing)return -1;
    if(n>f->length-f->offset)n=f->length-f->offset;
    if(!n)return 0;
    if(!f->id)memcpy(buf,playlist+f->offset,n);
    else{
        unsigned pos=f->offset+(f->id==2?sizes[1]:0);
        if(cerberus_read(f->id<0?f->save:MEDIA,pos,buf,n)!=n)return -1;
    }
    f->offset+=n;return n;
}
char *filestream_gets(RFILE *f,char *s,size_t n){
    size_t i=0;
    while(i+1<n&&filestream_read(f,s+i,1)==1)if(s[i++]=='\n')break;
    if(n)s[i]=0;return i?s:NULL;
}
int64_t filestream_read_file(const char *path,void **buf,int64_t *len){
    RFILE *f=filestream_open(path,1,0);
    if(!f)return -1;
    unsigned size=f->length;
    char *p=malloc(size+1);
    int ok=p&&filestream_read(f,p,size)==size;
    filestream_close(f);
    if(!ok){free(p);return -1;}
    p[size]=0;*buf=p;if(len)*len=size;return 1;
}
int64_t filestream_write(RFILE *f,const void *buf,int64_t n){
    if(!f||!f->writing||n<0||n>SAVE_LIMIT-f->offset)return -1;
    unsigned end=f->offset+n;
    if(end>f->capacity){
        void *tmp=realloc(f->buf,end);
        if(!tmp)return -1;
        f->buf=tmp;f->capacity=end;
    }
    memcpy(f->buf+f->offset,buf,n);f->offset=end;
    if(end>f->length)f->length=end;
    return n;
}
static int commit(RFILE *f){
    const char *name=f->save;
    if(!cerberus_file(name))return !ioc_addfile(name,f->buf,f->length);
    char old[32],next[32];
    snprintf(old,sizeof old,"%s.old",name);snprintf(next,sizeof next,"%s.new",name);
    if(cerberus_file(old)||cerberus_file(next)||ioc_addfile(next,f->buf,f->length))return 0;
    if(ioc_movefile(name,old)){ioc_movefile(next,NULL);return 0;}
    if(ioc_movefile(next,name)){ioc_movefile(old,name);return 0;}
    ioc_movefile(old,NULL);return 1;
}
int filestream_close(RFILE *f){
    if(!f)return -1;
    int ok=!f->writing||(f->length&&commit(f));
    free(f->buf);free(f);return ok?0:-1;
}
int filestream_vprintf(RFILE *f,const char *fmt,va_list args){return -1;}

void oa_effect(const char *name,float x,float y,float angle,float gain){
    game_effect('d',name,x,y,angle,gain,1200.f);
}
static bool env(unsigned cmd,void *p){
    switch(cmd){
        case RETRO_ENVIRONMENT_GET_VARIABLE:{
            struct retro_variable *v=p;
            if(!strcmp(v->key,"prboom-resolution"))v->value="320x200";
            else if(!strcmp(v->key,"prboom-sound_samplerate"))v->value="32000";
            else if(!strcmp(v->key,"prboom-mouse_on"))v->value="enabled";
            else if(!strcmp(v->key,"prboom-purge_limit"))v->value="8";
            else if(!strcmp(v->key,"prboom-render_threads"))v->value="1";
            else if(!strcmp(v->key,"prboom-complevel"))v->value="21";
            else {v->value=NULL;return false;}
            return true;
        }
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:((struct retro_log_callback*)p)->log=report;return true;
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:*(const char**)p="/";return true;
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:*(const char**)p="/saves";return true;
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:return *(enum retro_pixel_format*)p==RETRO_PIXEL_FORMAT_RGB565;
        case RETRO_ENVIRONMENT_SHUTDOWN:ended=1;return true;
        default:return false;
    }
}
static uint16_t fb[320*240];
static void video(const void *data,unsigned w,unsigned h,size_t pitch){
    if(!data)return;
    if(w!=320||h!=200||pitch<640){failed=1;return;}
    for(unsigned y=0;y<240;y++)
        memcpy(fb+y*320,(const char*)data+(y*200/240)*pitch,640);
}
static size_t audio(const int16_t *p,size_t n){return n;}
static int keys[RETROK_LAST],motion_x,motion_y,mouse,held;
static int16_t relative_axis(int delta){
    return delta>32767?32767:delta< -32767?-32767:(int16_t)delta;
}
static unsigned held_at;
static const int binds[]={RETROK_w,RETROK_s,RETROK_a,RETROK_d,RETROK_LEFT,RETROK_RIGHT,
    RETROK_LSHIFT,RETROK_LCTRL,RETROK_SPACE,RETROK_UP,RETROK_DOWN,RETROK_LSHIFT,RETROK_LCTRL,RETROK_SPACE};
static int keycode(int sc){
    static const char row1[]="1234567890-=",row2[]="qwertyuiop[]",row3[]="asdfghjkl;'",
        row4[]="zxcvbnm,./";
    if(sc>=2&&sc<=13)return row1[sc-2];
    if(sc>=16&&sc<=27)return row2[sc-16];
    if(sc>=30&&sc<=40)return row3[sc-30];
    if(sc>=44&&sc<=53)return row4[sc-44];
    if(sc>=59&&sc<=68)return RETROK_F1+sc-59;
    switch(sc){
        case 1:case 41:return RETROK_ESCAPE;
        case 14:return RETROK_BACKSPACE;case 15:return RETROK_TAB;
        case 28:case 156:return RETROK_RETURN;
        case 29:case 157:return RETROK_LCTRL;
        case 42:case 54:return RETROK_LSHIFT;
        case 56:return RETROK_LALT;case 57:return RETROK_SPACE;
        case 200:return RETROK_UP;case 203:return RETROK_LEFT;
        case 205:return RETROK_RIGHT;case 208:return RETROK_DOWN;
        default:return 0;
    }
}
static void poll(void){}
extern void oa_typed_key(int key);
static void inputs(unsigned t){
    for(int i=0;i<RETROK_LAST;i++)if(keys[i]==2)keys[i]=0;
    motion_x=motion_y=0;
    for(int i=0;i<64;i++){
        unsigned e=ioc_request(8,17,0,0);
        if(!e)break;
        if(e&0x10000000){
            int k=(e>>16)&3,bit=1<<((e>>18)&3);
            if(!k)mouse|=bit;else if(k==2)mouse&=~bit;
        }else{
            int sc=(e>>16)&255,up=e&0x20000000;
            if(sc==255&&!up){held=e&16383;held_at=t;}
            else if(sc==254&&!up)motion_x+=(int16_t)e;
            // OAsm counts up as positive. Libretro counts down as positive.
            else if(sc==253&&!up)motion_y-=(int16_t)e;
            else {
                int key=keycode(sc);
                if(!key)continue;
                // Sampled states lose ordering and repeated letters in a single frame.
                if(!up && key<128)oa_typed_key(key);
                keys[key]=up?2:1;
            }
        }
    }
    if(t-held_at>750)held=0;
}
static int16_t input(unsigned port,unsigned dev,unsigned index,unsigned id){
    if(port)return 0;
    if(dev==RETRO_DEVICE_KEYBOARD&&id<RETROK_LAST){
        if(keys[id])return 1;
        if((id==RETROK_SPACE&&keys[RETROK_e])||(id==RETROK_LCTRL&&keys[RETROK_f]))return 1;
        for(unsigned i=0;i<14;i++)if(binds[i]==id&&(held&(1<<i)))return 1;
    }else if(dev==RETRO_DEVICE_MOUSE){
        if(id==RETRO_DEVICE_ID_MOUSE_X)return relative_axis(motion_x);
        if(id==RETRO_DEVICE_ID_MOUSE_Y)return relative_axis(motion_y);
        if(id==RETRO_DEVICE_ID_MOUSE_LEFT)return mouse&1;
        if(id==RETRO_DEVICE_ID_MOUSE_RIGHT)return (mouse>>1)&1;
    }
    return 0;
}
static int start(unsigned campaign,unsigned base,unsigned patch){
    static const char *packs[]={"dtwid.wad","nerve.wad","sigil.wad","sigil2.wad","id1.wad"};
    if(campaign>=5||base<12||patch<12)return 0;
    names[1]=campaign==1||campaign==4?"doom2.wad":"doom.wad";
    names[2]=packs[campaign];
    sizes[1]=base;sizes[2]=patch;
    sizes[0]=snprintf(playlist,sizeof playlist,"%s\n%s\n",names[1],names[2]);
    retro_set_environment(env);retro_set_video_refresh(video);retro_set_audio_sample_batch(audio);
    retro_set_input_poll(poll);retro_set_input_state(input);retro_init();
    struct retro_game_info gi={"/launch.m3u",NULL,0,NULL};
    if(!retro_load_game(&gi))return 0;
    retro_set_controller_port_device(0,RETRO_DEVICE_KEYBOARD);
    return 1;
}
extern int gamestate,gameepisode,gamemap,gameskill,menuactive,gametic,FinaleStage,FinaleCount;
extern void G_DeferedInitNew(int,int,int);
unsigned industrial_main(void){
    // Byte 0 = campaign, byte 1 = incoming skill + 1, byte 2 = sequel available.
    unsigned setup[3]={0},result=0;
    if(ioc_read_arguments((void*)setup,sizeof setup)!=sizeof setup||(setup[0]&255)>=5||
       !start(setup[0]&255,setup[1],setup[2])){
        message(diagnostic[0]?diagnostic:"Could not load DOOM campaign. Check the two WADs.");
        for(;;)if(ioc_request(8,17,0,0))return 1;else ioc_request(8,20,0,0);
    }
    ioc_request(13,47,1,0x494e5054);
    struct retro_system_av_info timing={0};
    retro_get_system_av_info(&timing);
    unsigned fps=(unsigned)timing.timing.fps;
    if(fps<35||fps>144)fps=60;
    unsigned campaign=setup[0]&255, incoming=(setup[0]>>8)&255;
    unsigned last=now(),debt=1000;
    while(!ended&&!failed){
        unsigned t=now();
        debt+=t-last>250?1000:fps*(t-last);last=t;
        if(debt<1000){ioc_request(8,20,0,0);continue;}
        debt=debt>3000?0:debt-1000;
        inputs(t);
        if(incoming && incoming<=5 && (campaign==2 || campaign==3) && gametic>=2){
            G_DeferedInitNew(incoming-1,campaign==2?5:6,1);
            incoming=0;
        }
        if(campaign==2 && (setup[0]&0x10000) && gamestate==2 && gameepisode==5 &&
           gamemap==8 && FinaleStage==1 && FinaleCount>=175 && !menuactive){
            result=0x4f410100u | (unsigned)gameskill;
            break;
        }
#ifdef CAMPAIGN_TEST
        { unsigned request=ioc_request(99,1,0,0);
          extern void G_ExitLevel(void);
          extern void G_SaveGame(int,char *);
          extern void G_LoadGame(int,int);
          if(request==3)G_ExitLevel();
          else if(request==1)G_SaveGame(0,"OASM CHECK");
          else if(request==2)G_LoadGame(0,0);
          else if(request)G_DeferedInitNew((setup[0]&0xff00)?gameskill:2,request>>8,request&255); }
#endif
        retro_run();
#ifdef CAMPAIGN_TEST
        { extern int gamemode,gameepisode,gamemap,gamestate,leveltime,gametic;
          extern int movement_mouselook,movement_mouseinvert,centery,viewheight;
          ioc_request(99,4,movement_mouselook|(movement_mouseinvert<<1)|(menuactive!=0?4:0),centery-viewheight/2);
          extern int oa_cheat_flags(void);
          ioc_request(99,5,oa_cheat_flags(),0);
          ioc_request(99,3,gameskill,FinaleStage);
          ioc_request(99,2,gamestate<<16|gameepisode<<8|gamemap,leveltime);
          if(gametic%20==0)report(0,"GM %d E%dM%d state %d tic %d leveltime %d",gamemode,gameepisode,gamemap,gamestate,gametic,leveltime); }
#endif
        if(gfx_dimensions()!=((320u<<16)|240u)||ioc_request(13,17,0,0)!=IOC_RGB565)
            if(!gfx_mode(320,240,IOC_RGB565))break;
        if(!gfx_upload(0,fb,sizeof fb)||!gfx_present())break;
    }
    ioc_request(13,47,0,0x494e5054);gfx_close();return failed?1:result;
}
bool retro_dirent_error(struct RDIR *r){return false;}
bool retro_dirent_is_dir(struct RDIR *r,const char *p){return false;}
int64_t path_get_size(const char *p){int id=asset(p);return id<0?-1LL:sizes[id];}
