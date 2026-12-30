extern int cerberus_read(const char *,unsigned,unsigned char *,unsigned);
extern int cerberus_next_file(const char *,const char *,char *);
#define APC_LIMIT (1024u*1024)
#define APC_RECEIPT "home/.apc-installed-"
#define APC_CACHE "home/.apc-cache-"
#define APC_INDEX "home/.apc-index"
#include "private_apc.h"
#ifdef K9_HOST
static int start_desktop;
#endif
#ifdef K9_DESKTOP
static unsigned k9_changed_drives;
#endif

typedef struct {
    char name[41],version[28],target[100],dependencies[256],config[100];
    unsigned header,bytes,hash[48];
    int packed;
} ApcPackage;

static void apc_location(const char *target){
    cerberus_print("/");number(active_volume);cerberus_print("/");
    if(active_volume>1&&!strncmp(target,"home/",5))target+=5;
    cerberus_print(target);cerberus_print("\n");
}
static void apc_help(void){
    int multi=mount_exists(2);
    cerberus_print("Assembly Package Catalogue\n");
#ifdef K9_HOST
    cerberus_print(multi?"apc -i /1/ k9            Install K9 desktop on boot disk\n":
                         "apc -i k9                Install K9 desktop on boot disk\n");
#endif
    cerberus_print(multi?
        "apc -i /N/ NAME[@VERSION] | ./FILE.apc   Install on drive N\n"
        "apc -if /2/ quake         Force refresh on drive 2\n"
        "apc -rm /N/ NAME          Uninstall from drive N\n"
        "apc -yu /N/               Upgrade packages on drive N\n":
        "apc -i NAME[@VERSION] | ./FILE.apc   Install on the only drive\n"
        "apc -if doom              Force refresh DOOM\n"
        "apc -rm NAME              Uninstall from the only drive\n"
        "apc -yu                   Upgrade installed packages\n");
    cerberus_print(
        "  Stack -v (verbose), -f (force), or -n (skip dependencies) with -i\n"
        "  -rm frees program and data space. Use -rma to also purge declared config.\n"
        "apc -s TEXT | -q NAME     Search catalog or query installed package\n"
        "apc -dk NAME[@VERSION]    Download without installing\n"
        "apc -y                   Sync catalog\n"
        "apc -c | -li             Clear download cache or list compatible releases\n"
        "  quake.wasm [-HIPNOTIC | -ROGUE]    Free campaign: librequake.wasm\n"
        "  doom.wasm -DOOM | -DOOM2 | -PLUTONIA | -TNT   Optional -file NAME.WAD\n"
        "apc --drives             List logical volumes (1 = boot)\n"
        "apc --help               Show this help\n");
}

static void apc_message(const char *message){
    cerberus_print(message);cerberus_print("\n");
}

static int apc_token(const char *s){
    return *s && strspn(s,"abcdefghijklmnopqrstuvwxyz0123456789_.-")==strlen(s)
        && strspn(s,"abcdefghijklmnopqrstuvwxyz0123456789")>0;
}

static int apc_version(const char *s){
    unsigned parts=0;
    do{
        unsigned digits=strspn(s,"0123456789");
        if(!digits||digits>6||++parts>4)return 0;
        s+=digits;
        if(!*s)return 1;
    }while(*s++=='.');
    return 0;
}

static int apc_compare(const char *a,const char *b){
    for(unsigned part=0;part<4;part++){
        char *ae,*be;
        long left=strtol(a,&ae,10),right=strtol(b,&be,10);
        if(left!=right)return left>right?1:-1;
        a=*ae?ae+1:ae;b=*be?be+1:be;
    }
    return 0;
}

static int apc_path(const char *s,int executable){
    if(strncmp(s,"home/",5))return 0;
    const char *leaf=s+5;
    size_t n=strlen(leaf);
    if(!apc_token(leaf))return 0;
    int wasm=n>5&&!strcmp(leaf+n-5,".wasm");
    return executable==wasm;
}

static int apc_field(const unsigned char *data,unsigned size,unsigned *at,char *out,unsigned cap){
    unsigned start=*at;
    while(*at<size && data[*at]!='\n'){
        if(data[*at]<32||data[*at]>126||*at-start>=cap-1)return 0;
        ++*at;
    }
    if(*at==size)return 0;
    memcpy(out,data+start,*at-start);out[*at-start]=0;++*at;
    return 1;
}

