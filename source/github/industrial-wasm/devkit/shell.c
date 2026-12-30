#include "devkit.h"
#include "industrial.h"
#include "peripheral.h"
#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#include <ctype.h>

#define LIMIT (1024u*1024)
#define MAX_FILES 256
#define TERM(op,a,b) ioc_request(8,op,a,b)
typedef struct {char name[96];unsigned offset,size;int dev;} File;
static File files[MAX_FILES];
static unsigned count,tail,end_disk;
static char cwd[96]="/",history[16][256];static unsigned histories;
static int status;
int append(Buffer *b,const void *data,unsigned n){
    if(n>LIMIT-b->size)return 0;
    if(b->size+n+1>b->cap){unsigned cap=(b->size+n+1)*2;unsigned char *p=realloc(b->data,cap);if(!p)return 0;b->data=p;b->cap=cap;}
    if(n)memcpy(b->data+b->size,data,n);b->size+=n;b->data[b->size]=0;return 1;
}
void print_text(const char *s){while(*s)TERM(1,(unsigned char)*s++,0);}
static unsigned word(int dev,unsigned p){return ioc_request(dev,dev==11?7:1,p,0);}
static unsigned u32(const unsigned char *p){return p[0]|p[1]<<8|p[2]<<16|(unsigned)p[3]<<24;}
static int readat(int dev,unsigned off,void *ptr,unsigned n){
    unsigned char temp[1024],*out=ptr;
    while(n){unsigned k=ioc_request(dev,15,off,(uintptr_t)temp);if(!k)return 0;if(k>n)k=n;memcpy(out,temp,k);out+=k;off+=k;n-=k;}return 1;
}
static int path(const char *s,char *dest){
    char tmp[192];int n=snprintf(tmp,sizeof(tmp),"%s%s%s",*s=='/'?"":cwd,*s=='/'||!strcmp(cwd,"/")?"":"/",s);
    if(n<0||n>=sizeof(tmp))return 0;unsigned used=0;char *save=NULL;
    for(char *part=strtok_r(tmp,"/",&save);part;part=strtok_r(NULL,"/",&save)){
        if(!strcmp(part,"."))continue;
        if(!strcmp(part,"..")){while(used && dest[--used]!='/'){}continue;}
        unsigned len=strlen(part);if(used+1+len>=95)return 0;
        dest[used++]='/';for(unsigned i=0;i<len;i++)dest[used++]=tolower((unsigned char)part[i]);
    }
    if(!used)dest[used++]='/';dest[used]=0;return 1;
}
static File *lookup(const char *name){
    char full[96];if(!path(name,full))return NULL;
    for(unsigned i=count;i;i--)if(!strcmp(files[i-1].name,full))return &files[i-1];
    return NULL;
}
#include "../guest/usage_scan.h"
static unsigned usage_entries(unsigned first,unsigned last,const char *dir){
    unsigned bytes=0;
    size_t len=strlen(dir);
    for(unsigned i=first;i<last;i++){
        const char *name=files[i].name;
        if(!strcmp(dir,"/") || (!strncmp(name,dir,len) && (name[len]==0 || name[len]=='/')))
            bytes+=files[i].size;
    }
    return bytes;
}
static File *addfile(const char *name,unsigned pos,unsigned size,int dev){
    File *f=lookup(name);if(!f){if(count==MAX_FILES)return NULL;f=&files[count++];if(!path(name,f->name)){count--;return NULL;}}
    f->offset=pos;f->size=size;f->dev=dev;return f;
}
int load_file(const char *name,Buffer *b){
    File *f=lookup(name);if(!f || f->size>LIMIT)return 0;
    unsigned char *v=malloc(f->size+1);if(!v)return 0;
    if(!readat(f->dev,f->offset,v,f->size)){free(v);return 0;}
    v[f->size]=0;free(b->data);*b=(Buffer){v,f->size,f->size+1};return 1;
}

