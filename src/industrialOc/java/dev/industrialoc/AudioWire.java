package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.network.*;
import net.minecraftforge.fml.common.network.simpleimpl.*;
import net.minecraftforge.fml.relauncher.Side;

public final class AudioWire implements IMessage {
    static final SimpleNetworkWrapper NET=NetworkRegistry.INSTANCE.newSimpleChannel("ioc_audio");
    net.minecraft.util.math.BlockPos origin;
    long now;int dimension;NBTTagCompound data;
    public AudioWire(){}
    static void init(){NET.registerMessage(Receiver.class,AudioWire.class,0,Side.CLIENT);}
    static void silence(TileEntity t,RecordDeck d){broadcast(t,d,true);}
    static void send(TileEntity t,RecordDeck d){broadcast(t,d,false);}
    private static void broadcast(TileEntity t,RecordDeck d,boolean silence){
        if(!(t.getWorld() instanceof net.minecraft.world.WorldServer) || d.output.isEmpty())return;
        AudioWire m=new AudioWire();m.origin=t.getPos();m.now=t.getWorld().getTotalWorldTime();
        m.dimension=t.getWorld().provider.getDimension();m.data=d.save();if(silence)m.data.setString("state","stopped");
        NET.sendToAllAround(m,new NetworkRegistry.TargetPoint(m.dimension,d.sink.getX()+.5,d.sink.getY()+.5,d.sink.getZ()+.5,80));
    }
    public void toBytes(ByteBuf b){WorldPosition.write(b,origin);b.writeLong(now).writeInt(dimension);ByteBufUtils.writeTag(b,data);}
    public void fromBytes(ByteBuf b){origin=WorldPosition.read(b);now=b.readLong();dimension=b.readInt();data=ByteBufUtils.readTag(b);}
    public static final class Receiver implements IMessageHandler<AudioWire,IMessage>{
        public IMessage onMessage(AudioWire msg,MessageContext ctx){ClientRecordDeck.receive(msg);return null;}
    }
}