static int apc_parse(const unsigned char *data,unsigned size,ApcPackage *pkg){
    unsigned at=5;
    pkg->bytes=0;
    if(size<5||(memcmp(data,"APC1\n",5)&&memcmp(data,"APC2\n",5))
        ||!apc_field(data,size,&at,pkg->name,sizeof(pkg->name))||!apc_token(pkg->name)
        ||!apc_field(data,size,&at,pkg->version,sizeof(pkg->version))||!apc_version(pkg->version)
        ||!apc_field(data,size,&at,pkg->target,sizeof(pkg->target))||!apc_path(pkg->target,1)
        ||!apc_field(data,size,&at,pkg->dependencies,sizeof(pkg->dependencies))
        ||!apc_field(data,size,&at,pkg->config,sizeof(pkg->config))
        ||(*pkg->config&&(!apc_path(pkg->config,0)||!strcmp(pkg->config,pkg->target))))return 0;
    if(data[3]=='2'){
        char field[10];
        if(!apc_field(data,size,&at,field,sizeof(field))||strspn(field,"0123456789")!=strlen(field))return 0;
        pkg->bytes=strtoul(field,NULL,10);
        if(!pkg->bytes||pkg->bytes>48*APC_LIMIT)return 0;
        for(unsigned i=0;i*APC_LIMIT<pkg->bytes;i++){
            if(!apc_field(data,size,&at,field,sizeof(field))||strlen(field)!=8||strspn(field,"0123456789abcdef")!=8)return 0;
            pkg->hash[i]=strtoul(field,NULL,16);
        }
        if(at>600)return 0;
    }
    /* Optional WASM custom section. Legacy launchers still need numbered files. */
    static const char marker[]="\0\x09\x08" "apc.data";
    pkg->packed=pkg->bytes&&size-at>=sizeof(marker)-1&&!memcmp(data+size-(sizeof(marker)-1),marker,sizeof(marker)-1);
    pkg->header=at;
    return 1;
}

static int apc_spec(const char *input,char name[41],char version[28]){
    unsigned n=strcspn(input,"@");
    if(n>40)return 0;
    memcpy(name,input,n);name[n]=0;
    if(!apc_token(name))return 0;
    if(!strcmp(name,"dc18"))strcpy(name,"dc-oasm");
    *version=0;
    if(!input[n])return 1;
    if(!apc_version(input+n+1))return 0;
    strcpy(version,input+n+1);return 1;
}

static unsigned char *apc_read(const char *file,unsigned cap,unsigned *size){
    if(!cerberus_file(file)||!ioc_disk_usage(file,size)||*size>cap)return NULL;
    unsigned char *data=malloc(*size+1);
    if(!data)return NULL;
    if(cerberus_read(file,0,data,*size)!=(int)*size){free(data);return NULL;}
    data[*size]=0;return data;
}

typedef void (*ApcProgress)(unsigned,unsigned,int);
extern const char *ioc_addstaged(const char *,const unsigned char *,unsigned,unsigned,ApcProgress);
static void apc_update_display(void){
#ifdef K9_DESKTOP
    extern void k9_progress(void);
    k9_progress();
#endif
}
static void apc_progress(unsigned done,unsigned total,int verify){
    char text[72];
    snprintf(text,sizeof text,"\r%-9s /%u/  %7u / %u bytes    ",verify?"Verifying":"Writing",active_volume,done,total);
    cerberus_print(text);
    apc_update_display();
}
/* Metadata and network extents use the same on-disk check without replacing the
 * active download meter with a second meter for each extent. */
static void apc_quiet(unsigned done,unsigned total,int verify){}
static const char *apc_store(const char *file,const unsigned char *data,unsigned size,ApcProgress progress){
    if(!cerberus_file(file))return ioc_addstaged(file,data,size,0,progress);
    const char *stage="home/.apc-stage",*backup="home/.apc-backup";
#ifdef K9_DESKTOP
    // ustar directories are implicit. Keep a staged sibling in a document's
    // folder so it still exists while its only file is moved to the backup.
    const char *leaf=strrchr(file,'/');
    char sibling[100];
    if(leaf&&(leaf-file!=4||strncmp(file,"home/",5))){
        if(snprintf(sibling,sizeof sibling,"%.*s/.apc-stage",(int)(leaf-file),file)>=sizeof sibling)
            return "Folder path too long to save safely.";
        stage=sibling;
    }
#endif
    if(cerberus_file(stage)||cerberus_file(backup))return "APC staging files already exist";
    const char *error=ioc_addstaged(stage,data,size,0,progress);
    if(error)return error;
    error=ioc_movefile(file,backup);
    if(!error){
        error=ioc_movefile(stage,file);
        if(!error)return ioc_movefile(backup,NULL);
        if(ioc_movefile(backup,file))return "Rollback failed. Original file retained at /home/.apc-backup";
    }
    ioc_movefile(stage,NULL);
    return error;
}

