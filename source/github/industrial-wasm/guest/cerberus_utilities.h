static const struct {const char *name,*usage;} utility_help[]={
    {"lscpu","lscpu [-v]   Show logical CPUs and processor details"},
    {"lspci","lspci [-t]   List devices on the guest peripheral bus"},
    {"lsmem","lsmem [-c]   Show installed memory and channel information when exposed"},
    {"df","df [-b] [/N/]   Total, used and free by drive or inserted medium. -b shows bytes."},
    {"lsblk","lsblk [-a]   List logical disks and numbered removable bays"},
    {"taskset","taskset -c CPU[-CPU][,CPU...] COMMAND   Launch on the lowest matching logical CPU"},
    {"ip","ip link show   Show the guest's upstream relay link"},
    {"hexdump","hexdump -C FILE   Show offsets, hexadecimal bytes, and printable characters"}
};

static int help_utility(const char *name){
    for(unsigned i=0;i<sizeof(utility_help)/sizeof(*utility_help);i++){
        if(!strcmp(name,utility_help[i].name)){apc_message(utility_help[i].usage);return 1;}
    }
    return 0;
}

static int affinity(const char *set){
    unsigned count=ioc_cpu_count(),lowest=count;
    for(;;){
        char *end;
        if(*set<'0'||*set>'9')return -1;
        unsigned long first=strtoul(set,&end,10),last=first;
        if(*end=='-'){
            set=end+1;
            if(*set<'0'||*set>'9')return -1;
            last=strtoul(set,&end,10);
        }
        if(last<first||last>=count)return -1;
        if(first<lowest)lowest=first;
        if(!*end)return lowest<count?(int)lowest:-1;
        if(*end!=',')return -1;
        set=end+1;
    }
}

static int utility(const char *cmd,char *args){
    int help=!strcmp(args,"--help")||!strcmp(args,"-h");
    if(help)return help_utility(cmd);
    if(!strcmp(cmd,"lscpu")&&(!*args||!strcmp(args,"-v"))){
        cerberus_print("Logical CPUs: ");number(ioc_cpu_count());apc_message("");
        if(*args){
            char cpu[96]={0};
            ioc_hardware_report(22,cpu,sizeof(cpu));
            cerberus_print("Processor: ");apc_message(*cpu?cpu:"Unknown");
            cerberus_print("Current logical CPU: ");number(ioc_cpu_id());apc_message("");
            apc_message("Guest architecture: wasm32");
        }
    }else if(!strcmp(cmd,"lspci")&&(!*args||!strcmp(args,"-t"))){
        if(*args)apc_message("Guest peripheral bus");
        char empty[1]={0};component(0,empty);
    }else if(!strcmp(cmd,"lsmem")&&(!*args||!strcmp(args,"-c"))){
        cerberus_print("Memory: ");number(ioc_read(8)/1024);apc_message(" KiB");
        if(*args)apc_message("Memory channel topology is unavailable through the guest bus.");
    }else if(!strcmp(cmd,"df")){
        int exact=0;
        char *drive=word(&args);
        if(!strcmp(drive,"-b")){exact=1;drive=word(&args);}
        const char *tail;
        if(*word(&args)||(*drive&&(!mount_id(drive,&tail)||(*tail&&strcmp(tail,"/")))))return help_utility(cmd);
        int n=media_request(MEDIA_SPACE,*drive?drive:NULL,exact,NULL,0);
        if(n<=0)apc_message(n==-1?"Drive unavailable":"Storage statistics unavailable");
        else{
            apc_message(exact?"Drive       Total        Used        Free Use%  Type (bytes)":"Drive       Total        Used        Free Use%  Type");
            cerberus_print((char*)media_data);
        }
    }else if(!strcmp(cmd,"lsblk")&&(!*args||!strcmp(args,"-a"))){
        apc_command("--drives");
        media_mounts(1);
    }else if(!strcmp(cmd,"ip")&&!strcmp(args,"link show")){
        char address[128];
        if(internet_address(address)){
            cerberus_print("sir0: UP  ");apc_message(address);
        }else apc_message("sir0: DOWN  No reachable Satellite Internet Relay");
    }else if(!strcmp(cmd,"hexdump")){
        const char *argv[2];
        char file[102];
        if(arguments(args,argv,2)!=2||strcmp(argv[0],"-C")||!path(file,argv[1]))return help_utility(cmd);
        unsigned char data[16];
        unsigned offset=0;
        int n;
        while((n=cerberus_read(file+1,offset,data,sizeof(data)))>0){
            char line[80],*out=line;
            out+=sprintf(out,"%08x  ",offset);
            for(int i=0;i<16;i++){
                if(i==8)*out++=' ';
                out+=i<n?sprintf(out,"%02x ",data[i]):sprintf(out,"   ");
            }
            *out++=' ';*out++='|';
            for(int i=0;i<n;i++)*out++=data[i]>=32&&data[i]<127?data[i]:'.';
            *out++='|';*out=0;apc_message(line);
            offset+=n;
        }
        if(n<0)apc_message("Cannot read file");
        else{char end[12];snprintf(end,sizeof(end),"%08x",offset);apc_message(end);}
    }else return help_utility(cmd);
    return 1;
}
