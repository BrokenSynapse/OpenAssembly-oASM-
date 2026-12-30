/* Desktop backing store for the 80-column Cerberus console. The host exports
 * the same grayscale masks it uses on the text screen, once per desktop. */
static int CW,CH,AW,AH;
static int glyph_w,glyph_h,art_w,art_h;
enum { SHADES=9, FIRST_INK=PRESSED+1 };
static const unsigned syntax[]={
    0xffead5,0xef6c76,0xb7d789,0xeac574,0xe6a0ba,0x707780,0x83c9ef,0xc8a2f0
};
enum { SYNTAX_COUNT=sizeof(syntax)/sizeof(*syntax), PENS=SYNTAX_COUNT+10 };
_Static_assert(FIRST_INK+PENS*SHADES<=256,"Terminal colors exceed the VGA palette");
static byte *masks, inks[LINES][WIDTH], ink;
static int have_masks,terminal_busy;
static char drive_names[32*5+1];
static unsigned cycling,cycle_index,cycle_stem;
static byte art_rows[LINES],art_left;
static const char *art_line[48];
static int art_lines;
extern void k9_put(unsigned);
extern const char *cerberus_hint(const char *,unsigned,unsigned,unsigned,unsigned,unsigned,unsigned,
    unsigned,const char *,const char *,char *,int,unsigned,unsigned,char *,unsigned *,
    unsigned *,unsigned *,unsigned *,int *);