static void mountfs(void){
    count=tail=end_disk=0;
    unsigned char sec[2048];if(ioc_request(11,0,0,0) && readat(11,32768,sec,2048) && !memcmp(sec+1,"CD001",5)){
        unsigned root=u32(sec+158)*2048,length=u32(sec+166);
        for(unsigned pos=0;pos<length && pos<65536;pos+=2048){
            if(!readat(11,root+pos,sec,2048))break;
            for(unsigned j=0;j+34<=2048 && sec[j];j+=sec[j]){
                unsigned n=sec[j+32];if(sec[j]<34 || j+sec[j]>2048 || n+33>sec[j])break;
                if(sec[j+25]&2 || n>=82)continue;
                char name[96]="/cd/";memcpy(name+4,sec+j+33,n);name[n+4]=0;char *v=strchr(name,';');if(v)*v=0;
                addfile(name,u32(sec+j+2)*2048,u32(sec+j+10),11);
            }
        }
    }
    unsigned capacity=ioc_request(9,0,0,0);unsigned char mbr[512];
    if(!capacity || !readat(9,0,mbr,512) || mbr[510]!=85 || mbr[511]!=170)return;
    for(unsigned i=446;i<510;i+=16)if(mbr[i+4]==0xdb){
        unsigned start=u32(mbr+i+8),len=u32(mbr+i+12);if(!start || !len || start>=capacity/512 || len>capacity/512-start)return;
        tail=start*512;end_disk=tail+len*512;break;
    }
    while(tail && tail+8<=end_disk){
        unsigned size=word(9,tail);if(!size)break;
        unsigned char head[102];if(size<6 || size>end_disk-tail-8 || !readat(9,tail+4,head,2))goto bad;
        unsigned n=head[0]|head[1]<<8;if(!n || n>=96 || n+6>size || !readat(9,tail+6,head,n+4))goto bad;
        unsigned bytes=u32(head+n);head[n]=0;if(bytes!=size-n-6 || head[0]!='/')goto bad;
        if(!addfile((char*)head,tail+10+n,bytes,9))goto bad;
        tail+=4+((size+3)&~3u);
    }
    return;
bad:tail=end_disk=0;print_text("Invalid or oversized data directory; mounted read-only.\n");
}
static int put(const char *name,const unsigned char *data,unsigned size){
    char full[96];if(!tail || !path(name,full) || !strncmp(full,"/cd/",4) || !strcmp(full,"/"))return 0;
    unsigned n=strlen(full),len=n+6+size,aligned=(len+3)&~3u;
    if(aligned+8>end_disk-tail || (!lookup(full) && count>=MAX_FILES))return 0;
    unsigned char *record=calloc(1,aligned);if(!record)return 0;
    record[0]=n;memcpy(record+2,full,n);memcpy(record+2+n,&size,4);memcpy(record+6+n,data,size);
    for(unsigned i=0;i<aligned;i+=4)ioc_request(9,2,tail+4+i,u32(record+i));
    ioc_request(9,2,tail+4+aligned,0);ioc_request(9,2,tail,len);
    addfile(full,tail+10+n,size,9);tail+=4+aligned;free(record);return 1;
}
static void stitch_style(const char *language);
static const char *commands="help clear cls devices ls pwd cd cat edit echo cp mount df du install asm cc exec validate hex bat stitch fastfetch exit";
static int line(char *s,unsigned cap,int recall){
    unsigned used=0,h=histories;s[0]=0;
    for(;;){unsigned c=TERM(13,0,0);if(!c)continue;
        if(c==10||c==13){print_text("\n");s[used]=0;if(recall && used){strcpy(history[histories%16],s);histories++;}return 1;}
        if(c==3 || c==4){print_text("\n");return 0;}
        if(recall && (c==16 || c==14)){if(c==16 && h>(histories>16?histories-16:0))h--;else if(c==14 && h<histories)h++;else continue;
            TERM(10,used,0);strcpy(s,h==histories?"":history[h%16]);used=strlen(s);print_text(s);continue;}
        if(c==8 && used){used--;TERM(10,1,0);}
        else if(c>=32 && c<127 && used+1<cap){s[used++]=c;TERM(1,c,0);}s[used]=0;
    }
}
static void number(unsigned v){char s[20];snprintf(s,sizeof(s),"%u",v);print_text(s);}
static int run(char *text,unsigned depth){
    if(depth>8)return 1;
    text[strcspn(text,"\r")]=0;char *rest=text;while(*rest==' ')rest++;
    if(!*rest || *rest=='#')return 0;
        if(!strncmp(rest,"bg ",3)||!strncmp(rest,"fg ",3)){
            char *command=rest+3;
            int lane=-1;
            if(!strncmp(command,"-j ",3)){
                command+=3;char *end;
                long n=strtol(command,&end,10);
                if(end==command||*end!=' '||!end[1]||n<0||n>65535){print_text("Usage: bg|fg [-j CPU] COMMAND\n");return 1;}
                lane=(int)n;command=end+1;
            }
            int id=ioc_task_fork(*rest=='f',lane);
            if(id<0)print_text("Task unavailable\n");
            else if(!id){status=run(command,depth+1);TERM(45,status,0);return status;}
            else{char message[40];snprintf(message,sizeof(message),"Task %d\n",id);print_text(message);}
            return id<0;
        }
    char *cmd=rest;while(*rest && *rest!=' ')rest++;if(*rest)*rest++=0;
    if(!strcmp(cmd,"echo")){print_text(rest);print_text("\n");return 0;}
    char *save=NULL,*a=strtok_r(rest," ",&save),*b=strtok_r(NULL," ",&save),*c=strtok_r(NULL," ",&save);
    if(!strcmp(cmd,"fastfetch")){
        print_text("  __       __   OS       oASM DevKit\n / /  <>  / /   Runtime  WebAssembly\n| |  oASM | |    CPUs     ");
        number(ioc_cpu_count());print_text("\n \\_\\  />  \\_\\   RAM      ");number(ioc_read(8)/1024);
        print_text(" KiB\n                Uptime   ");number(ioc_read(6)/20);
        print_text(" s\n                HDD      ");number(ioc_request(9,0,0,0));print_text(" bytes\n                Optical  ");
        number(ioc_request(11,3,0,0));print_text(" bytes\n");
        unsigned video=ioc_request(13,0,0,0);
        if(video){print_text("                GPU VRAM ");number(video/1024);print_text(" KiB\n");}
        return 0;
    }
    if(!strcmp(cmd,"stitch")){
        static int active=0;Buffer module={0},in={0},out={0};
        if(active || !(load_file("/stitch.wasm",&module)||load_file("/cd/stitch.was",&module)))return 1;
        stitch_style(a?a:"shell");active=1;int rc=process(&module,&in,&out,2);active=0;free(module.data);free(out.data);return rc;
    }
    if(!strcmp(cmd,"clear") || !strcmp(cmd,"cls")){TERM(1,12,0);return 0;}
    if(!strcmp(cmd,"help")){print_text(commands);print_text("\ncat /cd/help.txt for usage\n");return 0;}
    if(!strcmp(cmd,"devices")){print_text("CPUs ");number(ioc_cpu_count());print_text(" RAM KiB ");number(ioc_read(8)/1024);print_text(" HDD bytes ");number(ioc_request(9,0,0,0));print_text(" optical bytes ");number(ioc_request(11,3,0,0));print_text("\n");return 0;}
    if(!strcmp(cmd,"ls")){char dir[96];if(!path(a?a:cwd,dir))return 1;for(unsigned i=0;i<count;i++){
        const char *name=files[i].name;if(strcmp(dir,"/") && (strncmp(name,dir,strlen(dir)) || name[strlen(dir)]!='/'))continue;print_text(name);print_text("\n");}return 0;}
    if(!strcmp(cmd,"pwd")){print_text(cwd);print_text("\n");return 0;}
    if(!strcmp(cmd,"cd")&&a){char dir[96];if(!path(a,dir))return 1;unsigned n=strlen(dir);int exists=!strcmp(dir,"/");for(unsigned i=0;i<count;i++)exists|=!strncmp(files[i].name,dir,n)&&files[i].name[n]=='/';if(exists)strcpy(cwd,dir);return !exists;}
    if(!strcmp(cmd,"du")){
        char dir[96];if(!path(a?a:cwd,dir))return 1;
        int found=!strcmp(dir,"/");
        size_t len=strlen(dir);
        for(unsigned i=0;!found && i<count;i++)found=!strncmp(files[i].name,dir,len) &&
                (files[i].name[len]==0 || files[i].name[len]=='/');
        if(!found){print_text("Path unavailable\n");return 1;}
        number(usage_scan(0,count,dir,usage_entries));print_text(" bytes\n");return 0;
    }
    if(!strcmp(cmd,"df")){number(tail?end_disk-tail:0);print_text(" writable bytes\n");return 0;}
    if(!strcmp(cmd,"mount")){mountfs();return 0;}
    if(!strcmp(cmd,"install")){
        File *f=lookup("/cd/install.img");
        if(!a || strcmp(a,"confirm") || !f || !ioc_request(9,0,0,0) || ioc_request(9,18,0,0)){
            print_text("Select a blank HDD. Type install confirm.\n");return 1;}
        unsigned sectors=ioc_request(9,0,0,0)/512;
        unsigned data_lba=word(11,f->offset+470);
        if(!data_lba || data_lba>=sectors || f->size>sectors*512)return 1;
        for(unsigned i=2048;i<f->size;i+=2048)if(!ioc_request(11,11,f->offset+i,i))return 1;
        if(!ioc_request(11,11,f->offset,0))return 1;
        unsigned data_sectors=sectors-data_lba;
        ioc_request(9,2,472,(word(9,472)&65535)|(data_sectors<<16));
        ioc_request(9,2,476,(word(9,476)&0xffff0000)|(data_sectors>>16));
        mountfs();print_text("Installed. HDD is bootable.\n");return 0;
    }
    if(!strcmp(cmd,"edit") && a){Buffer buf={0};char row[256];print_text("Replace text. A line with . saves; Ctrl+C cancels.\n");
        int ok=0;while(line(row,sizeof(row),0)){if(!strcmp(row,".")){ok=put(a,buf.data?buf.data:(unsigned char*)"",buf.size);break;}
            if(!append(&buf,row,strlen(row))||!append(&buf,"\n",1))break;}free(buf.data);return !ok;}
    if(!a)return 1;
    Buffer input={0},output={0},tool={0};int rc=1;
    if(!load_file(a,&input)){print_text("File unavailable\n");goto done;}
    if(!strcmp(cmd,"cat")){print_text((char*)input.data);rc=0;}
    else if(!strcmp(cmd,"cp")&&b)rc=!put(b,input.data,input.size);
    else if(!strcmp(cmd,"hex")){char s[8];unsigned start=b?strtoul(b,NULL,0):0;for(unsigned i=start;i<input.size && i-start<128;i++){snprintf(s,sizeof(s),"%02x ",input.data[i]);print_text(s);}print_text("\n");rc=0;}
    else if(!strcmp(cmd,"bat")){char *next=NULL;rc=0;for(char *row=strtok_r((char*)input.data,"\n",&next);row && !rc;row=strtok_r(NULL,"\n",&next))rc=run(row,depth+1);}
    else if(!strcmp(cmd,"exec")||!strcmp(cmd,"validate")){Buffer empty={0};rc=process(&input,&empty,&output,!strcmp(cmd,"validate"));if(output.data)print_text((char*)output.data);}
    else if(!strcmp(cmd,"cc") || !strcmp(cmd,"asm")){
        const char *file=!strcmp(cmd,"cc")?"cc.was":"asm.was";char target[32];snprintf(target,sizeof(target),"/%s",file);
        if((!b || strcmp(b,"-o") || !c) || (!load_file(target,&tool) && (snprintf(target,sizeof(target),"/cd/%s",file),!load_file(target,&tool))))goto done;
        rc=process(&tool,&input,&output,0);
        if(!rc && output.size>=8 && !memcmp(output.data,"\0asm",4))rc=!put(c,output.data,output.size);
        else{if(output.data)print_text((char*)output.data);rc=1;}
    }
done:free(input.data);free(output.data);free(tool.data);return rc;
}
static char st_line[256];
static int st_pos,st_shown,st_history;
static char st_previous[256];
/* The native frontend reads the same theme and definition bytes as OpenOS. */
enum {ST_ARG,ST_CMD,ST_UNKNOWN,ST_KEYWORD,ST_TYPE,ST_FN,ST_CONST,ST_NUM,
      ST_STRING,ST_COMMENT,ST_FLAG,ST_OP,ST_PROMPT,ST_COUNT};
