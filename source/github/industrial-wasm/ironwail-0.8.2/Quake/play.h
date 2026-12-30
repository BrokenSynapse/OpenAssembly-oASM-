static void graphics(void);
edict_t **bbox_linked;
void Con_AddToTabList(const char*a,const char*b,const char*c){}
static client_t local;
void OASM_Print(const char*s){q_strlcpy(message,s,sizeof message);until=realtime+3;}
static int gained,lost;
static double healUntil,hurtUntil;
#define showfps settings[S_FPS]
static int fps,paused,redraw,quit;
static void menu_input(int sc,int value);
static void menu_render(void);
static void read_settings(void);
static void write_settings(void);
#ifdef OASM_PRIVATE
#define EDITION "Quake"
static char map_names[128][51];
static int MAPS;
static void campaign(void){
 byte game=0;
 if(ioc_argument_size()==1)ioc_read_arguments(&game,1);
 hipnotic=game==1;rogue=game==2;standard_quake=!game;
 strcpy(map_names[MAPS++],"start");
 for(int i=0;i<512&&*entries[i].name;i++){
  const char *path=entries[i].name,*name=path+5;
  int n=strlen(path)-9;
  if(n<1||strncmp(path,"maps/",5)||strcmp(name+n,".bsp"))continue;
  if(game==1?strncmp(name,"hip",3)||!strncmp(name,"hipdm",5):
     game==2?name[0]!='r':(name[0]!='e'||(name[1]!='n'&&(name[1]<'1'||name[1]>'4'))))continue;
  if(MAPS<128){memcpy(map_names[MAPS],name,n);map_names[MAPS++][n]=0;}
 }
 for(int i=2;i<MAPS;i++)for(int j=i;j>1&&strcmp(map_names[j],map_names[j-1])<0;j--){
  char tmp[51];strcpy(tmp,map_names[j]);strcpy(map_names[j],map_names[j-1]);strcpy(map_names[j-1],tmp);
 }
}
#elif defined(OASM_APC)
#define EDITION "LibreQuake"
#else
#define EDITION "LibreQuake Lite"
#endif

