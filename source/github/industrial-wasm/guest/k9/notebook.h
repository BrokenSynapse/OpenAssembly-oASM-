/* Same bounded transfers as cp. Commit a replacement document only after EOF.
 * Keep byte positions even in text mode, including CRLFs and trailing blanks. */
static byte *note;
static int note_len,note_capacity,hex_mode,nibble,crlf;

static int reserve_note(byte **data,int *capacity,int size){
    if(size>MEDIA_MAX)return 0;
    if(size<=*capacity)return 1;
    int cap=*capacity?*capacity:4096;
    while(cap<size)cap*=2;
    if(cap>MEDIA_MAX)cap=MEDIA_MAX;
    byte *buf=realloc(*data,cap);
    if(!buf)return 0;
    *data=buf;*capacity=cap;return 1;
}
static int note_open(const char *src,int media,const char *rel){
    if(dirty){front(NOTES);strcpy(note_status,"Save or discard this note before opening another.");return 1;}
    byte *data=NULL;
    int size=0,cap=0,binary=0,dos=0;
    if(!media){
        unsigned bytes=0;
        data=apc_read(rel,MEDIA_MAX,&bytes);
        if(!data){strcpy(file_status,bytes>MEDIA_MAX?"File exceeds 1 MiB. Nothing truncated.":"Cannot open file.");return 0;}
        size=cap=bytes;
    }
    while(media){
        int n=media_request(MEDIA_READ,src,size,NULL,0);
        if(!n)break;
        if(n<0||n>MEDIA_CHUNK||!reserve_note(&data,&cap,size+n)){
            free(data);strcpy(file_status,n>0&&size+n>MEDIA_MAX?"File exceeds 1 MiB. Nothing truncated.":"Could not read entire file.");return 0;
        }
        memcpy(data+size,media_data,n);size+=n;
    }
    for(int i=0;i<size;i++){
        int c=data[i];
        if(c=='\r'&&i+1<size&&data[i+1]=='\n'){dos=1;i++;}
        else if(c!='\n'&&c!='\t'&&(c<32||c>126)){binary=1;break;}
    }
    free(note);note=data;note_len=size;note_capacity=cap;hex_mode=binary;crlf=dos;
    strcpy(filename,src);strcpy(original,src);namepos=strlen(src);
    caret=top_line=edit_name=dirty=confirm_close=nibble=0;
    note_status[0]=0;front(NOTES);return 1;
}
static int hex_cols(void){return NOTE_COLS>=58?16:8;}
static int note_start(int p){
    if(hex_mode)return p-p%hex_cols();
    int start=p;
    while(start&&note[start-1]!='\n')start--;
    return p-(p-start)%NOTE_COLS;
}
static int note_next(int start){
    if(hex_mode)return start+hex_cols();
    int end=start+NOTE_COLS;
    for(int i=start;i<end&&i<note_len;i++){
        if(note[i]=='\n')return i+1;
        if(note[i]=='\r'&&i+1<note_len&&note[i+1]=='\n')return i+2;
    }
    return end;
}
static int note_prev(int start){
    if(!start)return 0;
    if(hex_mode)return start-hex_cols();
    if(note[start-1]!='\n')return start-NOTE_COLS;
    return note_start(start-(start>1&&note[start-2]=='\r'?2:1));
}
static int note_end(int start){
    int next=note_next(start);
    if(next>note_len)return note_len;
    return next-1-(!hex_mode&&next>=2&&note[next-1]=='\n'&&note[next-2]=='\r');
}
static int note_shift(int start,int rows){
    for(;rows<0&&start;rows++)start=note_prev(start);
    for(;rows>0;rows--){
        int next=note_next(start);
        if(next>note_len)break;
        start=next;
    }
    return start;
}
static void note_move(int rows){
    int from=note_start(caret),to=note_shift(from,rows);
    caret=k9_limit(to+caret-from,to,note_end(to));nibble=0;
}
static void note_scroll(int rows){
    top_line=note_shift(note_start(top_line),rows);
    caret=k9_limit(caret,top_line,note_end(note_shift(top_line,NOTE_ROWS-1)));nibble=0;
}
static void note_click(int col,int row){
    int start=note_shift(top_line,row);
    caret=k9_limit(start+(hex_mode?(col-8)/3:col),start,note_end(start));
    nibble=hex_mode&&caret<note_len&&col>=8&&(col-8)%3==1;
}
static int note_step(int p){
    return !hex_mode&&p+1<note_len&&note[p]=='\r'&&note[p+1]=='\n'?2:1;
}
static void note_key(unsigned scan,int c){
    if(scan==200||scan==208||scan==201||scan==209){
        note_move(scan==200?-1:scan==208?1:scan==201?1-NOTE_ROWS:NOTE_ROWS-1);return;
    }
    int back=caret-1;
    if(!hex_mode&&back>0&&note[back]=='\n'&&note[back-1]=='\r')back--;
    if(scan==203||scan==205||scan==199||scan==207){
        if(scan==203&&caret)caret=back;
        if(scan==205&&caret<note_len)caret+=note_step(caret);
        if(scan==199)caret=note_start(caret);
        if(scan==207)caret=note_end(note_start(caret));
        nibble=0;return;
    }
    if(scan==14||c==8||scan==211){
        if(scan!=211){if(!caret)return;caret=back;}
        if(caret>=note_len)return;
        int len=note_step(caret);
        memmove(note+caret,note+caret+len,note_len-caret-len);note_len-=len;nibble=0;
    }else if(hex_mode&&scan!=210){
        int digit=c>='0'&&c<='9'?c-'0':(c|32)>='a'&&(c|32)<='f'?(c|32)-'a'+10:-1;
        if(digit<0)return;
        if(caret==note_len){
            if(!reserve_note(&note,&note_capacity,note_len+1))goto full;
            note[note_len++]=0;
        }
        if(nibble){note[caret]=(note[caret]&240)|digit;caret++;}
        else note[caret]=(note[caret]&15)|(digit<<4);
        nibble=!nibble;
    }else{
        if(hex_mode)c=0;
        else if(c!=10&&(c<32||c>126))return;
        int len=1+(crlf&&c==10);
        if(!reserve_note(&note,&note_capacity,note_len+len))goto full;
        memmove(note+caret+len,note+caret,note_len-caret);
        if(len==2)note[caret++]='\r';
        note[caret]=c;if(!hex_mode)caret++;
        note_len+=len;nibble=0;
    }
    dirty=1;confirm_close=0;note_status[0]=0;return;
full:
    strcpy(note_status,"Cannot grow file. Check available RAM and 1 MiB limit.");
}
