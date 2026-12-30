/* Canonical T4 terminal. Input history and unread bytes are checkpointed in guest RAM. */
#include "../guest/industrial.h"
#include <string.h>
enum { COLS=80, ROWS=25, LINE_MAXIMUM=4096, HISTORY=16 };
static unsigned col,row,started,history_count,history_next,pending_at,pending_end;
static char history[HISTORY][LINE_MAXIMUM+1], line[LINE_MAXIMUM+2], draft[LINE_MAXIMUM+1];
static void console(unsigned op,unsigned a,unsigned b){ioc_request(8,op,a,b);}
static void start_screen(void){if(!started){console(18,1,0);started=1;}}
static void newline(void){
    col=0;
    if(++row==ROWS){
        console(7,(24u<<24)|(80u<<16)|(1u<<8),0xff00);
        console(6,(1u<<24)|(80u<<16)|(24u<<8),' ');
        row--;
    }
}
#ifdef CERBERUS
static char *capture;
static unsigned captured;
void cerberus_capture(char *buffer){capture=buffer;captured=0;}
unsigned cerberus_captured(void){capture=NULL;return captured;}
#endif
static void put(unsigned c){
#ifdef CERBERUS
    if(capture){
        if(captured<65536)capture[captured++]=(char)c;
        else captured=65537;
        return;
    }
#endif
#ifdef K9_DESKTOP
    extern void k9_put(unsigned);
    k9_put(c);
    return;
#endif
    start_screen();
    if(c==12){console(6,(ROWS<<24)|(COLS<<16),' ');col=row=0;return;}
    if(c=='\n'){newline();return;}
    if(c=='\r'){col=0;return;}
    if(c=='\t'){unsigned spaces=8-col%8;while(spaces--)put(' ');return;}
    if(c<32)return;
    if(col>=COLS)newline();
    console(5,row*COLS+col++,c);
}
/* Horizontal scrolling leaves the prompt fixed, including during long pastes. */
static void edit_display(unsigned origin,unsigned pos,unsigned len,int caret){
    static unsigned old[COLS];
    static int previous=-1;
    unsigned width=COLS-origin, offset=pos>=width?pos-width+1:0;
    unsigned base=row*COLS+origin;
    if(previous!=(int)base){
        console(6,(1u<<24)|(width<<16)|(row<<8)|origin,' ');
        for(unsigned i=0;i<width;i++)old[i]=' ';
    }
    for(unsigned i=0;i<width;i++){
        unsigned c=offset+i<len?(unsigned char)line[offset+i]:' ';
        unsigned cell=row*COLS+origin+i;
        int active=caret && offset+i==pos;
        unsigned styled=c|(active?256:0);
        if(old[i]!=styled){
            if(active)console(14,0,0xffffff);
            console(5,cell,c);
            if(active)console(14,0xffffff,0);
            old[i]=styled;
        }
    }
    previous=caret?(int)(row*COLS+origin):-1;
    col=origin+pos-offset;
    console(12,caret?row*COLS+col:(unsigned)-1,0);
}
static void replace_line(const char *s,unsigned *pos,unsigned *len){
    strcpy(line,s);*pos=*len=strlen(s);
}
/* Complete an absolute IOC path through the current component of its name. */
static void complete_path(unsigned *pos,unsigned *len){
    unsigned start=*pos;
    while(start && line[start-1]!=' ')start--;
    if(start==*pos || line[start]!='/')return;
    unsigned typed=*pos-start-1, common=0;
    const char *match=NULL;
    for(unsigned i=0;i<file_count;i++){
        const char *name=files[i].path;
        if(strncmp(name,line+start+1,typed))continue;
        const char *suffix=name+typed;
        unsigned n=strcspn(suffix,"/");
        if(suffix[n]=='/')n++;
        if(!match){match=suffix;common=n;}
        else{
            if(common>n)common=n;
            unsigned j=0;
            while(j<common && match[j]==suffix[j])j++;
            common=j;
        }
    }
    if(!common || common>LINE_MAXIMUM-*len)return;
    memmove(line+*pos+common,line+*pos,*len-*pos+1);
    memcpy(line+*pos,match,common);*pos+=common;*len+=common;
}
static int read_line(void){
    start_screen();if(col>=COLS-1)newline();
    unsigned origin=col,pos=0,len=0,back=0;
    line[0]=0;draft[0]=0;
    static unsigned paste_remaining;
    for(;;){
        if(!paste_remaining)edit_display(origin,pos,len,1);
        unsigned c;
        if(!paste_remaining){
            do { c=ioc_request(8,9,1,0); } while(!c);
            if(c>0x10000)paste_remaining=c-0x10000;
        }
        if(paste_remaining){c=ioc_request(8,2,0,0);paste_remaining--;}
        if(c==10||c==13||c==4){
            edit_display(origin,len,len,0);
            if(c==4 && !len)return 0;
            if(len && (!history_count || strcmp(history[(history_next+HISTORY-1)%HISTORY],line))){
                strcpy(history[history_next],line);history_next=(history_next+1)%HISTORY;
                if(history_count<HISTORY)history_count++;
            }
            if(c!=4){line[len++]='\n';newline();}
            pending_at=0;pending_end=len;return 1;
        }
        if(c==16 && back<history_count){
            if(!back)strcpy(draft,line);
            back++;replace_line(history[(history_next+HISTORY-back)%HISTORY],&pos,&len);
        }else if(c==14 && back){
            back--;replace_line(back?history[(history_next+HISTORY-back)%HISTORY]:draft,&pos,&len);
        }else if(c==2 && pos)pos--;
        else if(c==6 && pos<len)pos++;
        else if(c==1)pos=0;
        else if(c==5)pos=len;
        else if(c==9)complete_path(&pos,&len);
        else if(c==21 || c==23){
            unsigned start=pos;
            if(c==21)start=0;
            else{
                while(start && line[start-1]==' ')start--;
                while(start && line[start-1]!=' ')start--;
            }
            memmove(line+start,line+pos,len-pos+1);len-=pos-start;pos=start;
        }
        else if((c==8||c==127)&&pos){memmove(line+pos-1,line+pos,len-pos+1);pos--;len--;}
        else if(c>=32&&c<127&&len<LINE_MAXIMUM){
            memmove(line+pos+1,line+pos,len-pos+1);line[pos++]=c;len++;
        }
    }
}
