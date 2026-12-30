/* Shared geometry and shading. The GPU build counts issued scalar slots per
   active warp path. Costs estimate ALU, control and special-function work. */
#ifdef GPU_TRACE
static unsigned paths,steps[6],slots,warp;
#define SITE(x) ,x
#define PATH(bit) (paths|=1u<<(bit))
#define STEP(i) do{if(steps[site]<(unsigned)(i)+1)steps[site]=(i)+1;}while(0)
static void finish_warp(void){
    // Camera, jitter, random sequence, normalization, accumulation.
    unsigned n=104;
    for(unsigned k=0;k<2;k++){
        unsigned mask=paths>>(4*k);
        if(mask&1)n+=20;  // nearest plane
        if(mask&2)n+=126; // bevel, palette, specular
        if(mask&4)n+=112; // floor, hemisphere and reflection
        if(mask&8)n+=28;  // backdrop
    }
    for(unsigned i=0;i<6;i++){
        if(paths&(256u<<i))n+=12; // slab intersection
        if(steps[i])n+=36+steps[i]*15;
        steps[i]=0;
    }
    slots+=warp*n;paths=0;
}
#else
#define SITE(x)
#define PATH(bit) ((void)0)
#define STEP(i) ((void)0)
#endif
typedef struct {float x,y,z;} vec;
static vec add(vec a,vec b){return (vec){a.x+b.x,a.y+b.y,a.z+b.z};}
static vec mul(vec a,float s){return (vec){a.x*s,a.y*s,a.z*s};}
static float dot(vec a,vec b){return a.x*b.x+a.y*b.y+a.z*b.z;}
static vec unit(vec a){return mul(a,1.f/__builtin_sqrtf(dot(a,a)));}
static float sat(float a){return a<0?0:a>1?1:a;}
static float shine(float x){x=sat(x);x*=x;x*=x;x*=x;x*=x;return x*x;}
static const char dust[16][19]={
    "..................",
    ".........11.......",
    "........1541......",
    ".......165431.....",
    "....11.154321.....",
    "...16415333211....",
    "...153465543231...",
    "..1433543334231...",
    ".154234223653211..",
    ".1431235434432541.",
    "13224543432214331.",
    "123433232145332211",
    ".1122211143322111.",
    "...11122322111....",
    "......11111.......",
    ".................."
};
static int cell(int x,int y){
    if(x<0 || x>=18 || y<0 || y>=16)return 0;
    int c=dust[15-y][x];return c=='.'?0:c-'0';
}
/* Intersect the depth slab, then visit only the cells traversed inside it. */
static int sprite(vec o,vec d,float *hit,vec *normal SITE(int site)){
    PATH(8+site);
    float t=((d.z<0?1.65f:-1.65f)-o.z)/d.z;
    float end=((-1.65f*(d.z<0?1.f:-1.f))-o.z)/d.z;
    if(end<=.002f)return 0;
    if(t<.002f)t=.002f;
    vec p=add(o,mul(d,t));
    p.x+=9;p.y+=1;
    int x=(int)__builtin_floorf(p.x),y=(int)__builtin_floorf(p.y);
    int dx=d.x>0?1:-1,dy=d.y>0?1:-1;
    float tx=t+(x+(dx>0)-p.x)/d.x,ty=t+(y+(dy>0)-p.y)/d.y;
    *normal=(vec){0,0,d.z<0?1:-1};
    for(int i=0;i<38 && t<=end;i++){
        STEP(i);
        int v=cell(x,y);
        if(v){*hit=t;return v;}
        if(tx<ty){x+=dx;t=tx;tx+=dx/d.x;*normal=(vec){-dx,0,0};}
        else{y+=dy;t=ty;ty+=dy/d.y;*normal=(vec){0,-dy,0};}
    }
    return 0;
}
static vec trace(vec o,vec d,vec lamp,unsigned rng){
    vec sum={0,0,0};
    float energy=1;
    for(int bounce=0;bounce<2;bounce++){
        float dist=0;
        vec n;
        PATH(4*bounce);
        int v=sprite(o,d,&dist,&n SITE(3*bounce));
        float floorT=d.y<0?-o.y/d.y:10000;
        float wallT=d.z<0?(-14-o.z)/d.z:10000;
        if(v && dist<floorT && dist<wallT){
            PATH(4*bounce+1);
            static const vec palette[]={{0,0,0},{.12f,.001f,.006f},{.33f,.002f,.005f},
                {.61f,.006f,.005f},{.91f,.016f,.007f},{1.35f,.09f,.018f},{1.7f,.49f,.16f}};
            vec p=add(o,mul(d,dist));
            float u=p.x-__builtin_floorf(p.x),w=p.y-__builtin_floorf(p.y);
            float side=n.z==0;
            if(!side){
                int x=(int)__builtin_floorf(p.x)+9,y=(int)__builtin_floorf(p.y)+1;
                // Chamfer the pixel boundaries and give the brightest facets extra polish.
                float k=.085f;
                float bevel=.4f+.05f*v;
                n.x=bevel*(sat(1-(1-u)/k)-sat(1-u/k));
                n.y=bevel*(sat(1-(1-w)/k)-sat(1-w/k));
                if(!cell(x-1,y))n.x-=sat(1-u/.17f);
                if(!cell(x+1,y))n.x+=sat(1-(1-u)/.17f);
                if(!cell(x,y+1))n.y+=sat(1-(1-w)/.17f);
                if(!cell(x,y-1))n.y-=sat(1-w/.17f);
            }else{
                float z=(p.z+1.65f)/3.3f;
                n.z=.88f*(sat((z-.94f)*17)-sat((.06f-z)*17));
            }
            n=unit(n);
            float spec=shine(dot(n,unit(add(lamp,mul(d,-1)))));
            float edge=sat(dot(n,(vec){.88f,.46f,-.12f}));
            float height=sat(p.y/4);
            vec tint=mul(palette[v],(.41f+1.06f*sat(dot(n,lamp)))*(.6f+.4f*height));
            if(side)tint=add(mul(tint,.56f),(vec){.042f,.002f,.006f});
            tint=add(tint,mul((vec){.43f,.029f,.018f},edge*edge));
            tint=add(tint,mul((vec){1,.61f,.43f},spec*(.22f+.1f*v)));
            return add(sum,mul(tint,energy));
        }
        if(floorT<wallT){
            PATH(4*bounce+2);
            vec p=add(o,mul(d,floorT)),sn;
            float t;
            int shadow=sprite(add(p,(vec){0,.01f,0}),lamp,&t,&sn SITE(3*bounce+1));
            float glow=1/(1+.028f*p.x*p.x+.16f*p.z*p.z);
            vec base=add((vec){.009f,.012f,.025f},mul((vec){.26f,.013f,.004f},glow));
            // Cosine-weighted hemisphere ray for contact shadow and red bounce.
            float u=((rng&65535)+.5f)/32768.f-1;
            float w=((rng>>16)+.5f)/32768.f-1;
            vec indirect={u*__builtin_sqrtf(1-w*w*.5f),__builtin_sqrtf((1-u*u)*(1-w*w)),
                          w*__builtin_sqrtf(1-u*u*.5f)};
            int bounceColor=sprite(add(p,(vec){0,.01f,0}),indirect,&t,&sn SITE(3*bounce+2));
            float occ=bounceColor?1/(1+.06f*t*t):0;
            base=add(mul(base,1-.78f*occ),mul((vec){.018f,.0007f,.0001f},occ*bounceColor));
            sum=add(sum,mul(base,energy*(shadow?.22f:1.f)));
            // Glossy floor. Integrate a spread of reflected rays over the pixel.
            energy*=.39f;
            d=unit((vec){d.x+.021f*u,-d.y,d.z+.021f*w});
            o=p;o.y=.005f;
        }else{
            PATH(4*bounce+3);
            vec p=add(o,mul(d,wallT));
            float r=(p.x+7)*(p.x+7)+(p.y-6)*(p.y-6);
            float glow=1/(1+.007f*r);
            return add(sum,mul((vec){.006f+.14f*glow,.008f+.023f*glow,.024f+.058f*glow},energy));
        }
    }
    return sum;
}

