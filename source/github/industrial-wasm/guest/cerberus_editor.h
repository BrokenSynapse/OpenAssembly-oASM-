char *cerberus_prompt_line(const char *prompt,const char *commands,const char *packages){
    unsigned pos=0,len=0,back=0;
    unsigned cycleStem=0,cycleIndex=0;
    char drives[32*5+1]={0};
    int cycling=0;
    ioc_prompt(prompt,0xef6c76);unsigned width=ioc_edit_width();
    line[0]=draft[0]=0;
    for(;;){
        unsigned offset=pos>=width?pos-width+1:0;
        unsigned visible=len-offset;if(visible>width)visible=width;
        char shown[COLS+1];unsigned colors[COLS],display,count,extra,stem=cycling?cycleStem:len;
        int driveChoice;
        const char *match=cerberus_hint(line,pos,len,width,offset,visible,LINE_MAXIMUM,0xef6c76,
            commands,packages,drives,cycling,stem,cycleIndex,shown,colors,&display,&count,&extra,&driveChoice);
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
#ifdef STITCH_INLINE
        else if(k==9 && !driveChoice){
            extern void mount_complete(char *,unsigned *,unsigned *,unsigned);
            mount_complete(line,&pos,&len,LINE_MAXIMUM);
        }
#else
        else if(k==9)complete_path(&pos,&len);
#endif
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
