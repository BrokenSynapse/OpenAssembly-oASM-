/* Compact software transform + hardware triangle pipeline.
   A closed 20 x 10 indexed mesh, backface rejection, far-to-near painter order.
   The fixed-function GPU has no depth buffer or vertex shader. */
#define RINGS 20
#define SIDES 10
#define VERTS (RINGS*SIDES)
struct vertex { vec p; int x,y; };
struct face { unsigned a,b,c,rgb;float depth; };
static struct vertex vertices[VERTS];
static struct face faces[VERTS*2];
static unsigned visible,triangles;
static float sine(int i){
    static const float table[]={0,.156434f,.309017f,.45399f,.587785f,.707107f,
        .809017f,.891007f,.951057f,.987688f,1};
    i%=40;
    return (i>=20?-1.f:1.f)*table[i%20>10?20-i%20:i%20];
}
static vec sub(vec a,vec b){return add(a,mul(b,-1));}
static vec cross(vec a,vec b){
    return (vec){a.y*b.z-a.z*b.y,a.z*b.x-a.x*b.z,a.x*b.y-a.y*b.x};
}
static void facet(unsigned a,unsigned b,unsigned c){
    vec p=vertices[a].p,q=vertices[b].p,r=vertices[c].p;
    vec n=unit(cross(sub(q,p),sub(r,p)));
    if(dot(n,p)>=0)return;
    float key=sat(dot(n,(vec){-.53f,.65f,-.54f}));
    float rim=sat(dot(n,(vec){.93f,-.26f,.25f}));
    float gloss=shine(dot(n,(vec){-.30f,.36f,-.882f}));
    int red=31*sat(.08f+.08f*key+gloss+rim);
    int green=63*sat(.14f+.67f*key+gloss+.09f*rim);
    int blue=31*sat(.32f+.65f*key+gloss+.22f*rim);
    struct face f={vertices[a].x<<16|vertices[a].y,vertices[b].x<<16|vertices[b].y,
                   vertices[c].x<<16|vertices[c].y,(red<<11)|(green<<5)|blue,p.z+q.z+r.z};
    unsigned i=visible++;
    while(i && faces[i-1].depth<f.depth){faces[i]=faces[i-1];i--;}
    faces[i]=f;
}
static int torus(unsigned frame){
    float sa=sine(frame+3),ca=sine(frame+13),sb=sine(frame/2),cb=sine(frame/2+10);
    for(int i=0;i<RINGS;i++)for(int j=0;j<SIDES;j++){
        float radius=1.45f+.56f*sine(j*4+10);
        float x=radius*sine(2*i+10),y=radius*sine(2*i),z=.56f*sine(j*4);
        float v=y*ca-z*sa,d=z*ca+y*sa;
        vec p={x*cb+d*sb,v,5.9f+d*cb-x*sb};
        float f=frame_height*1.22f/p.z;
        vertices[i*SIDES+j]=(struct vertex){p,(int)(frame_width*.5f+p.x*f),(int)(frame_height*.5f-p.y*f)};
    }
    visible=0;
    for(int i=0;i<RINGS;i++)for(int j=0;j<SIDES;j++){
        int k=(i+1)%RINGS,l=(j+1)%SIDES;
        int a=i*SIDES+j,b=k*SIDES+j,c=k*SIDES+l,d=i*SIDES+l;
        facet(a,b,c);facet(a,c,d);
    }
    if(!box(0,0,480,270,0x0845))return 0;
    for(unsigned i=0;i<visible;i++){
        struct face f=faces[i];
        while(!gfx_triangle(f.a,f.b,f.c,f.rgb))if(!retry())return 0;
    }
    return 1;
}
