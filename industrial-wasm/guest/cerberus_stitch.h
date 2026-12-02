/* Native adapter for the packaged Stitch key export. */
static void stitch_move(int target,unsigned *pos,unsigned *len){
    *pos=target<0?0:(unsigned)target>*len?*len:(unsigned)target;
}
static void stitch_erase(int a,int b,unsigned *pos,unsigned *len){
    if(a<0)a=0;if(b>(int)*len)b=*len;
    if(a>=b)return;
    memmove(line+a,line+b,*len-b+1);*len-=b-a;*pos=a;
}
static void stitch_edit(unsigned key,unsigned *pos,unsigned *len){
    if(key<32||key>=127||*len>=LINE_MAXIMUM)return;
    memmove(line+*pos+1,line+*pos,*len-*pos+1);line[(*pos)++]=key;(*len)++;
}
#include "cerberus_stitch_generated.h"
static int optical_bytes(unsigned at,unsigned char *out,unsigned n){
    unsigned char buf[1024];
    while(n){
        unsigned got=ioc_request(11,15,at,(uintptr_t)buf);
        if(!got||got>sizeof(buf))return 0;
        if(got>n)got=n;memcpy(out,buf,got);at+=got;out+=got;n-=got;
    }
    return 1;
}
int cerberus_stitch_ready(void){
    Handle h;unsigned char bytes[sizeof(stitch_module)];
    if(lookup("lib/stitch.wasm",15,&h)||h.kind!=4)return 0;
    Entry *e=&files[h.file];
    return e->size==sizeof(bytes)&&diskread(e->start,bytes,sizeof(bytes))&&!memcmp(bytes,stitch_module,sizeof(bytes));
}
const char *cerberus_stitch_install(void){
    unsigned char vol[190],rec[256],bytes[sizeof(stitch_module)];
    if(!optical_bytes(32768,vol,sizeof(vol))||memcmp(vol,"\1CD001",6))return "Insert the Stitch M-Disc";
    unsigned root=le(vol+158),size=le(vol+166);
    if(root>32767||size>65536)return "Invalid optical directory";
    for(unsigned at=0;at<size;){
        if(!optical_bytes(root*2048+at,rec,1))break;
        unsigned n=rec[0];if(!n){at=(at/2048+1)*2048;continue;}
        if(n<34||at+n>size||!optical_bytes(root*2048+at,rec,n))break;
        if(n>=45 && rec[32]==12 && !memcmp(rec+33,"STITCH.WAS;1",12)){
            if(le(rec+10)!=sizeof(bytes)||le(rec+2)>32767||!optical_bytes(le(rec+2)*2048,bytes,sizeof(bytes))||
               memcmp(bytes,stitch_module,sizeof(bytes)))return "Unsupported Stitch core version";
            return ioc_addfile("lib/stitch.wasm",bytes,sizeof(bytes));
        }
        at+=n;
    }
    return "Stitch package missing from drive D";
}
char *cerberus_stitch_line(const char *prompt,const char *commands){
    unsigned pos=0,len=0,back=0;
    ioc_prompt(prompt,0xf0ab59);unsigned width=ioc_edit_width();
    line[0]=draft[0]=0;
    for(;;){
        unsigned first=strcspn(line," "),offset=pos>=width?pos-width+1:0;
        unsigned visible=len-offset;if(visible>width)visible=width;
        char shown[COLS+1];unsigned colors[COLS];memcpy(shown,line+offset,visible);
        for(unsigned i=0;i<visible;i++)colors[i]=offset+i<first?0x60cf79:0xeeeeee;
        const char *match=NULL;unsigned extra=0;
        if(pos && pos==len && first==len){
            for(const char *s=commands;*s;){
                unsigned n=strcspn(s," ");
                if(n>len&&!strncmp(s,line,len)){match=s+len;extra=n-len;break;}
                s+=n;if(*s)s++;
            }
        }
        unsigned display=visible;
        for(unsigned j=0;j<extra && display<width;j++){shown[display]=match[j];colors[display++]=0x707780;}
        ioc_draw(shown,colors,display,pos-offset,0);
        unsigned k=ioc_key();
        if(k==10||k==13||k==4){
            ioc_draw(shown,colors,visible,visible,1);
            if(k==4&&!len)return NULL;
            if(len&&(!history_count||strcmp(line,history[(history_next+HISTORY-1)%HISTORY]))){
                strcpy(history[history_next],line);history_next=(history_next+1)%HISTORY;
                if(history_count<HISTORY)history_count++;
            }
            return line;
        }
        if(k==16&&back<history_count){if(!back)strcpy(draft,line);back++;replace_line(history[(history_next+HISTORY-back)%HISTORY],&pos,&len);}
        else if(k==14&&back){back--;replace_line(back?history[(history_next+HISTORY-back)%HISTORY]:draft,&pos,&len);}
        else if((k==9||k==6)&&extra){memcpy(line+len,match,extra);pos=len+=extra;line[len]=0;}
        else if(k==9)complete_path(&pos,&len);
        else stitch_key(k==2?715:k==6?717:k==127?8:k,&pos,&len);
    }
}
