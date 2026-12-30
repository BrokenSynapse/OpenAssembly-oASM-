// Render history lives outside the saved game structs. Physics and demos use
// the original fixed-point positions and never see an intermediate pose.
#include <stdint.h>
#include <string.h>
#include "doomdef.h"
#include "p_local.h"
#include "doomstat.h"

typedef struct {mobj_t *id;fixed_t x,y,z;angle_t angle;} Pose;
static Pose actors[1024],camera;
static fixed_t gunX[NUMPSPRITES],gunY[NUMPSPRITES];
static struct {fixed_t floor,ceiling,realFloor,realCeiling;} heights[512];
static int active,heightCount;
static unsigned fraction;
static angle_t lateTurn;
extern angle_t oasm_mouse_turn, OASM_LateTurn(void);
static int slot(mobj_t *a){return (((uintptr_t)a>>3)*2654435761u)>>22;}
static fixed_t mix(fixed_t a,fixed_t b){
    return a+(((int64_t)b-a)*fraction>>16);
}
static angle_t turn(angle_t a,angle_t b){
    return a+(((int64_t)(int32_t)(b-a)*fraction)>>16);
}
static int near(fixed_t a,fixed_t b){
    return (int64_t)b-a<=64*FRACUNIT && (int64_t)a-b<=64*FRACUNIT;
}
void OASM_ResetHistory(void){active=0;}
void OASM_Snapshot(void){
    player_t *p=&players[displayplayer];
    active=leveltime>0 && p->mo!=NULL;
    if(!active)return;
    camera=(Pose){p->mo,p->mo->x,p->mo->y,p->viewz,p->mo->angle};
    // Mouse yaw was visible before this tic. Interpolate only the remainder
    // (e.g. keyboard turns), or the view would jump back on each tick.
    if(displayplayer==consoleplayer && !demoplayback && p->playerstate==PST_LIVE &&
       !p->mo->reactiontime && !(p->mo->flags&MF_JUSTATTACKED))
        camera.angle+=oasm_mouse_turn;
    for(int i=0;i<NUMPSPRITES;i++){
        gunX[i]=p->psprites[i].sx;gunY[i]=p->psprites[i].sy;
    }
    memset(actors,0,sizeof actors);
    for(thinker_t *t=thinkercap.next;t!=&thinkercap;t=t->next){
        if(t->function.acp1!=(actionf_p1)P_MobjThinker)continue;
        mobj_t *a=(mobj_t*)t;
        if(!(a->momx|a->momy|a->momz) && (a->flags&MF_NOBLOCKMAP))continue;
        int k=slot(a);
        for(int i=0;i<8;i++,k=(k+1)&1023)
            if(!actors[k].id){actors[k]=(Pose){a,a->x,a->y,a->z,a->angle};break;}
    }
    heightCount=numsectors<512?numsectors:512;
    for(int i=0;i<heightCount;i++){
        heights[i].floor=sectors[i].floorheight;
        heights[i].ceiling=sectors[i].ceilingheight;
    }
}
void OASM_BeginView(unsigned alpha){
    fraction=alpha;
    lateTurn=OASM_LateTurn();
    if(!active)return;
    for(int i=0;i<heightCount;i++){
        sector_t *s=sectors+i;
        heights[i].realFloor=s->floorheight;
        heights[i].realCeiling=s->ceilingheight;
        s->floorheight=mix(heights[i].floor,s->floorheight);
        s->ceilingheight=mix(heights[i].ceiling,s->ceilingheight);
    }
}
void OASM_EndView(void){
    if(!active)return;
    for(int i=0;i<heightCount;i++){
        sectors[i].floorheight=heights[i].realFloor;
        sectors[i].ceilingheight=heights[i].realCeiling;
    }
}
void OASM_View(player_t *p){
    if(!active || p->mo!=camera.id || !near(camera.x,viewx) || !near(camera.y,viewy) ||
       !near(camera.z,viewz) || p->mo->reactiontime)return;
    viewx=mix(camera.x,viewx);viewy=mix(camera.y,viewy);viewz=mix(camera.z,viewz);
    viewangle=turn(camera.angle,p->mo->angle)+(viewangle-p->mo->angle)+lateTurn;
}
void OASM_Weapon(pspdef_t *p,fixed_t *x,fixed_t *y){
    *x=p->sx;*y=p->sy;
    if(!active)return;
    for(int i=0;i<NUMPSPRITES;i++)if(p==&players[displayplayer].psprites[i]){
        *x=mix(gunX[i],*x);*y=mix(gunY[i],*y);break;
    }
}
void OASM_Sprite(mobj_t *a,fixed_t *x,fixed_t *y,fixed_t *z,angle_t *angle){
    *x=a->x;*y=a->y;*z=a->z;*angle=a->angle;
    if(!active)return;
    int k=slot(a);
    for(int i=0;i<8;i++,k=(k+1)&1023){
        Pose *p=actors+k;
        if(!p->id)return;
        if(p->id!=a)continue;
        if(near(p->x,*x)&&near(p->y,*y)&&near(p->z,*z)){
            *x=mix(p->x,*x);*y=mix(p->y,*y);*z=mix(p->z,*z);*angle=turn(p->angle,*angle);
        }
        return;
    }
}