static const char *apc_write(const char *file,const unsigned char *data,unsigned size){
    return apc_store(file,data,size,NULL);
}
static void apc_completions(const unsigned char *data,unsigned size){
    unsigned used=0;
#ifdef K9_HOST
    strcpy(package_names,"k9 ");used=3;
#endif
    for(unsigned at=0;at<size;){
        unsigned start=at;
        while(at<size&&data[at]!='\t'&&data[at]!='\n')at++;
        unsigned n=at-start;
        if(n&&n<=40&&used+n+1<sizeof(package_names)){
            int found=0;
            for(unsigned p=0;p<used;){
                unsigned length=strcspn(package_names+p," ");
                if(length==n&&!memcmp(package_names+p,data+start,n)){found=1;break;}
                p+=length+1;
            }
            if(!found){
                memcpy(package_names+used,data+start,n);
                used+=n;package_names[used++]=' ';package_names[used]=0;
            }
        }
        while(at<size&&data[at++]!='\n'){}
    }
    package_names[used]=0;
}

static int apc_sync(void){
    unsigned char *data=NULL;
    unsigned size=0;
    const char *error=download_bytes("apcIndex","cerberus",65535,&data,&size);
    if(!error)error=apc_write(APC_INDEX,data,size);
    if(!error)apc_completions(data,size);
    free(data);
    if(error){apc_message(error);return 0;}
    apc_message("Repository synchronized.");return 1;
}

static int apc_installed(const char *name,ApcPackage *pkg){
    char file[100];unsigned size;
    snprintf(file,sizeof(file),APC_RECEIPT "%s",name);
    unsigned char *data=apc_read(file,600,&size);
    int valid=data&&apc_parse(data,size,pkg)&&pkg->header==size&&!strcmp(pkg->name,name);
    free(data);return valid;
}

static int apc_catalog(const char *name,char version[28],char url[512],int list){
#ifdef K9_HOST
    if(list && strstr("k9",name)){
        apc_message("k9@1.0");
        if(!strcmp(name,"k9"))return 1;
    }
    if(!list&&!strcmp(name,"player")){
        if(!*version)strcpy(version,"1.1");
        if(strcmp(version,"1.1")&&strcmp(version,"1.0")){apc_message("Available: player@1.1");return 0;}
        snprintf(url,512,"oasm-local:player/%s.apc",version);return 1;
    }
    if(!list&&!strcmp(name,"k9")){
        if(*version&&strcmp(version,"1.0")){apc_message("Available: k9@1.0");return 0;}
        strcpy(version,"1.0");strcpy(url,"oasm-local:k9/1.0.apc");return 1;
    }
#endif
    if(!list&&!strcmp(name,"quake")){
        if(*version&&strcmp(version,"1.1")){apc_message("Use quake for private PAKs or librequake for the free campaign");return 0;}
        strcpy(version,"1.1");strcpy(url,"oasm-local:quake/1.1.apc");return 1;
    }
    if(!list&&!strcmp(name,"doom")){
        if(*version&&strcmp(version,"1.1")){apc_message("Use doom@1.1 for private game data");return 0;}
        strcpy(version,"1.1");strcpy(url,"oasm-local:doom/1.1.apc");return 1;
    }
    unsigned size;
    if(!cerberus_file(APC_INDEX)&&!apc_sync())return 0;
    unsigned char *data=apc_read(APC_INDEX,65535,&size);
    if(!data){apc_message("Cannot read APC catalog");return 0;}
    char pinned[28];strcpy(pinned,version);
    *url=0;
    for(char *row=(char *)data;*row;){
        char *next=strchr(row,'\n');
        if(!next)break;
        *next++=0;
        char *v=strchr(row,'\t');
        char *link=v?strchr(v+1,'\t'):NULL;
        if(v&&link){
            *v++=0;*link++=0;
            if(apc_token(row)&&apc_version(v)&&strlen(link)<512){
                if(list&&strstr(row,name)){
                    cerberus_print(row);cerberus_print("@");apc_message(v);
                }else if(!list&&!strcmp(row,name)&&
                    (*pinned?!strcmp(v,pinned):(!*url||apc_compare(v,version)>0))){
                    strcpy(version,v);strcpy(url,link);
                }
            }
        }
        row=next;
    }
    free(data);
    if(list||*url)return 1;
    apc_message("Compatible package version unavailable");return 0;
}

static void apc_part(char file[100],const ApcPackage *pkg,unsigned i){
    snprintf(file,100,"home/.apc-%s-%s-%02u",pkg->name,pkg->version,i);
}
extern unsigned ioc_stage_start(void);

