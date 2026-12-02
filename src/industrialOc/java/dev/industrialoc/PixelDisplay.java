package dev.industrialoc;

import java.util.Arrays;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;

/** One scanout mirror per receiving display. Chunk joins receive a full baseline. */
final class PixelDisplay {
    boolean rackSignal;
    int w,h,f,revision;
    NBTTagCompound guiText=new NBTTagCompound();
    int panelHeight(){return w*9L>=h*14L?720:960;}
    int dirtyStart=Integer.MAX_VALUE,dirtyEnd;
    byte[] pixels=new byte[0];
    int[] palette=new int[0];
    private NBTTagCompound last;
    private long watchedAt;
    private long slideStarted;
    private int slideDirection;
    private PixelDisplay outgoing;
    void watchWindow(){watchedAt=System.nanoTime();}
    PixelDisplay outgoingWindow(){
        if(outgoing!=null && slideProgress()>=1)outgoing=null;
        return outgoing;
    }
    double slideProgress(){
        return Math.clamp((System.nanoTime()-slideStarted)/220_000_000d,0,1);
    }
    int slideDirection(){return slideDirection;}

    private void beginSlide(NBTTagCompound text){
        long serial=text.getLong("SlideSerial");
        long now=System.nanoTime();
        if(serial==0 || serial==guiText.getLong("SlideSerial") ||
            now-watchedAt>500_000_000L || (w<=0 && !guiText.hasKey("RackRows")))return;
        PixelDisplay snapshot=new PixelDisplay();
        snapshot.w=w;snapshot.h=h;snapshot.f=f;
        snapshot.guiText=guiText;snapshot.palette=palette;snapshot.pixels=pixels.clone();
        outgoing=snapshot;
        slideDirection=text.getInteger("SlideDirection")<0?-1:1;
        slideStarted=now;
    }
    NBTTagCompound packet(){
        NBTTagCompound n=new NBTTagCompound();n.setInteger("W",w);n.setInteger("H",h);n.setInteger("F",f);
        n.setTag("GuiText",guiText);n.setByteArray("Data",pixels);n.setIntArray("Pal",palette);return n;
    }
    void publish(TileEntity tile,NBTTagCompound state){
        if(state==last)return;last=state;
        int nw=state==null?0:state.getInteger("W"),nh=state==null?0:state.getInteger("H"),nf=state==null?0:state.getInteger("F");
        NBTTagCompound text=state==null?new NBTTagCompound():state.getCompoundTag("GuiText");
        boolean dashboard=text.getBoolean("NativeDashboard");
        if(dashboard){
            nw=1280;nh=720;
            nf=0;
        }
        boolean layout=w!=nw || h!=nh || f!=nf;
        boolean textChanged=!text.equals(guiText);
        if(textChanged)guiText=text;
        if(nw==0 && !layout && !textChanged)return;
        byte[] next=nf==0?new byte[0]:state.getByteArray(state.hasKey("Front")?"Front":"Back");
        int[] colors=nf==0?new int[0]:state.getIntArray(state.hasKey("VisiblePalette")?"VisiblePalette":"Palette");
        int start=0,end=next.length;
        boolean colorChange=layout || !Arrays.equals(colors,palette);
        if(!layout){
            if(next==pixels)end=0;
            else{
                while(start<end && pixels[start]==next[start])start++;
                while(end>start && pixels[end-1]==next[end-1])end--;
            }
            if(!textChanged && !colorChange && start==end)return;
        }
        w=nw;h=nh;f=nf;pixels=next;palette=colors;revision++;
        if(!(tile.getWorld() instanceof WorldServer))return;
        WorldServer world=(WorldServer)tile.getWorld();
        NBTTagCompound n=new NBTTagCompound();n.setBoolean("PixelPatch",true);if(rackSignal)n.setBoolean("RackSignal",true);n.setInteger("W",w);n.setInteger("H",h);n.setInteger("F",f);
        n.setInteger("Offset",start);if(end>start)n.setByteArray("Data",start==0 && end==next.length?next:Arrays.copyOfRange(next,start,end));
        if(textChanged || layout)n.setTag("GuiText",guiText);
        if(colorChange)n.setIntArray("Pal",colors);
        SPacketUpdateTileEntity update=new SPacketUpdateTileEntity(tile.getPos(),0,n);
        for(EntityPlayerMP player:world.getMinecraftServer().getPlayerList().getPlayers()){
            if(player.world==world && world.getPlayerChunkMap().isPlayerWatchingChunk(player,tile.getPos().getX()>>4,tile.getPos().getZ()>>4))player.connection.sendPacket(update);
        }
    }
    void receive(NBTTagCompound n){
        int nw=n.getInteger("W"),nh=n.getInteger("H"),nf=n.getInteger("F");
        if(nw<0||nh<0||nw>PixelGpu.MAX_WIDTH||nh>PixelGpu.MAX_HEIGHT||nf<0||nf>4)return;
        int size=nw*nh*nf,at=n.getInteger("Offset");byte[] patch=n.getByteArray("Data");
        if(size>PixelGpu.MAX_VIDEO_BYTES/2||at<0||at>size||patch.length>size-at)return;
        boolean full=nw!=w||nh!=h||nf!=f||!n.getBoolean("PixelPatch");
        if(full || n.hasKey("GuiText")){
            NBTTagCompound text=n.getCompoundTag("GuiText");
            beginSlide(text);
            guiText=text;
        }
        if(full)pixels=new byte[size];
        if(full || n.hasKey("Pal")){dirtyStart=0;dirtyEnd=size;}
        else{dirtyStart=Math.min(dirtyStart,at);dirtyEnd=Math.max(dirtyEnd,at+patch.length);}
        System.arraycopy(patch,0,pixels,at,patch.length);
        if(n.hasKey("Pal"))palette=n.getIntArray("Pal");
        w=nw;h=nh;f=nf;revision++;
    }
    int rgb(int pixel){
        int i=pixel*f,b=pixels[i]&255;
        if(f==1)return b<palette.length?palette[b]:0;
        int g=pixels[i+1]&255;
        if(f==2){int v=b|(g<<8);return (v>>>11)*255/31<<16|((v>>5)&63)*255/63<<8|(v&31)*255/31;}
        return (pixels[i+2]&255)<<16|g<<8|b;
    }
}
