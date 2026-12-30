/* This APC is a normal Cerberus child. The parent resumes its prompt on return.
 * Share the command implementation at compile time, never a second OS install. */
#include "cerberus.c"
#include "graphics.h"
enum { FILES,HOME,TERMINAL,NOTES,SETTINGS,RUN,WELCOME,COLLECTION,APPS };
#include "paint.h"

typedef struct {int x,y,w,h,open,minimized;} Window;
static Window win[APPS]={
    {143,40,447,349},{0},{125,58,502,330},{128,94,450,320},
    {192,75,298,391},{134,176,393,103},{139,104,424,252},{107,77,460,326}
};
static const char *titles[]={"My Computer","Home","Terminal","Notepad","Control Panel","Run...","Welcome to K9","DOOM Collection"};
static Window restored[APPS];
static int stack[APPS],count,menu,choice,drag=-1,dx,dy,quit;
static byte prefs[5]={0,1,2,0,0}; // color, hide Welcome, icon size, Explorer view, UI scale
static const byte k9_colors[]={BLACK,TEAL,SLATE,FERN,PLUM,BRICK,NAVY,GRAY};
static int active(void){
    for(int i=count-1;i>=0;i--)if(!win[stack[i]].minimized)return stack[i];
    return -1;
}
static void remove_app(int app){
    for(int i=0;i<count;i++)if(stack[i]==app){
        count--;memmove(stack+i,stack+i+1,(count-i)*sizeof(int));break;
    }
    win[app].open=0;
}
static void front(int app){
    remove_app(app);stack[count++]=app;win[app].open=1;win[app].minimized=0;
    menu=0;
}
static void save_prefs(void){
    if(apc_write("home/.k9",prefs,prefs[4]?sizeof prefs:4))apc_message("Could not save K9 preferences.");
}

enum { LINES=256, WIDTH=360, VIEW=22, CMD=4096 };
static char lines[LINES][WIDTH+1],command[CMD+1],recent[16][CMD+1],run[CMD+1];
static int last,colno,scroll,k9_cursor,recall,total,runpos;
#include "terminal.h"
static void next_line(void){
    last++;colno=0;lines[last%LINES][0]=0;art_rows[last%LINES]=art_left?FETCH_BLOCK_ROWS+1-art_left--:0;
}
void k9_put(unsigned c){
    if(c==12){last=colno=scroll=0;lines[0][0]=0;art_rows[0]=art_left=0;return;}
    if(c=='\n'){next_line();return;}
    if(c=='\r'){colno=0;return;}
    if(c=='\t'){int spaces=8-colno%8;while(spaces--)k9_put(' ');return;}
    if(c<32)return;
    if(colno>=term_cols())next_line();
    char *dst=lines[last%LINES];
    inks[last%LINES][colno]=ink;
    dst[colno++]=c<127?c:'?';dst[colno]=0;
}
static void message(const char *text){front(TERMINAL);scroll=0;apc_message(text);}
static int safe_name(const char *s){
    return *s&&strspn(s,"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789./_-+@")==strlen(s);
}
static int task_ended,dispatching,media_changed;
void k9_file_changed(void){
    if(dispatching)k9_changed_drives|=1u<<(active_volume-1);
}
void k9_media_changed(void){if(dispatching)media_changed=1;}
static void dispatch(const char *s);
static void refresh_documents(void);
#include "files.h"
#include "shortcuts.h"
#include "context.h"
static void open_app(int app){
    if(app==SETTINGS)display_query();
    if(app==HOME||app==FILES){browse(app==HOME?"/1/home":"/");app=FILES;}
    front(app);
}
static void dispatch(const char *s){
    char cmd[CMD+1];
    while(*s==' ')s++;
    if(!*s)return;
    strcpy(cmd,s);
    int n=strlen(cmd);
    while(n&&cmd[n-1]==' ')cmd[--n]=0;
    strcpy(recent[total++%16],cmd);recall=scroll=0;
    terminal_echo(cmd);
    if(!strcmp(cmd,"k9 exit")){
        if(dirty){message("Save or discard the edited note before leaving K9.");front(NOTES);return;}
        quit=1;return;
    }
    if(!strcmp(cmd,"exit")){remove_app(TERMINAL);return;}
    if(!strcmp(cmd,"k9")||!strcmp(cmd,"k9.wasm")||!strcmp(cmd,"/1/home/k9.wasm")){open_app(WELCOME);return;}
    if(!strcmp(cmd,"notepad")){open_app(NOTES);return;}
    if(!strncmp(cmd,"notepad ",8)){
        char abs[102],disk[102];
        if(!normalize(abs,cmd+8)||!mount_id(abs,NULL)){message("Invalid file path.");return;}
        int media=media_path(abs);
        if(!media&&(!resolve_mount(disk,abs,0)||!cerberus_file(disk+1)))message("File unavailable.");
        else if(!note_open(abs,media,media?NULL:disk+1))message(file_status);
        select_volume(1,0);return;
    }
    if(!strcmp(cmd,"files")){open_app(FILES);return;}
    dispatching=1;
    if(shell_dispatch(cmd))task_ended=1;
    dispatching=0;
    if(!task_ended&&(k9_changed_drives||media_changed)){
        if(k9_changed_drives)refresh_shortcuts(k9_changed_drives);
        k9_changed_drives=media_changed=0;
        if(win[FILES].open)browse(folder);
    }
    if(start_desktop){start_desktop=0;apc_message("Restart K9 to use the updated desktop.");}
}
#include "windows.h"
// Damage accumulates across the whole input batch. A popup, changed focus,
// scroll or command execution always takes precedence over a prompt edit.
enum { NO_CHANGE, PROMPT_ONLY, TERMINAL_ONLY, FULL_DESKTOP };
static int repaint=FULL_DESKTOP;
#include "input.h"
static int paint_desktop(int first){
    if(first||repaint==FULL_DESKTOP){
        draw();
        return present(first);
    }
    if(repaint==NO_CHANGE)return gfx_present();
    Window t=win[TERMINAL];
    if(repaint==TERMINAL_ONLY){
        terminal_view(t.x,t.y+22,1);
        grip(t);
        return present_rows(0,t.y+24,t.y+t.h-2);
    }
    int x=t.x+11,y=t.y+32+CH*prompt_row;
    rect(x,y,term_cols()*CW,CH,BLACK);
    terminal_draw(x,y,0,0,1);
    return present_rows(0,y,y+CH);
}
void k9_progress(void){
    if(active()!=TERMINAL)return;
    terminal_busy=1;draw();present(0);terminal_busy=0;
}

