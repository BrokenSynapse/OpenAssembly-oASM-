/* OASM guest storage for Ironwail. The game is paused, so the renderer's
 * triangle and atlas workspace can hold a complete version 5 save. */
extern int cerberus_read(const char*,unsigned,unsigned char*,unsigned);
extern const char *quake_store_bank(const char*,byte*,unsigned,unsigned);
#define FD_GAME "quake"
#define FD_COUNT 21
#include "game_floppy.h"
#define SCRATCH ((byte*)&frame + offsetof(typeof(frame),t))
#define SCRATCH_BYTES (sizeof(frame)-offsetof(typeof(frame),t))
#define SLOT_CAP (1024u*1024u)
_Static_assert(SCRATCH_BYTES>=SLOT_CAP+96,"Save scratch too small");
static int art_ready;
static char feedback[80];
static void report(const char*s){q_strlcpy(feedback,s,sizeof feedback);}
#ifdef OASM_APC
#define SAVE_PREFIX "home/.iron-full-"
#else
#define SAVE_PREFIX "home/.iron-lite-"
#endif
typedef struct {
 unsigned magic,serial,length,crc,entities;
 char label[40];
 unsigned header_crc;
} Bank;
enum { MAGIC=0x314d5749, QUICK=20, CONFIG=21 };
static void bank_name(char *buf,int slot,int half){
 snprintf(buf,64,SAVE_PREFIX "%02d-%c.%s",slot,'a'+half,slot==CONFIG?"cfg":"sav");
}
static unsigned sum_bytes(unsigned h,const byte *data,unsigned n){
 for(unsigned i=0;i<n;i++)h=(h^data[i])*16777619u;
 return h;
}
_Static_assert(sizeof(Bank)==64,"Floppy bank header");
static int header(int slot,int half,Bank *b){
 char name[64];bank_name(name,slot,half);
 if(fd_selected.id&&slot!=CONFIG){
  if(half)return 0;
  memcpy(b,fd_headers[slot],sizeof *b);
 }else if(cerberus_read(name,0,(byte*)b,sizeof *b)!=sizeof *b)return 0;
 return b->magic==MAGIC&&
        b->length>0&&b->length<SLOT_CAP-sizeof *b&&b->serial&&
        b->header_crc==sum_bytes(2166136261u,(byte*)b,offsetof(Bank,header_crc));
}
static int newest(int slot,Bank *b){
 Bank other;
 int a=header(slot,0,b);
 if(header(slot,1,&other)&&(!a||other.serial>b->serial)){*b=other;return 1;}
 return a?0:-1;
}
static int fetch_bank(int slot,int half,Bank *b,byte *out,unsigned cap){
 char name[64];bank_name(name,slot,half);
 if(fd_selected.id&&slot!=CONFIG){
  snprintf(name,sizeof name,"quake%d.sav",slot);
  if(!header(slot,half,b)||b->length>cap)return 0;
  if(fd_read(name,SCRATCH,SLOT_CAP)!=(int)(sizeof *b+b->length))return 0;
  return !memcmp(SCRATCH,b,sizeof *b)&&b->crc==sum_bytes(2166136261u,out,b->length);
 }
 return header(slot,half,b)&&b->length<=cap&&
   cerberus_read(name,sizeof *b,out,b->length)==(int)b->length&&
   b->crc==sum_bytes(2166136261u,out,b->length);
}
static byte config_saved[S_COUNT];
static const byte mins[S_COUNT]={0,1,0,0,1,0,0,0,0,0};
static const byte maxs_ui[S_COUNT]={10,20,1,1,15,12,10,1,1,MODE_COUNT-1};
static void read_settings(void){
 Bank b;int half=newest(CONFIG,&b);
 memcpy(settings,defaults,S_COUNT);
 for(int i=0;half>=0&&i<2;i++){
  byte data[S_COUNT]={0};
  if(!fetch_bank(CONFIG,half^i,&b,data,sizeof data)||(b.length!=sizeof data&&b.length!=S_RES))continue;
  int j=0;
  for(;j<S_COUNT;j++)if(data[j]<mins[j]||data[j]>maxs_ui[j])break;
  if(j==S_COUNT){memcpy(settings,data,S_COUNT);break;}
 }
 memcpy(config_saved,settings,S_COUNT);
}
static const char *store(int slot,unsigned len,const char *label){
 Bank prev={0},*b=(Bank*)SCRATCH;
 int half=newest(slot,&prev);
 // Never reuse the only readable bank if a previous write was interrupted.
 if(half>=0&&(!fd_selected.id||slot==CONFIG)){
  char path[64];bank_name(path,slot,half);
  unsigned crc=2166136261u;
  for(unsigned pos=0;pos<prev.length;){
   unsigned n=q_min(prev.length-pos,sizeof page);
   if(cerberus_read(path,sizeof(Bank)+pos,page,n)!=(int)n)return "Cannot verify previous save";
   crc=sum_bytes(crc,page,n);pos+=n;
  }
  if(crc!=prev.crc)half^=1;
 }
 *b=(Bank){MAGIC,half<0?1:prev.serial+1,len,sum_bytes(2166136261u,(byte*)(b+1),len),slot==CONFIG?0:qcvm->num_edicts};
 q_strlcpy(b->label,label,sizeof b->label);
 b->header_crc=sum_bytes(2166136261u,SCRATCH,offsetof(Bank,header_crc));
 char path[64];bank_name(path,slot,half<0?0:half^1);
 if(fd_selected.id&&slot!=CONFIG){
  // FloppyVolume stages a replacement. Keep just one variable-length file on disk.
  snprintf(path,sizeof path,"quake%d.sav",slot);
  Bank head=*b;
  if(!fd_write(path,SCRATCH,sizeof *b+len))return fd_reason();
  memcpy(fd_headers[slot],&head,sizeof head);
  return NULL;
 }
 return quake_store_bank(path,SCRATCH,sizeof *b+len,SLOT_CAP);
}
static void write_settings(void){
 if(!memcmp(settings,config_saved,S_COUNT))return;
 art_ready=0;memcpy(SCRATCH+sizeof(Bank),settings,S_COUNT);
 const char *error=store(CONFIG,S_COUNT,"Options");
 if(error)report("Settings in RAM only - check disk");
 else memcpy(config_saved,settings,S_COUNT);
}
static int save_slot(int slot){
 if(!sv.active||sv_player->v.health<=0||*next){
  report("Cannot save now");return 0;
 }
 art_ready=0;
 savedata_t s={0};
 s.numknownstrings=qcvm->numknownstrings;s.knownstrings=qcvm->knownstrings;
 s.globals=qcvm->globals;s.edicts=qcvm->edicts;s.num_edicts=qcvm->num_edicts;
 s.time=qcvm->time;s.skill=current_skill;
 q_strlcpy(s.mapname,sv.name,sizeof s.mapname);
 memcpy(s.spawn_parms,local.spawn_parms,sizeof s.spawn_parms);
 for(int i=0;i<MAX_LIGHTSTYLES;i++)s.lightstyles[i]=sv.lightstyles[i]?sv.lightstyles[i]:"m";
 char title[40];
 snprintf(title,sizeof title,"%02d %-8.8s %3d HP  KILLS %d/%d",slot+1,sv.name,(int)sv_player->v.health,
          (int)pr_global_struct->killed_monsters,(int)pr_global_struct->total_monsters);
 q_strlcpy(s.comment,title,sizeof s.comment);
 for(char*p=s.comment;*p;p++)if(*p==' ')*p='_';
 unsigned cap=SLOT_CAP-sizeof(Bank);
 s.file=fmemopen(SCRATCH+sizeof(Bank),cap,"w");
 if(!s.file){report("Save buffer unavailable");return 0;}
 SaveData_WriteHeader(&s);
 for(int i=0;i<s.num_edicts;i++)ED_Write(&s,EDICT_NUM(i));
 int failed=fflush(s.file)||ferror(s.file);
 long len=ftell(s.file);
 if(fclose(s.file)||failed||s.abort||len<=0||len>=cap){
  report("Could not serialize this level");return 0;
 }
 const char*error=store(slot,len,title);
 if(error){report(error);return 0;}
 OASM_Print(slot==QUICK?"Quicksaved":"Game saved");return 1;
}
static const char *read_line(const char *p,char *line,size_t size){
 if(!p)return NULL;
 const char *end=strchr(p,'\n');
 if(!end||end-p>=size)return NULL;
 memcpy(line,p,end-p);line[end-p]=0;return end+1;
}
// Restore in the same order as Host_Loadgame_f, without a network reconnect.
static int restore_bank(Bank b){
 char *src=(char*)SCRATCH+sizeof(Bank);
 src[b.length]=0;
 char line[1024],map[64];
 float parms[NUM_SPAWN_PARMS];
 const char *p=read_line(src,line,sizeof line);
 if(!p||atoi(line)!=SAVEGAME_VERSION||b.entities<2||b.entities>qcvm->max_edicts)return 0;
 p=read_line(p,line,sizeof line);
 for(int i=0;i<NUM_SPAWN_PARMS;i++){
  p=read_line(p,line,sizeof line);if(!p)return 0;parms[i]=atof(line);
 }
 p=read_line(p,line,sizeof line);if(!p)return 0;
 int level=atoi(line);
 p=read_line(p,map,sizeof map);
 if(!p||level<0||level>3||!find(va("maps/%s.bsp",map)))return 0;
 p=read_line(p,line,sizeof line);if(!p)return 0;
 double time=atof(line);
 const char *styles=p;
 for(int i=0;i<MAX_LIGHTSTYLES;i++)p=read_line(p,line,sizeof line);
 if(!p||*p!='{'||b.length<2||src[b.length-2]!='}')return 0;
 unsigned count=0;
 for(const char *t=p;*t;t++)if(*t=='{'&&(t==p||t[-1]=='\n'))count++;
 if(count!=b.entities+1)return 0;
 sv.active=false;Cvar_SetValue("skill",level);start(map);
 for(int i=0;i<MAX_LIGHTSTYLES;i++){
  styles=read_line(styles,line,sizeof line);
  sv.lightstyles[i]=Hunk_Strdup(line,"lightstyles");
 }
 p=ED_ParseGlobals(COM_Parse(p));
 for(int i=0;i<(int)b.entities;i++){
  edict_t *ent=EDICT_NUM(i);
  if(i<qcvm->num_edicts)ED_ClearEdict(ent);
  else {memset(ent,0,qcvm->edict_size);ent->baseline.scale=ENTSCALE_DEFAULT;}
  p=ED_ParseEdict(COM_Parse(p),ent);
  if(!ent->free)SV_LinkEdict(ent,false);
 }
 for(int i=b.entities;i<qcvm->num_edicts;i++)ED_ClearEdict(EDICT_NUM(i));
 qcvm->num_edicts=b.entities;qcvm->time=time;
 memcpy(local.spawn_parms,parms,sizeof parms);
 sv_player=local.edict=EDICT_NUM(1);host_client=&local;
 pr_global_struct->time=time;pr_global_struct->self=EDICT_TO_PROG(sv_player);
 memset(&local.cmd,0,sizeof local.cmd);
 return 1;
}
static int load_slot(int slot){
 Bank b;int half=newest(slot,&b);
 if(half<0){report("No saved game in this slot");return 0;}
 art_ready=0;
 for(int i=0;i<2;i++){
  if(fetch_bank(slot,half^i,&b,SCRATCH+sizeof(Bank),SLOT_CAP-sizeof(Bank)-1)&&restore_bank(b)){
   OASM_Print(i?"Recovered previous save":"Game loaded");return 1;
  }
 }
 report(fd_selected.id&&fd_error?fd_reason():"Damaged or incompatible save");return 0;
}
