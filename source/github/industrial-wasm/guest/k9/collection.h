/* One APC receipt on its actual volume. Keep only the drive number so an
 * install or F5 can rebuild the shortcut list without dangling pointers. */
static int master_page,selected_title;
static const char *const master_wads[]={
    "ATTACK","BLACKTWR","BLOODSEA","CANYON","CATWALK",
    "COMBINE","FISTULA","GARRISON","GERYON","MANOR",
    "MEPHISTO","MINOS","NESSUS","PARADOX","SUBSPACE",
    "SUBTERRA","TEETH","TTRAP","VESPERAS","VIRGIL"
};
enum { MASTER_COUNT=sizeof master_wads/sizeof *master_wads };
static void collection_choose(int n){
    static const char *const flags[]={""," -doom2"," -plutonia"," -tnt"};
    static const char *const addons[]={"-sigil","-sigil2","-nrftl","-rust","-dtwid"};
    if(!master_page&&n>=4){master_page=n-3;selected_title=0;return;}
    Shortcut *link=programs[collection_drive-1];
    while(link&&strcmp(link->name,"doom"))link=link->next;
    if(!link){remove_app(COLLECTION);return;}
    char cmd[160];
    if(master_page==2)snprintf(cmd,sizeof cmd,"%s %s",link->path,addons[n]);
    else if(master_page==1)snprintf(cmd,sizeof cmd,"%s -doom2 -file %s.WAD",link->path,master_wads[n]);
    else snprintf(cmd,sizeof cmd,"%s%s",link->path,flags[n]);
    win[COLLECTION].minimized=1;
    dispatch(cmd);
}
static void collection_click(int x,int y){
    if(master_page==1){
        if(y>=254&&y<278&&x>=14&&x<116){master_page=0;selected_title=4;return;}
        if(x<14||x>=446||y<48||y>=248)return;
        x-=14;y-=48;
        if(x%108<103&&y%40<35)collection_choose(y/40*4+x/108);
    }else{
        if(x<14||x>=446)return;
        if(master_page==2&&y>=265&&y<289&&x<116){master_page=0;selected_title=5;return;}
        if(y>=220&&y<(master_page?257:264)){
            if(master_page||x<226)collection_choose(4);
            else if(x>=234)collection_choose(5);
            return;
        }
        if(y<48||y>=218)return;
        x-=14;y-=48;
        if(x%220<212&&y%85<77)collection_choose(y/85*2+x/220);
    }
}
static void collection_key(unsigned scan,int enter){
    int width=master_page==1?4:2,n=master_page==1?MASTER_COUNT:master_page==2?5:6;
    int d=scan==203?-1:scan==205?1:scan==200?-width:scan==208?width:0;
    selected_title=k9_limit(selected_title+d,0,n-1);
    if(enter)collection_choose(selected_title);
}