static int set_screen(void){
    int oldw=W?W:640,oldh=H?H:480;
    free(canvas);free(previous);free(scaled);scaled=NULL;
    free(ui_masks);ui_masks=NULL;
    free(masks);art_lines=0;
    if(!desktop_mode(prefs[4]))return 0;
    if(win[TERMINAL].open){
        win[TERMINAL].x+=(win[TERMINAL].w-502)/2;
        win[TERMINAL].y+=(win[TERMINAL].h-330)/2;
    }
    win[TERMINAL].w=502;win[TERMINAL].h=330;
    for(int i=0;i<APPS;i++){
        if(restored[i].w){
            Window *r=&restored[i];
            r->w=k9_limit(r->w,1,W-BAR);r->h=k9_limit(r->h,1,H);
            r->x=k9_limit(r->x+(W-oldw)/2,BAR,W-r->w);r->y=k9_limit(r->y+(H-oldh)/2,0,H-r->h);
            win[i].x=BAR;win[i].y=0;win[i].w=W-BAR;win[i].h=H;continue;
        }
        if(win[i].w>W-BAR)win[i].w=W-BAR;
        if(win[i].h>H)win[i].h=H;
        win[i].x=k9_limit(win[i].x+(W-oldw)/2,BAR,W-win[i].w);
        win[i].y=k9_limit(win[i].y+(H-oldh)/2,0,H-win[i].h);
    }
    for(unsigned i=0;i<sizeof(palette)/sizeof(*palette);i++)gfx_palette(i,palette[i]);
    init_terminal();
    display_changed=0;
    return 1;
}
unsigned industrial_main(void){
    if(cerberus_read("home/.k9",0,prefs,sizeof(prefs))<2||prefs[0]>=sizeof(k9_colors)){prefs[0]=0;prefs[1]=1;}
    if(!prefs[2]||prefs[2]>3)prefs[2]=2;
    if(prefs[3]>3)prefs[3]=0;
    if(prefs[4]>=SCALE_COUNT)prefs[4]=0;
    if(!set_screen())return 1;
    load_layout();
    game_palette();
    unsigned catalog_size=0;
    unsigned char *catalog=apc_read(APC_INDEX,65535,&catalog_size);
    apc_completions(catalog,catalog_size);free(catalog);
    forge_crest();
    refresh_shortcuts(~0u);
    apc_message("Cerberus Terminal  |  K9 1.0");
    apc_message("Type help for commands. Run k9 exit to return to text mode.");
    if(!prefs[1])front(WELCOME);
    int first=1;
    for(;;){
        if(display_changed){
            if(!set_screen()){gfx_close();return 1;}
            game_palette();display_query();shortcut_page(link_page);
            drag=-1;first=1;
        }
        if(!paint_desktop(first)){gfx_close();return 1;}
        repaint=NO_CHANGE;
        first=0;
        // A blocking read parks the virtual CPU. Coalesce input already waiting.
        for(int i=0;i<32;i++){
            unsigned event=ioc_request(8,17,i==0,0);
            while(!i&&!event)event=ioc_request(8,17,1,0);
            if(!event)break;
            if((event&0x70000000)==0x20000000)
                pointer((event>>20)&3,((event&1023)|((event>>12)&3072))*W/output_w,
                    (((event>>10)&1023)|((event>>15)&1024))*H/output_h,(event>>24)&1);
            else if((event&0x60000000)==0x40000000)
                key((event>>16)&255,event&65535);
            else if(event>65536&&event<0x10000000){
                unsigned length=event-65536;
                while(length--&&!quit&&!task_ended)key(0,ioc_request(8,2,0,0));
            }else if(event<65536)key(0,event);
            if(task_ended)return 0;
            if(display_changed)break;
            if(quit){gfx_close();return 0;}
        }
    }
}
