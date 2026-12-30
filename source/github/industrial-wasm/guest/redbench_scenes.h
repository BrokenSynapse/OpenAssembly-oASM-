/* Stage 0 is identical in the GPU and mixed runs. Coordinates are in 480x270 design units. */
static unsigned stalls[7],stage,start_ms;
static int retry(void){
    stalls[stage]++;
    barrier();
    return now()-start_ms<6000;
}
static unsigned xy(int x,int y){
    return point(x*(int)frame_width/480,y*(int)frame_height/270);
}
static int tri(int x,int y,int a,int b,int c,int d,int color){
    while(!gfx_triangle(xy(x,y),xy(a,b),xy(c,d),color))if(!retry())return 0;
    return 1;
}
static int box(unsigned x,unsigned y,unsigned w,unsigned h,unsigned color){
    unsigned l=x*frame_width/480,t=y*frame_height/270;
    if(!gfx_rect(l,t,(x+w)*frame_width/480-l,(y+h)*frame_height/270-t))return 0;
    while(!gfx_fill(color))if(!retry())return 0;
    return 1;
}
// Side-scrolling 16-bit landscape. Clip offscreen scenery before submission.
// Broad bands share edges. Only the silhouettes and glints overlap them.
#define RGB(c) ((((c)>>8)&0xf800)|(((c)>>5)&0x7e0)|(((c)>>3)&31))
static uint16_t spans[400][5];
static unsigned spanCount;
static int flush_spans(void){
    unsigned offset=0,bytes=spanCount*10;
    while(offset<bytes){
        int n=(int)ioc_request(13,41,(uintptr_t)spans+offset,bytes-offset);
        if(n<0 || (unsigned)n>bytes-offset)return 0;
        offset+=n;
        if(offset<bytes && !retry())return 0;
    }
    spanCount=0;return 1;
}
static int strip(int x,int y,int w,int h,unsigned color){
    if(x<0){w+=x;x=0;}
    if(x+w>480)w=480-x;
    if(w<=0 || h<=0)return 1;
    if(spanCount==400 && !flush_spans())return 0;
    uint16_t *p=spans[spanCount++];
    p[0]=x;p[1]=y;p[2]=w;p[3]=h;p[4]=color;
    return 1;
}
static int pine(int x,int foot,int h,unsigned c){
    int r=h/5+1;
    if(x+r<=0 || x-r>=480)return 1;
    int top=foot-h;
    if(!strip(x-h/42,top,1+2*(h/42),h,c))return 0;
    if(h>=32){
        // Sawtooth branch tiers with narrow tips. Keep the trunk exposed at the base.
        for(int dy=3;dy<h*9/10;dy+=3){
            int tier=dy*4%h;
            int b=1+r*(dy+3)*(h+tier)/(2*h*h);
            if(!strip(x-b,top+dy,2*b+1,3,c))return 0;
        }
        return 1;
    }
    for(int i=0;i<3;i++){
        int y=top+h*(1+3*i)/12,b=r*(i+2)/4;
        int d=h/13+1;
        if(!strip(x-b/3,y,1+2*(b/3),d,c) ||
           !strip(x-b*2/3,y+d,1+2*(b*2/3),d,c) ||
           !strip(x-b,y+2*d,1+2*b,d,c))return 0;
    }
    return 1;
}
static int vista(unsigned ms){
    spanCount=0;
    static const unsigned sky[]={RGB(0x232354),RGB(0x312962),RGB(0x41306e),RGB(0x55387b),
        RGB(0x693c83),RGB(0x814489),RGB(0x994a8a),RGB(0xad508a),RGB(0xc35586),
        RGB(0xd95e82),RGB(0xeb6c7b),RGB(0xf87b72),RGB(0xff916c),RGB(0xffa66d),
        RGB(0xffbb76),RGB(0xffcc80),RGB(0xffdb91),RGB(0xffe9ab)};
    for(int j=0;j<18;j++)if(!strip(0,j*7,480,7,sky[j]))return 0;
    for(int j=-10;j<=10;j++){
        int w=(int)__builtin_sqrtf(1024.f-9.f*j*j);
        if(!strip(322-w,81+3*j,2*w,j<3?3:2,j<2?RGB(0xfff7be):RGB(0xffdf86)))return 0;
    }
    for(int i=0;i<6;i++){
        int x=(i*103+127-(int)ms/100)%620-107,y=34+(i*37)%61;
        if(!strip(x,y,84,2,RGB(0xffa299)) || !strip(x+12,y-3,53,3,RGB(0xf08599))
           || !strip(x+33,y-6,20,3,RGB(0xf08599)) || !strip(x+55,y+5,49,2,RGB(0xffb894)))return 0;
    }
    static const int peaks[]={9,15,28,20,36,51,27,18,21,9,14,22,32,24,37,21,
                             15,20,10,17,25,32,25,48,32,19,25,14,8,18,23,16};
    // Fill front to back in shared columns. Stop each ridge at its nearer
    // neighbour, even where the two slopes cross.
    for(int x=0;x<480;x+=3){
        int bottom=155;
        for(int l=1;l>=0;l--){
            int t=x+ms/(l?37:91)+l*181,k=t/18%32,f=t%18,h=peaks[k],g=peaks[(k+1)%32];
            int y=(l?151:123)-((18-f)*h+f*g)/(l?23:18)+(int)(mix(t/3)%4);
            if(y>=bottom)continue;
            int edge=h>g?2+(18-f)*(h-g)/28:0;
            if(edge>bottom-y)edge=bottom-y;
            if(!strip(x,y,3,edge,l?RGB(0x925284):RGB(0xe47b80)) ||
               !strip(x,y+edge,3,bottom-y-edge,l?RGB(0x603d79):RGB(0xae5981)))return 0;
            bottom=y;
        }
    }
    // Lake, haze and a broken column of sunlight.
    static const unsigned lake[]={RGB(0xffad88),RGB(0xf19587),RGB(0xe4868d),RGB(0xd57991),
        RGB(0xc06a93),RGB(0xae6399),RGB(0x98599b),RGB(0x825198),RGB(0x714c91),
        RGB(0x5c4187),RGB(0x503d7d),RGB(0x463873),RGB(0x40346a),RGB(0x383165)};
    for(int i=0;i<14;i++)if(!strip(0,155+i*6,480,6,lake[i]))return 0;
    for(int j=0;j<19;j++){
        int w=52-j*2+(j*17%29),k=(ms/(37+j)+13*j)%40;
        int x=322-w/2+(k<20?k:40-k)-10+(j*31%37)-18;
        if(!strip(x,156+j*3+j*j/13,w,1+(j%3),j<9?RGB(0xffec9b):RGB(0xff9c89)))return 0;
    }
    for(int j=0;j<45;j++)
        if(!strip((j*137+109-(int)ms/52)%531-51,161+(j*17)%74,6+(j*29)%32,1,lake[(j*17%74)/6]))return 0;
    // Wooded headlands, reflections and pine silhouettes on the near bank.
    for(int x=-((int)ms/24)%354-354;x<480;x+=354){
        if(x+180<=0)continue;
        for(int j=0;j<45;j++){
            int h=(j<14?j*2:(45-j)*9/10)+1;
            if(!strip(x+4*j,167-h,4,h,RGB(0x382e60)) ||
               !strip(x+4*j,167,4,h/3,RGB(0x895389)))return 0;
            if(j%3==1 && !pine(x+4*j,170-h,8+(j*7)%16,RGB(0x382e60)))return 0;
        }
        if(!strip(x+18,171,124,1,RGB(0xd47b95)))return 0;
    }
    unsigned near=RGB(0x191837);
    if(!strip(0,239,480,31,near))return 0;
    for(int x=-((int)ms/9)%147-147,i=ms/1323+16;x<480;x+=147,i++){
        for(int j=0;j<21;j++){
            int h=(j<12?j:21-j)+(int)(mix(21*i+j)%5);
            if(!strip(x+j*7,239-h,7,h,near))return 0;
            if(j%3==1 && !pine(x+j*7,242-h,9+(int)(mix(i*64+j)%35),near))return 0;
        }
    }
    unsigned front=RGB(0x090d23);
    if(!strip(0,254,480,16,front))return 0;
    for(int x=-((int)ms/5)%191-191,i=ms/955+16;x<480;x+=191,i++){
        int h=peaks[i&31];
        if(!pine(x+91,256,2*h+20,front) || !pine(x+116,257,h+22,front) ||
           !pine(x+70,258,h+8,front))return 0;
    }
    return flush_spans();
}
#undef RGB
static int orbit(unsigned ms){
    if(!box(0,0,480,270,0x0846))return 0;
    // Nested perspective gates. Each four-sided strip uses eight triangles.
    for(int i=9;i>=0;i--){
        int t=i*816+ms%816;
        int index=i-(int)ms/816;
        int r=2+t*t/(184*34*34),q=r*9/16+1,e=2+r/14;
        int phase=((int)ms/34+2*index+112)%112;
        int cx=240+((phase<56?phase:112-phase)-28)/2,cy=135;
        unsigned color=(index&1)?0x2ebc:0xd978;
        int x=cx-r,y=cy-q,u=cx+r,v=cy+q;
        if(!tri(x,y,u,y,x+e,y+e,color)||!tri(x+e,y+e,u,y,u-e,y+e,color)||
           !tri(u,y,u,v,u-e,y+e,color-0x1082)||!tri(u-e,y+e,u,v,u-e,v-e,color-0x1082)||
           !tri(x,v,u,v,x+e,v-e,color)||!tri(x+e,v-e,u,v,u-e,v-e,color)||
           !tri(x,y,x,v,x+e,y+e,color-0x1082)||!tri(x+e,y+e,x,v,x+e,v-e,color-0x1082))return 0;
    }
    return 1;
}
static int wave(int x,int y,unsigned frame){
    int k=(x*7+y*4+frame)%32;
    return 50+y*y*3+(k<16?k:32-k)-8;
}
static int tide(unsigned frame){
    if(!box(0,0,480,270,0x0849))return 0;
    // Adjacent facets share vertices along both axes.
    for(int j=0;j<9;j++)for(int i=0;i<12;i++){
        int x=i*40,u=x+40;
        int a=wave(i,j,frame),b=wave(i+1,j,frame);
        int c=wave(i+1,j+1,frame),d=wave(i,j+1,frame);
        unsigned color=((3+j)<<11)|((29+2*(a-b))<<5)|(30-j);
        if(!tri(x,a,u,b,u,c,color)||!tri(x,a,u,c,x,d,color-0x1083))return 0;
    }
    return 1;
}
#include "redbench_torus.h"
static int counter(unsigned rate){
    unsigned char packet[74]={6,0,6,0,8,14};
    if(frame_width>=800){packet[4]=12;packet[5]=21;}
    char label[17]="FPS:";
    unsigned n=4;
    if(!rate){label[n++]='-';label[n++]='-';}
    else{
        unsigned whole=rate/10,place=1;
        while(place<100000 && whole/10>=place)place*=10;
        for(;place;place/=10)label[n++]='0'+whole/place%10;
        label[n++]='.';label[n++]='0'+rate%10;
    }
    if(stage==3 || stage==5){label[n++]=' ';label[n++]=stage==3?'1':'M';label[n++]='T';}
    for(unsigned i=0;i<n;i++){
        unsigned char *p=packet+6+4*i;
        p[0]=label[i];p[1]=i<4?90:255;p[2]=245;p[3]=255;
    }
    if(!gfx_rect(3,3,n*packet[4]+6,packet[5]+6))return 0;
    while(!gfx_fill(0x0843))if(!retry())return 0;
    while(!ioc_request(13,35,(uintptr_t)packet,6+4*n))if(!retry())return 0;
    return 1;
}
static unsigned mix_hash[2],mix_lanes,bank_a,bank_b,local_ns,remote_ns,cross_pct,service[2];
static struct timing render(unsigned which){
    stage=which;stalls[which]=0;
    if(which==4)triangles=0;
    int mixed=which==3 || which==5,mt=which==5;
    if(mixed){
        int count=ray_call(10+mt);
        if(count<=0)return (struct timing){0,1};
        mix_lanes=count;
        bank_a=ray_call(15);bank_b=ray_call(16);
        local_ns=ray_call(17);remote_ns=ray_call(18);
        service[mt]=ray_call(20);
        if(mt)cross_pct=ray_call(19);
    }
    barrier();
    unsigned frames=0,ms=0,window=0,base=0,rate=0;
    start_ms=now();
    do{
        if(mixed){
            if(ray_call(12)!=(int)frames+1){frames=0;break;}
            if(!frames)mix_hash[mt]=ray_call(13);
        }
        unsigned phase=ms/34;
        if(!(which==4?torus(phase):which==1?orbit(ms):which==2?tide(phase):vista(ms)) || !counter(rate) || !gfx_present())break;
        if(which==4)triangles+=visible;
        frames++;
        ms=now()-start_ms;
        if(ms>window && (!rate || ms-window>=300)){
            rate=(frames-base)*10000/(ms-window);
            if(ms-window>=300){window=ms;base=frames;}
        }
    }while(ms<5000);
    if(mixed)ray_call(14);
    if(ms<5000)ms=now()-start_ms;
    return (struct timing){frames,ms?ms:1};
}
