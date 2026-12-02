char *cerberus_prompt_line(const char *prompt,const char *commands,const char *packages){
    unsigned pos=0,len=0,back=0;
    unsigned cycleStem=0,cycleIndex=0;
    int cycling=0;
    ioc_prompt(prompt,0xef6c76);unsigned width=ioc_edit_width();
    line[0]=draft[0]=0;
    for(;;){
        unsigned first=strcspn(line," "),offset=pos>=width?pos-width+1:0;
        unsigned visible=len-offset;if(visible>width)visible=width;
        char shown[COLS+1];unsigned colors[COLS];memcpy(shown,line+offset,visible);
        char quote=0;
        for(unsigned i=0;i<offset+visible;i++){
            char c=line[i];
            unsigned color=i<first?0xef6c76:0xffead5;
            if(quote || c=='"' || c=='\''){
                color=0xb7d789;
                if(quote==c)quote=0;
                else if(!quote)quote=c;
            }else if(c>='0'&&c<='9')color=0xeac574;
            else if(c=='|'||c=='>'||c=='<')color=0xe6a0ba;
            if(i>=offset)colors[i-offset]=color;
        }
        const char *match=NULL;
        unsigned extra=0,stem=cycling?cycleStem:len,count=0;
        const char *choices=NULL;
        unsigned start=!strncmp(line,"pkg install ",12)?12:!strncmp(line,"pkg update ",11)?11:0;
        if(!strncmp(line,"apc -",5)){
            const char *end=strchr(line+5,' ');
            if(end&&strspn(line+5,"ivfnusrmaqdk")==(size_t)(end-line-5))start=end-line+1;
        }
        if(pos==len && start){
            if(line[start]=='"'||line[start]=='\'')start++;
            choices=packages;
        }
        else if(pos==len && !strncmp(line,"apc ",4) && !strchr(line+4,' ')){
            start=4;choices="-i -iv -if -in -rm -rma -s -q -dk -y -yu -c -li -h --help";
        }
        else if(pos==len && !strncmp(line,"pkg ",4) && !strchr(line+4,' ')){
            start=4;choices="install list refresh update";
        }
        else if(pos && pos==len && first==len)choices=commands;
        if(choices){
            // Keep the original prefix while repeated Tab walks the matches.
            for(const char *name=choices;*name;){
                unsigned size=strcspn(name," ");
                if(size>stem-start && start+size<=LINE_MAXIMUM &&
                    !strncmp(name,line+start,stem-start)){
                    if(count==0 || count==cycleIndex){match=name+stem-start;extra=size-(stem-start);}
                    count++;
                }
                name+=size;if(*name)name++;
            }
        }
        unsigned display=visible;
        for(unsigned j=0;!cycling && j<extra && display<width;j++){shown[display]=match[j];colors[display++]=0x707780;}
        ioc_draw(shown,colors,display,pos-offset,0);
        unsigned k=ioc_key();
        if(k!=9){cycling=0;cycleIndex=0;}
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
        else if(k==9 && count){
            memcpy(line+stem,match,extra);pos=len=stem+extra;line[len]=0;
            cycling=1;cycleStem=stem;cycleIndex=(cycleIndex+1)%count;
        }
        else if(k==6 && !cycling && stem==len && extra){
            memcpy(line+len,match,extra);pos=len+=extra;line[len]=0;
        }
        else if(k==9)complete_path(&pos,&len);
        else if(k==2 && pos)pos--;
        else if(k==6 && pos<len)pos++;
        else if((k==8||k==127) && pos){
            memmove(line+pos-1,line+pos,len-pos+1);
            pos--;len--;
        }else if(k>=32 && k<127 && len<LINE_MAXIMUM){
            memmove(line+pos+1,line+pos,len-pos+1);
            line[pos++]=k;len++;
        }
    }
}
