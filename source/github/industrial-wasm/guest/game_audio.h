#pragma once
#include <math.h>
#include <stdint.h>
// Guest device 8, command 90. Tags refer only to locally packaged effects.
static void game_effect(char game,const char *name,float dx,float dy,float yaw,float gain,float range){
 if(!(gain>0)||!name)return;
 float dist=sqrtf(dx*dx+dy*dy);
 if(range>0)gain*=fminf(1.f,(range-dist)/(range*.85f));
 if(!(gain>0))return;
 uint32_t tag=(2166136261u^game)*16777619u;
 for(;*name;name++){unsigned c=(unsigned char)*name;if(c>='A'&&c<='Z')c+=32;tag=(tag^c)*16777619u;}
 float angle=dist>.01f?yaw-atan2f(dy,dx):0;
 uint32_t pos=(uint8_t)(int)(127*sinf(angle))|((uint32_t)(uint8_t)(int)(127*cosf(angle))<<8);
 ioc_request(8,90,tag,pos|((uint32_t)(255*fminf(1.f,gain))<<16));
}