// Indices 240..254 are five independently skinnable 3-color sprites. The
// final palette word describes zoom and window origin in logical coordinates.
// The host decorates only local pixels. Publish logical size and tile
// positions in unused palette registers so moved icons keep their skins.
enum { GAME_POS=211, CANVAS_SIZE=238, CANVAS_TAG=239, GAME_COLORS=240, GAME_LAYOUT=255 };
_Static_assert(GAME_POS+MAX_LINKS<=CANVAS_SIZE,"Too many shortcut positions");
_Static_assert(FIRST_INK+PENS*SHADES<=GAME_POS,"Icon palette overlaps the terminal");
static unsigned last_layout,last_pos[MAX_LINKS];
static void game_palette(void){
    static const unsigned rgb[]={0x170d0a,0xb22509,0xffc54e,0x170d0a,0xb22509,0xffc54e,
        0x16070a,0xbc4118,0xffcf85,0x130c0b,0x674128,0xe6b282,0x07180e,0x356342,0xf2ca68};
    for(int i=0;i<15;i++)gfx_palette(GAME_COLORS+i,rgb[i]);
    last_layout=0;
    memset(last_pos,0xff,sizeof last_pos);
    gfx_palette(CANVAS_TAG,0x4b3901);
    gfx_palette(CANVAS_SIZE,(W<<12)|H);
}
static void icon_layout(void){
    for(int k=0;k<MAX_LINKS;k++){
        int i=BUILTINS+k;
        unsigned pos=0;
        if(i<tile_count&&tiles[i].link->drive){
            const char *name=tiles[i].link->name;
            if(!strcmp(name,"doom")||!strcmp(name,"quake")){
                pos=((tiles[i].x-8*prefs[2])<<11)|tiles[i].y;
                if(*name=='q')pos|=1u<<23;
            }
        }
        if(pos!=last_pos[k]){gfx_palette(GAME_POS+k,pos);last_pos[k]=pos;}
    }
    Window f=win[COLLECTION];
    unsigned layout=(unsigned)prefs[2]<<22;
    if(f.open&&!f.minimized&&!master_page)layout|=(unsigned)f.x<<11|f.y;
    if(layout!=last_layout){gfx_palette(GAME_LAYOUT,layout);last_layout=layout;}
}
static void game_icon(int x,int y,int z,int game){
    int base=GAME_COLORS+3*game;
    rect(x,y,16*z,16*z,base);
    bevel(x,y,16*z,16*z,base+1,base+1);
    if(game==3){
        for(int j=0;j<10;j++)for(int i=0;i<14;i++){
            int d=(2*i-13)*(2*i-13)+(2*j-7)*(2*j-7);
            if(d>=90&&d<=158)rect(x+(i+1)*z,y+(j+1)*z,z,z,base+(i+j<9?2:1));
        }
        rect(x+5*z,y+5*z,z*6,z,base+2);
        rect(x+7*z,y+6*z,z*2,z*8,base+1);
    }else{
        print_at(x+3*z,y+z,game==4?"P":"D",base+2,2*z,0,1);
        if(game==2)for(int i=0;i<2;i++)rect(x+(9+i*3)*z,y+7*z,z*2,z*7,base+1);
    }
}
static void tnt_badge(int x,int y){
    rect(x,y,48,48,BLACK);
    for(int i=0;i<4;i++){
        rect(x+4+10*i,y+5,9,38,OXBLOOD);
        rect(x+4+10*i,y+6,7,35,BLOOD);
        rect(x+5+10*i,y+7,2,33,FLAME);
    }
    rect(x+2,y+14,44,20,INK);rect(x+3,y+15,42,18,GOLD);
    print_at(x+7,y+17,"TNT",BLACK,2,1,3);
}
static void collection_view(int x,int y){
    static const char *const names[]={"DOOM","DOOM II","Plutonia Experiment","TNT: Evilution"};
    static const char *const captions[]={"The Ultimate DOOM","Hell on Earth","Final DOOM","Final DOOM"};
    char drive[24];snprintf(drive,sizeof drive,"DRIVE  /%u/",collection_drive);
    rect(x+3,y,454,301,COAL);
    print_at(x+15,y+14,master_page==1?"MASTER LEVELS":master_page==2?"MORE CAMPAIGNS":"CHOOSE A GAME",BONE,2,1,20);
    label(x+442-6*strlen(drive),y+18,drive,GOLD);
    rect(x+14,y+36,432,1,OXBLOOD);
    if(master_page==1){
        for(int i=0;i<MASTER_COUNT;i++){
            int u=x+14+108*(i%4),v=y+48+40*(i/4);
            chrome(u,v,103,35,0);
            if(selected_title==i)bevel(u,v,103,35,GOLD,FIRE);
            strong(u+10,v+14,master_wads[i],WHITE);
        }
        button(x+14,y+254,102,"<  Collection");
        label(x+133,y+261,"Each map loads with DOOM II.",LIGHT);
        return;
    }
    static const char *const extra[]={"SIGIL","SIGIL II","No Rest for the Living","Legacy of Rust"};
    static const char *const sub[]={"DOOM   /   Episode 5","DOOM   /   Episode 6","DOOM II   /   9 maps","DOOM II   /   16 maps"};
    static const char *const badge[]={"V","VI","NR","LR"};
    static const int accent[]={FIRE,GOLD,SILVER,FLAME};
    for(int i=0;i<4;i++){
        int u=x+14+220*(i%2),v=y+48+85*(i/2);
        chrome(u,v,212,77,0);
        if(selected_title==i)bevel(u,v,212,77,GOLD,FIRE);
        if(master_page==2){
            rect(u+10,v+14,48,48,BLACK);
            bevel(u+11,v+15,46,46,accent[i],OXBLOOD);
            rect(u+18,v+22,32,2,OXBLOOD);rect(u+18,v+51,32,2,OXBLOOD);
            print_at(u+34-6*strlen(badge[i]),v+30,badge[i],accent[i],2,1,2);
        }else if(i==3)tnt_badge(u+10,v+14);
        else game_icon(u+10,v+14,3,i==2?4:i+1);
        strong(u+67,v+23,master_page?extra[i]:names[i],WHITE);
        label(u+67,v+44,master_page?sub[i]:captions[i],SILVER);
    }
    if(master_page==2){
        chrome(x+14,y+220,432,37,0);
        if(selected_title==4)bevel(x+14,y+220,432,37,GOLD,FIRE);
        strong(x+28,y+235,"DOOM the Way id Did",WHITE);
        label(x+288,y+235,"DOOM   /   27 maps",SILVER);
        button(x+14,y+265,102,"<  Collection");
        label(x+130,y+273,"E4 continues into SIGIL, then SIGIL II.",LIGHT);
        return;
    }
    for(int i=0;i<2;i++){
        int u=x+14+220*i;
        chrome(u,y+220,212,44,0);
        if(selected_title==4+i)bevel(u,y+220,212,44,GOLD,FIRE);
        strong(u+14,y+238,i?"More campaigns":"Master Levels for DOOM II",WHITE);
        label(u+190,y+238,">",GOLD);
    }
    label(x+16,y+279,"Click a title or use the arrow keys and Enter.",ASH);
}
