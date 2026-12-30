static void line_field(int x,int y,int width,const char *s,int pos,int focus,int fg,int bg){
    int n=width/6,start=pos<n?0:pos-n+1;
    print_at(x,y,s+start,fg,1,0,n);
    if(focus)rect(x+6*(pos-start),y+8,5,2,fg);
}
static void checkbox(int x,int y){
    panel(x,y,13,13,1,WHITE);
    if(!prefs[1]){
        for(int i=0;i<3;i++)rect(x+3+i,y+6+i,1,2,BLACK);
        for(int i=0;i<5;i++)rect(x+6+i,y+7-i,1,2,BLACK);
    }
    label(x+19,y+3,"Welcome on boot",BLACK);
}
static void welcome(int x,int y){
    panel(x+9,y+10,135,205,1,BLACK);
    int a=x+11,b=y+12;
    for(int r=0;r<100;r++)for(int j=0;j<66;j++){
        int c=crest[r*3/2][j*3/2];
        rect(a+j,b+19+r,1,1,c);rect(a+130-j,b+19+r,1,1,c);
    }
    print_at(a+39,b+130,"K9",BONE,4,1,2);
    strong(a+38,b+170,"CERBERUS",FIRE);
    label(a+45,b+183,"DESKTOP",ASH);
    int u=x+160;
    print_at(u,y+18,"Welcome to K9",SCARLET,2,1,15);
    label(u,y+44,"Your Cerberus desktop is ready.",BLACK);
    bevel(u,y+60,242,2,SHADOW,WHITE);
    int ids[]={FILES,TERMINAL,NOTES};
    const char *tips[]={"Browse drives and open programs","Run a Cerberus command","Create a text file"};
    for(int i=0;i<3;i++){
        int v=y+70+36*i;
        chrome(u,v,242,32,0);icon(u+8,v+8,ids[i],1);
        strong(u+33,v+6,titles[ids[i]],WHITE);label(u+33,v+18,tips[i],SILVER);
    }
    label(u,y+183,"F2 opens Terminal. Type k9 exit to unload.",NAVY);
    checkbox(u,y+200);button(u+174,y+197,68,"Close");
}
static void grip(Window f){
        for(int j=0;j<3;j++)for(int i=0;i<=j;i++){
            int a=f.x+f.w-5-3*i,b=f.y+f.h-5-3*(j-i);
            rect(a,b,2,2,SHADOW);rect(a+1,b+1,1,1,WHITE);
        }
}
static void terminal_view(int x,int y,int focus){
    Window t=win[TERMINAL];
    int n=visible_lines(),view=term_rows();
    scroll=k9_limit(scroll,0,n>view?n-view:0);
    int start=k9_limit(n-scroll-view,0,n);
    prompt_row=k9_limit(n-start,0,view);
    panel(x+6,y+6,t.w-12,t.h-46,1,BLACK);
    terminal_draw(x+11,y+10,start,prompt_row,focus);
    rect(x+8,y+t.h-37,t.w-16,11,SILVER);
    print_at(x+9,y+t.h-35,scroll?"Scrollback    Page Down to return":"Up/Down history    PgUp/PgDn scroll    k9 exit returns to Cerberus",BLACK,1,0,(t.w-18)/6);
}
static const char *tools[]={"Up","Refresh","Open","Copy","Paste","Delete"};
static void file_view(int x,int y){
    int fw=file_width(),fh=file_height();
    for(int i=0;i<6;i++)button(x+8+i*72,y+6,68,tools[i]);
    panel(x+8,y+31,fw+25,18,1,WHITE);
    label(x+14,y+36,folder+k9_limit((int)strlen(folder)-(fw+3)/6,0,100),BLACK);
    panel(x+8,y+54,fw+6,fh,1,WHITE);
    for(int i=0;i<page_size()&&i+offset<item_count;i++){
        int j=i+offset,v=y+57+i*13;
        int sel=j==selected;
        char *name=items[j];
        if(prefs[3]){
            int z=prefs[3],w=fw/columns(),h=row_height();
            int l=x+11+i%columns()*w,t=y+57+i/columns()*h;
            if(sel)rect(l+1,t+1,w-2,h-2,NAVY);
            int drive=!strcmp(folder,"/");
            int app=drive?FILES:strchr(name,'/')?HOME:executable(name)?RUN:NOTES;
            icon(l+w/2-8*z,t+4,app,z);
            char text[24];
            int cap=k9_limit((w-6)/6,4,sizeof text-1);
            if(drive)snprintf(text,sizeof text,"Drive %d",atoi(name));
            else if(strlen(name)>cap)snprintf(text,sizeof text,"%.*s...",cap-3,name);
            else snprintf(text,sizeof text,"%s",name);
            label(l+(w-6*(int)strlen(text))/2,t+16*z+9,text,sel?WHITE:INK);
            if(drive&&z>1)print_at(l+4,t+16*z+20,name,sel?LIGHT:DARK,1,0,cap);
            continue;
        }
        if(sel)rect(x+11,v,fw,13,NAVY);
        if(!strcmp(folder,"/")){
            rect(x+15,v+3,12,7,SHADOW);rect(x+15,v+3,11,5,SILVER);rect(x+22,v+5,2,2,FERN);
        }else if(strchr(name,'/')){
            rect(x+15,v+3,6,2,OCHRE);rect(x+15,v+4,12,7,OCHRE);
            rect(x+15,v+5,11,5,GOLD);rect(x+15,v+5,11,1,LEMON);
        }else if(executable(name)){
            rect(x+15,v+2,12,9,INK);rect(x+16,v+3,10,7,WHITE);rect(x+16,v+3,10,2,SKY);rect(x+18,v+6,4,2,BLUE);
        }else{
            rect(x+16,v+1,9,11,SHADOW);rect(x+17,v+2,7,9,PAPER);rect(x+18,v+4,5,1,SKY);rect(x+18,v+6,5,1,SKY);
        }
        print_at(x+33,v+3,name,sel?WHITE:BLACK,1,0,(fw-24)/6);
    }
    rect(x+14+fw,y+54,19,fh,LIGHT);
    button(x+14+fw,y+54,19,"^");button(x+14+fw,y+34+fh,19,"v");
    int range=max_offset()?max_offset():1;
    chrome(x+14+fw,y+74+offset*(fh-60)/range,19,20,0);
    print_at(x+10,y+59+fh,file_status,BLACK,1,0,70);
}
static void note_view(int x,int y,int focus){
    int nw=win[NOTES].w,nh=win[NOTES].h;
    label(x+9,y+13,"File",BLACK);
    panel(x+41,y+7,nw-130,20,1,WHITE);
    line_field(x+46,y+13,nw-144,filename,namepos,focus&&edit_name,BLACK,WHITE);
    button(x+nw-81,y+7,73,"Save F9");
    panel(x+7,y+33,nw-14,nh-74,1,PAPER);
    // Only lay out the visible rows. A megabyte of newlines must not
    // allocate a megabyte of row pointers or redraw the entire document.
    top_line=note_start(k9_limit(top_line,0,caret));
    if(note_shift(top_line,NOTE_ROWS-1)<note_start(caret))
        top_line=note_shift(note_start(caret),1-NOTE_ROWS);
    int start=top_line;
    for(int row=0;row<NOTE_ROWS&&start<=note_len;row++){
        int next=note_next(start),end=next<note_len?next:note_len;
        int line_y=y+38+row*12;
        if(hex_mode){
            char text[96];
            int n=snprintf(text,sizeof text,"%06X  ",(unsigned)start);
            for(int j=start;j<end;j++)n+=snprintf(text+n,sizeof text-n,"%02X ",note[j]);
            if(NOTE_COLS>=10+hex_cols()*4){
                while(n<9+hex_cols()*3)text[n++]=' ';
                for(int j=start;j<end;j++)text[n++]=note[j]>=32&&note[j]<=126?note[j]:'.';
                text[n]=0;
            }
            print_at(x+12,line_y,text,INK,1,0,n);
        }else{
            if(end>start&&note[end-1]=='\n')end--;
            if(end>start&&note[end-1]=='\r')end--;
            if(end>start)print_at(x+12,line_y,(char*)note+start,INK,1,0,end-start);
        }
        if(!edit_name&&focus&&caret>=start&&caret<next){
            int col=hex_mode?8+3*(caret-start)+nibble:caret-start;
            rect(x+12+col*6,line_y+8,5,2,BLACK);
        }
        start=next;
    }
    char status[80];
    snprintf(status,sizeof status,"%d bytes   %s   F9 Save",note_len,hex_mode?"HEX overwrite   Ins adds byte":"Text   Tab changes field");
    print_at(x+9,y+nh-35,*note_status?note_status:status,BLACK,1,0,(nw-16)/6);
}
static char display_status[45]="Use the arrows to select a supported mode.";
static void display_step(int row,int direction){
    if(!selected_mode)return;
    if(row==0){
        do selected_mode=(selected_mode+MODE_COUNT+direction)%MODE_COUNT;
        while(!timings[selected_mode].mask);
        if(!(timings[selected_mode].mask&(1u<<selected_rate))){
            selected_rate=0;
            while(!(timings[selected_mode].mask&(1u<<selected_rate)))selected_rate++;
        }
    }else{
        do selected_rate=(selected_rate+RATE_COUNT+direction)%RATE_COUNT;
        while(!(timings[selected_mode].mask&(1u<<selected_rate)));
    }
    strcpy(display_status,"Apply to save on this monitor.");
}
static void display_button(int reset){
    strcpy(display_status,display_apply(reset)?"Saved on this monitor.":"Display change failed.");
}
static void scale_step(int step){
    int next=k9_limit(ui_scale+step,0,max_scale);
    if(next==ui_scale)return;
    prefs[4]=next;save_prefs();display_changed=1;
}
static void settings(int x,int y){
    char size[40];
    bevel(x+12,y+302,274,2,SHADOW,WHITE);
    strong(x+14,y+321,"App and text size",BLACK);
    button(x+150,y+315,24,"-");button(x+256,y+315,24,"+");
    panel(x+178,y+315,74,20,1,WHITE);
    snprintf(size,sizeof size,"%u%%",scales[ui_scale]);
    label(x+203,y+321,size,BLACK);
    snprintf(size,sizeof size,"Maximum here: %u%%",scales[max_scale]);
    label(x+14,y+347,size,DARK);
    label(x+151,y+347,"Use - / + to adjust",DARK);
    strong(x+13,y+13,"Wallpaper   /   Solid color",BLACK);
    for(int i=0;i<8;i++)panel(x+13+i*34,y+32,31,29,i==prefs[0],k9_colors[i]);
    checkbox(x+14,y+74);
    bevel(x+12,y+97,274,2,SHADOW,WHITE);
    strong(x+14,y+111,"Display",BLACK);
    label(x+102,y+112,(monitor&65536)?"CRT   70 kHz / 135 MHz":"LCD    1280 x 720",DARK);
    if(!selected_mode){label(x+14,y+145,"No display modes available",DARK);return;}
    char mode[48];unsigned dims=timings[selected_mode].dims,rate=rates[selected_rate];
    for(int i=0;i<2;i++){
        int v=y+133+27*i;
        label(x+14,v+6,i?"Refresh":"Resolution",BLACK);
        button(x+98,v,20,"<");button(x+260,v,20,">");
        panel(x+121,v,136,20,1,WHITE);
        if(!i)snprintf(mode,sizeof mode,"%u x %u",dims>>16,dims&65535);
        else snprintf(mode,sizeof mode,"%u Hz  %s",rate&255,rate&INTERLACE?"interlaced":"progressive");
        label(x+128,v+6,mode,BLACK);
    }
    timing_text(mode,sizeof mode,selected_mode,selected_rate);
    label(x+14,y+194,mode,DARK);
    label(x+14,y+211,rate&INTERLACE?"Half-frame fields    Brightness 75%":"Full frames          Brightness 100%",DARK);
    bevel(x+12,y+231,274,2,SHADOW,WHITE);
    button(x+14,y+244,90,"Default");button(x+193,y+244,87,"Apply");
    label(x+14,y+280,display_status,BLACK);
}
static const int entries[]={FILES,HOME,TERMINAL,NOTES,SETTINGS,RUN,WELCOME};
static int task_y[APPS];
static int min_w(int app){
    const int sizes[]={447,0,48*CW+22,320,298,393,424,460};
    return sizes[app];
}
static int min_h(int app){
    const int sizes[]={189,0,6*CH+54,164,391,103,252,326};
    return sizes[app];
}
// Palette metadata publishes the task rail, guest foreground and popup bounds.
_Static_assert(FIRST_INK+PENS*SHADES<=206,"Reserved palette slots");
static void frame_info(int app){
    Window f=app>=0?win[app]:(Window){0};
    int enabled=app>=0&&!popup&&!menu;
    int dialog=popup==CTX_NEW?4:popup==CTX_DELETE?5:popup?16+context_rows():0;
    gfx_palette(207,enabled?0x4b3902:menu?0x4b3903:popup?0x4b3900+dialog:0);
    gfx_palette(208,(f.x<<12)|f.y);
    gfx_palette(209,(f.w<<12)|f.h);
    gfx_palette(210,enabled&&!restored[app].w?(min_w(app)<<12)|min_h(app):popup==CTX_DELETE?
                  (dx0()<<12)|dy0():popup?(px<<12)|py:0);
}
static void draw(void){
    frame_info(active());
    int current=active();
    icon_layout();
    memset(canvas,k9_colors[prefs[0]],stride*rows_px);
    if(!prefs[0]){
        int scale=k9_limit((H-40)/TALL,2,5);
        hound((W+BAR)/2-HALF*scale,(H-TALL*scale)/2,scale);
    }
    draw_shortcuts();
    for(int i=0;i<count;i++){
        int id=stack[i];Window f=win[id];if(f.minimized)continue;
        int x=f.x,y=f.y,w=f.w,on=id==current;
        panel(x,y,w,f.h,0,SILVER);
        rect(x+3,y+3,w-6,19,on?SCARLET:SHADOW);icon(x+5,y+5,id,1);
        strong(x+26,y+9,titles[id],on?WHITE:LIGHT);
        if(id==NOTES&&dirty)label(x+81,y+9,"*",WHITE);
        chrome(x+w-59,y+5,16,15,0);rect(x+w-56,y+8,10,9,WHITE);rect(x+w-55,y+11,8,5,GRAPHITE);
        chrome(x+w-40,y+5,16,15,0);rect(x+w-37,y+14,10,3,WHITE);
        chrome(x+w-21,y+5,16,15,0);strong(x+w-16,y+9,"X",WHITE);
        y+=22;
        switch(id){
            case FILES:file_view(x,y);break;
            case TERMINAL:terminal_view(x,y,on);break;
            case NOTES:note_view(x,y,on);break;
            case SETTINGS:settings(x+(w-298)/2,y+(f.h-391)/2);break;
            case RUN:
                label(x+12,y+10,"Enter a command or program path. Press Enter to run.",BLACK);
                panel(x+12,y+26,w-25,20,1,WHITE);
                line_field(x+17,y+32,w-39,run,runpos,on,BLACK,WHITE);
                button(x+w-160,y+f.h-50,70,"OK");button(x+w-83,y+f.h-50,70,"Cancel");break;
            case WELCOME:welcome(x+(w-424)/2,y+(f.h-252)/2);break;
            case COLLECTION:collection_view(x+(w-460)/2,y+(f.h-326)/2);break;
        }
        grip(f);
    }
    // Three lights form an icon-only Start button.
    rect(0,0,BAR,H,GRAPHITE);bevel(0,0,BAR,H,RIM,EDGE);
    chrome(2,START_Y,START_W,START_W,menu);
    for(int i=0;i<3;i++){
        int x=(i==0?14:i==1?8:20)+menu,y=(i?19:8)+menu;
        int color=menu?FIRE:BONE;
        rect(x+1,y,4,6,color);rect(x,y+1,6,4,color);
    }
    bevel(3,35,28,2,BLACK,EDGE);
    int at=H-70,focused_slot=0;
    for(int app=0;app<APPS;app++)if(win[app].open){
        int on=app==current;
        task_y[app]=at;
        if(on)focused_slot=1+(H-70-at)/(TASK_W+3);
        chrome(2,at,TASK_W,TASK_W,on);
        icon(9+on,at+7+on,app,1);
        if(on)rect(2,at+2,2,TASK_W-4,FLAME);
        else if(win[app].minimized)rect(10,at+25,14,2,LIGHT);
        at-=TASK_W+3;
    }
    gfx_palette(206,0x4b3000|(focused_slot<<4)|(H-70-at)/(TASK_W+3));
    bevel(3,TRAY_Y-5,28,2,BLACK,EDGE);
    chrome(2,TRAY_Y,30,28,1);
    print_at(5,TRAY_Y+7,"K9",LIGHT,2,0,2);
    if(menu){
        chrome(BAR,3,149,217,0);
        for(int i=0;i<7;i++){
            int v=6+30*i;
            if(i==choice)rect(BAR+3,v,143,30,SCARLET);
            icon(BAR+11,v+7,entries[i],1);label(BAR+38,v+11,titles[entries[i]],i==choice?WHITE:LIGHT);
        }
    }
    draw_popup();
}
