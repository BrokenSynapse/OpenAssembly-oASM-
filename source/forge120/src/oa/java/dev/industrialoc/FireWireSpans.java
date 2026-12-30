package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class FireWireSpans implements IMessage {
   double[] coords = new double[0];
   int dimension;
   static final Map<ServerPlayer, List<PatchLinks.Link>> previous = new WeakHashMap<>();

   public FireWireSpans() {
   }

   FireWireSpans(List<PatchLinks.Link> list, int dimension) {
      this.dimension = dimension;
      this.coords = new double[list.size() * 7];
      int i = 0;

      for (PatchLinks.Link link : list) {
         for (PatchLinks.End e : new PatchLinks.End[]{link.a, link.b}) {
            this.coords[i++] = e.point.x;
            this.coords[i++] = e.point.y;
            this.coords[i++] = e.point.z;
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
      if (event.phase == Phase.END && event.player instanceof ServerPlayer && event.player.tickCount % 10 == 0) {
         ServerPlayer p = (ServerPlayer)event.player;
         List<PatchLinks.Link> visible = new ArrayList<>();

         for (PatchLinks.Link l : PatchLinks.get(p.level()).wires) {
            if ((l.a.port >= 16 || l.externalEthernet()) && (p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(l.a.pos)) < 9216.0 || p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(l.b.pos)) < 9216.0)) {
               visible.add(l);
               if (visible.size() == 4096) {
                  break;
               }
            }
         }

         if (!visible.equals(previous.put(p, visible))) {
            Packets var10000 = RackInteractions.NET;
            FireWireSpans var10001 = new FireWireSpans(visible, p.level().dimension().location().toString().hashCode());
            Ports.orient(var10001.coords, visible, p.level());
            var10000.sendTo(var10001, p);
         }
      }
   }

   public static final class Handler implements IMessageHandler<FireWireSpans, IMessage> {
      public IMessage onMessage(FireWireSpans m, net.minecraftforge.network.NetworkEvent.Context ctx) {
         Minecraft mc = Minecraft.getInstance();
         mc.execute(() -> {
            if (mc.level != null && mc.level.dimension().location().toString().hashCode() == m.dimension) {
               FireWireRenderer.world = mc.level;
               FireWireRenderer.coords = m.coords;
            }
         });
         return null;
      }
   }
}
