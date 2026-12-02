package dev.industrialoc;

import java.io.IOException;
import java.util.Arrays;
import net.minecraft.nbt.NBTTagCompound;

/** Transactional devices shared by all execution contexts in one epoch. */
final class GuestBus {
    PixelGpu gpu;
    private int displayRoute,integratedCount;
    private boolean routed;
    private boolean pixelTerminal, redrawTerminal;
    private int pixelScale;
    private int cols=80, rows=25;
    private boolean dashboard;
    private byte[] cpuReport, gpuReport;
    private static byte[] reportBytes(String report){
        return report.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    }
    private byte[] terminalArt;
    private int terminalArtRow;
    private boolean terminalArtDirty;

    boolean acceptsTerminalArt(int length){
        return pixelTerminal && length>32 && length<=4096;
    }
    int attachTerminalArt(byte[] packet){
        if(!acceptsTerminalArt(packet.length) || (packet[0]&255)>=rows ||
                (packet[1]&255)!=ART_ROWS)return 0;
        int columns=0, rows=1;
        for(int i=32;i<packet.length;i++){
            int glyph=packet[i]&255;
            if(glyph==10){ columns=0; if(++rows>46)return 0; }
            else if(glyph<32 || glyph>126 || ++columns>80)return 0;
        }
        if(terminalArt!=null)invalidateArt(terminalArtRow);
        terminalArt=packet;
        terminalArtRow=packet[0]&255;
        terminalArtDirty=true;
        return 1;
    }
    private static final int ART_ROWS=18, ART_COLUMNS=40;
    private void invalidateArt(int row){
        for(int y=Math.max(0,row);y<Math.min(rows,row+ART_ROWS);y++)
            changedCells.set(y*cols,y*cols+ART_COLUMNS);
    }
    private void moveArt(int dy){
        if(terminalArt==null)return;
        invalidateArt(terminalArtRow);
        terminalArtRow+=dy;
        if(terminalArtRow+ART_ROWS<=0 || terminalArtRow>=rows)terminalArt=null;
        terminalArtDirty=true;
    }

