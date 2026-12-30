/* K9's indexed VGA canvas. Draw all windows in RAM; transfer only changed scanlines. */
enum { BAR=34,START_Y=2,START_W=30,TASK_W=30 };
static int W,H,output_w,output_h;
#define TRAY_Y (H-31)
typedef unsigned char byte;
enum { BLACK,INK,DARK,SHADOW,SILVER,LIGHT,WHITE,NAVY,BLUE,SKY,ICE,TEAL,FERN,
       GOLD,LEMON,OCHRE,RED,ROSE,PAPER,SEA,SLATE,PLUM,GRAPE,BRICK,ORANGE,GRAY,
       COAL,FUR,IRON,STEEL,ASH,OXBLOOD,BLOOD,FLAME,FIRE,SUN,BONE,SCARLET,GRAPHITE,EDGE,RIM,PRESSED };
static const unsigned palette[]={
    0x000000,0x121827,0x333743,0x808080,0xc0c0c0,0xdfdfdf,0xffffff,
    0x000080,0x144bb8,0x388aca,0x9cdaff,0x008080,0x276b51,
    0xffc34c,0xffec9e,0x9b581e,0xc02f29,0xff9191,0xfffeea,0x59dfbc,
    0x364d72,0x533e68,0x56509a,0x803831,0xe28231,0x53575e,
    0x0c0912,0x211d2d,0x393549,0x605b70,0x9794a6,0x460c19,0x961427,0xe7341a,
    0xff761a,0xffd14d,0xffefd5,0x80000e,0x29292e,0x64636a,0x434349,0x141417
};
// W and H are layout units. Only modes below the minimum desktop need
// resampling. All other modes draw straight into physical monitor pixels.
static byte *canvas,*previous,*scaled,*ui_masks;
static int stride,rows_px,normal_px,bold_px,font_px;
#define frame ((byte (*)[stride])canvas)
#define shown ((byte (*)[stride])previous)
static int pixel_x(int x){return (x*stride+W-1)/W;}
static int pixel_y(int y){return (y*rows_px+(y>0?H-1:0))/H;}
static int native_size(int n);
static const unsigned scales[]={100,110,125,150,175,200,225,250,275,300};
enum { SCALE_COUNT=sizeof scales/sizeof *scales };
static int ui_scale,max_scale;
static int native_size(int n){return (n*scales[ui_scale]+50)/100;}
static int desktop_mode(int preferred){
    unsigned mode=gfx_preferred();
    output_w=mode>>16;output_h=mode&65535;
    if(output_w<480||output_h<270||output_w>2160||output_h>1440||
       !gfx_mode(output_w,output_h,IOC_INDEX8)){
        output_w=640;output_h=480;
        if(!gfx_mode(output_w,output_h,IOC_INDEX8))return 0;
    }
    /* Small modes scale the minimum desktop to fit, preserving aspect and hit targets. */
    H=output_h<480?480:output_h;
    W=output_w*H/output_h;
    if(W<640)W=640;
    // Match the host timing exactly. Only the logical desktop and hit grid change.
    max_scale=0;
    while(max_scale+1<SCALE_COUNT && output_w*100>=640*scales[max_scale+1] &&
          output_h*100>=480*scales[max_scale+1])max_scale++;
    ui_scale=preferred<max_scale?preferred:max_scale;
    if(ui_scale){
        W=output_w*100/scales[ui_scale];
        H=output_h*100/scales[ui_scale];
    }
    stride=W>output_w?W:output_w;
    rows_px=H>output_h?H:output_h;
    canvas=malloc(stride*rows_px);previous=malloc(stride*rows_px);
    int reduced=stride!=output_w||rows_px!=output_h;
    if(reduced)scaled=malloc(output_w*32);
    if(ui_scale){
        normal_px=native_size(6);bold_px=native_size(7);font_px=native_size(8);
        unsigned size=95*(normal_px+bold_px)*font_px;
        ui_masks=malloc(size);
        if(ui_masks&&ioc_request(13,60,(uintptr_t)ui_masks,size)!=size){
            free(ui_masks);ui_masks=NULL;
        }
    }
    return canvas&&previous&&(!reduced||scaled);
}
static int k9_limit(int a,int low,int high){return a<low?low:a>high?high:a;}
static void rect(int x,int y,int w,int h,int c){
    int l=pixel_x(k9_limit(x,0,W)),r=pixel_x(k9_limit(x+w,0,W));
    if(r<=l)return;
    int bottom=pixel_y(k9_limit(y+h,0,H));
    for(int i=pixel_y(y<0?0:y);i<bottom;i++)memset(frame[i]+l,c,r-l);
}
static void bevel(int x,int y,int w,int h,int a,int b){
    rect(x,y,w,1,a);rect(x,y,1,h,a);
    rect(x+w-1,y,1,h,b);rect(x,y+h-1,w,1,b);
}
static void panel(int x,int y,int w,int h,int inset,int c){
    rect(x,y,w,h,c);
    bevel(x,y,w,h,inset?SHADOW:WHITE,inset?WHITE:BLACK);
    bevel(x+1,y+1,w-2,h-2,inset?BLACK:LIGHT,inset?LIGHT:SHADOW);
}
/* Original 5x7 monospace, one column per byte, ascenders at bit 0. */
static const byte type[96][5]={
{0},{0,0,95},{0,7,0,7},{20,127,20,127,20},{36,42,127,42,18},{35,19,8,100,98},{54,73,85,34,80},{0,0,7},
{0,28,34,65},{0,65,34,28},{20,8,62,8,20},{8,8,62,8,8},{0,128,96},{8,8,8,8,8},{0,0,96},{96,16,8,4,3},
{62,81,73,69,62},{0,66,127,64},{98,81,73,73,70},{34,65,73,73,54},{24,20,18,127,16},{39,69,69,69,57},{62,73,73,73,50},{1,97,17,9,7},
{54,73,73,73,54},{38,73,73,73,62},{0,0,54},{0,128,102},{8,20,34,65},{20,20,20,20,20},{65,34,20,8},{2,1,89,5,2},
{62,65,93,85,30},{126,9,9,9,126},{127,73,73,73,54},{62,65,65,65,34},{127,65,65,34,28},{127,73,73,73,65},{127,9,9,9,1},{62,65,73,73,122},
{127,8,8,8,127},{0,65,127,65},{32,64,65,63,1},{127,8,20,34,65},{127,64,64,64,64},{127,2,12,2,127},{127,4,8,16,127},{62,65,65,65,62},
{127,9,9,9,6},{62,65,81,33,94},{127,9,25,41,70},{38,73,73,73,50},{1,1,127,1,1},{63,64,64,64,63},{31,32,64,32,31},{63,64,56,64,63},
{99,20,8,20,99},{3,4,120,4,3},{97,81,73,69,67},{0,127,65,65},{3,4,8,16,96},{0,65,65,127},{4,2,1,2,4},{64,64,64,64,64},
{0,1,2},{32,84,84,84,120},{127,68,68,68,56},{56,68,68,68,40},{56,68,68,68,127},{56,84,84,84,24},{8,126,9,1,2},{24,164,164,164,124},
{127,4,4,4,120},{0,68,125,64},{64,128,132,125},{127,16,40,68},{0,65,127,64},{124,4,120,4,120},{124,4,4,4,120},{56,68,68,68,56},
{252,36,36,36,24},{24,36,36,36,252},{124,8,4,4,8},{72,84,84,84,36},{4,63,68,64,32},{60,64,64,32,124},{28,32,64,32,28},{60,64,56,64,60},
{68,40,16,40,68},{28,160,160,160,124},{68,100,84,76,68},{8,54,65},{0,0,127},{65,54,8},{8,4,8,16,8},{127,65,65,65,127}
};
static void print_at(int x,int y,const char *s,int c,int scale,int bold,int n){
    for(int i=0;i<n&&*s;i++,s++,x+=6*scale+bold){
        unsigned k=(unsigned char)*s-32;
        if(k>=96)k=95;
        if(ui_masks&&scale==1&&k<95&&x>=0&&y>=0){
            int width=bold?bold_px:normal_px;
            const byte *mask=ui_masks+((bold?95*normal_px:0)+k*width)*font_px;
            int u=pixel_x(x),v=pixel_y(y),right=pixel_x(x+6+bold);
            for(int j=0;j<font_px&&v+j<rows_px;j++)
                for(int a=0;a<width&&u+a<stride&&u+a<right;a++)
                    if(mask[j*width+a])frame[v+j][u+a]=c;
            continue;
        }
        for(int j=0;j<5;j++){
            unsigned bits=type[k][j];
            for(int r=0;bits;r++,bits>>=1)if(bits&1)rect(x+j*scale,y+r*scale,scale+bold,scale,c);
        }
    }
}
static void label(int x,int y,const char *s,int c){print_at(x,y,s,c,1,0,110);}
static void strong(int x,int y,const char *s,int c){print_at(x,y,s,c,1,1,90);}
static void chrome(int x,int y,int w,int h,int pressed){
    rect(x,y,w,h,pressed?PRESSED:GRAPHITE);
    bevel(x,y,w,h,pressed?BLACK:EDGE,pressed?EDGE:BLACK);
    bevel(x+1,y+1,w-2,h-2,pressed?COAL:RIM,pressed?RIM:PRESSED);
}
static void button(int x,int y,int w,const char *text){
    chrome(x,y,w,20,0);label(x+(w-6*(int)strlen(text))/2,y+6,text,WHITE);
}
#ifndef PLAYER_STANDALONE
#include "cerberus.h"
static void icon(int x,int y,int app,int z){
#define R(a,b,w,h,c) rect(x+(a)*z,y+(b)*z,(w)*z,(h)*z,c)
    switch(app){
    case FILES:
        R(2,0,12,12,INK);R(2,0,11,11,WHITE);R(3,1,10,10,SILVER);R(3,1,9,9,SHADOW);
        R(4,2,8,7,NAVY);R(4,2,7,6,SKY);R(4,2,3,1,ICE);R(11,10,1,1,FERN);
        R(1,12,14,4,INK);R(1,12,13,3,SILVER);R(1,12,13,1,WHITE);R(8,13,5,1,BLACK);R(3,13,1,1,FERN);break;
    case HOME:
        R(0,3,15,11,INK);R(1,2,6,2,INK);R(1,4,13,9,OCHRE);R(1,3,5,2,GOLD);
        R(2,5,11,5,WHITE);R(1,7,15,6,INK);R(2,8,13,5,GOLD);R(2,8,12,1,LEMON);R(2,8,1,5,LEMON);break;
    case TERMINAL:
        R(0,1,16,14,BLACK);R(0,1,15,13,SILVER);R(1,2,13,2,NAVY);R(12,2,2,1,WHITE);
        R(1,5,13,8,BLACK);R(3,6,1,1,WHITE);R(4,7,1,1,WHITE);R(5,8,1,1,WHITE);R(4,9,1,1,WHITE);R(3,10,1,1,WHITE);R(7,10,4,1,SEA);break;
    case NOTES:
        R(2,1,12,15,INK);R(2,1,11,14,WHITE);R(2,1,11,3,BLUE);
        for(int i=0;i<5;i++){R(3+2*i,0,1,3,LIGHT);R(4,5+i*2,8,1,ICE);}
        for(int i=0;i<8;i++){R(7+i,12-i,2,2,OCHRE);R(7+i,12-i,1,2,GOLD);}R(6,14,1,1,INK);break;
    case SETTINGS:
        R(0,1,16,14,BLACK);R(0,1,15,13,SILVER);R(0,1,15,1,WHITE);
        for(int i=0;i<3;i++){
            int dx=3+i*4,dy=i==1?8:4+i;
            R(dx,3,1,10,SHADOW);R(dx+1,3,1,10,WHITE);R(dx-1,dy,4,3,INK);R(dx-1,dy,3,2,BLUE);R(dx-1,dy,3,1,ICE);
        }break;
    case COLLECTION:
        R(0,0,16,16,COAL);R(0,0,16,2,FIRE);R(1,14,14,1,RED);
        print_at(x+6*z,y+4*z,"D",GOLD,z,1,1);break;
    case RUN:
        R(0,3,16,11,INK);R(0,3,15,10,WHITE);R(1,4,13,2,NAVY);R(2,8,11,3,SILVER);
        for(int i=0;i<5;i++){R(7+i,i+5,1,9-2*i,FERN);}R(2,8,6,3,FERN);break;
    default:
        R(0,0,16,16,BLACK);R(0,0,15,15,FLAME);R(0,0,15,1,GOLD);R(0,0,1,15,GOLD);mark(x+z,y+2*z,z);
    }
#undef R
}
#endif
static int present_rows(int first,int start,int end){
    end=pixel_y(end);
    for(int y=pixel_y(start);y<end;){
        if(!first&&!memcmp(shown[y],frame[y],stride)){y++;continue;}
        int top=y++;
        while(y<end&&(first||memcmp(shown[y],frame[y],stride)))y++;
        int bytes=(y-top)*stride;
        if(!scaled){
            if(!gfx_upload(top*stride,frame[top],bytes))return 0;
        }else{
            int bottom=(y*output_h+H-1)/H;
            for(int a=(top*output_h+H-1)/H;a<bottom;a+=32){
                int n=k9_limit(bottom-a,1,32);
                for(int r=0;r<n;r++)for(int i=0;i<output_w;i++)
                    scaled[r*output_w+i]=frame[(a+r)*H/output_h][i*W/output_w];
                if(!gfx_upload(a*output_w,scaled,n*output_w))return 0;
            }
        }
        memcpy(shown[top],frame[top],bytes);
    }
    return gfx_present();
}
static int present(int first){return present_rows(first,0,H);}
