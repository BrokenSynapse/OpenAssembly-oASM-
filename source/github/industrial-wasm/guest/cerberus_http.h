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
    limit=ioc_peripheral_exchange(packet,length,sizeof(packet));
    cursor=0;
    if(limit<2)return -1;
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
typedef struct {
    char address[128],token[128];
    uint64_t last;
} InternetStream;
static void stream_close(InternetStream *stream){
    if(stream->token[0])internet_call(stream->address,stream->token,NULL,"close");
    stream->token[0]=0;
}
static const char *stream_open(InternetStream *stream,const char *method,const char *argument){
    char *address=stream->address,*token=stream->token;
    token[0]=0;
    if(!internet_address(address))return "No reachable Satellite Internet Relay";
    if(internet_call(address,NULL,method,argument)!=1)return "Request failed";
    unsigned n;
    const unsigned char *s=wire_string(&n);
    if(!s||!n||n>=sizeof(stream->token))return "Invalid internet stream";
    memcpy(token,s,n);token[n]=0;
    uint64_t last=ioc_powered_ticks();
    for(;;){
        if(ioc_powered_ticks()-last>=1200)return "Connection timed out";
        if(internet_call(address,token,NULL,"finishConnect")!=1)return "Connection failed";
        unsigned state=take();
        if(state==2)break;
        if(state!=1)return "Connection failed";
        ioc_request(8,20,0,0);
    }
    if(internet_call(address,token,NULL,"response")<1)return "HTTP request failed";
    unsigned tag=take();
    if((tag!=3&&tag!=4)||limit-cursor<8)return "Invalid HTTP response";
    uint64_t bits=0;for(unsigned i=0;i<8;i++)bits=bits*256+take();
    double status=(double)bits;if(tag==4)memcpy(&status,&bits,8);
    stream->last=ioc_powered_ticks();
    return status>=200 && status<300?NULL:"HTTP request failed";
}
/* The returned view lasts until the next component operation. Only an
 * explicit EOF ends the stream. A pending relay read returns an empty string. */
static const char *stream_read(InternetStream *stream,const unsigned char **s,unsigned *n){
    for(;;){
        int count=internet_call(stream->address,stream->token,NULL,"read");
        if(count==0 || (count==1 && cursor<limit && packet[cursor]==0)){*n=0;return NULL;}
        if(count!=1 || !(*s=wire_string(n)))return "Download interrupted";
        if(*n){stream->last=ioc_powered_ticks();return NULL;}
        if(ioc_powered_ticks()-stream->last>=1200)return "Download timed out";
        ioc_request(8,20,0,0);
    }
}
static const char *download_bytes(const char *method,const char *argument,unsigned cap,
                                  unsigned char **body,unsigned *length){
    InternetStream stream;
    const char *error=stream_open(&stream,method,argument);
    unsigned char *data=NULL;
    unsigned used=0,allocated=0;
    while(!error){
        unsigned n;
        const unsigned char *s;
        error=stream_read(&stream,&s,&n);
        if(error||!n)break;
        if(n>cap-used){error="Download exceeds the filesystem write limit";break;}
        if(used+n>allocated){
            allocated=allocated?allocated*2:4096;
            if(allocated<used+n)allocated=used+n;
            if(allocated>cap)allocated=cap;
            unsigned char *grown=realloc(data,allocated);
            if(!grown){error="Insufficient guest memory";break;}
            data=grown;
        }
        memcpy(data+used,s,n);used+=n;
    }
    stream_close(&stream);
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
