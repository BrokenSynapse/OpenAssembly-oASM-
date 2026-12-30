// Device 13:51 uploads immutable buffers, 52 draws an indexed scene, 53 blits UI.
// Buffer 0 is the palette colormap and font, 16*model+lump is brush geometry,
// 8192+model is a mesh. Pose bytes travel with each animated instance.
typedef struct {
 int instances,flags;
 char hud[80],hint[80];
 vec3_t eye,right,up,forward;
 float focus;
 int leaves;
} Scene;
typedef struct {
 int model,vertices;
 vec3_t origin;
 float yaw;
 int first,count;
} Instance;
_Static_assert(sizeof(Scene)==224&&sizeof(Instance)==32,"scene ABI");
static int gpuScene,resident,sceneError;
static byte uploaded[MAX_MODELS];
static unsigned drawBytes;
static Scene *packet(void){return (Scene*)frame.t;}
static int submitGpu(int op,void *data,unsigned size){
 for(;;){
  int result=ioc_request(13,op,(uintptr_t)data,size);
  if(op==52&&result==2)continue; // More work, still within this tick's GPU budget.
  if(result)return result;
  ioc_request(8,20,0,0);
 }
}
static void resetScene(void){
 if(gpuScene)ioc_request(13,51,0,1);
 resident=sceneError=0;
 memset(uploaded,0,sizeof uploaded);
}
static void uploadBuffer(int key,const void *data,unsigned size){
 for(unsigned at=0;!sceneError&&at<size;){
  unsigned n=q_min(65536u,size-at);
  unsigned d[]={key,size,at,(uintptr_t)data+at,n};
  int result=submitGpu(51,d,sizeof d);
  if(result!=1){sceneError=result;return;}
  at+=n;
 }
}
static void uploadBrush(int id){
 if(uploaded[id])return;
 byte *b=raw[id];
 const int lumps[]={1,2,3,6,7,8,12,13,10,11};
 for(int i=0;i<(id==1?10:8);i++){
  int k=lumps[i];
  uploadBuffer(16*id+k,L(k),((dheader_t*)b)->lumps[k].filelen);
 }
 uploaded[id]=!sceneError;
}
static byte *beginScene(void){
 if(!uploaded[1]){
  uploadBuffer(0,frame.light,32768);
  uploadBrush(1);
 }
 byte *vis=Mod_LeafPVS(Mod_PointInLeaf(eye,worlds),worlds);
 Scene *s=packet();
 s->instances=0;s->flags=*(int*)raw[1]==BSP2VERSION_BSP2;
#ifdef OASM_APC
 s->flags|=2;
#endif
 VectorCopy(eye,s->eye);VectorCopy(rt,s->right);VectorCopy(up,s->up);VectorCopy(fw,s->forward);
 s->focus=focus;s->leaves=worlds->numleafs;
 unsigned len=(s->leaves+7)/8;
 memcpy(s+1,vis,len);
 drawBytes=sizeof(Scene)+((len+3)&~3u);
 return vis;
}
static void addInstance(int id,int n,vec3_t pos,float yaw,int first,int count,const byte *vertices){
 unsigned bytes=sizeof(Instance)+4*n;
 if(drawBytes+bytes>sizeof frame.t){sceneError=-4;return;}
 Instance *i=(Instance*)((byte*)packet()+drawBytes);
 *i=(Instance){id,n,{pos[0],pos[1],pos[2]},yaw,first,count};
 if(n)memcpy(i+1,vertices,4*n);
 drawBytes+=bytes;packet()->instances++;
}
static void drawModel(int id,int pose,vec3_t pos,float yaw,int gun){
 if(sceneError||id<=0||id>=MAX_MODELS)return;
 if(!models[id]){
  byte*b=raw[id];
  if(!b&&sv.model_precache[id]&&*sv.model_precache[id]=='*'){
   dmodel_t*d=worlds->submodels+atoi(sv.model_precache[id]+1);
   addInstance(1,0,pos,yaw,d->firstface,d->numfaces,NULL);
  }else if(b&&*(int*)b==29){
   dmodel_t*d=(void*)L(LUMP_MODELS);
   uploadBrush(id);
   addInstance(id,0,pos,yaw,0,d->numfaces,NULL);
  }
  return;
 }
 if(!gun){
  V a=view(pos,0,0);
  if(a.z< -96||fabsf(a.x)>q_max(1.f,videoW*.75f/videoH)*a.z+144||fabsf(a.y)>a.z+144)return;
 }
 byte*b=pageFor(id,0);
 mdl_t*m=(void*)b;
 int n=m->numverts;
 if(m->ident!=0x4f504449||n<=0||n>1024)return;
 stvert_t*st=(void*)((byte*)(m+1)+4096);
 dtriangle_t*t=(void*)(st+n);
 unsigned*index=(unsigned*)(t+m->numtris);
 if(!uploaded[id]){
  uploadBuffer(8192+id,b,(byte*)index-b);
  uploaded[id]=!sceneError;
 }
 if(pose<0||pose>=m->numframes)pose=0;
 unsigned page=index[2*pose],offset=index[2*pose+1];
 byte*s=pageFor(id,page)+offset;
 int group=*(int*)s;s+=4;int count=1;
 if(group){count=*(int*)s;s+=12+count*4;}
 s+=(24+n*4)*((int)(realtime*10)%count)+24;
 addInstance(-id,n,pos,yaw,gun,0,s);
}
static int submitScene(void){
 if(sceneError)return sceneError;
 memcpy(packet()->hud,frame.hud,80);memcpy(packet()->hint,frame.hint,80);
 return submitGpu(52,packet(),drawBytes);
}
