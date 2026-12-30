// Adapted for the Cerberus ustar disk driver. Never format or repartition a disk.
extern int cerberus_file(const char *);
extern int cerberus_read(const char *,unsigned,unsigned char *,unsigned);
extern const char *ioc_addfile(const char *,const unsigned char *,unsigned);
extern const char *ioc_movefile(const char *,const char *);
#define FD_GAME "doom"
#define FD_COUNT 6
#include "game_floppy.h"
void oasm_save_scan(int delta){fd_scan(delta);}
char *oasm_save_label(void){return fd_label;}
const char *oasm_save_error(int writing){
    if(!fd_selected.id)return writing?"NEED WRITABLE CERBERUS HDD":"SAVE UNAVAILABLE";
    return fd_error?fd_reason():"BAD FLOPPY SAVE";
}
#define LIMIT_SAVE 0x2c000
typedef struct {char magic[8];unsigned length,sum;byte bytes[LIMIT_SAVE];} Slot;
// Saves run between frames, after the renderer has flushed all shader commands.
// Reuse its scratch space so save support costs no extra permanent guest RAM.
_Static_assert(sizeof(Slot)+96<=184320,"save slot exceeds shared scratch");
#define slotData (*(Slot*)shaderData)
static unsigned save_sum(void){
    unsigned s=1;for(unsigned i=0;i<slotData.length;i++)s=s*31+slotData.bytes[i];
    return s;
}
static int valid_slot(const char *name){
    return strlen(name)==12 && !strncmp(name,"doomsav",7) && name[7]>='0' && name[7]<='5' && !strcmp(name+8,".dsg");
}
static int read_slot(const char *name,int head){
    unsigned need=head?40:sizeof(slotData);
    int got;
    if(!fd_selected.id)got=cerberus_read(name,0,(byte*)&slotData,need);
    else if(head){memcpy(&slotData,fd_headers[name[7]-'0'],need);got=need;}
    else got=fd_read(name,(byte*)&slotData,need);
    if(got<40 || memcmp(slotData.magic,"OASMSAV1",8) || slotData.length<50 || slotData.length>LIMIT_SAVE)return 0;
    if(head)return 1;
    return got==16+slotData.length && slotData.sum==save_sum() && slotData.bytes[slotData.length-1]==0x1d
        && !memcmp(slotData.bytes+24,"version 110",12);
}
int oasm_slot_title(int slot,char *dst){
    char path[]="doomsav0.dsg";path[7]+=slot;
    if(!read_slot(path,1))return 0;
    memcpy(dst,slotData.bytes,23);dst[23]=0;return 1;
}
boolean M_WriteFile(const char *name,void *src,int n){
    if(!valid_slot(name) || n<50 || n>LIMIT_SAVE)return false;
    int prior=fd_selected.id?fd_headers[name[7]-'0'][0]:cerberus_file(name);
    if(prior && !read_slot(name,0))return false;
    memcpy(slotData.magic,"OASMSAV1",8);slotData.length=n;
    memcpy(slotData.bytes,src,n);slotData.sum=save_sum();
    if(fd_selected.id){
        unsigned char head[64];memcpy(head,&slotData,64);
        if(!fd_write(name,(byte*)&slotData,n+16))return false;
        memcpy(fd_headers[name[7]-'0'],head,64);
        return true;
    }
    if(!prior)return !ioc_addfile(name,(byte*)&slotData,n+16);
    char next[32],old[32];sprintf(next,"%s.new",name);sprintf(old,"%s.old",name);
    if(cerberus_file(next)||cerberus_file(old)||ioc_addfile(next,(byte*)&slotData,n+16))return false;
    if(ioc_movefile(name,old)){ioc_movefile(next,NULL);return false;}
    if(ioc_movefile(next,name)){ioc_movefile(old,name);return false;}
    ioc_movefile(old,NULL);return true;
}
int M_ReadFile(const char *name,byte **dst){
    if(!valid_slot(name)||!read_slot(name,0))return 0;
    *dst=Z_Malloc(slotData.length,PU_STATIC,NULL);
    memcpy(*dst,slotData.bytes,slotData.length);
    return slotData.length;
}
