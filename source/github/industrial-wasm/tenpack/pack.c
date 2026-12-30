#include "graphics.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#include <assert.h>
#include "upstream/raytris/tetromino.h"
enum{FLAGGED=-2,EXPLOSION=-4,GameState_Won=1,GameState_Lost};
typedef struct{int fieldWidth,fieldHeight,numMines,totalVisible,totalNonMineTiles,fieldsGenerated,gameState;int8_t mines[100],visibleField[100];} Minefield;
void minefield_randomize(Minefield*,uint8_t,uint8_t);
typedef struct{int valor,naipe;} CARTA;
typedef struct{CARTA cartas[52];int qtd;} BARALHO;
#include "ports.h"

typedef unsigned char byte;
static byte fb[240][320],hit[256],down[256];
static int game=-1,sel,dx,dy,enter,dt,score,done,age;
static const char *names[]={"MINEFIELD","SOLITAIRE","BLACKJACK","PINBALL","RAYTRIS","SNAKE","PADDLE DUEL","SUDOKU","2048","FOUR LINK"};
static const char *tips[]={"ARROWS MOVE  SPACE REVEAL  F FLAG","ARROWS SELECT  ENTER MOVE  F HOME  D DRAW","H HIT   S STAND   ENTER DEAL","SPACE LAUNCH   LEFT AND RIGHT FLIPPERS","UP ROTATE  DOWN STEP  SPACE DROP","ARROWS TURN   EAT THE GOLD","UP AND DOWN   FIRST TO SEVEN","ARROWS MOVE   1 TO 9 WRITE   0 CLEAR","ARROWS SLIDE   MERGE EQUAL TILES","LEFT AND RIGHT   SPACE DROP"};
static const unsigned pal[]={0x101732,0xf9f6e8,0x08847e,0xbcc9ce,0x596482,0x273c88,0xffc84d,0xe44157,0x56ebbf,0x2997db,0x994db2,0xff8845,0x195444,0x853146,0x62d6fa,0x303961};
static void box(int x,int y,int w,int h,int c){
 int end=y+h;if(y<0)y=0;if(x<0){w+=x;x=0;}if(x+w>320)w=320-x;
 if(w>0)for(;y<end&&y<240;y++)memset(fb[y]+x,c,w);
}
static void bevel(int x,int y,int w,int h,int c){
 box(x,y,w,h,0);box(x,y,w-1,h-1,1);box(x+1,y+1,w-2,h-2,c);
}
static void circle(int x,int y,int r,int c){
 for(int i=-r;i<=r;i++){int w=sqrtf(r*r-i*i);box(x-w,y+i,2*w+1,1,c);}
}
static void label(int x,int y,int c,int s,const char *str){
 static const unsigned font[]={0x69996,0x26227,0xe16cf,0xe161e,0x99f11,0xf8e1e,0x68e96,0xf1244,0x69696,0x69716,
 0x69f99,0xe9e9e,0x78887,0xe999e,0xf8e8f,0xf8e88,0x78b97,0x99f99,0x72227,0x31196,0x9aca9,0x8888f,0x9ff99,0x9db99,0x69996,0xe9e88,0x699b7,0xe9ea9,0x7861e,0xf2222,0x99996,0x99964,0x99ff9,0x99699,0x99622,0xf124f};
 for(;*str;str++,x+=5*s){
  unsigned a=*str,mask=a>='A'&&a<='Z'?font[a-'A'+10]:a>='0'&&a<='9'?font[a-'0']:a=='-'?0xf00:a=='/'?0x12248:0;
  for(int i=0;i<20;i++)if(mask&(0x80000>>i))box(x+i%4*s,y+i/4*s,s,s,c);
 }
}
static void number(int x,int y,int c,int s,int v){char a[16];snprintf(a,sizeof a,"%d",v);label(x,y,c,s,a);}
static void menu(){
 box(0,0,320,240,2);bevel(12,10,296,220,3);box(15,13,290,42,5);
 label(22,21,6,4,"10");label(67,21,1,4,"IN 1");label(155,22,8,3,"GAME PACK");
 label(23,46,1,1,"OPENASSEMBLY    /    M-DISC COLLECTION     VOL 01");
 for(int i=0;i<10;i++){
  int x=20+142*(i/5),y=62+28*(i%5);
  bevel(x,y,137,25,i==sel?5:3);box(x+4,y+4,17,17,0);
  number(x+8,y+7,6+i%6,2,(i+1)%10);label(x+25,y+8,i==sel?1:0,2,names[i]);
 }
 label(24,211,5,1,"ARROWS AND ENTER   /   1 TO 0 QUICK START   /   F2 RESET");
 label(24,220,0,1,"ESC RETURNS HERE");
}
static void mines(int reset){
 static Minefield m;static int x,y;
 if(reset){m=(Minefield){10,10,14,0,86};memset(m.visibleField,-1,100);x=y=4;}
 x=(x+dx+10)%10;y=(y+dy+10)%10;int p=10*x+y;
 if(!m.gameState){
  if(hit[33]&&m.visibleField[p]<0)m.visibleField[p]=m.visibleField[p]==-1?-2:-1;
  if(enter&&m.visibleField[p]!=FLAGGED)minefield_cascade(&m,x,y);
 }
 score=m.totalVisible;done=m.gameState;
 for(int i=0;i<100;i++){
  int a=70+i/10*18,b=26+i%10*18,v=m.visibleField[i];
  bevel(a,b,18,18,i==p?6:v<0?3:4);
  if(done&&m.mines[i])circle(a+9,b+9,6,7);
  else if(v==-2)label(a+5,b+4,7,2,"F");
  else if(v>0)number(a+5,b+4,i==p?0:v==1?1:v==2?8:6,2,v);
 }
}
static void card(int x,int y,int r,int suit,int mark){
 box(x-1,y-1,34,29,mark?6:0);box(x,y,32,27,r?1:5);
 if(r){char a[]={" A23456789TJQK"[r],' ',"SHCD"[suit],0};label(x+2,y+2,suit%2?7:0,2,a);}
 else box(x+4,y+4,24,19,9);
}
static void sol(int reset){
 static int pos,src;
 if(reset){tbl_Init();pos=0;src=-1;}
 pos=(pos+dx+8)%8;if(dy)pos=dy<0?7:0;
 if(hit[32]){tbl_DrawNextCard();src=-1;}
 if(hit[33]){if(pos==7)tbl_MovePackToColors();else tbl_MoveDeskToColors(pos);src=-1;}
 if(enter){
  if(src<0)src=pos;
  else{if(pos!=src&&pos!=7){if(src==7)tbl_MovePackToDesk(pos);else tbl_MoveDeskToDesk(src,pos);}src=-1;}
 }
 if(PackStack.m_size)card(12,24,0,0,0);
 for(int i=0;i<12;i++){
  SolStack_t *t=i<7?DeskStacks+i:i==7?&RestStack:ColorStacks+i-8;
  int x=i<7?12+i*44:i==7?56:144+44*(i-8),y=i<7?62:24;
  box(x,y,32,27,12);
  int step=t->m_size>10?120/(t->m_size-1):13;
  for(int j=i<7?0:(int)t->m_size-1;j>=0&&j<t->m_size;j++){
   Card_t c=t->m_cards[j];card(x,y,c.m_face?c.m_type:0,c.m_color,0);if(j+1<t->m_size)y+=step;
  }
  if(i==pos||i==src)box(x,y+28,32,3,i==src?6:8);
 }
 score=Score;done=tbl_IsVictory();
}
static int points(CARTA *c,int n){
 int a=0,p=0;for(int i=0;i<n;i++){int v=c[i].valor+1;a+=v==1;p+=v>10?10:v;}return p<=11&&a?p+10:p;
}
static void jack(int reset){
 static BARALHO deck;static CARTA hand[2][16];static int n[2],over;
 if(reset||(over&&enter)){
  deck=iniciar_baralho();embaralhar(&deck);over=0;
  for(int i=0;i<2;i++){n[i]=2;for(int j=0;j<2;j++)hand[i][j]=puxaCarta(&deck);}
 }
 if(!over){
  if(hit[35])hand[1][n[1]++]=puxaCarta(&deck);
  int p=points(hand[1],n[1]);
  if(hit[31]||p>=21||points(hand[0],2)==21){
   while(p<=21&&points(hand[0],n[0])<17)hand[0][n[0]++]=puxaCarta(&deck);
   int d=points(hand[0],n[0]);over=p>21?2:d>21||p>d?1:d==p?3:2;score+=(over==1)-(over==2);
  }
 }
 for(int i=0;i<2;i++){
  int y=34+78*i;label(18,y,1,2,i?"PLAYER":"HOUSE");
  if(i||over)number(92,y,6,2,points(hand[i],n[i]));
  for(int j=0;j<n[i];j++){CARTA c=hand[i][j];card(18+j*(n[i]>7?24:39),y+18,i||j||over?c.valor+1:0,c.naipe,0);}
 }
 if(over)label(95,181,6,2,over==1?"YOU WIN":over==2?"HOUSE WINS":"PUSH");
}

