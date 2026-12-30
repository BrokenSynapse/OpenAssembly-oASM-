/* OASM FireWire saves. Formats 0..2 are floppies, 3..5 are optical. One menu scan per disk selection. A game sees only
 * save names, never a general-purpose removable filesystem handle. */
enum { FD_BAYS=6, FD_INDEX, FD_READ, FD_WRITE };
typedef struct { unsigned char id,format,mode; char uuid[36]; } FloppyBay;
_Static_assert(sizeof(FloppyBay)==39,"Floppy descriptor");
static FloppyBay fd_selected;
static unsigned char fd_headers[FD_COUNT][64];
static int fd_error;
static char fd_label[40];
static const char *fd_reason(void){
    switch(fd_error){
    case -1:return "NO MEDIA INSERTED";
    case -2:return "WRITE PROTECTED";
    case -3:return "SAVE NOT FOUND";
    case -5:return "DISK CHANGED - REOPEN MENU";
    case -6:return "DISK FULL";
    default:return "DISK I/O ERROR";
    }
}
static int fd_request(int op,const char *file,unsigned pos,unsigned char *data,unsigned n){
    unsigned char local[96];
    char path[80]={0};
    if(file)snprintf(path,sizeof path,"%.36s/%s",fd_selected.uuid,file);
    unsigned head=7+strlen(path);
    // The save buffer is renderer scratch, with room reserved for this prefix.
    unsigned char *p=local;
    if(op==FD_WRITE){p=data;memmove(p+head,data,n);}
    p[0]=op;p[1]=fd_selected.id;
    memcpy(p+2,&pos,4);memcpy(p+6,path,head-6);
    int rc=(int)ioc_request(9,26,(uintptr_t)p,head+(op==FD_WRITE?n:0));
    if(rc>0&&(op==FD_WRITE||(unsigned)rc>n||ioc_request(9,27,(uintptr_t)data,rc)!=(unsigned)rc))rc=-4;
    fd_error=rc<0?rc:0;
    return rc;
}
static void fd_scan(int delta){
    memset(fd_headers,0,sizeof fd_headers);fd_error=0;
    if(delta||fd_selected.id){
        FloppyBay bays[96];
        int bytes=fd_request(FD_BAYS,NULL,0,(unsigned char*)bays,sizeof bays);
        int count=bytes>0?bytes/sizeof(FloppyBay):0,cur=0;
        for(int i=0;i<count;i++)if(bays[i].id==fd_selected.id)cur=i+1;
        if(!delta&&!cur){fd_error=-5;fd_selected.mode=0;}
        else{
            cur=(cur+delta+count+1)%(count+1);
            fd_selected=cur?bays[cur-1]:(FloppyBay){0};
            if(delta&&!count){strcpy(fd_label,"NO SAVE MEDIA - GAME DISK");return;}
        }
    }
    if(!fd_selected.id){strcpy(fd_label,"< GAME DISK >");return;}
    if(fd_selected.mode){
        int n=fd_request(FD_INDEX,FD_GAME,0,(unsigned char*)fd_headers,sizeof fd_headers);
        if(n!=(int)sizeof fd_headers&&!fd_error)fd_error=-4;
    }else if(!fd_error)fd_error=-1;
    static const char *const types[] = {
        "3.5 IN FLOPPY", "5.25 IN FLOPPY", "8 IN FLOPPY", "CD-RW", "M-DISC", "BD"
    };
    const char *type = fd_selected.format < sizeof(types)/sizeof(*types) ? types[fd_selected.format] : "MEDIA";
    snprintf(fd_label,sizeof fd_label,"< /%u/ %s  %s >",fd_selected.id,type,
             !fd_selected.mode?"EMPTY":fd_error?"ERROR":fd_selected.mode==1?"RO":"RW");
}
static int fd_read(const char *name,unsigned char *buf,unsigned n){
    if(!fd_selected.mode){fd_error=-1;return 0;}
    unsigned pos=0;
    while(pos<n){
        int rc=fd_request(FD_READ,name,pos,buf+pos,n-pos);
        if(rc<0)return 0;
        pos+=rc;
        if(rc<16384)break;
    }
    return pos;
}
static int fd_write(const char *name,unsigned char *buf,unsigned n){
    if(fd_selected.mode!=2){fd_error=fd_selected.mode?-2:-1;return 0;}
    return fd_request(FD_WRITE,name,0,buf,n)==0;
}
