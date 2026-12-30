// Single-player OASM platform for Ironwail 0.8.2, GPL-2.0-or-later.
#include "quakedef.h"
#include "graphics.h"
#include "miniz.h"
#include "game_audio.h"
enum { S_VOLUME, S_MOUSE, S_INVERT, S_RUN, S_TURN, S_BRIGHT, S_FOV, S_WEAPON, S_FPS, S_RES, S_COUNT };
static const byte defaults[S_COUNT]={10,8,0,0,7,4,4,1,0,0};
static byte settings[S_COUNT];
static float focus=1;
void oasm_sound(edict_t *entity,const char *sample,int volume,float attenuation){
 if(!sv_player||!entity||!sv.active)return;
 float x=0,y=0;
 if(entity!=sv_player){
  x=entity->v.origin[0]+.5f*(entity->v.mins[0]+entity->v.maxs[0])-sv_player->v.origin[0];
  y=entity->v.origin[1]+.5f*(entity->v.mins[1]+entity->v.maxs[1])-sv_player->v.origin[1];
 }
 game_effect('q',sample,x,y,sv_player->v.v_angle[1]*.01745329252f,volume/255.f*settings[S_VOLUME]*.1f,attenuation>0?1000.f/attenuation:0);
}
double realtime,host_frametime;
float scr_centertime_off;
int current_skill;
client_t *host_client;
client_state_t cl;
qboolean isDedicated=true,host_initialized;
overflowtimes_t dev_overflows;
unsigned d_8to24table[256];
#define CV(x,v) cvar_t x={#x,#v}
CV(hostname,OASM);CV(skill,1);CV(coop,0);CV(deathmatch,0);CV(teamplay,0);CV(developer,0);
#ifdef OASM_APC
CV(max_edicts,1536);
#else
CV(max_edicts,512);
#endif
CV(map_checks,0);CV(sv_autoload,0);CV(sv_autosave,0);CV(sv_autosave_interval,60);
static char next[64],message[80];
static double until;
static void status(const char*s){
 ioc_request(8,12,~0u,0);ioc_request(8,14,0xeec875,0x141018);
 ioc_request(8,6,(80u<<16)|(25u<<24),' ');
 for(int i=0;s[i]&&i<78;i++)ioc_request(8,5,80*11+i+1,s[i]);
}
#define FAIL(fn) void fn(const char*f,...){char s[256];va_list a;va_start(a,f);vsnprintf(s,sizeof s,f,a);va_end(a);gfx_close();status(s);for(;;)ioc_request(8,20,0,0);}
FAIL(Sys_ReportError) FAIL(Host_ReportError)
#define QUIET(fn) void fn(const char*f,...){}
QUIET(Con_Printf) QUIET(Con_DPrintf) QUIET(Con_DPrintf2) QUIET(Con_DWarning) QUIET(Con_Warning) QUIET(Con_SafePrintf) QUIET(Sys_Printf) QUIET(Host_ClientCommands) QUIET(SV_BroadcastPrintf)
void Host_Callback_Notify(cvar_t*v){}
void Host_WaitForSaveThread(void){}
qboolean Sys_IsDebuggerPresent(void){return false;}
void TexMgr_FreeTexturesForOwner(qmodel_t*x){}
int NET_SendToAll(sizebuf_t*x,double t){return 0;}
float V_CalcRoll(vec3_t a,vec3_t b){return 0;}
size_t Mod_SanitizeMapDescription(char*d,size_t n,const char*s){return q_strlcpy(d,s,n);}
unsigned COM_HashString(const char*s){unsigned h=2166136261u;while(*s)h=(h^*s++)*16777619;return h;}
const char*LOC_GetString(const char*s){return s;}
qboolean LOC_HasPlaceholders(const char*s){return false;}
size_t LOC_Format(const char*s,const char*(*g)(int,void*),void*u,char*d,size_t n){return q_strlcpy(d,s,n);}
cmd_function_t* Cmd_AddCommand2(const char*s,xcommand_t f,cmd_source_t t,qboolean q){return NULL;}
qboolean Cmd_AliasExists(const char*s){return false;}
qboolean Cmd_Exists(const char*s){return false;}
int Cmd_Argc(void){return 0;}
const char*Cmd_Argv(int i){return "";}
qboolean Cmd_ExecuteString(const char*s,cmd_source_t t){return false;}
void Cbuf_AddText(const char*s){if(!strncmp(s,"changelevel ",12))sscanf(s+12,"%63s",next);else if(!strncmp(s,"restart",7))q_strlcpy(next,sv.name,sizeof next);}
static unsigned base;
typedef struct {char name[56];unsigned offset,len,size;} Entry;
static Entry entries[512];
static byte page[16384];
#ifdef OASM_APC
extern int cerberus_read(const char*,unsigned,unsigned char*,unsigned);
static void readat(unsigned off,byte*dst,unsigned n){
 #ifdef OASM_LIBRE
 #define OASM_DATA "home/.apc-librequake-1.0"
 #else
 #define OASM_DATA "home/.apc-quake-1.0"
 #endif
 if(cerberus_read(OASM_DATA ".dat",off,dst,n)==(int)n)return;
 while(n){
  unsigned part=off>>20,at=off&1048575,k=q_min(n,1048576-at);
  char path[80];snprintf(path,sizeof path,OASM_DATA "-%02u",part);
  if(cerberus_read(path,at,dst,k)!=(int)k)Sys_Error("Quake data %u missing. Reinstall package",part);
  off+=k;dst+=k;n-=k;
 }
}
static void mount(void){ readat(0,(byte*)entries,sizeof entries); }
#else
static void readat(unsigned o,byte*d,unsigned n){
 while(n){unsigned k=ioc_request(11,21,o,(uintptr_t)page);
 if(!k||k>sizeof page)Sys_Error("M-Disc read error");
 if(k>n)k=n;memcpy(d,page,k);d+=k;o+=k;n-=k;}
}
static void mount(void){
 unsigned dir;readat(32768,page,16384);memcpy(&dir,page+158,4);
 readat(dir*2048,page,16384);
 for(int j=0;j<1900&&page[j];j+=page[j])if(!memcmp(page+j+33,"LITE.PAK;1",10)){memcpy(&base,page+j+2,4);base*=2048;break;}
 if(!base)Sys_Error("Insert LibreQuake Lite M-Disc");
 readat(base,(byte*)entries,sizeof entries);
}
#endif
static Entry*find(const char*s){for(int i=0;i<512&&*entries[i].name;i++)if(!q_strcasecmp(s,entries[i].name))return entries+i;return NULL;}
qboolean COM_FileExists(const char*s,unsigned*p){return find(s)!=NULL;}
static size_t unpack(unsigned off,unsigned len,byte*out,size_t cap){
 tinfl_decompressor z;tinfl_init(&z);size_t written=0;
 while(len){
 size_t a=q_min(len,sizeof page),b=cap-written;
 readat(base+off,page,a);
 int more=len>a;
 tinfl_status st=tinfl_decompress(&z,page,&a,out,out+written,&b,TINFL_FLAG_USING_NON_WRAPPING_OUTPUT_BUF|(more?TINFL_FLAG_HAS_MORE_INPUT:0));
 written+=b;off+=a;len-=a;
 if(st==TINFL_STATUS_DONE)return written;
 if(st!=TINFL_STATUS_NEEDS_MORE_INPUT||!a)break;
 }
 Sys_Error("Invalid compressed resource");
}
byte* COM_LoadHunkFile(const char*s,unsigned*p){
 Entry*e=find(s);if(!e){com_filesize=-1;return NULL;}
 if(p)*p=1;
 size_t b=e->size;if(b>10000000)Sys_Error("Invalid asset");
 byte*out=Hunk_AllocNameNoFill(b+1,s);
 if(unpack(e->offset,e->len,out,b)!=b)Sys_Error("Bad asset %s",s);
 out[b]=0;com_filesize=b;return out;
}
typedef struct{unsigned id,stamp;byte bytes[65536];} Slot;
static Slot*cache;
static int slots;
static unsigned age;
static Entry*models[MAX_MODELS];
static byte*pageFor(int id,int num){
 unsigned tag=id*1024+num;
 Slot*old=cache;
 for(int i=0;i<slots;i++){
 if(cache[i].id==tag){cache[i].stamp=++age;return cache[i].bytes;}
 if(cache[i].stamp<old->stamp)old=cache+i;
 }
 unsigned pair[2];readat(base+models[id]->offset+8*num,(byte*)pair,8);
 unpack(pair[0],pair[1],old->bytes,65536);
 old->id=tag;old->stamp=++age;return old->bytes;
}
#include "collision.c"
static qmodel_t *worlds;
static byte *raw[MAX_MODELS];
static int mark;
void Host_ClearMemory(void){
 PR_ClearProgs(&sv.qcvm);memset(&sv,0,sizeof sv);memset(raw,0,sizeof raw);memset(models,0,sizeof models);for(int k=0;k<slots;k++)cache[k].stamp=cache[k].id=0;
 Hunk_FreeToLowMark(mark);
}
qmodel_t*Mod_ForName(const char*s,qboolean crash){
 if(*s=='*')return worlds+atoi(s+1);
 int id=1;while(id<MAX_MODELS&&sv.model_precache[id]&&strcmp(s,sv.model_precache[id]))id++;
 if(id>=MAX_MODELS)Sys_Error("Too many models");
 if(strstr(s,".mdl")){
 models[id]=find(s);if(!models[id])Sys_Error("Missing %s",s);
 qmodel_t*m=Hunk_AllocName(sizeof(*m),"alias");m->type=mod_alias;q_strlcpy(m->name,s,sizeof m->name);return m;
 }
 byte*b=raw[id]=COM_LoadHunkFile(s,NULL);
 if(!b){if(crash)Sys_Error("Missing %s",s);return NULL;}
 dheader_t*h=(void*)b;lump_t*l=h->lumps;
 int wide=h->version==BSP2VERSION_BSP2;
 int count=(wide||h->version==29)?l[LUMP_MODELS].filelen/sizeof(dmodel_t):1;
 qmodel_t*m=Hunk_AllocName(sizeof(*m)*count,"models");q_strlcpy(m->name,s,sizeof m->name);
 if(h->version!=29&&!wide){m->type=mod_alias;return m;}
 if(id==1)worlds=m;
 loadmodel=m;mod_base=b;
 Mod_LoadPlanes(l+LUMP_PLANES);Mod_LoadVisibility(l+LUMP_VISIBILITY);
 if(wide){Mod_ProcessLeafs_L2((void*)(b+l[LUMP_LEAFS].fileofs),l[LUMP_LEAFS].filelen);Mod_LoadNodes_L2(l+LUMP_NODES);}
 else{Mod_ProcessLeafs_S((void*)(b+l[LUMP_LEAFS].fileofs),l[LUMP_LEAFS].filelen);
 Mod_LoadNodes_S(l+LUMP_NODES);}
 Mod_LoadClipnodes(l+LUMP_CLIPNODES,wide);Mod_MakeHull0();Mod_LoadSubmodels(l+LUMP_MODELS);
 m->entities=(char*)b+l[LUMP_ENTITIES].fileofs;
 for(int i=0;i<count;i++){
 dmodel_t*d=m->submodels+i;if(i){m[i]=*m;sprintf(m[i].name,"*%d",i);}
 for(int j=0;j<3;j++)m[i].hulls[j].firstclipnode=d->headnode[j];
 VectorCopy(d->mins,m[i].mins);VectorCopy(d->maxs,m[i].maxs);
 VectorCopy(d->mins,m[i].clipmins);VectorCopy(d->maxs,m[i].clipmaxs);
 m[i].numleafs=d->visleafs;
 }
 return m;
}
#include "play.h"