static void pin(int reset){
 static float x,y,u,v;static int live,lives,lights;
 if(reset){live=lights=0;lives=3;}
 if(!live){x=224;y=168;if(enter){u=-52-rand()%49;v=-313;live=1;}}
 int l=down[203]||hit[203],r=down[205]||hit[205];
 int targets[]={187,209,233,255};
 for(int t=0;live&&t<dt;t+=4){
  v+=1.6;x+=u*.004;y+=v*.004;
  if(x<86||x>232){x=x<86?86:232;u=-u;}
  if(y<28){y=28;v=fabsf(v);}
  for(int i=0;i<4;i++)if(fabsf(x-50-targets[i]*.5f)<4&&fabsf(y-47)<7&&!(lights>>i&1)){
   score+=25;lights|=1<<i;if(lights==15){score+=500;lights=0;}
  }
  for(int i=0;i<3;i++){
   float a=x-50-bump[i][0]*.5,b=y-bump[i][1]*.5,d=hypotf(a,b);
   if(d>0&&d<4+bump[i][2]*.5){
    a/=d;b/=d;float dot=u*a+v*b;
    if(dot<0){score+=100;u-=a*(2*dot-30);v-=b*(2*dot-30);}
   }
  }
  float dist=fabsf(x-159);int flip=x<159?l:r;
  float h=dist>43?171-(dist-43)*.65:171+(43-dist)*(flip?-.42:.4);
  if(dist>=8&&y>=h-5&&y<h+7&&v>0){
   y=h-6;v=flip&&dist<44?-310:-v*.63;u=(x<159?1:-1)*(50+dist*.8);
  }
  if(y>209){live=0;if(!--lives)done=2;}
 }
 box(81,22,156,185,9);box(83,24,152,181,0);
 for(int i=0;i<4;i++)box(49+targets[i]/2,42,3,10,lights>>i&1?6:7);
 for(int i=0;i<3;i++){int a=50+bump[i][0]*.5,b=bump[i][1]*.5;circle(a,b,11,1);circle(a,b,9,7);circle(a,b,5,6);}
 for(int s=-1;s<=1;s+=2)for(int i=8;i<76;i++)circle(159+s*i,i>43?171-(i-43)*.65:171+(43-i)*((s<0?l:r)?-.42:.4),2,i>43?14:6);
 circle(x,y,4,1);label(12,65,1,2,"BALLS");number(32,83,6,2,lives);
}
static int well[20][10];
static int piece(tetromino_t *p,int a,int b,int paint){
 for(int i=0;i<4;i++)for(int j=0;j<4;j++)if(p->shape[i][j]){
  int x=a+j,y=b+i;
  if(x<0||x>=10||y>=20||y<0||well[y][x])return 0;
  if(paint==1)well[y][x]=p->shape[i][j]+5;
  if(paint==2)bevel(115+x*9,25+y*9,9,9,p->shape[i][j]+5);
 }
 return 1;
}
static void blocks(int reset){
 static tetromino_t bag[7],p;static int x,y,n;
 if(reset){memset(well,0,sizeof well);n=7;}
 else{
  if(piece(&p,x+dx,y,0))x+=dx;
  if(dy<0){tetromino_t q=p;tetromino_rotate(&p,&q,COUNTERCLOCKWISE);if(piece(&q,x,y,0))p=q;}
  if(enter)while(piece(&p,x,y+1,0))y++;
  if(enter||dy>0||age>450){
   age=0;if(piece(&p,x,y+1,0))y++;
   else{
    piece(&p,x,y,1);
    for(int i=19;i>=0;i--){int j=0;while(j<10&&well[i][j])j++;
     if(j==10){score+=100;memmove(well[1],well,i*sizeof well[0]);memset(well[0],0,sizeof well[0]);i++;}}
    reset=1;
   }
  }
 }
 if(reset){if(n>=7){choose_sequence(bag);n=0;}p=bag[n++];x=3;y=0;if(!piece(&p,x,y,0))done=2;}
 box(114,24,92,182,0);
 for(int i=0;i<20;i++)for(int j=0;j<10;j++)if(well[i][j])bevel(115+j*9,25+i*9,9,9,well[i][j]);
 piece(&p,x,y,2);
}
// cnake ring buffer with wrapped coordinates
static void snake(int reset){
 static int x[700],y[700],head,tail,fx,fy,u,v,pu,pv;
 if(reset){head=3;tail=0;for(int i=0;i<=3;i++){x[i]=10+i;y[i]=10;}u=pu=1;v=pv=0;fx=23;fy=10;}
 if(dx&&dy)dy=0;
 if((dx&&!u)||(dy&&!v)){pu=dx;pv=dy;}
 if(age>=135){
  age=0;u=pu;v=pv;int n=(head+1)%700;
  x[n]=(x[head]+u+34)%34;y[n]=(y[head]+v+20)%20;head=n;
  if(x[n]!=fx||y[n]!=fy)tail=(tail+1)%700;
  else{
   if(++score==676)done=1;
   for(int ok=0;!done&&!ok;){fx=rand()%34;fy=rand()%20;ok=1;
    for(int i=tail;;i=(i+1)%700){if(x[i]==fx&&y[i]==fy)ok=0;if(i==head)break;}}
  }
  for(int i=tail;i!=head;i=(i+1)%700)if(x[i]==x[head]&&y[i]==y[head])done=2;
 }
 box(7,25,306,180,0);circle(11+fx*9,29+fy*9,4,6);
 for(int i=tail;;i=(i+1)%700){box(7+x[i]*9,25+y[i]*9,8,8,i==head?1:8);if(i==head)break;}
}
static float limit(float v,float a,float b){return fmaxf(a,fminf(v,b));}
static void paddle(int reset){
 static struct Rect ball,a,b;static float u,v;static int cpu;
 if(reset){a=(struct Rect){14,112,6,38};b=a;b.posX=305;cpu=0;}
 if(reset||ball.posX<0||ball.posX>320){
  if(!reset){if(ball.posX<0)cpu++;else score++;}
  if(cpu>=7||score>=7)done=score>=7?1:2;
  ball=(struct Rect){160,112,6,6};u=-142;v=74;
 }
 for(int i=0;i<dt;i+=5){
  a.posY=limit(a.posY+((down[208]||hit[208])-(down[200]||hit[200]))*1.1,44,186);
  b.posY=limit(b.posY+limit(ball.posY-b.posY,-.62,.62),44,186);
  ball.posX+=u*.005;ball.posY+=v*.005;
  if((ball.posY<28&&v<0)||(ball.posY>202&&v>0))v=-v;
  struct Rect *p=u<0?&a:&b;
  if(check_rect_rect_col(&ball,p)){u=limit(-u*1.06,-300,300);v=(ball.posY-p->posY)*9;}
 }
 box(0,25,320,180,0);for(int i=26;i<205;i+=9)box(159,i,2,5,4);
 number(117,37,8,3,score);number(185,37,7,3,cpu);
 box(11,a.posY-19,6,38,8);box(302,b.posY-19,6,38,7);box(ball.posX-3,ball.posY-3,6,6,1);
}
// Remove a clue only when it can be recovered by a simple forced move.
static void puzzle(sudoku *base){
 int digits[9]={1,2,3,4,5,6,7,8,9};
 for(int i=8;i>0;i--){int j=rand()%(i+1),t=digits[i];digits[i]=digits[j];digits[j]=t;}
 for(int i=0;i<81;i++){
  int a=i/9,b=i%9;
  insertNumber(base,a,b,digits[(a*3+a/3+b)%9]);
 }
 for(int k=0,removed=0;k<500&&removed<42;k++){
  int a=rand()%9,b=rand()%9,v=getNumber(base,a,b);
  if(!v)continue;
  int mask=0;
  for(int j=0;j<9;j++)
   mask|=(1<<getNumber(base,a,j))|(1<<getNumber(base,j,b))|(1<<getNumber(base,a/3*3+j/3,b/3*3+j%3));
  if((mask&1022)==1022){insertNumber(base,a,b,0);removed++;}
 }
}
static void grid(int reset){
 static sudoku s,base;static int x,y;
 if(reset){
  x=y=0;puzzle(&base);s=base;
 }
 x=(x+dx+9)%9;y=(y+dy+9)%9;
 if(!getNumber(&base,y,x))for(int j=2;j<=11;j++)if(hit[j])insertNumber(&s,y,x,(j-1)%10);
 score=0;
 for(int i=0;i<81;i++){
  int a=i/9,b=i%9,v=getNumber(&s,a,b),xx=70+b*20,yy=25+a*20,bad=0;
  for(int j=0;j<81;j++)if(i!=j&&v==getNumber(&s,j/9,j%9)&&(j/9==a||j%9==b||(j/27==a/3&&j%9/3==b/3)))bad=1;
  box(xx,yy,19-(b%3==2),19-(a%3==2),x==b&&y==a?6:1);
  if(v){if(!bad)score++;number(xx+5,yy+4,bad?7:getNumber(&base,a,b)?0:9,2,v);}
 }
 if(score==81){
  done=1;
  for(int i=0;i<9;i++)if(!checkRow(&s,i)||!checkCol(&s,i)||!checkBlock(&s,i))done=0;
 }
}
static void merge(int reset){
 static int g[6][6];
 if(reset){memset(g,0,sizeof g);adicionaNovaPeca(g);adicionaNovaPeca(g);}
 if(dx<0?movePraEsquerda(g,&score):dx>0?movePraDireita(g,&score):dy<0?movePraCima(g,&score):dy>0?movePraBaixo(g,&score):0)adicionaNovaPeca(g);
 int legal=0;
 for(int i=1;i<=4;i++)for(int j=1;j<=4;j++){
  int a=72+(j-1)*44,b=26+(i-1)*44,v=g[i][j];
  if(!v||g[i+1][j]==v||g[i][j+1]==v)legal=1;
  bevel(a,b,44,44,v?6+__builtin_ctz(v)%6:4);
  if(v)number(a+(v<10?17:v<100?12:v<1000?7:2),b+16,0,v>=10000?1:2,v);
  if(v==2048)done=1;
 }
 if(!legal&&!done)done=2;
}
static void four(int reset){
 static struct connect4_game g;static int x;
 if(reset){connect4_startup();connect4_game_init(&g);x=3;}
 x=(x+dx+7)%7;
 if(enter&&connect4_valid(g.state[0]|g.state[1],x)){
  if(!connect4_game_move(&g,x)){
   int pick=-1;
   for(int side=1;side>=0&&pick<0;side--)for(int j=0;j<7;j++){
    struct connect4_game t=g;t.turn=side;
    if(connect4_valid(t.state[0]|t.state[1],j)&&connect4_game_move(&t,j)==CONNECT4_RESULT_WIN){pick=j;break;}
   }
   while(pick<0){int i=rand()%7;if(connect4_valid(g.state[0]|g.state[1],i))pick=i;}
   connect4_game_move(&g,pick);
  }
  done=g.winner+1;
 }
 box(69,46,182,156,5);circle(82+x*26,33,8,6);
 for(int i=0;i<42;i++){uint64_t m=1ULL<<i;int a=82+i%7*26,b=59+i/7*26;
  circle(a,b,11,g.state[0]&m?6:g.state[1]&m?7:0);if(g.marker&m)circle(a,b,3,1);}
}
unsigned industrial_main(void){
 void (*run[])(int)={mines,sol,jack,pin,blocks,snake,paddle,grid,merge,four};
 gfx_mode(320,240,IOC_INDEX8);for(int i=0;i<16;i++)gfx_palette(i,pal[i]);
 unsigned last=ioc_request(13,21,0,0);srand(last+7);
 for(;;){
  memset(hit,0,sizeof hit);
  for(int i=0;i<128;i++){
   unsigned e=ioc_request(8,17,0,0);if(!e)break;int k=e>>16&255;
   if(k==255){down[203]=!!(e&16);down[205]=!!(e&32);down[200]=!!(e&512);down[208]=!!(e&1024);continue;}
   if(e&0x20000000)down[k]=0;else hit[k]=down[k]=1;
  }
  unsigned now=ioc_request(13,21,0,0);dt=now-last;last=now;if(dt<0||dt>100)dt=50;
  dx=hit[205]-hit[203];dy=hit[208]-hit[200];enter=hit[28]||hit[57];
  int before=game;int reset=hit[60];if(hit[1]||hit[41])game=-1;
  if(game<0){
   sel=(sel+dy+dx*5+10)%10;if(enter)game=sel;
   for(int i=0;i<10;i++)if(hit[i+2])game=sel=i;
   reset=1;
  }
  if(before!=game){
   int capture=game==3||game==6;
   if(capture||before==3||before==6)ioc_request(13,47,capture,0x494e5054);
   memset(down,0,sizeof down);
  }
  if(game<0)menu();
  else{
   if(reset){srand(now+last+game*77+rand());age=score=done=enter=dx=dy=0;memset(hit,0,sizeof hit);}
   if(!done){
    age+=dt;box(0,0,320,240,game==1||game==2?12:2);
    box(0,0,320,20,5);label(7,5,1,2,names[game]);label(229,8,8,1,"SCORE");
    run[game](reset);number(260,8,6,1,score);
    box(0,212,320,28,0);label(7,217,1,1,tips[game]);label(7,228,8,1,"F2 RESTART    ESC MENU");
   }
   if(done){bevel(91,98,138,36,5);label(101,105,6,2,done==1?"YOU WIN":done==3?"DRAW":"GAME OVER");label(101,121,1,1,"F2 PLAY AGAIN");}
  }
  gfx_upload(0,fb,sizeof fb);gfx_present();ioc_request(8,20,0,0);
 }
}
