// OASM indexed shader command encoder, 2026-12-23.
#include <stdint.h>
#include <string.h>
#include "doomdef.h"
#include "v_video.h"
#include "industrial.h"

typedef struct {int next,dst,n,src,light,u,v,du,dv;} Run;
extern byte *shaderData;
extern unsigned shaderBytes;
#ifdef OASM_VERIFY
static byte expected[64000],before[64000];
extern void I_Error(char *,...);
#endif
static int used=8,count,enabled;
typedef struct {const byte *base;int size,offset;} Ref;
static Ref cache[1024];
static int resource(const byte *ptr,int size){
    Ref *r=&cache[((uintptr_t)ptr>>2)&1023];
    if(r->base!=ptr || r->size!=size){
        *r=(Ref){ptr,size,used};
        memcpy(shaderData+used,ptr,size);
        used+=size;
    }
    return r->offset;
}
void OASM_ShaderInit(void){
    enabled=ioc_request(13,46,0,0)==1;
}
void OASM_Flush(void){
    if(!count)return;
#ifdef OASM_VERIFY
    memcpy(expected,screens[0],64000);
    memcpy(screens[0],before,64000);
#endif
    ((uint32_t*)shaderData)[0]=(uintptr_t)screens[0];((uint32_t*)shaderData)[1]=count;
    int ok=ioc_request(13,46,(uintptr_t)shaderData,used);
    if(!ok){
        ioc_request(8,20,0,0);
        ok=ioc_request(13,46,(uintptr_t)shaderData,used);
    }
    // An unsupported or oversized list is replayed in submission order.
    if(ok!=1){
        int pos=8;
        for(int i=0;i<count;i++){
            Run r;memcpy(&r,shaderData+pos,sizeof r);pos=r.next;
            int col=r.n<0;
            for(int j=0;j<(col?-r.n:r.n);j++){
                int spot=col?((r.u>>16)&127):(((r.v>>10)&4032)|((r.u>>16)&63));
                screens[0][r.dst]=shaderData[r.light+shaderData[r.src+spot]];
                r.u+=r.du;r.v+=r.dv;r.dst+=col?320:1;
            }
        }
    }
#ifdef OASM_VERIFY
    if(ok!=1 || memcmp(expected,screens[0],64000))I_Error("Shader verification failed");
#endif
    count=0;used=8;memset(cache,0,sizeof cache);
}
int OASM_Run(byte *dst,int n,byte *src,byte *light,int u,int v,int du,int dv){
    if(!enabled || !n)return 0;
    int size=n<0?128:4096;
    if(used+sizeof(Run)+size+256>shaderBytes || count>=4096)OASM_Flush();
#ifdef OASM_VERIFY
    if(!count)memcpy(before,screens[0],64000);
#endif
    int pos=used;used+=sizeof(Run);
    int tex=resource(src,size);
    int lut=resource(light,256);
    Run r={used,dst-screens[0],n,tex,lut,u,v,du,dv};
    memcpy(shaderData+pos,&r,sizeof r);count++;
#ifdef OASM_VERIFY
    return 0; // Also execute the original C loop as the reference.
#else
    return 1;
#endif
}