extern int ioc_pack(const char *,unsigned,const char *const *,unsigned);
static void apc_dat(char file[100],const ApcPackage *pkg){
    snprintf(file,100,"home/.apc-%s-%s.dat",pkg->name,pkg->version);
}
/* Keep at most one verification extent in RAM. Resume from the first gap. */
static unsigned apc_length(const ApcPackage *pkg,unsigned i){
    unsigned n=pkg->bytes-i*APC_LIMIT;
    return n>APC_LIMIT?APC_LIMIT:n;
}
static unsigned apc_hash(unsigned h,const unsigned char *p,unsigned n){
    while(n--)h=(h^*p++)*16777619u;
    return h;
}
static const char *apc_receive(const ApcPackage *pkg,const char *url,unsigned first,unsigned end,
                               unsigned total,unsigned *downloaded){
    char link[544],file[100],line[96];
    snprintf(link,sizeof(link),"oasm-data:%02u:%02u:%s",first,end,url);
    int staging=ioc_request(9,22,0,2)==0x53544731;
    unsigned char *data=malloc(apc_length(pkg,first));
    if(!data)return "Insufficient guest memory";
    InternetStream stream;
    const char *err=stream_open(&stream,"request",link);
    uint64_t last=UINT64_MAX;
    for(unsigned i=first;i<end&&!err;i++){
        unsigned want=apc_length(pkg,i),used=0,h=2166136261u,written=0,start=0;
        if(staging&&want>=32768){
            ioc_request(9,24,0,0);
            start=ioc_stage_start();
        }
        while(used<want){
            /* One 16 KiB transfer per powered tick at most. Slow disks and
             * links can only reduce the rate. Never bank a catch-up burst. */
            if(last==ioc_powered_ticks())ioc_request(8,20,0,0);
            const unsigned char *s;unsigned n;
            if((err=stream_read(&stream,&s,&n)))break;
            last=ioc_powered_ticks();
            if(!n||n>16384||n>want-used){err="Incorrect package data length";break;}
            memcpy(data+used,s,n);
            h=apc_hash(h,s,n);
            used+=n;
            if(start&&used-written>=32768){
                if(ioc_request(9,23,start+written,(uintptr_t)(data+written))!=32768){
                    err="Disk staging failed";break;
                }
                written+=32768;
            }
            *downloaded+=n;
            if(!(*downloaded%131072)||*downloaded==total){
                snprintf(line,sizeof(line),"\rDownloading %s  %3u%%  %5u/%u KiB",pkg->name,
                    (unsigned)((uint64_t)*downloaded*100/total),(*downloaded+1023)/1024,(total+1023)/1024);
                cerberus_print(line);apc_update_display();
            }
        }
        if(!err&&h!=pkg->hash[i])err="Package data checksum mismatch";
        if(!err&&i+1==end){
            const unsigned char *s;unsigned n;
            err=stream_read(&stream,&s,&n);
            if(!err&&n)err="Excess package data";
        }
        if(!err){
            apc_part(file,pkg,i);
            err=ioc_addstaged(file,data,want,written,apc_quiet);
        }
        if(err&&start)ioc_request(9,24,0,0);
    }
    stream_close(&stream);
    free(data);
    return err;
}
static const char *apc_parts(const ApcPackage *pkg,const char *url,unsigned size){
    unsigned cap=ioc_request(9,0,0,0),used=ioc_request(9,18,0,0);
    unsigned need=size+3072,count=(pkg->bytes+APC_LIMIT-1)/APC_LIMIT,total=0,downloaded=0;
    char file[100];
    unsigned char present[48];
    apc_dat(file,pkg);
    if(cerberus_file(file)){
        if(!pkg->packed)return "This launcher requires an older data layout. Keep the installed version.";
        unsigned length=0;
        if(!ioc_disk_usage(file,&length)||length!=pkg->bytes)return "Installed data size mismatch";
        unsigned char *buf=malloc(16384);
        if(!buf)return "Insufficient guest memory";
        int valid=1;
        for(unsigned i=0;i<count&&valid;i++){
            unsigned h=2166136261u;
            for(unsigned pos=0,posEnd=apc_length(pkg,i);pos<posEnd;pos+=16384){
                unsigned n=posEnd-pos<16384?posEnd-pos:16384;
                if(cerberus_read(file,i*APC_LIMIT+pos,buf,n)!=(int)n){valid=0;break;}
                h=apc_hash(h,buf,n);
            }
            if(h!=pkg->hash[i])valid=0;
        }
        free(buf);
        return valid?NULL:"Installed data checksum mismatch";
    }
    for(unsigned i=0;i<count;i++){
        apc_part(file,pkg,i);
        present[i]=cerberus_file(file)!=0;
        if(!present[i]){
            total+=apc_length(pkg,i);
            need+=1024+apc_length(pkg,i);
        }
    }
    if(used>cap||need>cap-used)return "Not enough disk space for package data";
    for(unsigned i=0;i<count;i++)if(present[i]){
        apc_part(file,pkg,i);
        unsigned n=0;
        unsigned char *part=apc_read(file,APC_LIMIT,&n);
        int valid=part&&n==apc_length(pkg,i)&&apc_hash(2166136261u,part,n)==pkg->hash[i];
        free(part);
        if(!valid)return "Existing package data checksum mismatch";
    }
    if(!total)return NULL;
    cerberus_print("Downloading ");cerberus_print(pkg->name);cerberus_print("    0%");
    const char *err=NULL;
    for(unsigned i=0;i<count&&!err;){
        if(present[i]){i++;continue;}
        unsigned first=i;
        while(i<count&&!present[i])i++;
        err=apc_receive(pkg,url,first,i,total,&downloaded);
    }
    cerberus_print("\n");
    return err;
}
static void apc_quake_help(const char *target){
    apc_message("Private Quake. Copy classic pak0.pak and pak1.pak to:");
    apc_message("config/OpenAssembly/media/import/quake/id1/");
    apc_message("Optional -HIPNOTIC or -ROGUE uses the matching folder's pak0.pak.");
    cerberus_print("Run ");apc_location(target);
}
static void apc_doom_help(const char *target){
    apc_message("Launcher only. Copy local IWADs into config/OpenAssembly/media/import/doom/");
    apc_message("Default game uses config/OpenAssembly/media/import/doom/DOOM.WAD");
    apc_message("Use -DOOM2, -PLUTONIA or -TNT to switch. Put -file PWADs in doom/extra/.");
    cerberus_print("Run ");apc_location(target);
}
static int apc_install(const char *input,int verbose,int force,int skip,int cache,
                       char chain[8][41],unsigned depth){
    char name[41]={0},version[28]={0},file[102],url[512];
    unsigned char *data=NULL;
    unsigned size=0;
    const char *error=NULL;
    int local=strchr(input,'/')!=NULL;
    if(depth==8){apc_message("Dependency nesting limit reached");return 0;}
    if(local){
        if(cache||depth||!same_volume(file,input)){apc_message("Invalid local bundle path");return 0;}
        data=apc_read(file+1,APC_LIMIT,&size);
    }else{
        if(!apc_spec(input,name,version)){apc_message("Invalid package name or version");return 0;}
        if(!apc_catalog(name,version,url,0))return 0;
        snprintf(file,sizeof(file),APC_CACHE "%s@%s.apc",name,version);
#ifdef K9_HOST
        if(!strcmp(name,"k9")){
            // The mod supplies a read-only local APC source, independent of SIR.
            size=ioc_request(9,28,~0u,0);
            if(!size||size>APC_LIMIT||!(data=malloc(size))){apc_message("K9 package unavailable");return 0;}
            for(unsigned at=0;at<size;at+=1024){
                unsigned n=size-at<1024?size-at:1024;
                if(ioc_request(9,28,at,(uintptr_t)(data+at))!=n){error="Incomplete K9 package";goto done;}
            }
        }else
#endif
        if(!strcmp(name,"doom")||!strcmp(name,"quake")){
            int quake=!strcmp(name,"quake");
            size=quake?sizeof quake_launcher:sizeof doom_launcher;data=malloc(size);
            if(!data){apc_message("Not enough memory for launcher");return 0;}
            memcpy(data,quake?quake_launcher:doom_launcher,size);
        }else if(!force)data=apc_read(file,APC_LIMIT,&size);
        if(!data){
            if(verbose){cerberus_print("Downloading ");apc_message(url);}
            error=download_bytes("request",url,APC_LIMIT,&data,&size);
        }
    }
    ApcPackage pkg,installed;
    if(error)goto done;
    if(!data||!apc_parse(data,size,&pkg)||size-pkg.header<8
        ||memcmp(data+pkg.header,"\0asm\1\0\0\0",8)
        ||(!local&&(strcmp(name,pkg.name)||strcmp(version,pkg.version)))){
        error="Invalid or unreadable APC bundle";goto done;
    }
    if(pkg.bytes&&(local||cache)){
        error=mount_exists(2)?"Multipart packages require apc -i /N/ NAME":"Multipart packages require apc -i NAME";
        goto done;
    }
    if(cache){
        if(!cerberus_file(file)){error=apc_store(file,data,size,apc_progress);cerberus_print("\n");}
        if(!error){cerberus_print("Cached /");apc_message(file);}
        goto done;
    }
    for(unsigned i=0;i<depth;i++){
        if(!strcmp(chain[i],pkg.name)){error="Package dependency cycle";goto done;}
    }
    strcpy(chain[depth],pkg.name);
#ifdef K9_HOST
    if(!strcmp(pkg.name,"k9")&&(active_volume!=1||strcmp(pkg.target,"home/k9.wasm"))){
        error="Install K9 on the boot volume with apc -i /1/ k9";goto done;
    }
#endif
    int managed=apc_installed(pkg.name,&installed);
    if(managed&&strcmp(installed.target,pkg.target)){error="Package changed its executable path. Remove the installed version first.";goto done;}
    if(managed&&!strcmp(pkg.name,"quake")&&installed.bytes&&!pkg.bytes){
        apc_message("This drive has the old LibreQuake package. Its saves stay on the drive.");
        cerberus_print("Run apc -rm ");
        if(mount_exists(2)){cerberus_print("/");number(active_volume);cerberus_print("/ ");}
        apc_message("quake first. Install librequake to keep playing that campaign.");
        goto done;
    }
    if(managed&&!strcmp(pkg.name,"doom")&&installed.bytes&&!pkg.bytes){
        apc_message("Old DOOM data is still on this drive. Back up any saves before removing it.");
        if(mount_exists(2)){
            cerberus_print("Run apc -rm /");number(active_volume);apc_message("/ doom and install again.");
        }else apc_message("Run apc -rm doom and install again.");
        goto done;
    }
    if(managed&&!force&&!strcmp(installed.version,pkg.version)&&cerberus_file(pkg.target)){
        apc_message("Package already installed");
        if(!strcmp(pkg.name,"doom")&&!pkg.bytes)apc_doom_help(pkg.target);
        if(!strcmp(pkg.name,"quake")&&!pkg.bytes)apc_quake_help(pkg.target);
        goto done;
    }
    if(!managed&&!force&&cerberus_file(pkg.target)){
        error="An unmanaged executable exists. Use -if to replace it.";goto done;
    }
    if(!skip){
        for(char *dep=pkg.dependencies;*dep;){
            char *next=strchr(dep,',');
            if(next)*next++=0;
            char dep_name[41],pin[28];
            if(!apc_spec(dep,dep_name,pin)){error="Invalid dependency";goto done;}
            if(!(apc_installed(dep_name,&installed)&&cerberus_file(installed.target)
                &&(!*pin||!strcmp(installed.version,pin)))&&!apc_install(dep,verbose,0,0,0,chain,depth+1)){
                error="Dependency installation failed";goto done;
            }
            if(!next)break;
            dep=next;
        }
    }
    char previous[100]="",other[100];
    while(cerberus_next_file(APC_RECEIPT,previous,other)){
        ApcPackage owner;
        strcpy(previous,other);
        if(apc_installed(other+sizeof(APC_RECEIPT)-1,&owner)&&strcmp(owner.name,pkg.name)
            &&(!strcmp(owner.target,pkg.target)||!strcmp(owner.config,pkg.target)
                ||(*pkg.config&&(!strcmp(owner.config,pkg.config)||!strcmp(owner.target,pkg.config))))){
            error="A different package owns the destination";goto done;
        }
    }
    if(pkg.bytes&&(error=apc_parts(&pkg,url,size)))goto done;
    cerberus_print("Installing ");apc_location(pkg.target);
    error=apc_store(pkg.target,data+pkg.header,size-pkg.header,apc_progress);
    cerberus_print("\n");
    if(!error){
        snprintf(file,sizeof(file),APC_RECEIPT "%s",pkg.name);
        error=apc_store(file,data,pkg.header,apc_quiet);
        if(error)apc_message("Executable written, but its receipt could not be saved.");
    }
    if(!error&&pkg.packed){
        apc_dat(file,&pkg);
        if(cerberus_file(file)){
            if(!ioc_pack(NULL,0,NULL,0))apc_message("Unused space could not be reclaimed.");
        }else{
            snprintf(file,sizeof(file),"home/.apc-%s-%s",pkg.name,pkg.version);
            if(!ioc_pack(file,pkg.bytes,NULL,0))error="Could not consolidate game files. Verified data retained. Retry with -if.";
        }
    }
    if(!error){
        cerberus_print("Installed ");cerberus_print(pkg.name);cerberus_print("@");apc_message(pkg.version);
#ifdef K9_HOST
        if(!depth&&!strcmp(pkg.name,"k9"))start_desktop=1;
#endif
        if(!strcmp(pkg.name,"doom")&&!pkg.bytes)apc_doom_help(pkg.target);
        if(!strcmp(pkg.name,"quake")&&!pkg.bytes)apc_quake_help(pkg.target);
    }
done:
    free(data);
    if(error)apc_message(error);
    return !error;
}

