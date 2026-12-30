// Indexed texture atlas and triangle stream. GPU clips and rasterizes in view space.
typedef struct {float x,y,z,u,v;} V;
typedef struct {int material;V a,b,c;} Tri;
static struct {int count,skins;char hud[80],hint[80];byte light[16384],font[16384];Tri t[12000];byte space[96*4096];} frame;
static byte *textures[256],seen[16384];
static vec3_t eye,fw,rt,up;
static int atlasKey(byte*b,int w,int h,byte*key){
 for(int i=0;i<frame.skins;i++)if(textures[i]==key)return i;
 if(frame.skins>=96)return 0;
 int id=frame.skins++;textures[id]=key;
 byte*d=frame.space+id*4096;
#ifdef OASM_APC
 memcpy(d,b,4096);
#else
 if(w==64&&h==64)memcpy(d,b,4096);
 else for(int y=0;y<64;y++)for(int x=0;x<64;x++)*d++=b[(y*h/64)*w+x*w/64];
#endif
 return id;
}
static V view(vec3_t pos,float u,float v){
 vec3_t p;VectorSubtract(pos,eye,p);
 return (V){DotProduct(p,rt)*focus,-DotProduct(p,up)*focus,DotProduct(p,fw),u,v};
}
static int videoW=320,videoH=240;
static int clip(V a){float hor=q_max(1.f,videoW*.75f/videoH);return (a.z<1)|((a.x < -hor*a.z)<<1)|((a.x>hor*a.z)<<2)|((a.y<-.75f*a.z)<<3)|((a.y>.75f*a.z)<<4);}
static void tri(int m,V a,V b,V c){
 if(frame.count<12000&&!(clip(a)&clip(b)&clip(c)))frame.t[frame.count++]=(Tri){m,a,b,c};
}
#define L(i) (b+((dheader_t*)b)->lumps[i].fileofs)
static void face(byte*b,int f,vec3_t off){
 int wide=*(int*)b==BSP2VERSION_BSP2;
 dlface_t temp,*d;
 if(wide)d=(dlface_t*)L(LUMP_FACES)+f;
 else{
  dsface_t*q=(dsface_t*)L(LUMP_FACES)+f;
  temp=(dlface_t){(unsigned short)q->planenum,q->side,q->firstedge,q->numedges,q->texinfo,{0},q->lightofs};d=&temp;
 }
 dplane_t*p=(dplane_t*)L(LUMP_PLANES)+d->planenum;
 if((DotProduct(eye,p->normal)-DotProduct(off,p->normal)<p->dist)!=!!d->side)return;
 texinfo_t*t=(texinfo_t*)L(LUMP_TEXINFO)+(unsigned short)d->texinfo;
 int*tex=(int*)L(LUMP_TEXTURES);
 if(t->miptex<0||t->miptex>=*tex||tex[t->miptex+1]<0)return;
 miptex_t*mt=(void*)((byte*)tex+tex[t->miptex+1]);int w=mt->width,h=mt->height;
 if(!w||!h||!mt->offsets[0])return;
 int light=d->lightofs<0?0:CLAMP(0,42-L(LUMP_LIGHTING)[d->lightofs]/3,40);
 int material=-1;V a,last;
 for(int j=0;j<d->numedges;j++){
 int e=((int*)L(LUMP_SURFEDGES))[d->firstedge+j];
 int idx=wide?((dledge_t*)L(LUMP_EDGES))[abs(e)].v[e<0]:((dsedge_t*)L(LUMP_EDGES))[abs(e)].v[e<0];
 float*x=((float*)L(LUMP_VERTEXES))+3*idx;vec3_t pos;VectorAdd(x,off,pos);
 V v=view(pos,(DotProduct(x,t->vecs[0])+t->vecs[0][3])*64/w,(DotProduct(x,t->vecs[1])+t->vecs[1][3])*64/h);
 if(!j)a=v;
 if(j>=2&&!(clip(a)&clip(last)&clip(v))){
 if(material<0)material=atlasKey((byte*)mt+mt->offsets[0],w,h,(byte*)mt)|(light<<8);
 tri(material,a,last,v);
 }
 last=v;
 }
}
static byte*world(void){
 byte*b=raw[1];byte*vis=Mod_LeafPVS(Mod_PointInLeaf(eye,worlds),worlds);
 int wide=*(int*)b==BSP2VERSION_BSP2;
 dsleaf_t*leaves=(void*)L(LUMP_LEAFS);unsigned short*marks=(void*)L(LUMP_MARKSURFACES);
 memset(seen,0,sizeof seen);
 for(int i=0;i<worlds->numleafs;i++)if(vis[i>>3]&(1<<(i&7))){
 dsleaf_t*d=leaves+i+1;
 dl2leaf_t*q=(dl2leaf_t*)leaves+i+1;
 int count=wide?q->nummarksurfaces:d->nummarksurfaces;
 for(int j=0;j<count;j++){unsigned f=wide?((unsigned*)marks)[q->firstmarksurface+j]:marks[d->firstmarksurface+j];if(f<8*sizeof seen&&!(seen[f>>3]&(1<<(f&7)))){seen[f>>3]|=1<<(f&7);face(b,f,vec3_origin);}}
 }
 return vis;
}
static void model(int id,int pose,vec3_t pos,float yaw,int gun){
 if(id<=0||id>=MAX_MODELS)return;
 if(!gun&&models[id]){V a=view(pos,0,0);if(a.z< -96||fabsf(a.x)>q_max(1.f,videoW*.75f/videoH)*a.z+144||fabsf(a.y)>a.z+144)return;}
 byte*b=models[id]?pageFor(id,0):raw[id];
 if(!b&&sv.model_precache[id]&&*sv.model_precache[id]=='*'){
 dmodel_t*d=worlds->submodels+atoi(sv.model_precache[id]+1);
 for(int i=0;i<d->numfaces;i++)face(raw[1],i+d->firstface,pos);
 return;
 }
 if(!b)return;
 if(*(int*)b==29){dmodel_t*d=(void*)L(LUMP_MODELS);for(int i=0;i<d->numfaces;i++)face(b,i,pos);return;}
 mdl_t*m=(void*)b;
 if(m->ident!=0x4f504449||m->numverts>1024)return;
 if(!gun){V center=view(pos,0,0);if(center.z< -96||fabsf(center.x)>q_max(1.f,videoW*.75f/videoH)*center.z+144||fabsf(center.y)>center.z+144)return;}
 int w=m->skinwidth,h=m->skinheight,n=m->numverts;
 byte*skin=(byte*)(m+1);
 stvert_t*st=(void*)(skin+4096);dtriangle_t*t=(void*)(st+n);
 if(pose<0||pose>=m->numframes)pose=0;
 unsigned*idx=(unsigned*)(t+m->numtris)+2*pose;
 byte*s=pageFor(id,idx[0])+idx[1];
 int group=*(int*)s;s+=4;int count=1;
 if(group){count=*(int*)s;s+=12+count*4;}
 s+=(24+n*4)*((int)(realtime*10)%count)+24;
 static V verts[1024];
 float co=cosf(yaw*.017453293f),si=sinf(yaw*.017453293f);
 for(int j=0;j<n;j++){
 vec3_t q,r;for(int k=0;k<3;k++)q[k]=s[j*4+k]*m->scale[k]+m->scale_origin[k];
 r[0]=pos[0]+q[0]*co-q[1]*si;r[1]=pos[1]+q[0]*si+q[1]*co;r[2]=pos[2]+q[2];
 V a=gun?(V){-q[1],-q[2]+1,q[0]}:view(r,0,0);
 a.u=st[j].s*64.f/w;a.v=st[j].t*64.f/h;verts[j]=a;
 }
 int mat=atlasKey(skin,64,64,(byte*)models[id])|(gun?65536:0);
 for(int j=0;j<m->numtris;j++,t++){
 V v[3];for(int k=0;k<3;k++){int ix=t->vertindex[k];v[k]=verts[ix];if(!t->facesfront&&st[ix].onseam)v[k].u+=32;}
 // Directional light from upper left, using the actual face normal.
 int a=t->vertindex[0]*4,b0=t->vertindex[1]*4,c=t->vertindex[2]*4;
 vec3_t l,r,norm;
 for(int k=0;k<3;k++){l[k]=s[b0+k]-s[a+k];r[k]=s[c+k]-s[a+k];}
 CrossProduct(l,r,norm);
 float len=sqrtf(DotProduct(norm,norm));
 int shade=len>0?15+(int)((norm[2]*10+norm[1]*5)/len):15;
 tri(mat|(shade<<8),v[0],v[1],v[2]);
 }
}
#include "oasm_gpu.h"
#define MODE(w,h) (((unsigned)(w)<<16)|(h))
// Stable settings IDs. New modes append here, independent of menu order.
static const unsigned modes[]={
 0,MODE(320,240),MODE(480,360),MODE(640,480),MODE(800,600),MODE(960,720),
 MODE(480,270),MODE(640,360),MODE(800,450),MODE(960,540),MODE(1120,630),MODE(1280,720),
 MODE(480,300),MODE(640,400),MODE(800,500),MODE(960,600),MODE(1120,700),
 MODE(512,384),MODE(1024,768),MODE(1120,840),MODE(1152,864),MODE(1280,960),MODE(1280,800)
};
enum { MODE_COUNT=sizeof modes/sizeof *modes };
static const char *const aspectNames[]={"4:3","16:9","16:10"};
static const byte modeGrid[][10]={
 {1,2,17,3,4,5,18,19,20,21},
 {6,7,8,9,10,11},
 {12,13,14,15,16,22}
};
static int modeRows(int column){
 int n=0;
 while(n<10&&modeGrid[column][n])n++;
 return n;
}
static int aspectOf(unsigned m){
 unsigned w=m>>16,h=m&65535;
 return w*3==h*4?0:w*9==h*16?1:2;
}
static unsigned videoLimit,videoBytes;
static unsigned biosMode(void){
 unsigned m=gfx_preferred();
 return (m>>16)>=320&&(m>>16)<=1280&&(m&65535)>=240&&(m&65535)<=960?m:modes[1];
}
static unsigned desiredMode(void){
 return settings[S_RES]?modes[settings[S_RES]]:biosMode();
}
static unsigned rgb[256];
static void setPalette(void){
 focus=1.f/tanf((70+5*settings[S_FOV])*0.00872664626f);
 for(int i=0;i<256;i++){
  int color=0;
  for(int shift=0;shift<=16;shift+=8){
   int channel=((rgb[i]>>shift)&255)*(16+settings[S_BRIGHT])/20;
   color|=q_min(255,channel)<<shift;
  }
  gfx_palette(i,color);
 }
}
static int fitsMode(unsigned m){
 unsigned w=m>>16,h=m&65535;
 return w<=(videoLimit>>16)&&h<=(videoLimit&65535)&&6*w*h+2048+32768<=videoBytes;
}
static int useMode(unsigned m){
 int w=m>>16,h=m&65535;
 // Two indexed scanouts and one 32-bit depth buffer.
 if(!fitsMode(m)||!gfx_mode(w,h,1))return 0;
 videoW=w;videoH=h;setPalette();return 1;
}
static int smallerMode(int w,int h){
 int col=aspectOf(MODE(w,h));
 for(int row=modeRows(col)-1;row>=0;row--){
  unsigned m=modes[modeGrid[col][row]];
  if((m>>16)<w&&useMode(m))return 1;
 }
 return w>320&&useMode(modes[1]);
}
static void restoreVideo(void){
 gpuScene=ioc_request(13,51,0,0)==0x4f475031;
 videoLimit=gpuScene?ioc_request(13,10,0,0):modes[1];
 if((videoLimit>>16)>1280||(videoLimit>>16)<320)videoLimit=MODE(1280,720); // original scene ABI
 videoBytes=gfx_vram();
 resetScene();resident=gpuScene;
 unsigned want=gpuScene?desiredMode():modes[1];
 if(!useMode(want)&&!smallerMode(want>>16,want&65535))Sys_Error("Need 320x240 indexed GPU mode");
}
static void graphics(void){
 byte*pal=COM_LoadHunkFile("gfx/palette.lmp",NULL);
 memcpy(frame.light,COM_LoadHunkFile("gfx/colormap.lmp",NULL),16384);
 byte*wad=COM_LoadHunkFile("gfx.wad",NULL);
 for(int i=0;i<((int*)wad)[1];i++){byte*d=wad+((int*)wad)[2]+32*i;if(!q_strcasecmp((char*)d+16,"conchars"))memcpy(frame.font,wad+*(int*)d,16384);}
 for(int i=0;i<256;i++,pal+=3)rgb[i]=pal[0]*65536+pal[1]*256+pal[2];
 restoreVideo();
}
// Match SV_WriteEntitiesToClient. QuakeC clears model on pickup but can
// retain modelindex for the entire lifetime of the hidden entity.
static int drawable(edict_t *e){
 return !e->free && e->v.modelindex && PR_GetString(e->v.model)[0];
}
static void draw(void){
 entvars_t*v=&sv_player->v;
 VectorAdd(v->origin,v->view_ofs,eye);vec3_t angles;VectorAdd(v->v_angle,v->punchangle,angles);if(shot>=0){
  const Camera*c=route+shot/SWEEP;
  VectorSet(eye,c->x*.125f,c->y*.125f,c->z*.125f+22);
  VectorSet(angles,c->pitch*(360.f/65536),c->yaw*(360.f/65536)+(shot%SWEEP)*(360.f/SWEEP),c->roll*(360.f/65536));
 }
 AngleVectors(angles,fw,rt,up);
 int retried=0;
retry:
 frame.skins=frame.count=0;
 byte*vis=resident?beginScene():world();
 for(int i=2;i<qcvm->num_edicts;i++){edict_t*e=EDICT_NUM(i);if(!drawable(e))continue;
 int visible=e->num_leafs==0||e->num_leafs==MAX_ENT_LEAFS;
 for(int j=0;!visible&&j<e->num_leafs;j++){
 int l=e->leafnums[j];if(l>=0&&l<worlds->numleafs)visible=vis[l>>3]&(1<<(l&7));
 }
 if(visible)(resident?drawModel:model)(e->v.modelindex,e->v.frame,e->v.origin,e->v.angles[1],0);}
 if(shot<0&&settings[S_WEAPON]&&v->health>0&&v->weaponmodel)(resident?drawModel:model)(SV_ModelIndex(PR_GetString(v->weaponmodel)),v->weaponframe,eye,0,1);
 snprintf(frame.hud,80,"HP %3d    ARM %3d    AMMO %3d   %s",(int)v->health,(int)v->armorvalue,(int)v->currentammo,sv.name);
 if(showfps)snprintf(frame.hud+29,12," %3d FPS",fps);
 q_strlcpy(frame.hint,v->health<=0?"ENTER TO RESTART":until>realtime?message:"",80);
 if(v->health>0&&!paused&&(healUntil>realtime||hurtUntil>realtime)){
  char hp[40]={0};
  if(healUntil>realtime)snprintf(hp,sizeof hp,"+%d HP  ",gained);
  if(hurtUntil>realtime)snprintf(hp+strlen(hp),sizeof hp-strlen(hp),"-%d HP",lost);
  snprintf(frame.hint,sizeof frame.hint,"%s\n%s",hp,until>realtime?message:"");
 }
 #ifdef OASM_PRIVATE
 #define PAN_LEVEL "START"
 #else
 #define PAN_LEVEL "DEMO1"
 #endif
 if(confirmDemo){
  q_strlcpy(frame.hint,"F8 " PAN_LEVEL " PAN TEST ENDS THIS GAME\nENTER START   ESC CANCEL",80);
 }else if(results){
  unsigned tenths=elapsed?(measured*10000u+elapsed/2)/elapsed:0;
  snprintf(frame.hint,80,PAN_LEVEL " %s  %u FRAMES  %u.%03u S\n%u.%u FPS AVERAGE  /  %s",
   measured==NFRAMES?"PAN":"ABORTED",measured,elapsed/1000,elapsed%1000,tenths/10,tenths%10,DEMO_MAP);
  q_strlcpy(frame.hud,"F8 REPEAT   ENTER NEW GAME   Q EXIT",80);
 }else if(shot>=0){
  snprintf(frame.hud,80,PAN_LEVEL " PAN  %d/%d   ESC STOP",shot+1,NFRAMES);frame.hint[0]=0;
 }
 int result,size=0;
 if(resident){
  result=submitScene();
  if(result==-8&&!retried++){resetScene();resident=1;goto retry;}
  if(result==-4){
   // Keep the selected pixel size and stream visible triangles on small cards.
   resetScene();goto retry;
  }
 }else{
 byte*end=(byte*)(frame.t+frame.count);memmove(end,frame.space,4096*frame.skins);
 size=end-(byte*)&frame+4096*frame.skins;
 result=submitGpu(48,&frame,size);
 if(result==-4&&smallerMode(videoW,videoH))goto retry;
 }
 if(result==-2&&!retried++){restoreVideo();goto retry;}
 if(result==-1)Sys_Error("Ironwail: GPU shader unavailable");
 if(result==-2)Sys_Error("Ironwail: indexed mode lost");
 if(result==-3)Sys_Error("Ironwail: invalid triangle packet range");
 if(result==-4)Sys_Error("VRAM: need %d KiB, have %d KiB",(size+6*videoW*videoH+2048+1023)/1024,gfx_vram()/1024);
 if(result==-5)Sys_Error("Ironwail: guest frame transfer failed");
 if(result==-6)Sys_Error("Ironwail: invalid triangle packet layout");
 if(result==-7)Sys_Error("Ironwail: invalid texture reference");
 if(result<0)Sys_Error("Ironwail: GPU error %d",result);
 static unsigned last,frames;
 if(result&&gfx_present())frames++;
 else if(shot>=0)Sys_Error("Benchmark presentation failed");
 unsigned now=ioc_request(13,21,0,0);
 if(now-last>=500){fps=frames*1000/(now-last);frames=0;last=now;}
}
