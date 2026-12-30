/* RedBench uses one outstanding 1 KiB request. Times include the guest/host crossing. */
#define RB_BLOCK 1024u
#define RB_SPAN (32u*RB_BLOCK)
static unsigned char rb_data[RB_BLOCK], rb_header[RB_BLOCK];
static unsigned rb_word(unsigned at){return ioc_request(9,1,at,0);}
static unsigned rb_le(const unsigned char *p){return p[0]|p[1]<<8|p[2]<<16|(unsigned)p[3]<<24;}
static void rb_store(unsigned at,unsigned v){ioc_request(9,2,at,v);}
static int rb_get(unsigned dev,unsigned at,unsigned char *buf){return ioc_request(dev,15,at,(uintptr_t)buf);}
static unsigned rb_oct(const unsigned char *p,unsigned n){
    unsigned v=0;while(n && *p==' '){p++;n--;}
    while(n && *p>='0' && *p<='7'){if(v>0x1fffffffu)return ~0u;v=v*8+*p++-'0';n--;}
    while(n--){if(*p && *p!=' ')return ~0u;p++;}return v;
}
static int rb_match(const unsigned char *p,const char *s){while(*s)if(*p++!=(unsigned char)*s++)return 0;return 1;}
static int rb_zero(unsigned pos,unsigned end,unsigned used){
    while(pos<end && pos<used){
        int n=rb_get(9,pos,rb_data);if(n<=0)return 0;
        for(unsigned i=0;i<(unsigned)n && pos+i<end;i++)if(rb_data[i])return 0;
        pos+=n;
    }return 1;
}
static const char rb_name[]="/.redbench.tmp";
struct rb_file {unsigned header,base,old_lbas,grown;};
/* Only accept the two primary partitions written by our installers. Refuse any
   ambiguous layout, occupied scratch name, or nonzero bytes after the directory. */