static unsigned pen_rgb(int n){return n<SYNTAX_COUNT?syntax[n]:colors[n-SYNTAX_COUNT];}
static byte pen(unsigned rgb){
    for(int i=0;i<PENS;i++)if(pen_rgb(i)==rgb)return i;
    return 0;
}
void k9_ink(unsigned rgb){ink=pen(rgb);}
static void init_terminal(void){
    CW=6;
    while(CW<14&&(CW+2)*80+22<=W-BAR&&(CW+2)*2*(VIEW+1)+54<=H)CW+=2;
    CH=2*CW;AW=CW/2;AH=CW-1;
    glyph_w=native_size(CW);glyph_h=2*glyph_w;
    art_w=glyph_w/2;art_h=glyph_w-1;
    unsigned size=95*glyph_w*glyph_h+10*art_w*art_h;
    masks=malloc(size);
    have_masks=masks&&ioc_request(13,60,(uintptr_t)masks,size)==size;
    Window *term=&win[TERMINAL];
    term->w=80*CW+22;term->h=(VIEW+1)*CH+54;
    term->x=k9_limit(term->x-(term->w-502)/2,BAR,W-term->w);
    term->y=k9_limit(term->y-(term->h-330)/2,0,H-term->h);
    for(int i=0;i<PENS;i++)for(int a=1;a<=SHADES;a++){
        unsigned rgb=0;
        for(int shift=0;shift<=16;shift+=8)
            rgb|=((((pen_rgb(i)>>shift)&255)*a+SHADES/2)/SHADES)<<shift;
        gfx_palette(FIRST_INK+i*SHADES+a-1,rgb);
    }
    for(const char *p=fetch_art;*p && art_lines<sizeof art_line/sizeof *art_line;){
        art_line[art_lines++]=p;
        p+=strcspn(p,"\n");if(*p)p++;
    }
}
int k9_inline(const char *picture,unsigned row,const unsigned *rgb){
    if(row>=25||picture!=fetch_art||rgb!=colors||!art_lines)return 0;
    art_rows[last%LINES]=1;art_left=FETCH_BLOCK_ROWS-1;
    return 1;
}
static void paint_mask(int x,int y,int w,int h,const byte *mask,byte color){
    int base=FIRST_INK+color*SHADES;
    for(int j=0;j<h;j++)for(int i=0;i<w;i++){
        int level=(*mask++*SHADES+127)/255;
        if(level&&(unsigned)(x+i)<stride&&(unsigned)(y+j)<rows_px)frame[y+j][x+i]=base+level-1;
    }
}
static void cell(int x,int y,unsigned c,byte color){
    if(c<=32||c>=127)return;
    if(have_masks)paint_mask(pixel_x(x),pixel_y(y),glyph_w,k9_limit(pixel_y(y+CH)-pixel_y(y),0,glyph_h),
                              masks+(c-32)*glyph_w*glyph_h,color);
    else print_at(x,y+2,(char[]){c,0},FIRST_INK+(color+1)*SHADES-1,1,0,1);
}
/* Clip at each scrollback row, including when the first line is offscreen. */
static void art_strip(int x,int y,int row){
    int y0=pixel_y(y),height=pixel_y(y+CH)-y0;
    int lo=y0-pixel_y(y-row*CH)-(native_size(FETCH_BLOCK_ROWS*CH)-art_lines*art_h)/2;
    for(int r=0;r<art_lines;r++){
        int a=k9_limit(lo-r*art_h,0,art_h),b=k9_limit(lo+height-r*art_h,0,art_h);
        if(a>=b)continue;
        const char *s=art_line[r];
        for(int i=0;i<80&&s[i]&&s[i]!='\n';i++){
            const char *shades=" .:-=+*#%@",*v=strchr(shades,s[i]);
            if(!v||v==shades)continue;
            int level=v-shades,top=y0+r*art_h-lo+a;
            if(have_masks)paint_mask(pixel_x(x+i*AW),top,art_w,b-a,masks+95*glyph_w*glyph_h+(level*art_h+a)*art_w,SYNTAX_COUNT+level);
            else for(int j=0;j<b-a;j++)memset(frame[top+j]+pixel_x(x+i*AW),
                        FIRST_INK+(SYNTAX_COUNT+level+1)*SHADES-1,art_w-1);
        }
    }
}
typedef struct {
    char text[WIDTH+1];
    unsigned fg[WIDTH],n,count,extra,stem;
    const char *match;
} Prompt;
static void prompt_hint(Prompt *p,const char *text,unsigned pos,unsigned width){
    unsigned len=strlen(text),off=pos>=width?pos-width+1:0;
    int drives;
    p->stem=cycling?cycle_stem:len;
    p->match=cerberus_hint(text,pos,len,width,off,k9_limit(len-off,0,width),CMD,syntax[1],
        commands,package_names,drive_names,cycling,p->stem,cycle_index,p->text,p->fg,
        &p->n,&p->count,&p->extra,&drives);
}
static void terminal_complete(int tab){
    if((unsigned)k9_cursor!=strlen(command)||(!tab&&cycling))return;
    Prompt p;prompt_hint(&p,command,k9_cursor,WIDTH);
    if(!p.count)return;
    memcpy(command+p.stem,p.match,p.extra);
    command[k9_cursor=p.stem+p.extra]=0;
    cycle_index=tab?(cycle_index+1)%p.count:0;cycle_stem=p.stem;cycling=tab;
}
static void terminal_echo(const char *cmd){
    cycling=cycle_index=0;
    ink=1;cerberus_print(cwd);cerberus_print(" # ");
    Prompt p;prompt_hint(&p,cmd,0,WIDTH);
    for(unsigned i=0;cmd[i];i++){
        ink=i<p.n?pen(p.fg[i]):0;k9_put(cmd[i]);
    }
    ink=0;k9_put('\n');
}
static int term_cols(void){return k9_limit((win[TERMINAL].w-22)/CW,48,WIDTH);}
static int term_rows(void){return k9_limit((win[TERMINAL].h-54)/CH-1,4,LINES-1);}
static int prompt_row;
// Keep the original text and ink arrays intact when narrowing a window.
static int wrapped[LINES*8], source_col[LINES*8];
static int visible_lines(void){
    int n=0,cols=term_cols();
    for(int i=last>=LINES-1?last-LINES+1:0;i<=last;i++){
        int line=i%LINES,len=strlen(lines[line]);
        for(int j=0;!j||j<len;j+=cols){
            wrapped[n]=line;source_col[n++]=j;
        }
    }
    return n;
}
static void terminal_draw(int x,int y,int start,int rows,int focus){
    for(int i=0;i<rows;i++){
        unsigned line=wrapped[start+i],skip=source_col[start+i];
        if(!skip&&art_rows[line])art_strip(x,y,art_rows[line]-1);
        for(int j=0;j<term_cols()&&lines[line][skip+j];j++)cell(x+j*CW,y,lines[line][skip+j],inks[line][skip+j]);
        y+=CH;
    }
    if(terminal_busy||scroll)return;
    char prompt[120];snprintf(prompt,sizeof prompt,"%s # ",cwd);
    int n=k9_limit(strlen(prompt),0,35);
    for(int i=0;i<n;i++)cell(x+i*CW,y,prompt[strlen(prompt)-n+i],1);
    Prompt p;prompt_hint(&p,command,k9_cursor,term_cols()-n);
    for(unsigned i=0;i<p.n;i++)cell(x+(i+n)*CW,y,p.text[i],pen(p.fg[i]));
    if(focus)rect(x+CW*k9_limit(n+k9_cursor,0,term_cols()-1),y+CH-2,CW-1,2,WHITE);
}
