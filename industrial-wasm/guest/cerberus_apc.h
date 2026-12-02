extern int cerberus_read(const char *,unsigned,unsigned char *,unsigned);
extern int cerberus_next_file(const char *,const char *,char *);
#define APC_LIMIT (1024u*1024)
#define APC_RECEIPT "home/.apc-installed-"
#define APC_CACHE "home/.apc-cache-"
#define APC_INDEX "home/.apc-index"

typedef struct {
    char name[41],version[28],target[100],dependencies[256],config[100];
    unsigned header;
} ApcPackage;

static void apc_help(void){
    cerberus_print("Advanced Package Controller\n"
        "apc -i NAME[@VERSION] | ./FILE.apc   Install\n"
        "  Stack -v (verbose), -f (force), or -n (skip dependencies) with -i\n"
        "apc -rm NAME | -rma NAME   Remove or purge declared configuration\n"
        "apc -s TEXT | -q NAME     Search catalog or query installed package\n"
        "apc -dk NAME[@VERSION]    Download without installing\n"
        "apc -y | -yu             Sync catalog or sync and upgrade installed packages\n"
        "apc -c | -li             Clear download cache or list compatible releases\n"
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
    if(size<5||memcmp(data,"APC1\n",5)
        ||!apc_field(data,size,&at,pkg->name,sizeof(pkg->name))||!apc_token(pkg->name)
        ||!apc_field(data,size,&at,pkg->version,sizeof(pkg->version))||!apc_version(pkg->version)
        ||!apc_field(data,size,&at,pkg->target,sizeof(pkg->target))||!apc_path(pkg->target,1)
        ||!apc_field(data,size,&at,pkg->dependencies,sizeof(pkg->dependencies))
        ||!apc_field(data,size,&at,pkg->config,sizeof(pkg->config))
        ||(*pkg->config&&(!apc_path(pkg->config,0)||!strcmp(pkg->config,pkg->target))))return 0;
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

static const char *apc_write(const char *file,const unsigned char *data,unsigned size){
    if(!cerberus_file(file))return ioc_addfile(file,data,size);
    const char *stage="home/.apc-stage",*backup="home/.apc-backup";
    if(cerberus_file(stage)||cerberus_file(backup))return "APC staging files already exist";
    const char *error=ioc_addfile(stage,data,size);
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

static void apc_completions(const unsigned char *data,unsigned size){
    unsigned used=0;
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

static int apc_install(const char *input,int verbose,int force,int skip,int cache,
                       char chain[8][41],unsigned depth){
    char name[41]={0},version[28]={0},file[102],url[512];
    unsigned char *data=NULL;
    unsigned size=0;
    const char *error=NULL;
    int local=strchr(input,'/')!=NULL;
    if(depth==8){apc_message("Dependency nesting limit reached");return 0;}
    if(local){
        if(cache||depth||!path(file,input)){apc_message("Invalid local bundle path");return 0;}
        data=apc_read(file+1,APC_LIMIT,&size);
    }else{
        if(!apc_spec(input,name,version)){apc_message("Invalid package name or version");return 0;}
        if(!apc_catalog(name,version,url,0))return 0;
        snprintf(file,sizeof(file),APC_CACHE "%s@%s.apc",name,version);
        if(!force)data=apc_read(file,APC_LIMIT,&size);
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
    if(cache){
        if(!cerberus_file(file))error=ioc_addfile(file,data,size);
        if(!error){cerberus_print("Cached /");apc_message(file);}
        goto done;
    }
    for(unsigned i=0;i<depth;i++){
        if(!strcmp(chain[i],pkg.name)){error="Package dependency cycle";goto done;}
    }
    strcpy(chain[depth],pkg.name);
    int managed=apc_installed(pkg.name,&installed);
    if(managed&&strcmp(installed.target,pkg.target)){error="Package changed its executable path. Remove the installed version first.";goto done;}
    if(managed&&!force&&!strcmp(installed.version,pkg.version)&&cerberus_file(pkg.target)){
        apc_message("Package already installed");goto done;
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
    if(verbose){cerberus_print("Writing /");apc_message(pkg.target);}
    error=apc_write(pkg.target,data+pkg.header,size-pkg.header);
    if(!error){
        snprintf(file,sizeof(file),APC_RECEIPT "%s",pkg.name);
        error=apc_write(file,data,pkg.header);
        if(error)apc_message("Executable written, but its receipt could not be saved.");
    }
    if(!error){
        cerberus_print("Installed ");cerberus_print(pkg.name);cerberus_print("@");apc_message(pkg.version);
    }
done:
    free(data);
    if(error)apc_message(error);
    return !error;
}

static void apc_command(char *args){
    const char *argv[16];
    int argc=arguments(args,argv,16);
    if(argc<=0||(argc==1&&(!strcmp(argv[0],"-h")||!strcmp(argv[0],"--help")))){apc_help();return;}
    unsigned flags=0;
#define APC_BIT(c) (1u<<((c)-'a'))
    int arg=0;
    while(arg<argc&&argv[arg][0]=='-'&&argv[arg][1]){
        const char *flag=argv[arg++]+1;
        for(;*flag;flag++){
            if(!strchr("ivfnrmasqdkyucl",*flag)){apc_help();return;}
            flags|=APC_BIT(*flag);
        }
    }
    const char *input=arg<argc?argv[arg]:"";
    char chain[8][41],name[41],version[28]={0},url[512],previous[100]="",file[100];
    unsigned install=APC_BIT('i'),modifiers=APC_BIT('v')|APC_BIT('f')|APC_BIT('n');
    unsigned remove=APC_BIT('r')|APC_BIT('m'),purge=APC_BIT('a');
    unsigned sync=APC_BIT('y'),upgrade=APC_BIT('u'),list=APC_BIT('l')|install;
    if(argc-arg>1){apc_help();return;}
    if(*input&&((flags&~modifiers)==install||flags==upgrade)){
        apc_install(input,flags&APC_BIT('v'),flags&APC_BIT('f'),flags&APC_BIT('n'),0,chain,0);
    }else if(*input&&flags==(APC_BIT('d')|APC_BIT('k'))){
        apc_install(input,0,0,0,1,chain,0);
    }else if(((flags==list||flags==APC_BIT('l'))&&!*input)||(flags==APC_BIT('s')&&*input)){
        apc_catalog(!strcmp(input,"dc18")?"dc-oasm":input,version,url,1);
    }else if(*input&&(flags==APC_BIT('q')||flags==remove||flags==(remove|purge))){
        ApcPackage pkg;
        if(!apc_spec(input,name,version)||*version){apc_help();return;}
        if(!apc_installed(name,&pkg)){apc_message("Package is not managed by APC");return;}
        if(flags==APC_BIT('q')){
            cerberus_print(pkg.name);cerberus_print("@");cerberus_print(pkg.version);
            cerberus_print(" /");apc_message(pkg.target);return;
        }
        const char *error=cerberus_file(pkg.target)?ioc_movefile(pkg.target,NULL):NULL;
        if(!error&&(flags&purge)&&*pkg.config&&cerberus_file(pkg.config))error=ioc_movefile(pkg.config,NULL);
        snprintf(file,sizeof(file),APC_RECEIPT "%s",pkg.name);
        if(!error)error=ioc_movefile(file,NULL);
        apc_message(error?error:"Package removed.");
    }else if(!*input&&flags==APC_BIT('c')){
        while(cerberus_next_file(APC_CACHE,previous,file)){
            strcpy(previous,file);
            const char *error=ioc_movefile(file,NULL);
            if(error){apc_message(error);return;}
        }
        apc_message("Download cache cleared.");
    }else if(!*input&&(flags==sync||flags==(sync|upgrade)||flags==APC_BIT('r'))){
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
