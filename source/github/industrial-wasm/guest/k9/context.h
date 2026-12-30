/* One popup at a time. All mouse and keyboard input stays in the popup. */
enum { CTX_NONE,CTX_DESKTOP,CTX_FILES,CTX_ICON,CTX_DELETE,CTX_NEW,CTX_W=154,CTX_ROW=20 };
static int popup,px,py,pick,target_item,from_files;
static char new_dir[102],new_name[100],new_error[76];
static int new_pos,replace_name;
static char renaming[102];
static void line_field(int,int,int,const char *,int,int,int,int);
static int edit(char *,int *,int,unsigned,unsigned);
static void open_app(int app);
static char delete_path[102],delete_package[41];
static int dx0(void){return (W-364)/2;}
static int dy0(void){return (H-124)/2;}
static void confirm_removal(const char *src){
    if(!strcmp(src,"/1/home/k9.wasm")||!strcmp(src,"/1/home/.k9")||!strcmp(src,"/1/home/.k9-layout")){
        message("K9 is running. Use the plain shell to remove it.");return;
    }
    if(dirty&&!strcmp(src,original)){front(NOTES);strcpy(note_status,"Save or discard your edits before deleting.");return;}
    strcpy(delete_path,src);delete_package[0]=0;
    unsigned id=mount_id(src,NULL);
    if(id&&id<=32)for(Shortcut *p=programs[id-1];p;p=p->next)
        if(!strcmp(p->path,src)){strcpy(delete_package,p->name);break;}
    popup=CTX_DELETE;
    pick=1; // Default to Cancel.
}
static void remove_target(void){
    popup=0;
    if(*delete_package){
        char cmd[80];
        snprintf(cmd,sizeof cmd,"apc -rm /%u/ %s",mount_id(delete_path,NULL),delete_package);
        front(TERMINAL);dispatch(cmd);return;
    }
    char rel[102];
    const char *err=NULL;
    if(media_path(delete_path)){
        if(media_request(MEDIA_RM,delete_path,0,NULL,0)<0)err="Cannot delete. Check media and write protection.";
    }else if(!resolve_mount(rel,delete_path,0))err="Drive unavailable.";
    else err=ioc_movefile(rel+1,NULL);
    select_volume(1,0);
    if(err){message(err);return;}
    if(!strcmp(delete_path,original)){original[0]=0;strcpy(note_status,"File deleted. Save to create a new copy.");}
    if(!strcmp(delete_path,clipboard))clipboard[0]=0;
    refresh_documents();
    if(win[FILES].open)browse(folder);
}
static int context_rows(void){
    if(popup==CTX_ICON)return target_item>=BUILTINS&&tiles[target_item].link->drive?3:2;
    return popup==CTX_FILES?7+(target_item>=0?5:0):7;
}
static void context_open(int id,int x,int y){
    popup=id==FILES?CTX_FILES:CTX_DESKTOP;
    from_files=id==FILES;
    target_item=from_files?-1:tile_at(x,y);
    if(target_item>=0)popup=CTX_ICON;
    if(from_files){
        front(FILES);
        target_item=item_at(x-win[FILES].x,y-win[FILES].y-22);
        if(target_item>=0)choose(target_item);
    }
    px=k9_limit(x,BAR,W-CTX_W-1);py=k9_limit(y,0,H-context_rows()*CTX_ROW-9);
    pick=0;
}
static void new_file(void){
    renaming[0]=0;
    popup=CTX_NEW;
    strcpy(new_dir,!from_files?"/1/home/Desktop":!strcmp(folder,"/")?"/1/home":folder);
    strcpy(new_name,"New.txt");new_pos=strlen(new_name);replace_name=1;
    new_error[0]=0;
}
static void rename_dialog(const char *src){
    if(!strcmp(src,"/1/home/k9.wasm")||!strcmp(src,"/1/home/.k9")||!strcmp(src,"/1/home/.k9-layout")){
        strcpy(file_status,"Cannot rename a running desktop file.");return;
    }
    if(dirty&&!strcmp(src,original)){strcpy(file_status,"Save or discard your changes first.");return;}
    unsigned id=mount_id(src,NULL);
    if(id&&id<=32)for(Shortcut *p=programs[id-1];p;p=p->next)
        if(!strcmp(p->path,src)){strcpy(file_status,"APC manages this program name.");return;}
    new_file();strcpy(renaming,src);
    strcpy(new_name,strrchr(src,'/')+1);new_pos=strlen(new_name);
}
static void create_file(void){
    char abs[102],rel[102];
    if(!safe_name(new_name)||strchr(new_name,'/')||new_name[0]=='.'){
        strcpy(new_error,"Use a regular filename without spaces or slashes.");return;
    }
    if(snprintf(abs,sizeof abs,"%s/%s",new_dir,new_name)>100){
        strcpy(new_error,"Path too long. Choose a shorter filename.");return;
    }
    const char *err=NULL,*exists="Already exists. Choose a different name.";
    if(*renaming){
        err=transfer_file(renaming,abs,1);
        if(!err){
            if(!strcmp(clipboard,renaming))strcpy(clipboard,abs);
            if(!strcmp(original,renaming)){strcpy(original,abs);strcpy(filename,abs);namepos=strlen(abs);}
        }
    }else if(media_path(abs)){
        int result=media_request(MEDIA_READ,abs,0,NULL,0);
        if(result>=0||media_request(MEDIA_DIR,abs,0,NULL,0)==0)err=exists;
        else if(result!=-3||media_request(MEDIA_WRITE,abs,0,NULL,0)<0)
            err="Cannot write. Check disk and write protection.";
    }else if(!resolve_mount(rel,abs,0))err="Drive unavailable.";
    else if(cerberus_file(rel+1)||cerberus_dir(rel+1))err=exists;
    else if(!strcmp(new_dir,"/1/home/Desktop")&&cerberus_file("home/Desktop"))
        err="A file named Desktop already exists in Home.";
    else err=ioc_addfile(rel+1,(const byte*)"",0);
    select_volume(1,0);
    if(err){snprintf(new_error,sizeof new_error,"%s",err);replace_name=1;return;}
    popup=0;
    if(!strcmp(new_dir,"/1/home/Desktop")){
        refresh_documents();
        int n=0;
        for(int i=0;i<33;i++)for(Shortcut *p=programs[i];p;p=p->next){
            if(hidden(p->path))continue;
            if(!strcmp(p->path,abs))shortcut_page(n/per_page());
            n++;
        }
    }
    if(from_files){
        browse(new_dir);
        for(int i=0;i<item_count;i++)if(!strcmp(items[i],new_name)){choose(i);break;}
    }else if(win[FILES].open)browse(folder);
}
static void context_action(void){
    int action=pick,kind=popup;popup=0;
    if(kind==CTX_ICON){
        int i=target_item;
        if(!action){open_tile(i);return;}
        if(action==2||(i>=BUILTINS&&!tiles[i].link->drive)){confirm_removal(tile_id(i));return;}
        Placement *p=placement(tile_id(i),1);
        if(!p){message("Desktop layout is full.");return;}
        p->y=FRACTION+1;
        save_layout();shortcut_page(link_page);
        return;
    }
    if(kind==CTX_DESKTOP&&action==6){
        layouts=0;save_layout();shortcut_page(0);return;
    }
    if(action==0){new_file();return;}
    if(action==1){
        if(from_files)browse(folder);else refresh_shortcuts(~0u);
    }else if(action<=5){
        if(from_files){prefs[3]=action==5?0:action-1;offset=0;choose(selected);}
        else if(action==5){open_app(SETTINGS);return;}
        else{int first=link_page*per_page();prefs[2]=action-1;shortcut_page(first/per_page());}
        save_prefs();
    }else file_action((int[]){4,2,3,5,6,7}[action-6]);
}
static int context_hit(int x,int y){
    if(x<px+4||x>=px+CTX_W-4||y<py+4||y>=py+4+context_rows()*CTX_ROW)return -1;
    return (y-py-4)/CTX_ROW;
}
static void popup_click(int x,int y){
    if(popup==CTX_DELETE){
        x-=dx0();y-=dy0();
        if(y>=87&&y<107){
            if(x>=166&&x<254)remove_target();
            else if(x>=261&&x<349)popup=0;
        }
        return;
    }
    if(popup==CTX_NEW){
        if(y>=271&&y<291){
            if(x>=343&&x<419)create_file();
            else if(x>=425&&x<501)popup=0;
        }else if(x>=173&&x<501&&y>=222&&y<243){
            replace_name=0;
            new_pos=k9_limit((x-179)/6+k9_limit(new_pos-51,0,99),0,strlen(new_name));
        }
        return;
    }
    int row=context_hit(x,y);
    if(row<0)popup=0;else{pick=row;context_action();}
}
static void popup_key(unsigned scan,unsigned c,int enter){
    if(scan==1||c==27){popup=0;return;}
    if(popup==CTX_DELETE){
        if(scan==203||scan==205||scan==15)pick=!pick;
        if(enter){if(pick)popup=0;else remove_target();}
        return;
    }
    if(popup==CTX_NEW){
        if(enter){create_file();return;}
        if(replace_name&&((c>=32&&c<=126)||scan==14||scan==211||c==8)){new_pos=0;new_name[0]=0;}
        replace_name=0;
        if(edit(new_name,&new_pos,99,scan,c))new_error[0]=0;
        return;
    }
    int n=context_rows();
    if(scan==208||scan==200)pick=(pick+(scan==208?1:n-1))%n;
    if(enter)context_action();
}
static void draw_popup(void){
    if(!popup)return;
    if(popup==CTX_DELETE){
        int x=dx0(),y=dy0();
        panel(x,y,364,124,0,SILVER);rect(x+3,y+3,358,19,SCARLET);
        strong(x+11,y+9,*delete_package?"Uninstall application":"Delete file",WHITE);
        label(x+15,y+35,*delete_package?"Remove this package and its installed data?":"Permanently delete this file?",BLACK);
        panel(x+14,y+51,336,21,1,WHITE);
        label(x+20,y+58,delete_path+k9_limit((int)strlen(delete_path)-53,0,100),BLACK);
        button(x+166,y+87,88,*delete_package?"Uninstall":"Delete");button(x+261,y+87,88,"Cancel");
        bevel(x+164+pick*95,y+85,92,24,SCARLET,SCARLET);
        return;
    }
    if(popup==CTX_NEW){
        panel(160,171,354,132,0,SILVER);rect(163,174,348,19,SCARLET);
        strong(171,180,*renaming?"Rename file":"New file",WHITE);
        label(174,205,new_dir+k9_limit((int)strlen(new_dir)-54,0,100),BLACK);
        panel(173,222,328,21,1,WHITE);
        if(replace_name)rect(178,226,k9_limit(new_pos,0,52)*6,13,NAVY);
        line_field(179,229,312,new_name,new_pos,!replace_name,replace_name?WHITE:BLACK,WHITE);
        print_at(174,252,*new_error?new_error:"Type a filename and press Enter. Esc cancels.",*new_error?SCARLET:DARK,1,0,54);
        button(343,271,76,*renaming?"Rename":"Create");button(425,271,76,"Cancel");return;
    }
    const char *rows[]={"New file...","Refresh","Small icons","Medium icons","Large icons",
                        from_files?"List":"Control Panel","Paste","Open","Copy","Delete...","Rename...","Edit in Notepad"};
    if(from_files&&!strcmp(folder,"/"))rows[0]="New file in Home...";
    if(popup==CTX_DESKTOP)rows[6]="Reset desktop icons";
    if(popup==CTX_ICON){
        rows[0]="Open";
        rows[1]=target_item<BUILTINS||tiles[target_item].link->drive?"Remove shortcut":"Delete...";
        rows[2]="Uninstall...";
    }
    chrome(px,py,CTX_W,context_rows()*CTX_ROW+8,0);
    for(int i=0;i<context_rows();i++){
        int y=py+4+i*CTX_ROW;
        if(i==pick)rect(px+4,y,CTX_W-8,CTX_ROW,SCARLET);
        if(i==2||i==(from_files?6:5))rect(px+6,y,CTX_W-12,1,EDGE);
        int z=prefs[from_files?3:2];
        if(popup!=CTX_ICON&&i==(z?z+1:5))rect(px+11,y+8,5,5,FIRE);
        label(px+23,y+7,rows[i],i==pick?WHITE:LIGHT);
    }
}
