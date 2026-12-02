/* Bounded, prevalidated index rows returned by the SIR. */
static char package_names[128*41+1];
static char package_rows[128*148+1];
static int package_ready;

static int package_refresh(void){
    unsigned char *body=NULL;
    unsigned length=0;
    const char *error=download_bytes("repoIndex","cerberus",sizeof(package_rows)-1,&body,&length);
    if(error){cerberus_print(error);cerberus_print("\n");return 0;}
    if(length)memcpy(package_rows,body,length);
    package_rows[length]=0;
    free(body);
    unsigned used=0;
    for(const char *row=package_rows;*row;){
        unsigned name=strcspn(row,"\t\n");
        if(name>40 || used+name+1>=sizeof(package_names))break;
        memcpy(package_names+used,row,name);
        used+=name;
        package_names[used++]=' ';
        row+=strcspn(row,"\n");
        if(*row)row++;
    }
    package_names[used]=0;
    package_ready=1;
    return 1;
}

static void apc_help(void){
    cerberus_print("apc -i PACKAGE   Install a package\n"
                   "apc -u PACKAGE   Update a package\n"
                   "apc -r           Refresh the package catalog\n"
                   "apc -l           List catalog packages\n"
                   "apc -h, --help   Show this help\n");
}

static void package_command(char *args,int apc){
    const char *argv[2];
    int argc=arguments(args,argv,2);
    const char *action=argc>0?argv[0]:"",*name=argc>1?argv[1]:"";
    if(apc && (argc==0 || (argc==1 && (!strcmp(action,"-h")||!strcmp(action,"--help"))))){
        apc_help();
        return;
    }
    if(apc){
        if(!strcmp(action,"-i"))action="install";
        else if(!strcmp(action,"-u"))action="update";
        else if(!strcmp(action,"-r"))action="refresh";
        else if(!strcmp(action,"-l"))action="list";
        else action="";
    }
    int list=!strcmp(action,"list"), refresh=!strcmp(action,"refresh");
    int install=!strcmp(action,"install")||!strcmp(action,"update");
    if(((list||refresh) && argc!=1) || (install && (argc!=2 || !*name)) || (!list&&!refresh&&!install)){
        if(apc)apc_help();
        else cerberus_print("pkg refresh | list | install NAME | update NAME\n");
        return;
    }
    if((refresh||install||!package_ready) && !package_refresh())return;
    size_t name_length=strlen(name);
    for(const char *row=package_rows;*row;){
        const char *version=strchr(row,'\t'),*id=version?strchr(version+1,'\t'):NULL;
        const char *end=id?strchr(id+1,'\n'):NULL;
        if(!end)break;
        if(list||refresh){
            for(const char *p=row;p<id;p++){
                char c[2]={*p=='\t'?' ':*p,0};
                cerberus_print(c);
            }
            cerberus_print("\n");
        }else if((size_t)(version-row)==name_length && !memcmp(name,row,name_length)){
            char url[128];
            snprintf(url,sizeof(url),"https://pastebin.com/raw/%.*s",(int)(end-id-1),id+1);
            const char *error=download(url,NULL);
            if(error){cerberus_print(error);cerberus_print("\n");}
            return;
        }
        row=end+1;
    }
    if(install)cerberus_print("Package unavailable for Cerberus\n");
    else if(!*package_rows)cerberus_print("No packages for Cerberus\n");
}
