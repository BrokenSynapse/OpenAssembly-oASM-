/* Removable bays follow the logical fixed disks. File data travels in
 * bounded packets. A write is published only after the entire file arrives. */
enum { MEDIA_ENUM,MEDIA_LIST,MEDIA_READ,MEDIA_WRITE,MEDIA_RM,MEDIA_DIR,MEDIA_SPACE=10,MEDIA_TRACK=11,MEDIA_RENAME=12 };
#define MEDIA_CHUNK 16384
#define MEDIA_MAX (1u<<20)
static unsigned char media_data[MEDIA_CHUNK+1];
static int media_request(unsigned op,const char *path,unsigned offset,const unsigned char *data,unsigned size){
    const char *tail="";
    unsigned id=path?mount_id(path,&tail):0;
    if(op==MEDIA_TRACK&&path&&!id)tail=path;
    if(*tail=='/')tail++;
    unsigned head=7+strlen(tail);
    unsigned char local[110],*p=size?malloc(head+size):local;
    if(!p)return -4;
    p[0]=op;p[1]=id;
    memcpy(p+2,&offset,4);
    strcpy((char *)p+6,tail);
    if(size)memcpy(p+head,data,size);
    int n=(int)ioc_request(9,26,(uintptr_t)p,head+size);
    if(size)free(p);
#ifdef K9_DESKTOP
    extern void k9_media_changed(void);
    if(n>=0&&(op==MEDIA_WRITE||op==MEDIA_RM||op==MEDIA_RENAME))k9_media_changed();
#endif
    if(n<=0)return n;
    if(n>MEDIA_CHUNK||ioc_request(9,27,(uintptr_t)media_data,n)!=(unsigned)n)return -4;
    media_data[n]=0;
    return n;
}
static void media_mounts(int detailed){
    int n=media_request(MEDIA_ENUM,NULL,!detailed,NULL,0);
    if(!detailed&&(n<3||memcmp(media_data,"/1/",3))){
        // Older hosts return only removable bays.
        for(unsigned i=1;i<=32&&mount_exists(i);i++){
            unsigned info=ioc_request(9,22,i,2);
            number(i);cerberus_print("/  ");
            if(i==1)cerberus_print("Boot  ");
            apc_message((info&65536)?"RAID":"Disk");
        }
    }
    if(n<=0)return;
    char *line=(char*)media_data;
    while(*line){
        char *end=strchr(line,'\n');
        if(!end)break;
        *end=0;
        apc_message(line+(!detailed&&*line=='/'));
        line=end+1;
    }
}
static int media_path(const char *absolute){
    unsigned id=mount_id(absolute,NULL);
    return id>1&&!mount_exists(id);
}
static int media_copy(const char *src,int removable,const char *dest,int to_media){
    char name[102];
    if(!removable&&(!resolve_mount(name,src,0)||!cerberus_file(name+1)))return -3;
    unsigned char *buf=NULL;
    unsigned length=0;
    int result=0;
    for(;;){
        int n=removable?media_request(MEDIA_READ,src,length,NULL,0):
            cerberus_read(name+1,length,media_data,MEDIA_CHUNK);
        if(n<0){result=n;break;}
        if(!n)break;
        if(length+n>MEDIA_MAX){result=-5;break;}
        unsigned char *p=realloc(buf,length+n);
        if(!p){result=-4;break;}
        buf=p;
        memcpy(buf+length,media_data,n);
        length+=n;
    }
    if(!result){
        if(to_media)result=media_request(MEDIA_WRITE,dest,0,buf,length);
        else if(!resolve_mount(name,dest,1))result=-3;
        else{
            const char *err=ioc_addfile(name+1,buf?buf:media_data,length);
            if(err)result=-4;
        }
    }
    free(buf);
    return result;
}
// Share path semantics between the plain shell and K9 Explorer. A bare
// rename target belongs to the source directory, including on another drive.
static const char *transfer_file(const char *src,const char *target,int rename_file){
    char a[102],b[102],from[102],to[102];
    const char *missing="File or drive unavailable",*longpath="Path too long";
    const char *exists="Destination already exists";
    if(!normalize(a,src)||!mount_id(a,NULL)||!strchr(a+1,'/'))return missing;
    const char *leaf=strrchr(a,'/')+1;
    if(rename_file&&!strchr(target,'/')){
        int prefix=leaf-a;
        if(!*target||!strcmp(target,".")||!strcmp(target,"..")||prefix+strlen(target)>100)return "Invalid name";
        memcpy(b,a,prefix);strcpy(b+prefix,target);
    }else if(!normalize(b,target)||!mount_id(b,NULL))return missing;
    int removable=media_path(a),out=media_path(b);
    int same=mount_id(a,NULL)==mount_id(b,NULL);
    if(rename_file&&!same)return "Rename stays on one drive. Copy across drives instead.";
    int root=!strchr(b+1,'/');
    if(!out&&!resolve_mount(to,b,!rename_file))return missing;
    int dir=root||!strcmp(b,"/1/home")||!strcmp(b,"/1/home/Desktop")||
            (out?media_request(MEDIA_DIR,b,0,NULL,0)==0:cerberus_dir(to+1));
    if(!rename_file&&dir){
        if(strlen(b)+1+strlen(leaf)>100)return longpath;
        strcat(b,"/");strcat(b,leaf);
        if(!out&&!resolve_mount(to,b,0))return missing;
    }else if(dir||target[strlen(target)-1]=='/')return "Expected a destination file";
    if(!strcmp(a,b))return "Source and destination are the same";
    if(!out&&(cerberus_file(to+1)||cerberus_dir(to+1)))return exists;
    if(!removable&&!resolve_mount(from,a,0))return missing;
    if(same&&!removable)
        return rename_file?ioc_movefile(from+1,to+1):cerberus_copy(from+1,to+1);
    if(out&&!rename_file&&media_request(MEDIA_READ,b,0,NULL,0)>=0)return exists;
    int n=rename_file?media_request(MEDIA_RENAME,a,0,(const unsigned char*)strchr(b+1,'/')+1,strlen(strchr(b+1,'/')+1)):
                      media_copy(a,removable,b,out);
    return n>=0?NULL:n==-1?"Drive unavailable or empty":n==-2?"Read-only media":
        n==-3?missing:n==-5?"Copy exceeds 1 MiB":n==-8?exists:"Media error or insufficient space";
}
static int media_command(const char *cmd,const char *args){
#ifdef K9_HOST
    int action=!strcmp(cmd,"play")?1:!strcmp(cmd,"pause")?2:!strcmp(cmd,"stop")?3:0;
    if(action){
        char resolved[102];
        if(!*args||strchr(args,' ')||!normalize(resolved,args)||!mount_id(resolved,NULL)){
            apc_message("Use play, pause or stop with a track such as /3/cat.mdk");return 1;
        }
        char local[102];
        int here=strchr(args,'/')||media_path(resolved)||(resolve_mount(local,resolved,0)&&cerberus_file(local+1));
        const char *track=here?resolved:args;
        int n=media_request(MEDIA_TRACK,track,action,NULL,0);
        if(n<=0)apc_message(n==-6?"Connect a speaker to the sound card.":n==-5?"Use the full /N/track.mdk path.":
                          n==-7?"That disc is not playing.":"Music disc unavailable. Try ls /");
        else{
            char *s=(char*)media_data,*end=strchr(s,' ');
            if(end&&(end=strchr(end+1,' '))) *end=0;
            apc_message(s);
        }
        return 1;
    }
#endif
    int rename_file=!strcmp(cmd,"rename");
    if(rename_file||!strcmp(cmd,"copy")||!strcmp(cmd,"cp")){
        char *line=strdup(args);
        if(!line){apc_message("Out of memory");return 1;}
        const char *argv[2];
        const char *err=arguments(line,argv,2)==2&&*argv[0]&&*argv[1]?transfer_file(argv[0],argv[1],rename_file):
            rename_file?"Usage: rename FILE NEW_NAME":"Usage: copy SOURCE DEST";
        if(err)apc_message(err);
        free(line);return 1;
    }
    int ls=!strcmp(cmd,"ls")||!strcmp(cmd,"list"),cd=!strcmp(cmd,"cd");
    int head=!strcmp(cmd,"head"),cat=!strcmp(cmd,"cat");
    int touch=!strcmp(cmd,"touch"),rm=!strcmp(cmd,"rm"),write=!strcmp(cmd,"write");
    if(!(ls||cd||head||cat||touch||rm||write))return 0;
    char a[102],*copy=strdup(args);
    if(!copy)return 0;
    char *rest=copy,*first=word(&rest);
    unsigned lines=10;
    if(head&&!strcmp(first,"-n")){
        char *value=word(&rest),*end;
        lines=strtoul(value,&end,10);
        if(!*value||*end||*value=='-'){free(copy);return 0;}
        first=word(&rest);
    }
    if((!*first&&!ls)||!normalize(a,*first?first:".")){free(copy);return 0;}
    if(!media_path(a)){free(copy);return 0;}
    if(rm&&*rest){
        apc_message("Usage: rm FILE");
        free(copy);return 1;
    }
    int n=0;
    if(cd){n=media_request(MEDIA_DIR,a,0,NULL,0);if(!n)strcpy(cwd,a);}
    else if(ls){n=media_request(MEDIA_LIST,a,0,NULL,0);if(n>0)cerberus_print((char*)media_data);}
    else if(write)n=media_request(MEDIA_WRITE,a,0,(unsigned char*)rest,strlen(rest));
    else if(rm)n=media_request(MEDIA_RM,a,0,NULL,0);
    else if(touch){
        n=media_request(MEDIA_READ,a,0,NULL,0);
        if(n==-3)n=media_request(MEDIA_WRITE,a,0,NULL,0);
    }else{
        unsigned pos=0;
        while(!head||lines){
            n=media_request(MEDIA_READ,a,pos,NULL,0);
            if(n<=0)break;
            if(head)for(int i=0;i<n;i++)if(media_data[i]=='\n'&&!--lines){media_data[i+1]=0;break;}
            cerberus_print((char*)media_data);
            pos+=n;
        }
        if(pos)cerberus_print("\n");
    }
    if(n<0)apc_message(n==-1?"Drive unavailable or empty":n==-2?"Read-only media":
        n==-3?"Path unavailable":n==-5?"Copy exceeds 1 MiB":"Media error or insufficient space");
    free(copy);
    return 1;
}
