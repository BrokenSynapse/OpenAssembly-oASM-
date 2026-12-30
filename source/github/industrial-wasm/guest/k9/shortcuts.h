/* Shortcuts are a view of APC receipts, never files owned by the user. */
enum { MAX_LINKS=27, LINK_Y=15 };
#define LINK_X (W-56)
#define PAGER_Y (H-29)
typedef struct Shortcut {
    struct Shortcut *next;
    char name[101],path[102];
    unsigned drive;
} Shortcut;
static Shortcut *programs[33]; // last list holds desktop documents
static int link_step(void){return (int[]){0,52,74,86}[prefs[2]];}
static int per_page(void){return (PAGER_Y-7)/link_step();}
#include "layout.h"
static void clear_links(Shortcut **tail){
    while(*tail){
        Shortcut *old=*tail;
        *tail=old->next;free(old);
    }
}
static void refresh_documents(void){
    const char *prefix="home/Desktop/";
    Shortcut **tail=&programs[32];
    clear_links(tail);
    char previous[101]="",file[101];
    while(cerberus_next_file(prefix,previous,file)){
        strcpy(previous,file);
        const char *leaf=file+strlen(prefix);
        if(strchr(leaf,'/')||!safe_name(leaf)||!strncmp(leaf,".apc-",5)||strlen(file)>97)continue;
        Shortcut *link=malloc(sizeof *link);
        if(!link){message("Not enough memory to display all documents.");break;}
        link->drive=0;link->next=NULL;
        strcpy(link->name,leaf);
        snprintf(link->path,sizeof link->path,"/1/%s",file);
        *tail=link;tail=&link->next;
    }
    shortcut_page(link_page);
}
static unsigned collection_drive;
static void refresh_shortcuts(unsigned changed){
    int out_of_memory=0,end_of_drives=0;
    for(unsigned id=1;id<=32;id++){
        if(!(changed&(1u<<(id-1))))continue;
        Shortcut **tail=&programs[id-1];
        clear_links(tail);
        // Never initialize a blank disk or probe removable media for programs.
        if(end_of_drives)continue;
        if(!mount_exists(id)){end_of_drives=1;continue;}
        if(!select_volume(id,0))continue;
        apc_invalidate_volume();
        char previous[101]="",file[101];
        while(cerberus_next_file(APC_RECEIPT,previous,file)){
            strcpy(previous,file);
            ApcPackage pkg;
            const char *name=file+sizeof(APC_RECEIPT)-1;
            if(!strcmp(name,"k9")||!apc_installed(name,&pkg)||!cerberus_file(pkg.target))continue;
            if(id==1&&strlen(pkg.target)>97)continue; // Cerberus accepts 100-byte absolute paths.
            Shortcut *link=malloc(sizeof *link);
            if(!link){out_of_memory=1;break;}
            link->drive=id;link->next=NULL;
            strcpy(link->name,pkg.name);
            // Secondary volumes expose their on-disk home/ directly at /N/.
            snprintf(link->path,sizeof link->path,"/%u/%s",id,pkg.target+(id>1?5:0));
            *tail=link;tail=&link->next;

        }
    }
    select_volume(1,0);
    if(win[COLLECTION].open){
        Shortcut *p=programs[collection_drive-1];
        while(p&&strcmp(p->name,"doom"))p=p->next;
        if(!p)remove_app(COLLECTION);
    }
    if(changed&1)refresh_documents();else shortcut_page(link_page);
    if(out_of_memory)message("Not enough memory to display all APC shortcuts.");
}

