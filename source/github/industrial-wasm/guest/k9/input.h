static void close_app(int app){
    if(app<0)return;
    if(app==NOTES&&dirty){
        if(!confirm_close){confirm_close=1;strcpy(note_status,"Unsaved. Close again to discard or press F9 to save.");return;}
        dirty=confirm_close=caret=edit_name=0;note_len=top_line=hex_mode=nibble=crlf=original[0]=note_status[0]=0;
        strcpy(filename,"/1/home/note.txt");namepos=strlen(filename);
    }
    if(restored[app].w){win[app]=restored[app];restored[app].w=0;}
    remove_app(app);
}
static void run_command(void){
    close_app(RUN);front(TERMINAL);dispatch(run);run[0]=0;runpos=0;
}
static Window initial;
static int edges;
static void settle(int x,int y){
    Window *f=win+drag;
    int l=initial.x,t=initial.y,r=l+initial.w,b=t+initial.h;
    if(!edges){
        f->x=k9_limit(x-dx,BAR,W-f->w);f->y=k9_limit(y-dy,0,H-f->h);
    }else{
        if(edges&1)l=k9_limit(x-dx,BAR,r-min_w(drag));
        if(edges&2)r=k9_limit(x-dx+initial.w,l+min_w(drag),W);
        if(edges&4)t=k9_limit(y-dy,0,b-min_h(drag));
        if(edges&8)b=k9_limit(y-dy+initial.h,t+min_h(drag),H);
        f->x=l;f->y=t;f->w=r-l;f->h=b-t;
        if(drag==FILES){offset=0;choose(selected);}
    }
}
static void scroll_by(int delta,int before){
    int prior=scroll;
    int cap=visible_lines()-term_rows();
    scroll=k9_limit(scroll+delta,0,cap<0?0:cap);
    repaint=(menu||before==FULL_DESKTOP)?FULL_DESKTOP:(prior==scroll?before:TERMINAL_ONLY);
}
static void pointer(int kind,int x,int y,int button_id){
    int before=repaint;
    if(kind==1&&drag<0&&pressed_icon<0&&!popup)return;
    repaint=FULL_DESKTOP;
    if(kind==2){
        if(drag>=0)settle(x,y);
        else if(pressed_icon<0)repaint=before;
        drag=-1;
        if(!button_id&&pressed_icon>=0){
            int i=pressed_icon;
            drag_tile(x,y,1);
            pressed_icon=-1;
            if(!moving_icon)open_tile(i);
            moving_icon=0;
        }
        return;
    }
    if(pressed_icon>=0){
        if(kind==1){drag_tile(x,y,0);return;}
        if(kind!=0)return;
        // A lost mouse-up (for example, closing the monitor) must not lock input.
        arrange_tiles();
    }
    if(popup){
        if(kind==0)popup_click(x,y);
        else if(kind==1&&popup!=CTX_NEW&&popup!=CTX_DELETE){
            int row=context_hit(x,y);
            if(row>=0)pick=row;
        }
        return;
    }
    if(kind==1){
        if(drag>=0)settle(x,y);
        return;
    }
    if(kind==3){
        int delta=button_id?-4:4;
        if(active()==TERMINAL)scroll_by(-delta,before);
        if(active()==NOTES)note_scroll(delta);
        if(active()==FILES)choose(selected+delta*columns());
        return;
    }
    drag=-1;
    if(button_id&&x<BAR){menu=0;return;}
    if(x<BAR){
        if(y>=START_Y&&y<START_Y+START_W){menu=!menu;choice=0;return;}
        menu=0;
        if(y>=TRAY_Y){open_app(WELCOME);return;}
        for(int a=0;a<APPS;a++)if(win[a].open&&y>=task_y[a]&&y<task_y[a]+TASK_W){
            if(a==active())win[a].minimized=1;else front(a);
            return;
        }
        return;
    }
    if(menu){
        menu=0;
        if(x>=BAR+3&&x<BAR+146&&y>=6&&y<216)open_app(entries[(y-6)/30]);
        return;
    }
    int id=-1;
    for(int i=count-1;i>=0;i--){
        Window f=win[stack[i]];
        if(!f.minimized&&x>=f.x&&x<f.x+f.w&&y>=f.y&&y<f.y+f.h){id=stack[i];break;}
    }
    if(button_id){
        if(id<0||id==FILES)context_open(id,x,y);
        return;
    }
    if(id<0){
        press_tile(x,y);
        return;
    }
    int already=id==active();
    front(id);
    Window *f=&win[id];x-=f->x;y-=f->y;
    edges=(x<5?1:x>=f->w-5?2:0)|(y<5?4:y>=f->h-5?8:0);
    if(!restored[id].w&&(edges||(y<22&&x<f->w-60))){
        drag=id;dx=x;dy=y;initial=*f;
        if(already)repaint=before;
        return;
    }
    if(y<22){
        if(x>=f->w-22)close_app(id);
        else if(x>=f->w-41)f->minimized=1;
        else if(x>=f->w-60){
            if(restored[id].w){*f=restored[id];restored[id].w=0;}
            else{restored[id]=*f;*f=(Window){BAR,0,W-BAR,H,1,0};}
        }

        return;
    }
    y-=22;
    if(id==SETTINGS||id==WELCOME||id==COLLECTION){
        x-=(f->w-min_w(id))/2;y-=(f->h-min_h(id))/2;
    }
    switch(id){
    case COLLECTION:collection_click(x,y);break;
    case WELCOME:
        if(x>=160&&x<402){
            if(y>=70&&y<178)open_app((int[]){FILES,TERMINAL,NOTES}[(y-70)/36]);
            if(y>=197&&y<217){
                if(x>=334)close_app(id);
                else if(x<278){prefs[1]=!prefs[1];save_prefs();}
            }
        }
        break;
    case RUN:
        if(y>=f->h-50&&y<f->h-30&&x>=f->w-160){if(x<f->w-87)run_command();else close_app(id);}
        else if(y>=26&&y<=46)runpos=k9_limit((x-17)/6+k9_limit(runpos-(f->w-39)/6+1,0,CMD),0,strlen(run));
        break;
    case SETTINGS:
        if(x>=13&&x<285&&y>=32&&y<61){prefs[0]=(x-13)/34;save_prefs();}
        if(y>=74&&y<90&&x>=14&&x<131){prefs[1]=!prefs[1];save_prefs();}
        if(y>=315&&y<335){
            if(x>=150&&x<174)scale_step(-1);
            if(x>=256&&x<280)scale_step(1);
        }
        if(!selected_mode)break;
        if((x>=98&&x<118)||(x>=260&&x<280)){
            if(y>=133&&y<153)display_step(0,x<118?-1:1);
            if(y>=160&&y<180)display_step(1,x<118?-1:1);
        }
        if(y>=244&&y<264&&((x>=14&&x<104)||(x>=193&&x<280)))display_button(x<104);
        break;
    case FILES:
        if(y>=6&&y<26&&x>=8&&x<440)file_action((x-8)/72);
        else if(y>=54&&y<54+file_height()&&x>=14+file_width())choose(selected+(y<74?-columns():y>=34+file_height()?columns():y<54+file_height()/2?-page_size():page_size()));
        else{
            int i=item_at(x,y);
            if(i>=0){if(selected==i)file_action(2);else choose(i);}
        }
        break;
    case NOTES:
        if(y>=7&&y<27&&x>=f->w-81)save_note();
        else if(y>=7&&y<27){edit_name=1;namepos=k9_limit((x-46)/6+k9_limit(namepos-(f->w-144)/6+1,0,100),0,strlen(filename));}
        else if(y>=33&&y<f->h-41){
            edit_name=0;note_click((x-12)/6,(y-38)/12);
        }
        break;
    }
}
static int edit(char *s,int *pos,int cap,unsigned scan,unsigned c){
    int n=strlen(s),p=*pos;
    if(scan==203){if(p)(*pos)--;}
    else if(scan==205){if(p<n)(*pos)++;}
    else if(scan==199)*pos=0;
    else if(scan==207)*pos=n;
    else if(scan==14||c==8){
        if(p){memmove(s+p-1,s+p,n-p+1);(*pos)--;return 1;}
    }else if(scan==211){
        if(p<n){memmove(s+p,s+p+1,n-p);return 1;}
    }else if(n<cap&&((c>=32&&c<=126))){
        memmove(s+p+1,s+p,n-p+1);s[p]=c;(*pos)++;return 1;
    }
    return 0;
}
static void key(unsigned scan,unsigned c){
    int previous_damage=repaint;
    repaint=FULL_DESKTOP;
    int enter=scan==28||scan==156||c==10||c==13;
    if(pressed_icon>=0){if(scan==1||c==27)arrange_tiles();return;}
    if(popup){popup_key(scan,c,enter);return;}
    int id=active();
    if(id==COLLECTION&&!menu&&master_page&&(scan==1||c==27)){selected_title=3+master_page;master_page=0;return;}
    if(scan==1||c==27){if(menu)menu=0;else close_app(id);return;}
    if(scan==68){menu=!menu;choice=0;return;}
    if(menu){
        if(scan==208||scan==200)choice=(choice+(scan==208?1:6))%7;
        if(enter)open_app(entries[choice]);
        return;
    }
    if(scan==59){open_app(WELCOME);return;}
    if(scan==60){open_app(TERMINAL);return;}
    if(scan==61){open_app(FILES);return;}
    if(scan==62){open_app(RUN);return;}
    if(scan==63){
        drive_names[0]=0;refresh_shortcuts(~0u);
        if(id==FILES)browse(folder);
        return;
    }
    if(scan==64&&count){front(stack[0]);return;}
    if(scan==65){open_app(NOTES);return;}
    if(scan==66){open_app(SETTINGS);return;}
    if(id==COLLECTION){collection_key(scan,enter);return;}
    if(id==SETTINGS&&(c=='+'||c=='='||c=='-'||scan==12||scan==13)){
        scale_step(c=='-'||scan==12?-1:1);return;
    }
    if(id==SETTINGS&&selected_mode){
        if(enter)display_button(0);
        if(scan==203||scan==205)display_step(0,scan==203?-1:1);
        if(scan==200||scan==208)display_step(1,scan==200?-1:1);
    }else if(id==TERMINAL){
        if(!enter&&!scroll&&scan!=201&&scan!=209&&previous_damage<TERMINAL_ONLY)
            repaint=PROMPT_ONLY;
        if(scan==15||c==9||(scan==205&&command[k9_cursor]==0)){
            terminal_complete(scan==15||c==9);return;
        }
        cycling=cycle_index=0;
        if(enter){drive_names[0]=0;dispatch(command);k9_cursor=0;command[0]=0;}
        else if(scan==200||scan==208){
            recall=k9_limit(recall+(scan==200?1:-1),0,k9_limit(total,0,16));
            strcpy(command,recall?recent[(total-recall)%16]:"");k9_cursor=strlen(command);
        }else if(scan==201||scan==209)scroll_by(scan==201?term_rows():-term_rows(),previous_damage);
        else{scroll=0;edit(command,&k9_cursor,CMD,scan,c);}
    }else if(id==RUN){
        if(enter)run_command();else edit(run,&runpos,CMD,scan,c);
    }else if(id==NOTES){
        if(scan==67){save_note();return;}
        if(scan==15||c==9){edit_name=!edit_name;return;}
        if(edit_name){
            if(enter)edit_name=0;
            else if(edit(filename,&namepos,100,scan,c))confirm_close=0;
        }else note_key(scan,enter?10:c);
    }else if(id==FILES){
        if(enter)file_action(2);
        if(scan==200||scan==208)choose(selected+(scan==200?-columns():columns()));
        if(scan==203||scan==205)choose(selected+(scan==203?-1:1));
        if(scan==201||scan==209)choose(selected+(scan==201?-page_size():page_size()));
        if(scan==14)parent_folder();
        if(scan==211)file_action(5);
    }else if(id==WELCOME&&enter)close_app(id);
    else if(id==SETTINGS&&(scan==203||scan==205)){prefs[0]=(prefs[0]+(scan==203?7:1))%8;save_prefs();}
}
