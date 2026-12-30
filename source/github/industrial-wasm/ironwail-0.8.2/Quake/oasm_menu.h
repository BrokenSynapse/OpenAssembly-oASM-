/* Indexed video + keyboard/mouse backend for the Ironwail 0.8.2 menus.
 * The native menu code in menu_native.h comes from menu.c at build time. */
#include "menu_lumps.h"
enum { MENU_W=320,MENU_H=240,CANVAS=MENU_W*MENU_H };
_Static_assert(CANVAS+PIC_BYTES<=SCRATCH_BYTES,"Menu does not fit frame workspace");
static double menu_clock;
enum m_state_e m_state;
keydest_t key_dest;
qboolean m_entersound;
static unsigned last_draw;
static int buttons,changed,mouse_y,option,level_idx,difficulty;
enum Prompt { NONE, OVERWRITE, NEW_GAME, START_MAP, QUICK_SAVE, QUICK_LOAD, LEAVE, RESET };
static enum Prompt prompt;
#ifdef OASM_PRIVATE
static unsigned menu_at[512];
#endif
static void unpack_menu(void){
 if(art_ready)return;
 tinfl_decompressor z;tinfl_init(&z);
 size_t a=sizeof artwork,b=PIC_BYTES;
 byte *out=SCRATCH+CANVAS;
 if(tinfl_decompress(&z,artwork,&a,out,out,&b,TINFL_FLAG_USING_NON_WRAPPING_OUTPUT_BUF)!=TINFL_STATUS_DONE||b!=PIC_BYTES)
  Sys_Error("Damaged menu art");
 #ifdef OASM_PRIVATE
 unsigned pos=PIC_BYTES;
 memset(menu_at,0,sizeof menu_at);
 for(int i=0;i<512&&*entries[i].name;i++){
  Entry *e=entries+i;
  if(strncmp(e->name,"gfx/",4)||!strstr(e->name,".lmp")||!strcmp(e->name,"gfx/palette.lmp")||!strcmp(e->name,"gfx/colormap.lmp"))continue;
  pos=(pos+3)&~3;
  if(e->size<8||e->size>SCRATCH_BYTES-CANVAS-pos||unpack(e->offset,e->len,out+pos,e->size)!=e->size)Sys_Error("Bad menu art %s",e->name);
  qpic_t *pic=(qpic_t*)(out+pos);
  if(pic->width>0&&pic->width<=320&&pic->height>0&&pic->height<=240&&pic->width*pic->height+8<=e->size)menu_at[i]=pos;
  pos+=e->size;
 }
 #endif
 art_ready=1;
}
qpic_t *Draw_CachePic(const char *key){
 for(int i=0;i<sizeof lump/sizeof *lump;i++)
  if(!strcmp(key,lump[i].name))return (qpic_t*)(SCRATCH+CANVAS+lump[i].at);
 #ifdef OASM_PRIVATE
 Entry *e=find(key);
 if(e&&menu_at[e-entries])return (qpic_t*)(SCRATCH+CANVAS+menu_at[e-entries]);
 #endif
 Sys_Error("Menu lump missing: %s",key);
}
static void pixel(int x,int y,int c){
 if((unsigned)x<320&&(unsigned)(y+20)<240)SCRATCH[(y+20)*320+x]=c;
}
void M_DrawSubpic(int x,int y,qpic_t*p,int left,int top,int w,int h){
 const byte*d=(byte*)p+8;
 for(int j=0;j<h;j++)for(int i=0;i<w;i++){
  byte c=d[(top+j)*p->width+left+i];
  if(c!=255)pixel(x+i,y+j,c);
 }
}
void M_DrawPic(int x,int y,qpic_t*p){M_DrawSubpic(x,y,p,0,0,p->width,p->height);}
void M_DrawTransPic(int x,int y,qpic_t*p){M_DrawPic(x,y,p);}
void Draw_CharacterEx(float x,float y,float w,float h,int n){
 int ofs=((n&240)<<6)+((n&15)<<3);
 for(int j=0;j<(int)h;j++)for(int i=0;i<(int)w;i++){
  byte c=frame.font[ofs+(j*8/(int)h)*128+i*8/(int)w];
  if(c)pixel(x+i,y+j,c);
 }
}
void Draw_Character(int x,int y,int n){Draw_CharacterEx(x,y,8,8,n);}
static void M_ThrottledSound(const char *s){oasm_sound(sv_player,s,180,0);}
static void M_ScanSaves(void);
static void menu_command(const char *s);
static void M_Menu_SinglePlayer_f(void);
static void M_Menu_Help_f(void);
#define IN_Activate() ((void)0)
#define IN_DeactivateForMenu() ((void)0)
#define M_Menu_MultiPlayer_f() ((void)0)
#define M_Menu_Mods_f() ((void)0)
#define M_Options_SelectMods() ((void)0)
#define M_SetSkillMenuMap(s) ((void)0)
#define M_Menu_Skill_f() ((void)0)
#define SCR_ModalMessage(s,t) (prompt=NEW_GAME,0)
#define Cbuf_AddText menu_command
#include "menu_native.h"
#undef Cbuf_AddText
#undef SCR_ModalMessage

