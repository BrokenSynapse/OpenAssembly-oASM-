package dev.industrialoc;
import io.netty.buffer.ByteBuf;
import java.util.*;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.simpleimpl.*;

/** Nearby peripheral spans are independent of rack tile visibility. */
public final class FireWireSpans implements IMessage {
    double[] coords=new double[0];int dimension;
    static final Map<EntityPlayerMP,List<PatchLinks.Link>> previous=new WeakHashMap<>();
    public FireWireSpans(){}
    FireWireSpans(List<PatchLinks.Link> list,int dimension){
        this.dimension=dimension;coords=new double[list.size()*7];int i=0;
        for(PatchLinks.Link link:list){
            for(PatchLinks.End e:new PatchLinks.End[]{link.a,link.b}){
                coords[i++]=e.point.x;coords[i++]=e.point.y;coords[i++]=e.point.z;
            }
            coords[i++]=link.externalEthernet()?1:0;
        }
    }
    public void toBytes(ByteBuf b){b.writeInt(dimension);b.writeInt(coords.length/7);for(double x:coords)b.writeDouble(x);}
    public void fromBytes(ByteBuf b){dimension=b.readInt();int count=b.readInt();if(count<0||count>4096||b.readableBytes()!=count*56)throw new IllegalArgumentException("Invalid span list");coords=new double[count*7];for(int i=0;i<coords.length;i++)coords[i]=b.readDouble();}
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event){
        if(event.phase!=TickEvent.Phase.END||!(event.player instanceof EntityPlayerMP)||event.player.ticksExisted%10!=0)return;
        EntityPlayerMP p=(EntityPlayerMP)event.player;
        List<PatchLinks.Link> visible=new ArrayList<>();
        for(PatchLinks.Link l:PatchLinks.get(p.world).wires)if((l.a.port>=FireWire.FIRST || l.externalEthernet()) &&
            (p.getDistanceSqToCenter(l.a.pos)<96*96 || p.getDistanceSqToCenter(l.b.pos)<96*96)){
            visible.add(l);if(visible.size()==4096)break;
        }
        if(!visible.equals(previous.put(p,visible)))RackInteractions.NET.sendTo(new FireWireSpans(visible,p.dimension),p);
    }
    public static final class Handler implements IMessageHandler<FireWireSpans,IMessage>{
        public IMessage onMessage(FireWireSpans m,MessageContext ctx){
            net.minecraft.client.Minecraft mc=net.minecraft.client.Minecraft.getMinecraft();
            mc.addScheduledTask(()->{if(mc.world!=null&&mc.world.provider.getDimension()==m.dimension){FireWireRenderer.world=mc.world;FireWireRenderer.coords=m.coords;}});
            return null;
        }
    }
}