static const char *st_names[ST_COUNT]={"argument","command","unknown","keyword","type","function","constant","number","string","comment","flag","operator","prompt"};
static unsigned st_color[ST_COUNT],st_old_color[256];
static Buffer st_definition;
static int st_shell=1;
static int st_setting(const Buffer *src,const char *key,char *value,unsigned capacity){
    if(!src->data || !capacity)return 0;
    size_t n=strlen(key);const char *p=(char*)src->data;
    while(*p){
        size_t length=strcspn(p,"\r\n");
        if(length>n && p[n]=='=' && !memcmp(p,key,n)){
            size_t copy=length-n-1;if(copy>=capacity)copy=capacity-1;
            memcpy(value,p+n+1,copy);value[copy]=0;return 1;
        }
        p+=length;p+=strspn(p,"\r\n");
    }
    return 0;
}
static int st_word(const char *list,const char *token,unsigned len){
    while(*list){list+=strspn(list," ");unsigned n=strcspn(list," ");if(n==len && !memcmp(list,token,n))return 1;list+=n;}
    return 0;
}
static void stitch_style(const char *language){
    Buffer theme={0};char value[16],pathbuf[96];
    if(!load_file("/default.theme",&theme))load_file("/cd/theme.cfg",&theme);
    for(int i=0;i<ST_COUNT;i++)st_color[i]=st_setting(&theme,st_names[i],value,sizeof(value))?strtoul(value,0,16):0xffffff;
    free(theme.data);free(st_definition.data);st_definition=(Buffer){0};
    st_shell=!strcmp(language,"shell");
    if(strlen(language)>32 || strspn(language,"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-")!=strlen(language))return;
    snprintf(pathbuf,sizeof(pathbuf),"/%s.stlang",language);
    if(!load_file(pathbuf,&st_definition)){snprintf(pathbuf,sizeof(pathbuf),"/cd/%s.lng",language);load_file(pathbuf,&st_definition);}
    st_shown=0;st_history=histories;
}
static void st_colors(unsigned *colors){
    char marker[32]="",words[4096];st_setting(&st_definition,"comment",marker,sizeof(marker));
    for(unsigned i=0;st_line[i];){
        unsigned j=i+1;const char *s=st_line+i;int kind=ST_ARG;
        if(*marker && !strncmp(s,marker,strlen(marker))){j=strlen(st_line);kind=ST_COMMENT;}
        else if(*s==34 || *s==39){while(st_line[j]){char ch=st_line[j++];if(ch==92 && st_line[j])j++;else if(ch==*s)break;}kind=ST_STRING;}
        else if(isalnum((unsigned char)*s)||*s=='_'||*s=='-'){
            while(isalnum((unsigned char)st_line[j])||strchr("_-.",st_line[j]) && st_line[j])j++;
            if(st_shell && !i)kind=st_word(commands,s,j-i)?ST_CMD:st_line[j]?ST_UNKNOWN:ST_ARG;
            else if(isdigit((unsigned char)*s))kind=ST_NUM;
            else if(*s=='-')kind=ST_FLAG;
            else{
                const char *fields[]={"keywords","types","functions","constants"};
                for(int k=0;k<4;k++)if(st_setting(&st_definition,fields[k],words,sizeof(words)) && st_word(words,s,j-i)){kind=ST_KEYWORD+k;break;}
            }
        }else if(ispunct((unsigned char)*s))kind=ST_OP;
        for(;i<j;i++)colors[i]=st_color[kind];
    }
}
int stitch_adapter(int op,int a,int b){
    int len=(int)strlen(st_line);
    switch(op){
    case 0:{
        unsigned k=TERM(13,0,0);
        if(k==4 && !len){st_shown=0;print_text("\n");return -1;}
        if(k==10)return 13;
        if(k==2)return 715;
        if(k==6)return 717;
        return k;
    }
    case 1:
        if(a==3){st_line[0]=0;st_pos=0;}
        if(a==16 || a==14){
            int bottom=histories>16?(int)histories-16:0;
            st_history+=a==16?-1:1;
            if(st_history<bottom)st_history=bottom;
            if(st_history>(int)histories)st_history=histories;
            strcpy(st_line,st_history==(int)histories?"":history[st_history%16]);st_pos=strlen(st_line);
        }else if(a>=32 && a<127 && len<255){
            memmove(st_line+st_pos+1,st_line+st_pos,len-st_pos+1);st_line[st_pos++]=(char)a;
        }
        return 0;
    case 2:
        {
            int prefix=0;unsigned colors[256];st_colors(colors);
            if(!st_shown){TERM(14,st_color[ST_PROMPT],0);print_text("stitch> ");}
            else {
                while(st_previous[prefix] && st_line[prefix]==st_previous[prefix] && colors[prefix]==st_old_color[prefix])prefix++;
                if(st_previous[prefix])TERM(10,strlen(st_previous)-prefix,0);
            }
            for(int i=prefix;i<len;i++){
                if(i==prefix || colors[i]!=colors[i-1])TERM(14,colors[i],0);
                TERM(1,(unsigned char)st_line[i],0);
            }
            memcpy(st_old_color,colors,len*sizeof(colors[0]));strcpy(st_previous,st_line);
            st_shown=len+8;TERM(11,len-st_pos+1,0);return 0;
        }
    case 3:{
        TERM(14,0xffffff,0);print_text("\n");st_shown=0;int leave=!strcmp(st_line,"exit");
        if(!leave && len){strcpy(history[histories++%16],st_line);status=run(st_line,0);if(status)print_text("Command failed\n");}
        st_line[0]=0;st_pos=0;st_history=histories;return !leave;
    }
    case 4:return st_pos;
    case 5:return len;
    case 6:st_pos=a<0?0:a>len?len:a;return 0;
    case 7:
        if(a<0)a=0;if(b>len)b=len;
        if(a<b){memmove(st_line+a,st_line+b,len-b+1);st_pos=a;}
        return 0;
    default:return 0;
    }
}
uint32_t industrial_main(void){
    mountfs();print_text("OpenAssembly Development Kit / HappyBorg Systems\n");
    char hw[]="devices";run(hw,0);char cmd[256];
    for(;;){print_text("DEVKIT> ");if(!line(cmd,sizeof(cmd),1) || !strcmp(cmd,"exit"))break;
        status=run(cmd,0);if(status)print_text("Command failed\n");}
    return 0;
}

