package dev.industrialoc;
import io.netty.buffer.ByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.api.distmarker.Dist;
import java.util.Optional;
import java.util.function.Supplier;

interface IMessage { void fromBytes(ByteBuf buf); void toBytes(ByteBuf buf); }
interface IMessageHandler<T,R>{R onMessage(T data,NetworkEvent.Context context);}
final class Packets {
    private final SimpleChannel channel;
    Packets(String name){
        channel=NetworkRegistry.newSimpleChannel(new ResourceLocation("industrialoc",name),()->"1","1"::equals,"1"::equals);
    }
    <T extends IMessage> void registerMessage(IMessageHandler<T,IMessage> handler, Class<T> cls, Supplier<T> create,int id,Dist dist){
        var direction=dist==Dist.CLIENT?NetworkDirection.PLAY_TO_CLIENT:NetworkDirection.PLAY_TO_SERVER;
        channel.registerMessage(id,cls,IMessage::toBytes,buf->{T t=create.get();t.fromBytes(buf);return t;},
            (data,context)->{var ctx=context.get();ctx.enqueueWork(()->handler.onMessage(data,ctx));ctx.setPacketHandled(true);},Optional.of(direction));
    }
    void sendTo(IMessage msg,ServerPlayer player){channel.send(PacketDistributor.PLAYER.with(()->player),msg);}
    void sendToServer(IMessage msg){channel.sendToServer(msg);}
    void sendToAllAround(IMessage msg,PacketDistributor.TargetPoint pt){channel.send(PacketDistributor.NEAR.with(()->pt),msg);}
}
