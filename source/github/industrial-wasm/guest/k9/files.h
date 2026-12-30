/* File manager and Notepad share Cerberus' logical volume and media drivers. */
enum { MAX_FILES=512 };
static int item_count,selected,offset;
#define NOTE_COLS ((win[NOTES].w-24)/6)
#define NOTE_ROWS ((win[NOTES].h-80)/12)
static int file_width(void){return win[FILES].w-42;}
static int file_height(void){return win[FILES].h-97;}
static int columns(void){return prefs[3]?file_width()/(prefs[3]==3?135:101):1;}
static int row_height(void){return (int[]){13,41,62,82}[prefs[3]];}
static int page_size(void){return ((file_height()-5)/row_height())*columns();}
static int max_offset(void){
    int n=item_count-page_size(),c=columns();
    return n>0?(n+c-1)/c*c:0;
}
extern int k9_list(const char *);
static char folder[102]="/",listing[65537],*items[MAX_FILES],file_status[106],clipboard[102];
static char filename[102]="/1/home/note.txt",original[102],note_status[80];
static int caret,namepos=16,edit_name,dirty,confirm_close,top_line;

static void browse(const char *dir){
    char pathbuf[102],target[102];
    strcpy(target,dir);
    int root=!strcmp(target,"/"),ok=1;
    cerberus_capture(listing);
    if(root)mounts();
    else if(media_path(target)){
        int n=media_request(MEDIA_LIST,target,0,NULL,0);
        if(n>0)cerberus_print((char*)media_data);
        ok=n>=0;
    }else ok=resolve_mount(pathbuf,target,0)&&k9_list(pathbuf+1);
    int length=cerberus_captured();
    select_volume(1,0);
    strcpy(folder,target);
    selected=offset=item_count=0;
    if(!ok){strcpy(file_status,"Drive empty or folder unavailable. Use Up to go back.");return;}
    if(length>65536){strcpy(file_status,"Directory too large. Use Terminal.");return;}
    listing[length]=0;
    for(char *p=listing;*p&&item_count<MAX_FILES;){
        char *e=strchr(p,'\n');if(e)*e=0;
        if(*p&&strncmp(p,".apc-",5)&&strcmp(p,".k9-layout")&&strcmp(p,".k9")&&strcmp(p,".")&&strcmp(p,".."))
            items[item_count++]=p;
        if(!e)break;
        p=e+1;
    }
    snprintf(file_status,sizeof(file_status),"%d item%s   |   Select a row, then Open or Enter",item_count,item_count==1?"":"s");
}
static void parent_folder(void){
    char copy[102];strcpy(copy,folder);
    char *slash=strrchr(copy,'/');
    if(slash)slash[slash==copy]=0;
    browse(copy);
}
static void choose(int i){
    selected=k9_limit(i,0,item_count?item_count-1:0);
    int row=selected/columns()*columns();
    if(row<offset)offset=row;
    if(selected>=offset+page_size())offset=row-page_size()+columns();
}
static int item_at(int x,int y){
    if(x<11||x>=11+file_width()||y<57||y>=57+page_size()/columns()*row_height())return -1;
    int i=offset+(y-57)/row_height()*columns()+(x-11)*columns()/file_width();
    return i<item_count?i:-1;
}
static int item_path(char *dst){
    if(!item_count)return 0;
    const char *name=items[selected];
    if(!strcmp(folder,"/")){
        int drive=atoi(name+(*name=='/'));
        if(drive<=0||drive>96)return 0;
        snprintf(dst,102,"/%d",drive);return 1;
    }
    int n=strcspn(name,"/");
    if(!safe_name(name)||!n||(name[n]&&name[n+1])||snprintf(dst,102,"%s/%.*s",folder,n,name)>100){
        strcpy(file_status,"Unsupported name or path too long.");return 0;
    }
    return 1;
}
static int executable(const char *name){
    int n=strlen(name);return n>5&&!strcmp(name+n-5,".wasm");
}
#include "notebook.h"
static void save_note(void){
    char abs[102],disk[102];
    if(!safe_name(filename)||!normalize(abs,filename)||!mount_id(abs,NULL)||!strcmp(abs,"/1/home/k9.wasm")||
       !strcmp(abs,"/1/home/.k9")||!strcmp(abs,"/1/home/.k9-layout")||strstr(abs,"/.apc-")){
        strcpy(note_status,"Enter a valid, writable file path.");return;
    }
    int media=media_path(abs);
    if(!media&&!resolve_mount(disk,abs,0)){strcpy(note_status,"Drive unavailable.");return;}
    const char *err=NULL;
    if(media){
        int existing=media_request(MEDIA_READ,abs,0,NULL,0);
        if(strcmp(original,abs)&&existing>=0)err="File already exists. Choose another name.";
        else if(media_request(MEDIA_WRITE,abs,0,note?note:media_data,note_len)<0)err="Cannot write. Check disk, space and write protection.";
    }else if(strcmp(original,abs)&&cerberus_file(disk+1))err="File already exists. Choose another name.";
    else err=apc_write(disk+1,note?note:media_data,note_len);
    select_volume(1,0);
    if(err){snprintf(note_status,sizeof(note_status),"%s",err);return;}
    strcpy(original,abs);dirty=confirm_close=edit_name=0;
    strcpy(note_status,"Saved");
    if(!strncmp(abs,"/1/home/Desktop/",16))refresh_documents();
    if(win[FILES].open)browse(folder);
}
static void confirm_removal(const char *src);
static void rename_dialog(const char *src);
static void file_action(int action){
    char src[102],rel[102];
    if(action==0){parent_folder();return;}
    if(action==1){browse(folder);return;}
    if(action==4){
        if(!*clipboard||!strcmp(folder,"/")){strcpy(file_status,"Copy a file and select a destination folder first.");return;}
        if(strlen(folder)+strlen(strrchr(clipboard,'/'))>100){strcpy(file_status,"Destination too long.");return;}
        const char *err=transfer_file(clipboard,folder,0);
        select_volume(1,0);browse(folder);refresh_documents();
        snprintf(file_status,sizeof file_status,"%s",err?err:"File copied.");return;
    }
    if(!item_path(src))return;
    if(!strcmp(folder,"/")){if(action==2)browse(src);return;}
    int media=media_path(src);
    if(!media&&!resolve_mount(rel,src,0)){strcpy(file_status,"Drive unavailable.");return;}
    int dir=media?media_request(MEDIA_DIR,src,0,NULL,0)==0:cerberus_dir(rel+1);
    if(dir){
        select_volume(1,0);
        if(action==2)browse(src);else strcpy(file_status,"Select a file first.");
        return;
    }
    if(action==2&&executable(src)){
        select_volume(1,0);
        if(media){strcpy(file_status,"Copy the program to a fixed drive to run.");return;}
        if(!strcmp(src,"/1/home/k9.wasm"))front(WELCOME);
        else dispatch(src);
        return;
    }
    if(action==2||action==7)note_open(src,media,media?NULL:rel+1);
    if(action==3){strcpy(clipboard,src);strcpy(file_status,"Copied path. Browse to the destination and click Paste.");}
    select_volume(1,0);
    if(action==5)confirm_removal(src);
    if(action==6)rename_dialog(src);
}