    private int diskCapacity=BootDrive.CAPACITY, diskHead=-1, mixedBytes, sequentialWriteBytes;
    private BootDrive.Model driveModel;
    private int diskLanes=1;
    private boolean lastWrite;
    private long diskCompletion;
    // Rates in KiB/s. Ordered sequential read/write, random read/write, sequential/random mixed and sustained write.
    private static final int[] BROWN_RATES={512,448,100,144,352,92,400};
    private static final int[] SSD_RATES={2048,1792,1792,1536,1536,1408,1408};
    private static final double[] REX_SCALE={175.0/155,159.0/140,1.65/1.19,4.2/2.47,106.0/89.3,1.58/1.07,154.0/135};
    void diskAccess(int offset,int length,boolean write){
        boolean sequential=diskHead<0 || offset==diskHead;
        if(diskHead>=0 && write!=lastWrite)mixedBytes=8192;
        else mixedBytes=Math.max(0,mixedBytes-length);
        sequentialWriteBytes=sequential && write?Math.min(65536,sequentialWriteBytes+length):0;
        int profile=mixedBytes>0?(sequential?4:5):sequentialWriteBytes>=65536?6:(sequential?0:2)+(write?1:0);
        double rate=driveModel==BootDrive.Model.SSD ? SSD_RATES[profile] :
                BROWN_RATES[profile]*(driveModel==BootDrive.Model.VELOCIREX?REX_SCALE[profile]:1);
        long now=System.nanoTime(),cost=(long)(length*1e9/(1024*rate*diskLanes));
        // Include IPC in service time. An idle drive can complete at most one request immediately.
        long due=Math.max(now,diskCompletion+cost);
        while(due-now>0 && !Thread.currentThread().isInterrupted()){
            java.util.concurrent.locks.LockSupport.parkNanos(due-now);
            now=System.nanoTime();
        }
        diskCompletion=due;diskHead=offset+length;lastWrite=write;
    }
    void attachGpu(NBTTagCompound old,IocClock clock){
        diskLanes=clock.diskLanes;diskCapacity=clock.diskCapacity;driveModel=clock.driveModel;lastWrite=old.getBoolean("DiskLastWrite");
        mixedBytes=old.getInteger("DiskMixedBytes");sequentialWriteBytes=old.getInteger("DiskWriteRun");
        diskHead=old.hasKey("DiskHead")?old.getInteger("DiskHead"):-1;
        displayRoute=clock.displayRoute;integratedCount=clock.integratedCount;routed=clock.routed;
        int threads=clock.logicalThreads>0?clock.logicalThreads:sockets;
        cpuReport=reportBytes(clock.cpuReport!=null?clock.cpuReport:"oASM CPU ("+threads+") @ unknown");
        gpuReport=reportBytes(clock.gpuReport!=null?clock.gpuReport:clock.videoBytes>0?"oASM graphics":"None");
        gpu=new PixelGpu(old.getCompoundTag("Graphics"),clock.videoBytes,clock.gpuPercent,clock.gpuMemoryPercent,clock.linkedCards,clock.linkLimit,clock.additionalGpuPercent,clock.graphicsBandwidth,clock.rasterSamples);
        pixelScale=Math.max(-1,Math.min(4,clock.pixelScale));
        if(pixelTerminal && (old.getInteger("TerminalScale")!=pixelScale ||
                old.getInteger("TerminalGlyphRevision")!=TerminalGlyphs.REVISION)){
            pixelTerminal=false;
            terminalMode(1);
        }
    }
    private final java.util.BitSet changedCells=new java.util.BitSet(80*25);
    private int terminalMode(int enable){
        if(enable==0){if(pixelTerminal && gpu!=null)gpu.request(6,0,0);pixelTerminal=false;return 1;}
        if(displayRoute==0 || gpu==null || gpu.capacity==0)return 0;
        int w=1280,h=720;
        if(!pixelTerminal || gpu.width!=w || gpu.height!=h || gpu.format!=2){
            if(gpu.request(1,(w<<16)|h,2)==0)return 0;
            changedCells.set(0,cols*rows);
            redrawTerminal=true;
        }
        pixelTerminal=true;return 1;
    }
    private int dashboardMode(boolean enable){
        if(dashboard==enable && pixelTerminal)return cols<<16|rows;
        dashboard=enable;
        cols=80;rows=25;
        if(enable){cols=120;rows=36;}
        terminalArt=null;
        cells=null;
        foreground=new int[0];background=new int[0];
        changedCells.clear();
        screenCaret=0;
        pixelTerminal=false;
        return terminalMode(1)!=0 ? cols<<16|rows : 0;
    }
    private int cellWidth(){return dashboard?(cols==120?10:16):TerminalGlyphs.width(pixelScale);}
    private int cellHeight(){return dashboard?(cols==120?20:28):TerminalGlyphs.height(pixelScale);}
    private int terminalLeft(){return dashboard && cols==120?40:0;}
    private int terminalTop(){return dashboard?(cols==120?0:10):4;}
    private final boolean hasDisk;
    private final byte[] hdd;
    private final int sockets;
    private final CharSequence input;
    private final StringBuilder terminal;
    private char[] cells;
    private int[] foreground,background;
    private int ink,paper;
    private int consumed;
    private int serialCaret, screenCaret;
    // The serial terminal can erase characters that the reader actually echoed.
    private int lastTyped, echoed;
    private byte[] writes;

    private final NBTTagCompound pending=new NBTTagCompound();
    private final byte[] floppy;
    private final boolean writable;
    private final MediaView optical;
    private int status;
    boolean submitPeripheral(byte[] data) throws IOException {
        if(peripheral(0,0,data.length,0)==0)return false;
        commands[0]=data;
        return peripheral(0,2,0,0)==1;
    }
    byte[] peripheralResult(){return results[0];}

    int drawTextCells(byte[] data) {
        if(data.length%12!=0 || data.length>24_000)return 0;
        java.nio.ByteBuffer input=java.nio.ByteBuffer.wrap(data);
        int oldInk=ink,oldPaper=paper;
        while(input.hasRemaining()){
            int cell=input.getShort()&65535, glyph=input.getShort()&65535;
            ink=input.getInt()&0xffffff;
            paper=input.getInt()&0xffffff;
            text(5,cell,glyph);
        }
        ink=oldInk;paper=oldPaper;
        return 1;
    }

