package dev.industrialoc;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.*;

public final class RackBiosFrame implements IMessage {
    int window;
    String[] rows;
    public RackBiosFrame(){}
    RackBiosFrame(int window,String[] rows){this.window=window;this.rows=rows;}
    public void toBytes(ByteBuf b){
        b.writeInt(window);int count=Math.min(25,rows.length);b.writeByte(count);
        for(int i=0;i<count;i++)ByteBufUtils.writeUTF8String(b,rows[i].substring(0,Math.min(80,rows[i].length())));
    }
    public void fromBytes(ByteBuf b){
        window=b.readInt();int n=b.readUnsignedByte();if(n>25)throw new IllegalArgumentException("BIOS rows");
        rows=new String[n];for(int i=0;i<n;i++)rows[i]=ByteBufUtils.readUTF8String(b);
    }
    public static final class Handler implements IMessageHandler<RackBiosFrame,IMessage>{
        public IMessage onMessage(RackBiosFrame f,MessageContext ctx){
            net.minecraft.client.Minecraft mc=net.minecraft.client.Minecraft.getMinecraft();
            mc.addScheduledTask(()->{
                if(mc.player!=null && mc.player.openContainer instanceof RackMenu && mc.player.openContainer.windowId==f.window)
                    ((RackMenu)mc.player.openContainer).screen=f.rows;
            });return null;
        }
    }
}