static void start(const char*s){
 healUntil=hurtUntil=0;
 char map[64];q_strlcpy(map,s,sizeof map);*next=0;
 status(va("IRONWAIL   /   " EDITION "     Loading %s ...",map));
 int carry=sv.active&&sv_player->v.health>0&&strcmp(map,sv.name);
 if(carry)SV_SaveSpawnparms();
 local.message.cursize=0;*message=0;
 local.active=false;local.spawned=false;sv.active=false;
 SV_SpawnServer(map);
 if(!sv.active)Sys_Error("Map unavailable: %s",map);
 host_client=&local;sv_player=local.edict;local.active=local.spawned=true;
 strcpy(local.name,"Player");
 local.message.data=local.msgbuf;local.message.maxsize=sizeof local.msgbuf;
 local.message.allowoverflow=true;
 sv_player->v.colormap=sv_player->v.team=1;
 sv_player->v.netname=PR_SetEngineString(local.name);
 if(carry){for(int i=0;i<NUM_SPAWN_PARMS;i++)(&pr_global_struct->parm1)[i]=local.spawn_parms[i];}
 else PR_ExecuteProgram(pr_global_struct->SetNewParms);
 pr_global_struct->time=qcvm->time;pr_global_struct->self=EDICT_TO_PROG(sv_player);
 PR_ExecuteProgram(pr_global_struct->ClientConnect);
 PR_ExecuteProgram(pr_global_struct->PutClientInServer);
 VectorCopy(sv_player->v.angles,sv_player->v.v_angle); graphics();
}
typedef struct {short x,y,z;unsigned short pitch,yaw,roll;} Camera;
#ifdef OASM_PRIVATE
#define FIRST_MAP "start"
#define DEMO_MAP FIRST_MAP
static Camera route[1];
#elif defined(OASM_APC)
#include "full_camera.h"
#define FIRST_MAP "start"
#else
#include "lite_camera.h"
#define FIRST_MAP "lq_e0m1"
#endif
enum { SWEEP=720,NFRAMES=SWEEP*(sizeof route/sizeof route[0]) };
static int confirmDemo,runDemo,shot=-1,results;
static unsigned measured,elapsed;
static int held,dx,dy,imp;
static void input(void){
 for(int i=0;i<128;i++){
 unsigned e=ioc_request(8,17,0,0);if(!e)break;
 int sc=e>>16&255;
 if(e&0x20000000)continue;
 if(paused){menu_input(sc,e&65535);if(!paused||quit)return;continue;}
 if(confirmDemo){
  if(sc==28){runDemo=1;confirmDemo=0;return;}
  if(sc==1||sc==66){confirmDemo=0;redraw=1;}
  continue;
 }
 if(sc==66){confirmDemo=1;redraw=1;held=dx=dy=imp=0;return;}
 if(sc==1||sc==25||sc==197||sc==60||sc==61||sc==64||sc==67){
  menu_input(sc,0);return;
 }
 if(sc==12)showfps=!showfps;
 if(sc==255)held=e&65535;
 if(sc==254)dx+=(short)e;
 if(sc==253)dy+=(short)e;
 if(sc>=2&&sc<=9)imp=sc-1;
 if(sc==28&&sv_player->v.health<=0)q_strlcpy(next,sv.name,sizeof next);
 }
}
static void tick(float dt){
 host_client=&local;host_frametime=dt;realtime+=dt;
 entvars_t*v=&sv_player->v;
 if(v->fixangle){VectorCopy(v->angles,v->v_angle);v->fixangle=0;}
 v->v_angle[1]+=dt*20*settings[S_TURN]*(!!(held&16)-!!(held&32))-dx*.02f*settings[S_MOUSE];
 v->v_angle[0]=CLAMP(-70,v->v_angle[0]+dt*100*(!!(held&1024)-!!(held&512))-dy*.02f*settings[S_MOUSE]*(settings[S_INVERT]?-1:1),80);
 dx=dy=0;
 int speed=(!!(held&(64|2048)) ^ settings[S_RUN])?400:220;
 local.cmd.forwardmove=speed*((held&1)-!!(held&2));
 local.cmd.sidemove=speed*(!!(held&8)-!!(held&4));
 v->button0=!!(held&(128|4096));v->button2=!!(held&8192);
 if(imp){v->impulse=imp;imp=0;}
 SZ_Clear(&sv.datagram);SZ_Clear(&sv.reliable_datagram);SZ_Clear(&local.message);
 int before=(int)v->health;
 SV_ClientThink();SV_Physics();
 // Keep both changes visible if damage follows a pickup in the same frame.
 int delta=(int)v->health-before;
 if(delta>0){gained=delta;healUntil=realtime+2;}
 if(delta<0){lost=-delta;hurtUntil=realtime+2;}
}
static void draw(void);
static void benchmark(void){
 // Camera replay with frozen entities and no gameplay pacing.
 runDemo=paused=redraw=0;
 for(;;){
  sv.active=false;
  srand(1);
  start(DEMO_MAP);
  #ifdef OASM_PRIVATE
  route[0]=(Camera){sv_player->v.origin[0]*8,sv_player->v.origin[1]*8,sv_player->v.origin[2]*8};
  #endif
  shot=results=measured=0;
  draw(); // Warm textures before timing.
  unsigned begin=ioc_request(13,21,0,0);
  for(;shot<NFRAMES;shot++){
   unsigned e=ioc_request(8,17,0,0);
   if(!(e&0x20000000)&&((e>>16)&255)==1)break;
   draw();measured++;
  }
  elapsed=ioc_request(13,21,0,0)-begin;
  results=1;
  shot=q_min(shot,NFRAMES-1);
  draw();
  for(;;){
   unsigned e=ioc_request(8,17,0,0);
   if(!e){ioc_request(8,20,0,0);continue;}
   if(e&0x20000000)continue;
   int sc=e>>16&255;
   if(sc==66)break;
   if(sc==16||sc==1){quit=1;return;}
   if(sc==28){
    results=0;shot=-1;sv.active=false;start(FIRST_MAP);
    held=dx=dy=imp=0;redraw=1;return;
   }
  }
 }
}
unsigned industrial_main(){
 status("IRONWAIL / Reading " EDITION);
 #ifdef OASM_APC
 if(ioc_read(8)<(20u<<20))Sys_Error("Full campaign requires at least 20 MiB RAM");
 unsigned arena=14u<<20;
 slots=q_min(192,(ioc_read(8)-arena-(5u<<20))/65544);
 #else
 if(ioc_read(8)<(8u<<20))Sys_Error("Ironwail requires 8 MiB guest memory");
 unsigned arena=4608<<10;
 static char*args[]={"ironwail",NULL};COM_InitArgv(1,args);
 slots=8+q_min(96,(ioc_read(8)-(8u<<20))>>16);
 #endif
 mount();
 #ifdef OASM_PRIVATE
 campaign();
 #endif
 read_settings();
 cache=calloc(slots,sizeof(Slot));if(!cache)Sys_Error("Model cache");
 void*mem=malloc(arena);if(!mem)Sys_Error("Not enough RAM");
 Memory_Init(mem,arena);
 cvar_t*vars[]={&hostname,&skill,&deathmatch,&coop,&teamplay,&developer,&max_edicts,&map_checks};
 for(int i=0;i<8;i++)Cvar_RegisterVariable(vars[i]);
 svs.maxclients=svs.maxclientslimit=1;svs.clients=&local;
 PR_Init();SV_Init();mark=Hunk_LowMark();PR_SwitchQCVM(&sv.qcvm);
 #ifdef CHECK_MAPS
 for(int i=1;i<=8;i++){
 start(va("lq_e0m%d",i));
 for(int j=0;j<12;j++){tick(.02f);draw();}
 status(va("Hunk %d edicts %d x%d",Hunk_LowMark(),qcvm->num_edicts,qcvm->edict_size));
 status(va("Passed %s @ %d %d %d : %d HP, pitch %d yaw %d",sv.name,(int)sv_player->v.origin[0],(int)sv_player->v.origin[1],(int)sv_player->v.origin[2],(int)sv_player->v.health,(int)sv_player->v.v_angle[0],(int)sv_player->v.v_angle[1]));
 }
 status("All maps passed");return 0;
 #endif
 #ifdef CHECK_ALL
 #ifdef OASM_PRIVATE
 #define levels map_names
 int count=MAPS;
 #else
 #include "levels.h"
 int count=sizeof levels/sizeof *levels;
 #endif
 for(int i=0;i<count;i++){
  start(levels[i]);for(int j=0;j<4;j++){tick(.02f);draw();}
  status(va("PASS %s %d %d",sv.name,Hunk_LowMark(),qcvm->num_edicts));
 }
 return 0;
 #endif
 #ifdef OASM_APC
 start("start");
 #else
 start("lq_e0m1");
 #endif
 ioc_request(13,47,1,0x494e5054);
 unsigned prev=ioc_request(13,21,0,0);
 for(;;){
 input();
 if(runDemo){benchmark();prev=ioc_request(13,21,0,0);}
 if(quit){write_settings();gfx_close();ioc_request(13,47,0,0x494e5054);return 0;}
 if(paused){menu_render();ioc_request(8,20,0,0);continue;}
 if(redraw){redraw=0;draw();prev=ioc_request(13,21,0,0);continue;}
 if(confirmDemo){ioc_request(8,20,0,0);continue;}
 if(*next){if(!find(va("maps/%s.bsp",next))){status("" EDITION "  /  Episode complete");gfx_close();ioc_request(13,47,0,0x494e5054);return 0;}start(next);}
 unsigned now=ioc_request(13,21,0,0),dt=now-prev;
 // The clock has millisecond precision. Only wait if it has not advanced
 // at all. Poll input again after waiting and never yield a full epoch here.
 if(!dt){ioc_request(13,49,prev+1,0x50414345);continue;}
 prev=now;dt=q_min(dt,150);
 while(dt>0){unsigned step=q_min(dt,32);tick(step*.001f);dt-=step;}
 draw();
 }
}
#include "oasm_render.h"
#include "oasm_save.h"
#include "oasm_menu.h"