    private final byte[][] commands=new byte[2][], results=new byte[2][];
    private int peripheral(int core,int op,int at,int value) throws IOException {
        String pendingKey="PeripheralCall"+core;
        switch(op) {
        case 0:
            if(pending.hasKey(pendingKey) || at<1 || at>PeripheralCalls.LIMIT)return 0;
            commands[core]=new byte[at]; results[core]=new byte[0];return 1;
        case 1:
            if(at<0 || at>=commands[core].length || pending.hasKey(pendingKey))return 0;
            for(int i=0;i<4 && at+i<commands[core].length;i++)commands[core][at+i]=(byte)(value>>>(8*i));
            return 1;
        case 2:
            if(commands[core].length==0 || pending.hasKey(pendingKey))return 0;
            pending.setByteArray(pendingKey,commands[core]);commands[core]=new byte[0];return 1;
        case 3:return results[core].length;
        case 4:
            int word=0;
            if(at>=0 && at<results[core].length)
                for(int i=0;i<4 && at+i<results[core].length;i++)word|=(results[core][at+i]&255)<<(8*i);
            return word;
        default:throw new IOException("Unknown peripheral register");
        }
    }
    GuestBus(NBTTagCompound old,byte[] hdd,int sockets,CharSequence input,byte[] floppy,boolean writable,MediaView optical) {
        for(int i=0;i<2;i++){
            commands[i]=old.getByteArray("PeripheralBuffer"+i).clone();
            results[i]=old.getByteArray("PeripheralResult"+i);
        }
        pixelTerminal=old.getBoolean("PixelTerminal");
        dashboard=old.getBoolean("DashboardText");
        if(dashboard && old.getInteger("TextColumns")==120){cols=120;rows=36;}
        if(old.hasKey("TerminalArt")){
            terminalArt=old.getByteArray("TerminalArt");
            terminalArtRow=old.getInteger("TerminalArtRow");
        }
        if(pixelTerminal && old.getInteger("TerminalGlyphRevision")!=TerminalGlyphs.REVISION)changedCells.set(0,cols*rows);
        this.floppy=floppy;this.writable=writable;this.optical=optical;this.status=old.getInteger("MediaStatus");
        hasDisk=hdd!=null;this.hdd=hasDisk?hdd:new byte[0]; this.sockets=sockets; this.input=input;
        if (old.hasKey("TextCells")) cells = old.getString("TextCells").toCharArray();
        foreground=old.getIntArray("CellFG").clone();background=old.getIntArray("CellBG").clone();
        ink=old.hasKey("Ink")?old.getInteger("Ink"):0xffffff;paper=old.getInteger("Paper");
        lastTyped=old.getInteger("SerialLastTyped"); echoed=old.getInteger("SerialEchoed");
        serialCaret=old.getInteger("SerialCaret"); screenCaret=old.getInteger("ScreenCaret");
        terminal=new StringBuilder(old.getString("Terminal"));
    }
    int request(int core,int dev,int op,int addr,int value) throws IOException {
        if(dev==8 && op==18)return terminalMode(addr);
        if(dev==8 && op==38)return dashboardMode(addr!=0);
        if(dev==8 && (op==22 || op==23)){
            byte[] report=op==22?cpuReport:gpuReport;
            return report!=null && addr>=0 && addr<report.length?report[addr]&255:0;
        }
        if(dev==8 && op==20)return 1; // DiskGuest ends the current epoch after this reply.
        if(dev==8 && op>=64 && op<=82){dev=13;op-=64;}
        if(dev==13){
            if(op==27)return displayRoute;
            if(op==28)return integratedCount;
            if(op==29)return routed?1:0;
            int r=gpu==null?0:gpu.request(op,addr,value);
            if(r!=0 && (op==1 || op==6))pixelTerminal=false;
            return r;
        }
        if(dev==12)return peripheral(core,op,addr,value);
        int reply=0;
        if(dev==11 && (op==8 || op==9) || dev==10 && op==8) {
            if(pending.hasKey("MediaCommand") || (dev==11 && !optical.drive)) return 0;
            pending.setInteger("MediaCommand",dev==10?6:op==8?4:5);
            status=0; return 1;
        } else if(dev==11 && op==10) return optical.query(op);
        else if(dev==10 && op==3) reply=writable?1:0;
        else if((dev==10 || dev==11) && op==6) reply=status;
        else if(dev==10 && op==4 || dev==11 && (op==4 || op==5)) {
            boolean clear=dev==11 && op==5;
            int max=dev==10?FloppyVolume.MAX:optical.query(3);
            if(pending.hasKey("MediaCommand") || (dev==10?!writable:!optical.present)
                    || (!clear && (addr<0 || value<=0 || value>max || addr>blocks().length-value))) reply=0;
            else {
                pending.setInteger("MediaCommand",dev==10?1:clear?3:2);
                if(!clear) pending.setByteArray("MediaData",java.util.Arrays.copyOfRange(blocks(),addr,addr+value));
                status=0; reply=1;
            }
        } else if(dev==11 && op==18)reply=optical.bytes.length;
        else if(dev==11 && op>=0 && op<=3) reply=optical.query(op);
        else if(dev==10 && op==0) reply=floppy.length;
        else if(dev==10 && op==1) reply=java.util.Arrays.hashCode(floppy);
        else if(dev==10 && op==2) reply=value==java.util.Arrays.hashCode(floppy) && floppy.length>0
                ? installBytes(addr,floppy) : 0;
        else if((dev==10 || dev==11) && op==7) {
            byte[] src=dev==10?floppy:optical.bytes;
            for(int i=0;i<4 && addr>=0 && addr<=src.length-1-i;i++) reply|=(src[addr+i]&255)<<(8*i);
        }
        else if(dev==11 && op==11) {
            // DMA one optical sector into the staged HDD image. Operands are byte offsets.
            if(!hasDisk || !optical.present || addr<0 || value<0 || addr>optical.bytes.length-2048 || value>diskCapacity-2048)return 0;
            if(writes==null || writes.length<value+2048)writes=Arrays.copyOf(blocks(),Math.max(blocks().length,value+2048));
            System.arraycopy(optical.bytes,addr,writes,value,2048);return 1;
        }
        else if(dev==8 && op==0)reply=sockets;
        else if(dev==8 && op==3)reply=0;
        else if(dev==8 && op==4)reply=core;
        else if(dev==8 && op>=5 && op<=8) reply=text(op,addr,value);
        else if(dev==8 && op==10) {
            int lineStart=terminal.lastIndexOf("\n")+1;
            terminal.setLength(terminal.length()-Math.min(Math.max(0,addr),terminal.length()-lineStart));
        } else if(dev==8 && op==11) serialCaret=Math.max(0,Math.min(1025,addr));
        else if(dev==8 && op==12) screenCaret=addr>=0 && addr<cols*rows ? addr+1 : 0;
        else if(dev==8 && op==14) { ink=addr&0xffffff;paper=value&0xffffff; }
        else if(dev==8 && (op==15 || op==16)) {
            int[] colors=op==15?foreground:background;
            return addr>=0 && addr<colors.length?colors[addr]:op==15?0xffffff:0;
        }
        else if(dev==8 && op==1){
            if(addr==12){terminal.setLength(0);serialCaret=0;echoed=0;lastTyped=0;return 0;}
            if(addr==10 || addr>=32&&addr<127) {
                echoed=addr>=32 && addr==lastTyped ? Math.min(1024,echoed+1) : 0;
                lastTyped=0;
                terminal.append((char)addr);
            }
            if(terminal.length()>1024)terminal.delete(0,terminal.length()-1024);
        } else if(dev==8 && (op==2 || op==9 || op==13 || op==17)) {
            if(op!=17 && input instanceof KeyboardInput) {
                while(consumed<input.length() && input.charAt(consumed)==0 && ((KeyboardInput)input).event(consumed)!=0)consumed++;
            }
            if((op==9 || op==17) && input instanceof KeyboardInput) {
                int run=((KeyboardInput)input).pasteLength(consumed);
                if(run>0) return 0x10000+run;
                if(op==17 && consumed<input.length()){
                    int event=((KeyboardInput)input).event(consumed);
                    if(event!=0){consumed++;return event;}
                }
            }
            if(consumed<input.length()) {
                reply=input.charAt(consumed++);
                lastTyped=reply;
                if(op!=13 && reply==8 && echoed>0 && terminal.length()>0) {
                    terminal.setLength(terminal.length()-1);
                    echoed--;
                }
                if(reply==10) echoed=0;
            }
        }
        else if(dev==9 && op==18)reply=blocks().length;
        else if(dev==9 && op==0)reply=hasDisk?diskCapacity:0;
        else if(dev==9 && (op==1||op==2) && addr>=0 && (addr&3)==0 && addr<=diskCapacity-4){
            diskAccess(addr,4,op==2);
            if(op==1){byte[] b=writes==null?hdd:writes;reply=addr+4<=b.length?BootDrive.word(b,addr):0;}
            else {
                if(!hasDisk)return 0;
                  if(writes==null)writes=Arrays.copyOf(hdd,Math.max(hdd.length,addr+4));
                else if(writes.length<addr+4)writes=Arrays.copyOf(writes,addr+4);
                for(int j=0;j<4;j++)writes[addr+j]=(byte)(value>>>(j*8));
            }
        } else throw new IOException("Unsupported guest device operation");
        return reply;
    }
    byte[] blocks() { return writes==null?hdd:writes; }
    int writeBlock(int at,byte[] data){
        if(!hasDisk || at<0 || data.length!=1024 || at>diskCapacity-data.length)return 0;
        diskAccess(at,data.length,true);
        if(writes==null || at+data.length>writes.length)
            writes=Arrays.copyOf(blocks(),Math.max(blocks().length,at+data.length));
        System.arraycopy(data,0,writes,at,data.length);
        return data.length;
    }
    int installBytes(int at,byte[] data) {
        if(at<0 || (at&3)!=0 || at>diskCapacity-data.length-4) return 0;
        writes=Arrays.copyOf(blocks(),Math.max(blocks().length,at+data.length+4));
        System.arraycopy(data,0,writes,at,data.length);
        Arrays.fill(writes,at+data.length,at+data.length+4,(byte)0);
        return 1;
    }
    private int text(int op, int addr, int value) {
        if (cells == null || cells.length != cols * rows) {
            cells = new char[cols * rows];
            Arrays.fill(cells, ' ');
        }
        if(foreground.length!=cells.length || background.length!=cells.length) {
            foreground=new int[cells.length];Arrays.fill(foreground,0xffffff);background=new int[cells.length];
        }
        char ch = value >= 32 && value <= 65535 ? (char)value : '?';
        if (op == 5 || op == 8) {
            if (addr < 0 || addr >= cells.length) return 0;
            if (op == 8) return cells[addr];
            if(pixelTerminal && (cells[addr]!=ch || foreground[addr]!=ink || background[addr]!=paper))changedCells.set(addr);
            cells[addr] = ch; foreground[addr]=ink;background[addr]=paper;
        } else {
            int x = addr & 255, y = (addr >>> 8) & 255;
            int w = Math.min((addr >>> 16) & 255, cols-x);
            int h = Math.min(addr >>> 24, rows-y);
            int dx = (byte)value, dy = (byte)(value >>> 8);
            if(op==7 && x==0 && y==1 && w==cols && h==rows-1 && dx==0 && dy==-1)
                moveArt(-1);
            else if(op==6 && x==0 && y==0 && w==cols && h==rows && terminalArt!=null){
                invalidateArt(terminalArtRow);
                terminalArt=null;
            }
            if (op == 7) {
                int left = Math.max(x, -dx), right = Math.min(x+w, cols-dx);
                int top = Math.max(y, -dy), bottom = Math.min(y+h, rows-dy);
                if (left >= right || top >= bottom || (dx == 0 && dy == 0)) return 1;
                int length = right-left;
                // Copy overlapping rows in memmove order. arraycopy handles horizontal overlap.
                for (int i=0; i<bottom-top; i++) {
                    int row = dy>0 ? bottom-1-i : top+i;
                    int src = row*cols+left, dst = src+dy*cols+dx;
                    if (pixelTerminal) {
                        for (int j=0; j<length; j++) {
                            if (cells[src+j]!=cells[dst+j] || foreground[src+j]!=foreground[dst+j]
                                    || background[src+j]!=background[dst+j]) changedCells.set(dst+j);
                        }
                    }
                    System.arraycopy(cells,src,cells,dst,length);
                    System.arraycopy(foreground,src,foreground,dst,length);
                    System.arraycopy(background,src,background,dst,length);
                }
            } else if (w>0) {
                for (int row=y; row<y+h; row++) {
                    int start=row*cols+x, end=start+w;
                    if (pixelTerminal) {
                        for (int i=start; i<end; i++) {
                            if (cells[i]!=ch || foreground[i]!=ink || background[i]!=paper) changedCells.set(i);
                        }
                    }
                    Arrays.fill(cells,start,end,ch);
                    Arrays.fill(foreground,start,end,ink);
                    Arrays.fill(background,start,end,paper);
                }
            }
        }
        return 1;
    }
    void save(NBTTagCompound next) {
        next.setInteger("DiskHead",diskHead);next.setBoolean("DiskLastWrite",lastWrite);
        next.setInteger("DiskMixedBytes",mixedBytes);next.setInteger("DiskWriteRun",sequentialWriteBytes);
        if(dashboard)next.setBoolean("DashboardText",true);
        next.setInteger("TextColumns",cols);
        if(pixelTerminal && gpu!=null && gpu.format==2){
            boolean drew=redrawTerminal;
            next.setInteger("TerminalScale",pixelScale);
            if(!dashboard && cells!=null && foreground.length==cells.length && background.length==cells.length)
                for(int i=changedCells.nextSetBit(0);i>=0 && i<cells.length;i=changedCells.nextSetBit(i+1)){
                    gpu.drawCell(i,cells[i],foreground[i],background[i],cols,cellWidth(),cellHeight(),terminalTop());drew=true;
                }
            if(terminalArt!=null && (drew || terminalArtDirty)){
                gpu.drawTerminalArt(terminalArt,terminalArtRow,ART_ROWS,ART_COLUMNS,pixelScale);
                drew=true;
            }
            if(drew)gpu.request(5,0,0);
            next.setBoolean("PixelTerminal",true);next.setInteger("TerminalGlyphRevision",TerminalGlyphs.REVISION);
        }
        if(gpu!=null && gpu.sequence!=0){
            NBTTagCompound graphics=gpu.save();
            if(pixelTerminal && terminalArt==null && !gpu.mixedGraphics && cells!=null && cells.length==cols*rows){
                NBTTagCompound text=new NBTTagCompound();
                text.setInteger("Scale",pixelScale);
                if(dashboard)text.setBoolean("NativeDashboard",true);
                text.setInteger("Cols",cols);text.setInteger("Rows",rows);
                text.setInteger("CellW",cellWidth());text.setInteger("CellH",cellHeight());
                text.setInteger("Top",terminalTop());text.setInteger("Left",terminalLeft());
                text.setString("Cells",new String(cells));text.setIntArray("FG",foreground);text.setIntArray("BG",background);
                graphics.setTag("GuiText",text);
            }
            if(routed)graphics.setInteger("OutputRoute",displayRoute);
            next.setTag("Graphics",graphics);
        }
        if(terminalArt!=null){
            next.setByteArray("TerminalArt",terminalArt);
            next.setInteger("TerminalArtRow",terminalArtRow);
        }
        next.setInteger("SerialCaret",serialCaret); next.setInteger("ScreenCaret",screenCaret);
        next.setInteger("SerialLastTyped",lastTyped);next.setInteger("SerialEchoed",echoed);
        for(int i=0;i<2;i++){
            if(commands[i].length>0)next.setByteArray("PeripheralBuffer"+i,commands[i]);
            if(results[i].length>0)next.setByteArray("PeripheralResult"+i,results[i]);
        }
        next.merge(pending);next.setInteger("MediaStatus",status);
        next.setInteger("Ink",ink);next.setInteger("Paper",paper);
        if(foreground.length>0){next.setIntArray("CellFG",foreground);next.setIntArray("CellBG",background);}
        if (cells != null) next.setString("TextCells", new String(cells));
        next.setInteger("Consumed",consumed);
        next.setString("Terminal",terminal.toString());
        if(writes!=null)next.setByteArray("Writes",writes);
    }
}

