#include <limits.h>
/* Positions are keyed by the full launch path or a built-in name. Store
 * fractions of usable desktop space so switching modes keeps icons on screen. */
enum { BUILTINS=5, MAX_TILES=BUILTINS+MAX_LINKS, MAX_SAVED=512, FRACTION=10000 };
static const int shortcuts[BUILTINS]={FILES,HOME,TERMINAL,NOTES,SETTINGS};
static const char *builtin_names[BUILTINS]={"@computer","@home","@terminal","@notes","@settings"};
typedef struct {char id[102];unsigned short x,y;} Placement;
typedef struct {int x,y; Shortcut *link;} Tile;
static Placement layout[MAX_SAVED];
static int layouts,link_page,link_pages;
static Tile tiles[MAX_TILES];
static int tile_count,pressed_icon=-1,moving_icon,grab_x,grab_y,press_x,press_y;
static Placement *placement(const char *id,int create){
    for(int i=0;i<layouts;i++)if(!strcmp(layout[i].id,id))return layout+i;
    if(!create||layouts==MAX_SAVED)return NULL;
    Placement *p=&layout[layouts++];
    memset(p,0,sizeof *p);strcpy(p->id,id);
    return p;
}
static void load_layout(void){
    int n=cerberus_read("home/.k9-layout",0,(byte*)layout,sizeof layout);
    if(n<=0||n%sizeof *layout)return;
    for(int i=0;i<n/sizeof *layout;i++){
        Placement *p=layout+i;
        if(!memchr(p->id,0,sizeof p->id)||!p->id[0]||p->x>FRACTION||p->y>FRACTION+1)return;
    }
    layouts=n/sizeof *layout;
}
static void save_layout(void){
    if(apc_write("home/.k9-layout",(byte*)layout,layouts*sizeof *layout))
        message("Could not save the desktop layout.");
}
static int hidden(const char *id){
    Placement *p=placement(id,0);
    return p&&p->y>FRACTION;
}
static const char *tile_id(int i){return i<BUILTINS?builtin_names[i]:tiles[i].link->path;}
enum { FIRST_X=BAR+45, CELL_HALF=50 };
static int tile_height(void){return 16*prefs[2]+32;}
static int tile_bottom(void){return PAGER_Y-tile_height()+4;}
static int tile_at(int x,int y){
    for(int i=tile_count-1;i>=0;i--){
        Tile t=tiles[i];
        if(t.x&&x>=t.x-CELL_HALF&&x<t.x+CELL_HALF&&y>=t.y-4&&y<t.y-4+tile_height())return i;
    }
    return -1;
}
// Use the same anchor and row pitch for documents, packages and built-ins.
// Distribute spare width across columns so both outer columns stay aligned.
static void place_near(int i,int x,int y){
    int span=LINK_X-FIRST_X,cols=span/(2*CELL_HALF),best=INT_MAX;
    for(int col=0;col<=cols;col++){
        int a=FIRST_X+(span*col+cols/2)/cols;
        for(int b=LINK_Y;b<=tile_bottom();b+=link_step()){
            int d=(a-x)*(a-x)+(b-y)*(b-y);
            if(d>=best)continue;
            int j=0;
            while(j<tile_count&&(j==i||tiles[j].x!=a||tiles[j].y!=b))j++;
            if(j<tile_count)continue;
            best=d;tiles[i].x=a;tiles[i].y=b;
            if(!d)return;
        }
    }
}
static void arrange_tiles(void){
    pressed_icon=-1;moving_icon=0;
    for(int i=0;i<tile_count;i++)tiles[i].x=0;
    for(int pass=0;pass<2;pass++)for(int i=0;i<tile_count;i++){
        Placement *p=placement(tile_id(i),0);
        if(p&&p->y>FRACTION)continue;
        if(!pass&&p)place_near(i,FIRST_X+(p->x*(LINK_X-FIRST_X)+FRACTION/2)/FRACTION,
                             5+(p->y*(tile_bottom()-5)+FRACTION/2)/FRACTION);
        if(pass&&!p)place_near(i,i<BUILTINS?FIRST_X:LINK_X,LINK_Y+(i<BUILTINS?i:i-BUILTINS)*link_step());
    }
}
static void shortcut_page(int page){
    int total=0;
    for(int i=0;i<33;i++)for(Shortcut *p=programs[i];p;p=p->next)if(!hidden(p->path))total++;
    link_pages=(total+per_page()-1)/per_page();
    link_page=link_pages?k9_limit(page,0,link_pages-1):0;
    tile_count=BUILTINS;
    int skip=link_page*per_page();
    for(int i=0;i<33;i++)for(Shortcut *p=programs[i];p;p=p->next){
        if(hidden(p->path))continue;
        if(skip>0){skip--;continue;}
        if(tile_count>=BUILTINS+per_page())break;
        tiles[tile_count++].link=p;
    }
    arrange_tiles();
}
static void drag_tile(int x,int y,int release){
    int i=pressed_icon;
    if(i<0)return;
    if(abs(x-press_x)>3||abs(y-press_y)>3)moving_icon=1;
    if(moving_icon){
        Tile *t=tiles+i;
        place_near(i,x-grab_x,y-grab_y);
        if(release){
            Placement *p=placement(tile_id(i),1);
            if(!p){message("Desktop layout is full.");return;}
            p->x=(t->x-FIRST_X)*FRACTION/(LINK_X-FIRST_X);
            p->y=(t->y-5)*FRACTION/(tile_bottom()-5);
            save_layout();
        }
    }
}