static int rb_create(struct rb_file *f,unsigned capacity,unsigned used){
    if(rb_get(9,0,rb_header)<512 || rb_header[510]!=85 || rb_header[511]!=170 ||
       rb_header[450]!=0xda || rb_header[466]!=0xdb || rb_le(rb_header+454)!=1)return 0;
    for(unsigned i=478;i<510;i++)if(rb_header[i])return 0;
    unsigned base=rb_le(rb_header+470),len=rb_le(rb_header+474);
    if(base<=1 || base>capacity/512 || rb_le(rb_header+458)!=base-1 ||
       !len || len>capacity/512-base)return 0;
    unsigned end=(base+len)*512,pos=base*512;
    if(rb_get(9,512,rb_header)<512 || !rb_match(rb_header,"boot.wasm") || !rb_match(rb_header+257,"ustar"))return 0;
    int tar=rb_match(rb_header+265,"Python ");
    if(!tar && !rb_match(rb_header+265,"Lua ") && !rb_match(rb_header+265,"IOC DevKit") && !rb_match(rb_header+265,"oASM DevKit"))return 0;
    while(pos<end){
        unsigned char *h=rb_header;
        int n=pos>=used?0:rb_get(9,pos,h);
        if(n==0 && pos<used)return 0;
        if(tar){
            if(n<512)return 0;
            if(!h[0])break;
            unsigned sum=0;for(unsigned i=0;i<512;i++)sum+=i>=148 && i<156?32:h[i];
            unsigned size=rb_oct(h+124,12);
            if(!rb_match(h+257,"ustar") || sum!=rb_oct(h+148,8) || end-pos<512 ||
               size>end-pos-512 || rb_match(h,rb_name+1))return 0;
            pos+=512+((size+511)&~511u);
        }else{
            if(!n)break;
            if(n<4)return 0;
            unsigned size=rb_le(h);if(!size)break;
            unsigned names=h[4]|h[5]<<8;
            if(n<10 || !names || names>255 || n<10+(int)names || size<6+names ||
               h[6]!='/' || rb_match(h+6,rb_name) || rb_le(h+6+names)!=size-6-names ||
               size>end-pos-4)return 0;
            pos+=4+((size+3)&~3u);
        }
    }
    unsigned nameLen=sizeof(rb_name)-1,header=tar?512:10+nameLen;
    unsigned finish=pos+header+RB_SPAN+(tar?1024:8);
    if(finish>capacity || (!tar && finish>end) || (tar && (end-pos<1024 || used>end)) ||
       !rb_zero(pos,finish,used))return 0;
    f->header=pos;f->base=pos+header;f->old_lbas=len;
    if(finish>end){
        unsigned newlen=(finish+511)/512-base;
        // This 16 MiB drive uses at most 32768 sectors, so only the low halfword changes.
        rb_store(472,(rb_word(472)&65535)|(newlen<<16));f->grown=1;
    }
    for(unsigned i=0;i<RB_BLOCK;i++)rb_header[i]=0;
    if(tar){
        for(unsigned i=1;i<=nameLen;i++)rb_header[i-1]=rb_name[i];
        rb_header[156]='0';
        const char *magic="ustar";for(unsigned i=0;i<5;i++)rb_header[257+i]=magic[i];
        rb_header[263]=rb_header[264]='0';
        unsigned v=RB_SPAN;for(int i=134;i>=124;i--){rb_header[i]='0'+(v&7);v>>=3;}
        unsigned sum=8*32;for(unsigned i=0;i<512;i++)sum+=rb_header[i];
        for(int i=153;i>=148;i--){rb_header[i]='0'+(sum&7);sum>>=3;}rb_header[155]=' ';
    }else{
        unsigned size=6+nameLen+RB_SPAN;
        for(unsigned i=0;i<4;i++)rb_header[i]=size>>(8*i);
        rb_header[4]=nameLen;
        for(unsigned i=0;i<nameLen;i++)rb_header[6+i]=rb_name[i];
        for(unsigned i=0;i<4;i++)rb_header[6+nameLen+i]=RB_SPAN>>(8*i);
    }
    rb_store((finish-4)&~3u,0);
    for(unsigned i=4;i<header;i+=4)rb_store(pos+i,rb_le(rb_header+i));
    rb_store(pos,rb_le(rb_header));return 1;
}
static void rb_remove(struct rb_file f){
    rb_store(f.header,0);
    for(unsigned i=0;i<RB_BLOCK;i++)rb_data[i]=0;
    for(unsigned i=0;i<RB_SPAN;i+=RB_BLOCK)ioc_request(9,19,f.base+i,(uintptr_t)rb_data);
    for(unsigned i=4;i<f.base-f.header;i+=4)rb_store(f.header+i,0);
    if(f.grown)rb_store(472,(rb_word(472)&65535)|(f.old_lbas<<16));
}
struct rb_score {unsigned rate,us,ok;};
static unsigned char rb_expected[RB_SPAN/RB_BLOCK];
static struct rb_score rb_measure(unsigned dev,unsigned base,unsigned span,int write,int random){
    struct rb_score result={0};unsigned blocks=span/RB_BLOCK;
    if(!blocks)return result;
    unsigned start=now(),elapsed=0,count=0,rng=73531;
    do{
        unsigned idx=random?(rng=mix(rng))%blocks:count%blocks;
        unsigned addr=base+idx*RB_BLOCK;
        if(write){
            unsigned char stamp=(unsigned char)(count+1+random*91);
            rb_expected[idx]=stamp;
            for(unsigned j=0;j<RB_BLOCK;j++)rb_data[j]=(unsigned char)(stamp+j*17+idx);
        }
        if(ioc_request(dev,write?19:15,addr,(uintptr_t)rb_data)!=RB_BLOCK)return result;
        count++;elapsed=now()-start;
    }while(elapsed<750 || count<32);
    result.ok=1;result.rate=rate((uint64_t)count*RB_BLOCK,elapsed,1048576);
    result.us=(unsigned)(((uint64_t)elapsed*1000+count/2)/count);return result;
}
static void rb_line(const char *label,struct rb_score s){
    text(label);if(!s.ok){text("unavailable\n");return;}
    decimal(s.rate);text(" MiB/s  ");number(s.us);text(" us/op avg\n");
}
static struct rb_score rb_scores[6],rb_stream[2];
static struct rb_score rb_large(unsigned dev,unsigned span){
    struct rb_score s={0};
    unsigned blocks=span/16384;
    if(!blocks)return s;
    unsigned start=now(),ms,count=0;
    do{
        if(ioc_request(dev,21,count%blocks*16384,(uintptr_t)ram)!=16384)return s;
        count++;ms=now()-start;
    }while(ms<750);
    s.rate=rate((uint64_t)count*16384,ms,1048576);
    s.us=(ms*1000+count/2)/count;s.ok=1;return s;
}
static int rb_scratch,rb_verified;
static int rb_writes;
static void rb_test(void){
    unsigned used=ioc_request(9,18,0,0),cap=ioc_request(9,0,0,0);
    struct rb_file f={0};rb_scratch=rb_writes && cap<= (16u<<20) && rb_create(&f,cap,used);
    unsigned base=rb_scratch?f.base:0,span=rb_scratch?RB_SPAN:used;
    if(rb_scratch){
        rb_scores[2]=rb_measure(9,base,span,1,0);
        rb_scores[3]=rb_measure(9,base,span,1,1);
        rb_verified=1;
        for(unsigned i=0;i<RB_SPAN/RB_BLOCK;i++){
            if(rb_get(9,base+i*RB_BLOCK,rb_data)!=RB_BLOCK){rb_verified=0;break;}
            for(unsigned j=0;j<RB_BLOCK;j++)
                if(rb_data[j]!=(unsigned char)(rb_expected[i]+j*17+i))rb_verified=0;
        }
    }
    rb_scores[0]=rb_measure(9,base,span,0,0);rb_scores[1]=rb_measure(9,base,span,0,1);
    if(rb_scratch)rb_remove(f);
    unsigned bytes=ioc_request(11,18,0,0);
    rb_stream[0]=rb_large(9,used);rb_stream[1]=rb_large(11,bytes);
    rb_scores[4]=rb_measure(11,0,bytes,0,0);rb_scores[5]=rb_measure(11,0,bytes,0,1);
}
static void rb_report(void){
    rb_line("Disk sequential read: ",rb_scores[0]);rb_line("Disk random read: ",rb_scores[1]);
    if(rb_scratch){rb_line("Disk sequential write: ",rb_scores[2]);rb_line("Disk random write: ",rb_scores[3]);
        text(rb_verified?"Scratch verified and removed.\n":"Scratch verification failed.\n");}
    else text(rb_writes?"Writes skipped: no safe scratch file.\n":"Read-only pass. Scratch writes disabled.\n");
    rb_line("M-Disc sequential read: ",rb_scores[4]);rb_line("M-Disc random read: ",rb_scores[5]);
    rb_line("Disk sequential 16 KiB: ",rb_stream[0]);rb_line("M-Disc sequential 16 KiB: ",rb_stream[1]);
}