static void scan_drive(int delta){
 fd_scan(delta);
 for(int i=0;i<MAX_SAVEGAMES;i++){
  Bank b;
  loadable[i]=newest(i,&b)>=0;
  if(loadable[i])snprintf(m_filenames[i],sizeof m_filenames[i],"%.36s",b.label);
  else snprintf(m_filenames[i],sizeof m_filenames[i],"%02d --- UNUSED SLOT ---",i+1);
 }
}
static void M_ScanSaves(void){scan_drive(0);}
static void menu_command(const char *s){
 if(!strcmp(s,"menu_save\n"))M_Menu_Save_f();
 else if(!strcmp(s,"menu_load\n"))M_Menu_Load_f();
 else if(!strcmp(s,"menu_maps\n"))m_state=m_maps;
 else if(!strncmp(s,"load s",6)){
  if(!load_slot(load_cursor))m_state=m_load;
 }else if(!strncmp(s,"save s",6)){
  if(loadable[load_cursor]){prompt=OVERWRITE;m_state=m_save;}
  else if(!save_slot(load_cursor))m_state=m_save;
 }
}
static void title(const char *path){
 M_DrawTransPic(16,4,Draw_CachePic("gfx/qplaque.lmp"));
 qpic_t*p=Draw_CachePic(path);M_DrawPic((320-p->width)/2,4,p);
}
static void centered(int y,const char *s){M_PrintWhite(160-(int)strlen(s)*4,y,s);}
static const char*const labels[]={"Sound volume","Mouse speed","Invert mouse","Always run","Turn speed","Brightness","Field of view","View weapon","Show FPS","Resolution","Controls","Reset defaults"};
enum { CONTROL=S_COUNT,RESTORE,NUM_OPTIONS };
static int picking,column,row;
static int chosenMode(void){return row<0?0:modeGrid[column][row];}
static void locateMode(int mode){
 row=-1;column=aspectOf(desiredMode());
 if(!mode)return;
 for(int i=0;i<modeRows(column);i++)if(modeGrid[column][i]==mode){row=i;return;}
}
static void applyMode(int mode){
 if(mode&&!fitsMode(modes[mode])){report("Mode exceeds video limits");return;}
 if(mode!=settings[S_RES]){settings[S_RES]=mode;restoreVideo();}
 picking=0;
 M_ThrottledSound("misc/menu3.wav");
}
static void mode_key(int k){
 if(k==K_ESCAPE){picking=0;return;}
 if(k==K_ENTER){applyMode(chosenMode());return;}
 if(k==K_UPARROW||k==K_DOWNARROW){
  int n=modeRows(column)+1;
  row=(row+1+n+(k==K_UPARROW?-1:1))%n-1;
 }else if(k==K_LEFTARROW||k==K_RIGHTARROW){
  column=(column+(k==K_LEFTARROW?2:1))%3;
  row=CLAMP(0,row,modeRows(column)-1);
 }else return;
 M_ThrottledSound("misc/menu1.wav");
}
static void mode_draw(void){
 unsigned bios=biosMode();
 centered(3,"VIDEO RESOLUTION");
 const char *name=va("BIOS   %ux%u   %s",bios>>16,bios&65535,aspectNames[aspectOf(bios)]);
 int x=160-4*strlen(name);
 M_Print(x,20,name);
 if(row<0)M_DrawArrowCursor(x-12,20);
 if(!settings[S_RES])M_PrintWhite(x+8*strlen(name)+4,20,"*");
 for(int c=0;c<3;c++){
  int mid=56+104*c;
  M_PrintWhite(mid-4*strlen(aspectNames[c]),38,aspectNames[c]);
  for(int i=0;i<modeRows(c);i++){
   int mode=modeGrid[c][i],y=51+11*i;
   unsigned m=modes[mode];
   int select=row==i&&column==c;
   if(select)M_DrawArrowCursor(mid-46,y);
   const char *label=va("%ux%u",m>>16,m&65535);
   if(select)M_PrintWhite(mid-4*strlen(label),y,label);
   else M_Print(mid-4*strlen(label),y,label);
   if(!fitsMode(m))M_PrintWhite(mid+36,y,"-");
   else if(mode==settings[S_RES])M_PrintWhite(mid+36,y,"*");
  }
 }
 int id=chosenMode();
 if(id&&!fitsMode(modes[id]))centered(168,"Unavailable on this GPU");
 else centered(168,va("Active %dx%d    * Selected",videoW,videoH));
 centered(184,"Arrows move   Enter apply   Esc back");
}
void M_Menu_Options_f(void){picking=0;m_state=m_options;m_entersound=true;}
void M_Menu_Quit_f(void){msgNumber=(int)(menu_clock*1.618)&7;prompt=LEAVE;}
static void options_draw(void){
 if(picking){mode_draw();return;}
 title("gfx/p_option.lmp");
 for(int i=0;i<NUM_OPTIONS;i++){
  int y=40+i*12;
  M_Print(144-8*strlen(labels[i]),y,labels[i]);
  if(option==i)M_DrawArrowCursor(150,y);
  if(i>=S_COUNT)continue;
  int v=settings[i];
  if(i==S_RES){
   unsigned want=desiredMode();
   M_Print(168,y,va("%s%ux%u %s",v?"":"BIOS ",want>>16,want&65535,aspectNames[aspectOf(want)]));
  }else if(maxs_ui[i]==1)M_DrawCheckbox(168,y,v);
  else M_DrawSlider(176,y,(float)(v-mins[i])/(maxs_ui[i]-mins[i]),
       va("%d",i==S_VOLUME?v*10:i==S_FOV?70+5*v:i==S_TURN?20*v:v));
 }
 centered(182,option==S_RES?va("Active %dx%d   Enter for all modes",videoW,videoH):"Left / Right to adjust");
}
static void options_key(int k){
 if(picking){mode_key(k);return;}
 if(k==K_ESCAPE){write_settings();M_Menu_Main_f();return;}
 if(k==K_UPARROW||k==K_DOWNARROW){
  option=(option+NUM_OPTIONS+(k==K_UPARROW?-1:1))%NUM_OPTIONS;
  M_ThrottledSound("misc/menu1.wav");return;
 }
 if(k!=K_ENTER&&k!=K_LEFTARROW&&k!=K_RIGHTARROW)return;
 if(option==CONTROL){m_state=m_keys;return;}
 if(option==RESTORE){prompt=RESET;return;}
 byte *v=&settings[option];
 if(option==S_RES){
  locateMode(*v);
  if(k==K_ENTER){picking=1;return;}
  // Quick cycling follows the same column order as the full picker.
  int index=0;
  do{
   if(k==K_LEFTARROW){
    if(row<0){column=2;row=modeRows(2)-1;}
    else if(row>0||column==0)row--;
    else {column--;row=modeRows(column)-1;}
   }else{
    if(row<0)column=0;
    if(++row==modeRows(column)){column=(column+1)%3;row=column?0:-1;}
   }
   index=chosenMode();
  }while(index&&!fitsMode(modes[index]));
  applyMode(index);return;
 }else if(maxs_ui[option]==1)*v=!*v;
 else *v=CLAMP(mins[option],(int)*v+(k==K_LEFTARROW?-1:1),maxs_ui[option]);
 if(option==S_BRIGHT||option==S_FOV)setPalette();
 M_ThrottledSound("misc/menu3.wav");
}
static void controls_draw(void){
 static const char*const lines[]={
 "Move             W A S D","Look             Mouse / arrows",
 "Attack           Mouse 1 / Ctrl","Jump             Space","Run / walk       Shift",
 "Weapon           1 - 8","FPS counter      -","Save / load      F2 / F3",
 "Quicksave        F6","Quickload        F9","Benchmark        F8",
 "Menu / back      Esc","Release monitor  Shift + Esc"};
 title("gfx/ttl_cstm.lmp");
 for(int i=0;i<sizeof lines/sizeof *lines;i++)M_Print(60,39+i*11,lines[i]);
}
#ifndef OASM_PRIVATE
static const char*const map_names[]={
#include "oasm_maps.h"
};
enum { MAPS=sizeof map_names/sizeof *map_names };
#endif
static void maps_draw(void){
 title("gfx/ttl_sgl.lmp");centered(30,"Level select");
 int first=CLAMP(0,level_idx-7,q_max(0,MAPS-15));
 for(int i=first;i<MAPS&&i<first+15;i++){
  int y=48+(i-first)*9;
  if(i==level_idx)M_DrawArrowCursor(82,y);
  M_Print(96,y,va("%02d   %s",i+1,map_names[i]));
 }
}
static void skill_draw(void){
 title("gfx/p_skill.lmp");M_Print(72,32,map_names[level_idx]);
 M_DrawTransPic(72,48,Draw_CachePic("gfx/skillmenu.lmp"));
 M_DrawQuakeCursor(54,48+difficulty*20);
}
static void dialog_draw(void){
 static const char*const question[]={"","Overwrite this saved game?","Start a new game?","Start this level?","Replace your quicksave?","Load your quicksave?","","Reset options to defaults?"};
 if(prompt==LEAVE){
  M_DrawTextBox(56,72,24,4);
  for(int i=0;i<4;i++)M_Print(64,80+8*i,quitMessage[msgNumber*4+i]);
 }else{
  M_DrawTextBox(32,72,30,4);centered(80,question[prompt]);centered(100,"Y / N");
 }
}
static void confirm_action(void){
 enum Prompt p=prompt;prompt=NONE;
 switch(p){
 case NEW_GAME:case START_MAP:
  sv.active=false;
  Cvar_SetValue("skill",p==START_MAP?difficulty:1);
  start(p==START_MAP?map_names[level_idx]:FIRST_MAP);m_state=m_none;break;
 case OVERWRITE:if(save_slot(load_cursor))m_state=m_none;break;
 case QUICK_SAVE:if(save_slot(QUICK))m_state=m_none;break;
 case QUICK_LOAD:if(load_slot(QUICK))m_state=m_none;break;
 case LEAVE:quit=1;break;
 case RESET:memcpy(settings,defaults,S_COUNT);restoreVideo();break;
 default:break;
 }
}
static void menu_input(int sc,int value){
 if(!paused){
  paused=1;changed=1;art_ready=0;buttons=held;mouse_y=0;held=dx=dy=imp=0;
  *feedback=0;prompt=NONE;m_singleplayer_showlevels=true;
  M_Menu_Main_f();
  if(sc==60)M_Menu_Save_f();
  if(sc==61)M_Menu_Load_f();
  if(sc==64){
   Bank b;
   if(newest(QUICK,&b)>=0)prompt=QUICK_SAVE;
   else if(save_slot(QUICK))m_state=m_none;
  }
  if(sc==67)prompt=QUICK_LOAD;
 }else{
  int k=0;
  switch(sc){
  case 1:case 14:k=K_ESCAPE;break;
  case 28:case 156:k=K_ENTER;break;
  case 200:k=K_UPARROW;break;case 208:k=K_DOWNARROW;break;
  case 203:k=K_LEFTARROW;break;case 205:k=K_RIGHTARROW;break;
  case 253:
   mouse_y-=(short)value;
   if(abs(mouse_y)<24)return;
   k=mouse_y<0?K_UPARROW:K_DOWNARROW;mouse_y=0;break;
  case 255:{
   int press=value&~buttons;buttons=value;
   if(press&16384)k=K_ESCAPE;else if(press&128)k=K_ENTER;else return;
   break;
  }
  case 21:k='y';break;case 49:k='n';break;
  case 16:k='q';break;case 25:case 197:k='p';break;
  default:return;
  }
  changed=1;*feedback=0;
  if(prompt){
   if(k=='y')confirm_action();
   else if(k=='n'||k==K_ESCAPE)prompt=NONE;
  }else if(k=='p')m_state=m_none;
  else switch(m_state){
  case m_main:if(k=='q')M_Menu_Quit_f();else M_Main_Key(k);break;
  case m_singleplayer:M_SinglePlayer_Key(k);break;
  case m_load:case m_save:
   if(k==K_LEFTARROW||k==K_RIGHTARROW)scan_drive(k==K_LEFTARROW?-1:1);
   else if(m_state==m_load)M_Load_Key(k);else M_Save_Key(k);
   break;
  case m_options:options_key(k);break;
  case m_keys:if(k==K_ESCAPE||k==K_ENTER)m_state=m_options;break;
  case m_help:M_Help_Key(k);break;
  case m_maps:
   if(k==K_ESCAPE)M_Menu_SinglePlayer_f();
   if(k==K_ENTER){difficulty=current_skill;m_state=m_skill;}
   if(k==K_DOWNARROW||k==K_UPARROW)level_idx=(level_idx+MAPS+(k==K_UPARROW?-1:1))%MAPS;
   break;
  case m_skill:
   if(k==K_ESCAPE)m_state=m_maps;
   if(k==K_ENTER)prompt=START_MAP;
   if(k==K_DOWNARROW||k==K_UPARROW)difficulty=(difficulty+(k==K_UPARROW?3:1))%4;
   break;
  default:break;
  }
 }
 if(m_state==m_none){
  write_settings();
  if(*feedback)OASM_Print(feedback);
  key_dest=key_game;paused=0;redraw=1;
  held=buttons&~(128|16384);dx=dy=imp=0;
 }
}
static void menu_render(void){
 unsigned now=ioc_request(13,21,0,0);
 if(!changed&&now-last_draw<95)return;
 changed=0;last_draw=now;menu_clock=now*.001;
 unpack_menu();
 const byte *background=(byte*)Draw_CachePic("gfx/conback.lmp")+8;
 memset(SCRATCH,0,CANVAS);
 for(int i=0;i<64000;i++)SCRATCH[6400+i]=frame.light[256*38+background[i]];
 switch(m_state){
 case m_main:M_Main_Draw();centered(178,"Esc to resume");break;
 case m_singleplayer:M_SinglePlayer_Draw();break;
 case m_options:options_draw();break;
 case m_keys:controls_draw();break;
 case m_load:M_Load_Draw();break;
 case m_save:M_Save_Draw();break;
 case m_maps:maps_draw();break;
 case m_skill:skill_draw();break;
 case m_help:M_Help_Draw();break;
 default:break;
 }
 if(prompt){
  dialog_draw();
 }
 if(m_state==m_load||m_state==m_save){
  centered(200,fd_label);
  if(!*feedback)centered(-13,"Left / Right to change drive");
 }
 if(*feedback)centered(211,va("%.39s",feedback));
 if(m_entersound){M_ThrottledSound("misc/menu2.wav");m_entersound=false;}
 int ok=gpuScene?ioc_request(13,53,(uintptr_t)SCRATCH,CANVAS):gfx_upload(0,SCRATCH,CANVAS);
 if(ok==-2)restoreVideo();
 if(ok!=1||!gfx_present())changed=1;
}
