/* HTTP downloads use the same scoped OC internet-card stream as the Lua guest. */
static const unsigned char *wire_string(unsigned *size){
    if(cursor+3>limit || take()!=5)return NULL;
    unsigned n=take()<<8;
    n+=take();
    if(n>limit-cursor)return NULL;
    const unsigned char *s=packet+cursor;
    cursor+=n;*size=n;
    return s;
}
static int exchange_packet(unsigned length){
    limit=ioc_peripheral_submit(packet,length);
    cursor=0;
    if(limit<2)return -1;
    ioc_peripheral_read(packet,limit);
    if(take()!=1)return -1;
    return take();
}
static int internet_address(char address[128]){
    packet[0]=0;
    if(exchange_packet(1)!=1 || take()!=6)return 0;
    unsigned count=take()<<8;
    count+=take();
    while(count--){
        unsigned n,k;
        const unsigned char *a=wire_string(&n),*t=wire_string(&k);
        if(!a||!t)return 0;
        if(k==8 && !memcmp(t,"internet",8) && n<128){
            memcpy(address,a,n);address[n]=0;return 1;
        }
    }
    return 0;
}
static unsigned append_field(unsigned at,const char *text){
    unsigned n=strlen(text);
    packet[at++]=n>>8;packet[at++]=n;
    memcpy(packet+at,text,n);
    return at+n;
}
static int internet_call(const char *address,const char *token,const char *method,const char *arg){
    packet[0]=2;
    unsigned at=append_field(1,address);
    at=append_field(at,token?"iocStream":method);
    packet[at++]=token?2:1;
    if(token){packet[at++]=5;at=append_field(at,token);}
    packet[at++]=5;at=append_field(at,arg);
    return exchange_packet(at);
}
static const char *download_bytes(const char *method,const char *argument,unsigned cap,
                                  unsigned char **body,unsigned *length){
    char address[128],token[128];
    if(!internet_address(address))return "No reachable Satellite Internet Relay";
    if(internet_call(address,NULL,method,argument)!=1)return "Request failed";
    unsigned n;
    const unsigned char *s=wire_string(&n);
    if(!s||!n||n>=sizeof(token))return "Invalid internet stream";
    memcpy(token,s,n);token[n]=0;
    unsigned char *data=NULL;
    unsigned used=0,allocated=0;
    const char *error="Connection failed";
    uint64_t last=ioc_powered_ticks();
    while(ioc_powered_ticks()-last<1200){
        if(internet_call(address,token,NULL,"finishConnect")!=1)goto done;
        unsigned state=take();
        if(state==2)break;
        if(state!=1)goto done;
        ioc_request(8,20,0,0);
    }
    if(ioc_powered_ticks()-last>=1200){error="Connection timed out";goto done;}
    error="HTTP request failed";
    if(internet_call(address,token,NULL,"response")<1)goto done;
    unsigned tag=take();
    if((tag!=3&&tag!=4)||limit-cursor<8)goto done;
    uint64_t bits=0;for(unsigned i=0;i<8;i++)bits=bits*256+take();
    double status=(double)bits;if(tag==4)memcpy(&status,&bits,8);
    if(!(status>=200 && status<300))goto done;
    error="Download interrupted";
    for(;;){
        int count=internet_call(address,token,NULL,"read");
        if(count==0 || (count==1 && cursor<limit && packet[cursor]==0)){
            error=NULL;break;
        }
        if(count!=1 || !(s=wire_string(&n)))break;
        if(!n){
            if(ioc_powered_ticks()-last>=1200)break;
            ioc_request(8,20,0,0);continue;
        }
        if(n>cap-used){error="Download exceeds the filesystem write limit";break;}
        if(used+n>allocated){
            allocated=allocated?allocated*2:4096;
            if(allocated<used+n)allocated=used+n;
            if(allocated>cap)allocated=cap;
            unsigned char *grown=realloc(data,allocated);
            if(!grown){error="Insufficient guest memory";break;}
            data=grown;
        }
        memcpy(data+used,s,n);used+=n;last=ioc_powered_ticks();
    }
done:
    internet_call(address,token,NULL,"close");
    if(error){free(data);return error;}
    *body=data;
    *length=used;
    return NULL;
}

extern int ioc_runpaste(const unsigned char *,unsigned);
static const char *download(const char *url,const char *dest){
    if(strncmp(url,"https://",8)&&strncmp(url,"http://",7))return "Expected an HTTP or HTTPS URL";
    if(dest && (cerberus_file(dest)||cerberus_dir(dest)))return "Destination already exists";
    unsigned char *data=NULL;
    unsigned used=0;
    const char *error=download_bytes("request",url,1048576,&data,&used);
    if(error)return error;
    if(dest)error=ioc_addfile(dest,data?data:(const unsigned char*)"",used);
    else{
        int status=used?ioc_runpaste(data,used):-1;
        if(status<0)error="Expected a Base64-encoded oASM WASM executable, or execution failed";
        else{
            cerberus_print("Exit ");number(status);cerberus_print("\n");
            if(status!=0)error="Installer failed";
        }
    }
    free(data);
    return error;
}