#include "collection.h"
static void program_icon(int x,int y,int z,const char *name){
    // Mini program window, monogram and shortcut arrow.
    static const byte colors[]={SCARLET,NAVY,TEAL,GRAPE,BRICK,FERN};
    char letter=(*name>='a'&&*name<='z')?*name-32:*name;
    char glyph[]={letter,0};
    int color=colors[letter%sizeof colors];
    panel(x+z,y,15*z,14*z,0,SILVER);
    rect(x+2*z,y+2*z,13*z,11*z,color);rect(x+3*z,y+2*z,11*z,z,LIGHT);
    print_at(x+6*z,y+4*z,glyph,WHITE,z,z>1,1);
    int a=x,b=y+9*z;
    rect(a,b,7*z,7*z,BLACK);rect(a+1,b+1,7*z-2,7*z-2,WHITE);
    for(int j=0;j<4*z;j++)rect(a+z+j,b+5*z-j,z,z,INK);
    rect(a+3*z,b+z,3*z,z,INK);rect(a+5*z,b+z,z,3*z,INK);
}
static void draw_tile(int i){
        int z=prefs[2],cx=tiles[i].x,x=cx-8*z,y=tiles[i].y;
        if(!cx)return;
        const Shortcut *p=tiles[i].link;
        const char *name=i<BUILTINS?titles[shortcuts[i]]:p->name;
        if(i<BUILTINS)icon(x,y,shortcuts[i],z);
        else if(!p->drive)icon(x,y,executable(name)?RUN:NOTES,z);
        else{
            if(!strcmp(name,"doom")){
                name="DOOM Collection";game_icon(x,y,z,0);
            }else if(!strcmp(name,"quake")){
                name="Quake";game_icon(x,y,z,3);
            }else{
                if(!strcmp(name,"librequake"))name="LibreQuake";
                else if(!strcmp(name,"mari0"))name="Mari0";
                program_icon(x,y,z,name);
            }
        }
        char title[18],drive[8];
        if(cx==FIRST_X&&strlen(name)>15)snprintf(title,sizeof title,"%.12s...",name);
        else if(strlen(name)>16)snprintf(title,sizeof title,"%.13s...",name);
        else strcpy(title,name);
        int left=cx-(int)strlen(title)*3;
        y+=16*z+6;
        label(left+1,y+1,title,BLACK);label(left,y,title,WHITE);
        if(p&&p->drive){
            snprintf(drive,sizeof drive,"/%u/",p->drive);
            int at=cx-(int)strlen(drive)*3;
            label(at+1,y+12,drive,BLACK);label(at,y+11,drive,LIGHT);
        }
}
static void draw_shortcuts(void){
    for(int i=0;i<tile_count;i++)if(!moving_icon||i!=pressed_icon)draw_tile(i);
    if(moving_icon)draw_tile(pressed_icon);
    if(link_pages>1){
        char text[16];snprintf(text,sizeof text,"%d/%d",link_page+1,link_pages);
        button(LINK_X-50,PAGER_Y,19,"<");button(LINK_X+31,PAGER_Y,19,">");
        label(LINK_X-(int)strlen(text)*3,PAGER_Y+6,text,WHITE);
    }
}
static void press_tile(int x,int y){
    if(x>=LINK_X-50&&x<LINK_X+50&&y>=PAGER_Y&&y<PAGER_Y+20&&link_pages>1){
        if(x<LINK_X-31)shortcut_page(link_page-1);
        if(x>=LINK_X+31)shortcut_page(link_page+1);
        return;
    }
    pressed_icon=tile_at(x,y);
    if(pressed_icon<0)return;
    press_x=x;press_y=y;
    grab_x=x-tiles[pressed_icon].x;grab_y=y-tiles[pressed_icon].y;
}
static void open_app(int app);
static void open_tile(int i){
    if(i<BUILTINS){open_app(shortcuts[i]);return;}
    Shortcut *link=tiles[i].link;
    if(link->drive&&!strcmp(link->name,"doom")){
        collection_drive=link->drive;
        master_page=selected_title=0;
        front(COLLECTION);
    }else if(executable(link->path))dispatch(link->path);
    else{
        note_open(link->path,0,link->path+3);
        if(active()!=NOTES)message(file_status);
    }
}
