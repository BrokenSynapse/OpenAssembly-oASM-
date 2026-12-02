package dev.industrialoc;


import net.minecraft.nbt.NBTTagCompound;

/** Epoch-local two-page scanout. Published arrays are immutable until their next write. */
final class PixelGpu {
    static final int MAX_VIDEO_BYTES=32<<20, T4_BYTES=4<<20, MAX_WIDTH=1280,MAX_HEIGHT=720, MAX_TRANSFER=4096;
    final int capacity;
    private final int linked,linkLimit;
    int width,height,format,offset,sequence,origin,extent;
    private int acceleratorBytes, rasterRemaining, vertexA, vertexB;
    private final int rasterLimit, clockPercent, bandwidthLimit;
    private int[] compute;
    private boolean copyCompute=true;
    byte[] back,front;
    int[] palette,publishedPalette;
    boolean mixedGraphics;
    boolean copyBack=true,copyPalette=true;
    static int bytes(int format){return format>=1 && format<=4?format:0;}
    PixelGpu(NBTTagCompound n,int capacity){
        this(n,capacity,100);
    }
    PixelGpu(NBTTagCompound n,int capacity,int percent){
        this(n,capacity,percent,1,1,0);
    }
    PixelGpu(NBTTagCompound n,int capacity,int percent,int linked,int linkLimit,int additionalPercent){
        this(n,capacity,percent,linked,linkLimit,additionalPercent,capacity);
    }
    PixelGpu(NBTTagCompound n,int capacity,int percent,int linked,int linkLimit,int additionalPercent,int bandwidth){
        this(n,capacity,percent,linked,linkLimit,additionalPercent,bandwidth,0);
    }
    PixelGpu(NBTTagCompound n,int capacity,int percent,int linked,int linkLimit,int additionalPercent,int bandwidth,int rasterSamples){
        this(n,capacity,percent,percent,linked,linkLimit,additionalPercent,bandwidth,rasterSamples);
    }
    PixelGpu(NBTTagCompound n,int capacity,double corePercent,double memoryPercent,int linked,int linkLimit,int additionalPercent,int bandwidth,int rasterSamples){
        this.linked=capacity==0?0:Math.max(1,linked);
        this.linkLimit=capacity==0?0:Math.max(1,linkLimit);
        this.capacity=Math.max(0,Math.min(MAX_VIDEO_BYTES,capacity));
        acceleratorBytes=(int)Math.min(Integer.MAX_VALUE,(long)(bandwidth>0?bandwidth:this.capacity)*memoryPercent*(100+(this.linked-1)*additionalPercent)/10000);
        clockPercent=(int)Math.round(corePercent);bandwidthLimit=acceleratorBytes;
        long rasterRate = rasterSamples>0 ? rasterSamples : (bandwidth>0?bandwidth:capacity)/4;
        rasterLimit=(int)Math.min(Integer.MAX_VALUE,rasterRate*corePercent*(100+(this.linked-1)*additionalPercent)/10000);
        rasterRemaining=rasterLimit;
        vertexA=n.getInteger("VertexA");vertexB=n.getInteger("VertexB");
        mixedGraphics=n.getBoolean("MixedGraphics");
        width=n.getInteger("W");height=n.getInteger("H");format=n.getInteger("F");sequence=n.getInteger("Seq");
        compute=n.getIntArray("Compute");
        if((long)compute.length*4>this.capacity)compute=new int[0];
        if(!fits(width,height,format)){width=height=format=0;return;}
        back=n.getByteArray("Back");front=n.hasKey("Front")?n.getByteArray("Front"):back;
        palette=n.getIntArray("Palette");publishedPalette=n.hasKey("VisiblePalette")?n.getIntArray("VisiblePalette"):palette;
        offset=n.getInteger("Offset");origin=n.getInteger("Origin");extent=n.getInteger("Extent");
        if(back.length!=width*height*format || front.length!=back.length || palette.length!=256 || publishedPalette.length!=256){
            width=height=format=0;front=back=null;
        }
    }
    private boolean fits(int w,int h,int f){
        return w>0 && h>0 && w<=MAX_WIDTH && h<=MAX_HEIGHT && bytes(f)>0 && 2L*w*h*f+2048+4L*compute.length<=capacity;
    }
    int request(int op,int a,int b){
        if(op==21)return (int)(System.nanoTime()/1000000L); // Monotonic presentation timer, modulo 2^32 milliseconds.
        if(op==24)return rasterLimit;
        if(op==25)return capacity>0?clockPercent:0;
        if(op==26)return bandwidthLimit;
        if(op==18)return linked;
        if(op==19)return linkLimit;
        if(op==0)return capacity;
        if(capacity==0)return 0;
        if(op>=30 && op<=34)return compute(op,a,b);
        if(op==10)return (MAX_WIDTH<<16)|MAX_HEIGHT;
        if(op==11)return 15;
        if(op==15)return (MAX_WIDTH<<16)|MAX_HEIGHT;
        if(op==16)return width<<16|height;
        if(op==17)return format;
        if(op==1){
            int w=a>>>16,h=a&65535;
            if(a==0){w=1280;h=720;}
            if(b==0)b=2; // Preferred true-color storage is RGB565.
            if(!fits(w,h,b))return 0;
            mixedGraphics=false;width=w;height=h;format=b;back=new byte[w*h*b];front=back;
            palette=new int[256];for(int i=0;i<256;i++)palette[i]=0x010101*i;
            publishedPalette=palette;copyBack=copyPalette=true;offset=origin=extent=0;sequence++;return 1;
        }
        if(back==null)return 0;
        switch(op){
        case 2:return width*format;
        case 3:if(a<0||a>back.length)return 0;offset=a;return 1;
        case 4:if(format!=1||a<0||a>=256)return 0;
            if(copyPalette){palette=palette.clone();copyPalette=false;}palette[a]=b&0xffffff;return 1;
        case 5:
            if(front!=back || publishedPalette!=palette){front=back;publishedPalette=palette;sequence++;}
            copyBack=copyPalette=true;return 1;
        case 6:width=height=format=0;front=back=null;sequence++;return 1;
        case 8:
            if(a<0||a>=width*height)return 0;
            mixedGraphics=true;writable();for(int j=0;j<format;j++)back[a*format+j]=(byte)(b>>>(8*j));return 1;
        case 9:return capacity-2*back.length-2048-4*compute.length;
        case 12:
            if(!rect(a,b))return 0;origin=a;extent=b;return 1;
        case 22:vertexA=a;vertexB=b;return 1;
        case 23:return triangle(a,b);
        case 20:{
            // Submit a bounded burst of blits with one epoch budget and report completions.
            if(b<1 || b>64)return 0;
            int completed=0;
            while(completed<b && request(14,a,0)!=0)completed++;
            return completed;
        }
        case 13:case 14:{
            if(!rect(origin,extent) || (op==14 && !rect(a,extent)))return 0;
            int w=extent>>>16,h=extent&65535,bytes=w*h*format;
            if(bytes>acceleratorBytes)return 0;acceleratorBytes-=bytes;mixedGraphics=true;writable();
            int source=(origin&65535)*width+(origin>>>16);
            int dest=op==14?(a&65535)*width+(a>>>16):source;
            if(w==width){
                // A full-width rectangle is contiguous, including overlapping vertical blits.
                if(op==14)System.arraycopy(back,source*format,back,dest*format,bytes);
                else fillSpan(source*format,w*h,a);
                return 1;
            }
            for(int row=0;row<h;row++){
                int y=op==14 && dest>source?h-1-row:row;
                int start=(dest+y*width)*format;
                if(op==14)System.arraycopy(back,(source+y*width)*format,back,start,w*format);
                else if(row==0)fillSpan(start,w,a);
                else System.arraycopy(back,source*format,back,start,w*format);
            }
            return 1;
        }
        default:return 0;
        }
    }
    // Twice the oriented edge function at a pixel centre.
    private static long edge(int x,int y,int dx,int dy,int px,int py){
        return (long)dx*(2*(py-y)+1)-(long)dy*(2*(px-x)+1);
    }
    private int triangle(int c,int color){
        int ax=vertexA>>16,ay=(short)vertexA,bx=vertexB>>16,by=(short)vertexB,cx=c>>16,cy=(short)c;
        long area=(long)(bx-ax)*(cy-ay)-(long)(by-ay)*(cx-ax);
        if(area==0)return 1;
        if(area<0){int t=bx;bx=cx;cx=t;t=by;by=cy;cy=t;}
        int left=Math.max(0,Math.min(ax,Math.min(bx,cx))),right=Math.min(width,Math.max(ax,Math.max(bx,cx)));
        int top=Math.max(0,Math.min(ay,Math.min(by,cy))),bottom=Math.min(height,Math.max(ay,Math.max(by,cy)));
        if(right<=left || bottom<=top)return 1;
        int samples=(right-left)*(bottom-top);
        if(samples>rasterRemaining || samples*format>acceleratorBytes)return 0;
        rasterRemaining-=samples;acceleratorBytes-=samples*format;
        writable();mixedGraphics=true;
        int dx0=bx-ax,dy0=by-ay,dx1=cx-bx,dy1=cy-by,dx2=ax-cx,dy2=ay-cy;
        long row0=edge(ax,ay,dx0,dy0,left,top),row1=edge(bx,by,dx1,dy1,left,top),row2=edge(cx,cy,dx2,dy2,left,top);
        // Top-left rule gives shared edges exactly one owner.
        if(dy0>0 || (dy0==0 && dx0<0))row0--;
        if(dy1>0 || (dy1==0 && dx1<0))row1--;
        if(dy2>0 || (dy2==0 && dx2<0))row2--;
        for(int y=top;y<bottom;y++,row0+=2*dx0,row1+=2*dx1,row2+=2*dx2){
            int from=0,to=right-left;
            // Each edge is linear along this scanline. Clip the horizontal span once.
            if(dy0<0 && row0<0)from=(int)Math.min(to,1+(-row0-1)/(-2*dy0));
            if(dy1<0 && row1<0)from=Math.max(from,(int)Math.min(to,1+(-row1-1)/(-2*dy1)));
            if(dy2<0 && row2<0)from=Math.max(from,(int)Math.min(to,1+(-row2-1)/(-2*dy2)));
            if((dy0>=0 && row0<0)||(dy1>=0 && row1<0)||(dy2>=0 && row2<0))continue;
            if(dy0>0)to=(int)Math.min(to,1+row0/(2*dy0));
            if(dy1>0)to=(int)Math.min(to,1+row1/(2*dy1));
            if(dy2>0)to=(int)Math.min(to,1+row2/(2*dy2));
            if(from<to)fillSpan(((y*width)+left+from)*format,to-from,color);
        }
        return 1;
    }
    // Guest-owned uint32 vector. A successful dispatch is atomic within the epoch.
    private int compute(int op,int a,int b){
        if(op==30){
            int free=capacity-(back==null?0:back.length*2+2048);
            if(a<0 || a>free/4)return 0;
            compute=new int[a];copyCompute=false;if(sequence==0)sequence=1;return 1;
        }
        if(op==34)return compute.length;
        if(a<0 || a>=compute.length)return 0;
        if(op==32)return compute[a];
        if(op==33 && (b<=0 || b>compute.length-a || b>rasterRemaining || 8L*b>acceleratorBytes))return 0;
        if(copyCompute){compute=compute.clone();copyCompute=false;}
        if(op==31)compute[a]=b;
        else {
            // Apply one xorshift32 iteration to each selected lane.
            rasterRemaining-=b;acceleratorBytes-=8*b;
            for(int i=a;i<a+b;i++){int x=compute[i];x^=x<<13;x^=x>>>17;compute[i]=x^(x<<5);}
        }
        return 1;
    }
    private void fillSpan(int start,int pixels,int color){
        int bytes=pixels*format;
        if(format==1){java.util.Arrays.fill(back,start,start+bytes,(byte)color);return;}
        for(int k=0;k<format;k++)back[start+k]=(byte)(color>>>(8*k));
        for(int filled=format;filled<bytes;filled*=2)
            System.arraycopy(back,start,back,start+filled,Math.min(filled,bytes-filled));
    }
    private boolean rect(int xy,int wh){
        int x=xy>>>16,y=xy&65535,w=wh>>>16,h=wh&65535;
        return w>0 && h>0 && x<=width-w && y<=height-h;
    }
    boolean accepts(int n){return back!=null && n>0 && n<=MAX_TRANSFER && offset>=0 && offset<=back.length-n;}
    private void writable(){if(copyBack){back=back.clone();copyBack=false;}}
    void drawCell(int index,char c,int fg,int bg,int columns,int cw,int ch,int top){
        writable();
        byte[] mask=TerminalGlyphs.sizedMask(c,cw,ch);
        int start=((top+(index/columns)*ch)*width+(index%columns)*cw)*2;
        int foreground=TerminalGlyphs.rgb565(fg),background=TerminalGlyphs.rgb565(bg);
        for(int y=0;y<ch;y++)for(int x=0;x<cw;x++){
            int a=mask[y*cw+x]&255;
            int color=a==0?background:a==255?foreground:TerminalGlyphs.blend(fg,bg,a);
            int at=start+2*(y*width+x);back[at]=(byte)color;back[at+1]=(byte)(color>>>8);
        }
    }
    // RGB565 glyph run: little-endian x/y, cell width/height, then ASCII + RGB triples.
    boolean acceptsText(int length){
        return back!=null && format==2 && length>=10 && length<=MAX_TRANSFER && (length-6)%4==0;
    }
    int drawText(byte[] packet){
        if(!acceptsText(packet.length))return 0;
        int x=(packet[0]&255)|((packet[1]&255)<<8), y=(packet[2]&255)|((packet[3]&255)<<8);
        int cw=packet[4]&255,ch=packet[5]&255,count=(packet.length-6)/4;
        if(cw<4 || cw>16 || ch<6 || ch>28 || !rect((x<<16)|y,((count*cw)<<16)|ch))return 0;
        int samples=count*cw*ch;
        if(2*samples>acceleratorBytes)return 0;
        for(int at=6;at<packet.length;at+=4)if(packet[at]<32 || packet[at]>126)return 0;
        acceleratorBytes-=2*samples;
        mixedGraphics=true;
        writable();
        for(int i=0;i<count;i++){
            int at=6+4*i;
            if(packet[at]==' ')continue;
            byte[] mask=TerminalGlyphs.sizedMask((char)packet[at],cw,ch);
            int rgb=((packet[at+1]&255)<<16)|((packet[at+2]&255)<<8)|(packet[at+3]&255);
            for(int row=0;row<ch;row++)for(int col=0;col<cw;col++){
                int alpha=mask[row*cw+col]&255;
                if(alpha==0)continue;
                int pixel=TerminalGlyphs.blend(rgb,0,alpha);
                int dest=2*((y+row)*width+x+i*cw+col);
                back[dest]=(byte)pixel;back[dest+1]=(byte)(pixel>>>8);
            }
        }
        return count;
    }
    void drawTerminalArt(byte[] packet,int row,int blockRows,int blockColumns,int scale){
        final String shades=" .:-=+*#%@";
        int lines=1;
        for(int i=32;i<packet.length-1;i++)if(packet[i]=='\n')lines++;
        int panelW=blockColumns*TerminalGlyphs.width(scale), rowH=TerminalGlyphs.height(scale);
        int h=Math.max(4,Math.min(rowH*blockRows/lines,panelW*9/(80*5)));
        int w=Math.max(2,(h*5+4)/9);
        int originX=Math.max(0,(panelW-80*w)/2), originY=4+row*rowH;
        writable();
        int x=0,y=originY;
        for(int i=32;i<packet.length;i++){
            char c=(char)(packet[i]&255);
            if(c=='\n'){x=0;y+=h;continue;}
            int shade=shades.indexOf(c);
            int left=originX+x*w;
            x++;
            if(c==' ' || shade<0 || y+h<=4 || y>=4+25*rowH || left+w>panelW)continue;
            int rgb=((packet[2+shade*3]&255)<<16)|((packet[3+shade*3]&255)<<8)|(packet[4+shade*3]&255);
            byte[] mask=TerminalGlyphs.sizedMask(c,w,h);
            for(int dy=Math.max(0,4-y);dy<h && y+dy<4+25*rowH;dy++){
                int start=2*((y+dy)*width+left);
                for(int dx=0;dx<w;dx++){
                    int alpha=mask[dy*w+dx]&255;
                    if(alpha==0)continue;
                    int color=TerminalGlyphs.blend(rgb,0,alpha), at=start+2*dx;
                    back[at]=(byte)color;back[at+1]=(byte)(color>>>8);
                }
            }
        }
    }
    int upload(byte[] data){
        if(!accepts(data.length))return 0;mixedGraphics=true;writable();System.arraycopy(data,0,back,offset,data.length);offset+=data.length;return data.length;
    }
    NBTTagCompound save(){
        NBTTagCompound n=new NBTTagCompound();n.setBoolean("MixedGraphics",mixedGraphics);n.setInteger("Seq",sequence);
        n.setInteger("VertexA",vertexA);n.setInteger("VertexB",vertexB);
        if(compute.length>0)n.setIntArray("Compute",compute);
        if(back!=null){
            n.setInteger("W",width);n.setInteger("H",height);n.setInteger("F",format);n.setInteger("Offset",offset);n.setInteger("Origin",origin);n.setInteger("Extent",extent);
            n.setByteArray("Back",back);if(front!=back)n.setByteArray("Front",front);
            n.setIntArray("Palette",palette);if(palette!=publishedPalette)n.setIntArray("VisiblePalette",publishedPalette);
        }
        return n;
    }
}