#define APC_BIT(c) (1u<<((c)-'a'))
static int apc_install_flags(unsigned flags){
    unsigned modifiers=APC_BIT('v')|APC_BIT('f')|APC_BIT('n');
    return (flags&~modifiers)==APC_BIT('i');
}
static int apc_remove_flags(unsigned flags){
    return (flags&~APC_BIT('a'))==(APC_BIT('r')|APC_BIT('m'));
}
static int apc_upgrade_flags(unsigned flags){
    return flags==(APC_BIT('y')|APC_BIT('u'));
}
// Both the built-in and Stitch prompts share the parser's flag rules.
// Cache read-only drive probes for this line only. Recheck on execution.
static void apc_paint(unsigned *colors,unsigned offset,unsigned visible,
                      unsigned begin,unsigned end,unsigned color){
    if(begin<offset)begin=offset;
    for(unsigned i=begin;i<end && i<offset+visible;i++)colors[i-offset]=color;
}
const char *apc_prompt(const char *line,const char *packages,char *drives,
                       unsigned *start,unsigned *colors,unsigned offset,unsigned visible){
    static const char options[]="-i -iv -if -in -rm -rma -s -q -dk -y -yu -c -li --drives -h --help";
    unsigned flags=0,p=4;
    for(;;){
        p+=strspn(line+p," ");
        *start=p;
        if(!line[p]){if(!flags)return options;break;}
        if(line[p]!='-')break;
        unsigned end=p+strcspn(line+p," ");
        apc_paint(colors,offset,visible,p,end,0x83c9ef);
        if(!line[end])return options;
        for(++p;p<end;p++){
            if(!strchr("ivfnrmasqdkyucl",line[p]))return NULL;
            flags|=APC_BIT(line[p]);
        }
    }
    static char installed[4096];
    static unsigned cached_drive;
    unsigned target=1;
    int install=apc_install_flags(flags),upgrade=apc_upgrade_flags(flags),remove=apc_remove_flags(flags);
    if(install||upgrade||remove){
        if(!*drives){
            cached_drive=0;
            strcpy(drives,"/1/");
            for(unsigned i=2;i<=32&&mount_exists(i);i++)
                snprintf(drives+strlen(drives),6," /%u/",i);
        }
        if(line[p]=='/'||drives[3]){
            unsigned end=p+strcspn(line+p," ");
            const char *tail;
            unsigned id=mount_id(line+p,&tail);
            int root=id && tail+1==line+end && *tail=='/';
            apc_paint(colors,offset,visible,p,end,root||!line[end]?0xeac574:0xef6c76);
            if(!line[end])return drives;
            if(!root)return NULL;
            target=id;
            p=end+strspn(line+end," ");
        }
        if(upgrade)return NULL;
        // Removal works offline, even if the catalog on drive 1 was never synced.
        if(remove){
            if(cached_drive!=target){
                unsigned back=active_volume,used=0;
                cached_drive=target;
                installed[0]=0;
                if(select_volume(target,0)){
                    char prev[101]="",file[101];
                    while(cerberus_next_file(APC_RECEIPT,prev,file)){
                        const char *name=file+sizeof(APC_RECEIPT)-1;
                        unsigned len=strlen(name);
                        if(used+len+2>sizeof(installed))break;
                        if(apc_token(name)){
                            memcpy(installed+used,name,len);
                            used+=len;installed[used++]=' ';installed[used]=0;
                        }
                        strcpy(prev,file);
                    }
                    select_volume(back,0);
                }
            }
            packages=installed;
        }
    }else if(flags!=APC_BIT('q') && flags!=APC_BIT('s') &&
             flags!=(APC_BIT('d')|APC_BIT('k')))return NULL;
    if(line[p]=='"'||line[p]==39)p++;
    *start=p;
    unsigned end=p+strcspn(line+p," \"'");
    unsigned version=p+strcspn(line+p,"@ \"'");
    apc_paint(colors,offset,visible,p,version,0xb7d789);
    apc_paint(colors,offset,visible,version,end,0xc8a2f0);
    return packages;
}
static void apc_current(char *args){
    const char *argv[16];
    int argc=arguments(args,argv,16);
    if(argc<=0||(argc==1&&(!strcmp(argv[0],"-h")||!strcmp(argv[0],"--help")))){apc_help();return;}
    unsigned flags=0;
    int arg=0;
    while(arg<argc&&argv[arg][0]=='-'&&argv[arg][1]){
        const char *flag=argv[arg++]+1;
        for(;*flag;flag++){
            if(!strchr("ivfnrmasqdkyucl",*flag)){apc_help();return;}
            flags|=APC_BIT(*flag);
        }
    }

    char chain[8][41],name[41],version[28]={0},url[512],previous[100]="",file[100];
    unsigned install=APC_BIT('i');
    unsigned remove=APC_BIT('r')|APC_BIT('m'),purge=APC_BIT('a');
    unsigned sync=APC_BIT('y'),upgrade=APC_BIT('u'),list=APC_BIT('l')|install;
    int installing=apc_install_flags(flags);
    int upgrading=apc_upgrade_flags(flags);
    unsigned bay=mount_id(cwd,NULL);
    int removing=apc_remove_flags(flags),named=installing||removing;
    if(named||upgrading){
        const char *tail=NULL;
        bay=arg<argc?mount_id(argv[arg],&tail):0;
        if(bay && !strcmp(tail,"/") && argc-arg==named+1){
            arg++;
        }else if(mount_exists(2)){
            apc_message(removing?"Use apc -rm /N/ NAME":installing?"Use apc -i /N/ NAME or apc -if /N/ NAME":"Use apc -yu /N/");
            return;
        }else if(argc-arg==named && (!named || argv[arg][0]!='/')){
            bay=1;
        }else{
            apc_message(removing?"Use apc -rm NAME":installing?"Use apc -i NAME or apc -if NAME":"Use apc -yu");
            return;
        }
    }
    if(argc-arg>1){apc_help();return;}
    const char *input=arg<argc?argv[arg]:"";
    if(named&&!*input){apc_help();return;}
    if(!select_volume(bay?bay:1,installing)){
        apc_message("Check apc --drives. Use apc -i /N/ NAME for a blank drive.");
        return;
    }
#ifdef K9_DESKTOP
    // Include partial installs (for example a dependency installed before a failure).
    if(installing||upgrading||removing)k9_changed_drives|=1u<<(active_volume-1);
#endif
    if(*input&&installing){
        apc_install(input,flags&APC_BIT('v'),flags&APC_BIT('f'),flags&APC_BIT('n'),0,chain,0);
    }else if(*input&&flags==(APC_BIT('d')|APC_BIT('k'))){
        apc_install(input,0,0,0,1,chain,0);
    }else if((flags==list&&!*input)||(flags==APC_BIT('s')&&*input)){
        apc_catalog(!strcmp(input,"dc18")?"dc-oasm":input,version,url,1);
    }else if(*input&&(flags==APC_BIT('q')||flags==remove||flags==(remove|purge))){
        ApcPackage pkg;
        if(!apc_spec(input,name,version)||*version){apc_help();return;}
        if(!apc_installed(name,&pkg)){apc_message("Package is not managed by APC");return;}
        if(flags==APC_BIT('q')){
            cerberus_print(pkg.name);cerberus_print("@");cerberus_print(pkg.version);
            cerberus_print(" ");apc_location(pkg.target);return;
        }
        char data[49][100];
        const char *drop[52];
        unsigned n=0;
        drop[n++]=pkg.target;
        if(pkg.bytes){
            apc_dat(data[48],&pkg);
            drop[n++]=data[48];
            for(unsigned i=0;i*APC_LIMIT<pkg.bytes;i++){
                apc_part(data[i],&pkg,i);
                drop[n++]=data[i];
            }
        }
        if((flags&purge)&&*pkg.config)drop[n++]=pkg.config;
        snprintf(file,sizeof(file),APC_RECEIPT "%s",pkg.name);
        drop[n++]=file;
        apc_message(ioc_pack(NULL,0,drop,n)?"Package removed.":"Uninstall failed. No files removed.");
    }else if(!*input&&flags==APC_BIT('c')){
        while(cerberus_next_file(APC_CACHE,previous,file)){
            strcpy(previous,file);
            const char *error=ioc_movefile(file,NULL);
            if(error){apc_message(error);return;}
        }
        apc_message("Download cache cleared.");
    }else if(!*input&&(flags==sync||upgrading)){
        if(!apc_sync()||flags!=(sync|upgrade))return;
        while(cerberus_next_file(APC_RECEIPT,previous,file)){
            ApcPackage pkg;
            strcpy(previous,file);
            const char *package=file+sizeof(APC_RECEIPT)-1;
            *version=0;
            if(apc_installed(package,&pkg)&&apc_catalog(package,version,url,0)
                &&apc_compare(version,pkg.version)>0)apc_install(package,0,0,0,0,chain,0);
        }
    }else apc_help();
#undef APC_BIT
}

extern void apc_invalidate_volume(void);
static void apc_command(char *args){
    if(!strcmp(args,"--drives")){
        for(unsigned i=1;i<=32;i++){
            unsigned v=ioc_request(9,22,i,2);
            if(!v||v>0x1ffff){if(i==1)apc_message("Drive list unavailable");break;}
            cerberus_print("Drive ");number(i);
            cerberus_print(i==1?"  boot  ":"        ");
            cerberus_print(v&65536?"RAID 0  ":"disk    ");
            number(v&65535);apc_message(" MiB");
        }
        return;
    }
    apc_current(args);
}
