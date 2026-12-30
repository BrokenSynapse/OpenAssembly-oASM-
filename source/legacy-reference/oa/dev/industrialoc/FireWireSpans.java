package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.common.gameevent.TickEvent.PlayerTickEvent;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;

public final class FireWireSpans implements IMessage {
   double[] coords = new double[0];
   int dimension;
   static final Map<EntityPlayerMP, List<PatchLinks.Link>> previous = new WeakHashMap<>();

   public FireWireSpans() {
   }

   FireWireSpans(List<PatchLinks.Link> list, int dimension) {
      this.dimension = dimension;
      this.coords = new double[list.size() * 7];
      int i = 0;

      for (PatchLinks.Link link : list) {
         for (PatchLinks.End e : new PatchLinks.End[]{link.a, link.b}) {
            this.coords[i++] = e.point.field_72450_a;
            this.coords[i++] = e.point.field_72448_b;
            this.coords[i++] = e.point.field_72449_c;
         }

         this.coords[i++] = link.externalEthernet() ? 1.0 : 0.0;
      }
   }

   public void toBytes(ByteBuf b) {
      b.writeInt(this.dimension);
      b.writeInt(this.coords.length / 7);

      for (double x : this.coords) {
         b.writeDouble(x);
      }
   }

   public void fromBytes(ByteBuf b) {
      this.dimension = b.readInt();
      int count = b.readInt();
      if (count >= 0 && count <= 4096 && b.readableBytes() == count * 56) {
         this.coords = new double[count * 7];

         for (int i = 0; i < this.coords.length; i++) {
            this.coords[i] = b.readDouble();
         }
      } else {
         throw new IllegalArgumentException("Invalid span list");
      }
   }

   @SubscribeEvent
   public static void tick(PlayerTickEvent event) {
      if (event.phase == Phase.END && event.player instanceof EntityPlayerMP && event.player.field_70173_aa % 10 == 0) {
         EntityPlayerMP p = (EntityPlayerMP)event.player;
         List<PatchLinks.Link> visible = new ArrayList<>();

         for (PatchLinks.Link l : PatchLinks.get(p.field_70170_p).wires) {
            if ((l.a.port >= 16 || l.externalEthernet()) && (p.func_174831_c(l.a.pos) < 9216.0 || p.func_174831_c(l.b.pos) < 9216.0)) {
               visible.add(l);
               if (visible.size() == 4096) {
                  break;
               }
            }
         }

         if (!visible.equals(previous.put(p, visible))) {
            SimpleNetworkWrapper var10000 = RackInteractions.NET;
            FireWireSpans var10001 = new FireWireSpans(visible, p.field_71093_bK);
            Ports.orient(var10001.coords, visible, p.field_70170_p);
            var10000.sendTo(var10001, p);
         }
      }
   }

   public static final class Handler implements IMessageHandler<FireWireSpans, IMessage> {
      public IMessage onMessage(FireWireSpans m, MessageContext ctx) {
         Minecraft mc = Minecraft.func_71410_x();
         mc.func_152344_a(() -> {
            if (mc.field_71441_e != null && mc.field_71441_e.field_73011_w.getDimension() == m.dimension) {
               FireWireRenderer.world = mc.field_71441_e;
               FireWireRenderer.coords = m.coords;
            }
         });
         return null;
      }
   }
}
