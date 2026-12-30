package dev.industrialoc;

import net.minecraft.client.Minecraft;

import io.netty.buffer.ByteBuf;

public final class RackBiosFrame implements IMessage {
   int window;
   String[] rows;

   public RackBiosFrame() {
   }

   RackBiosFrame(int window, String[] rows) {
      this.window = window;
      this.rows = rows;
   }

   public void toBytes(ByteBuf b) {
      b.writeInt(this.window);
      int count = Math.min(25, this.rows.length);
      b.writeByte(count);

      for (int i = 0; i < count; i++) {
         new net.minecraft.network.FriendlyByteBuf(b).writeUtf(this.rows[i].substring(0, Math.min(80, this.rows[i].length())));
      }
   }

   public void fromBytes(ByteBuf b) {
      this.window = b.readInt();
      int n = b.readUnsignedByte();
      if (n > 25) {
         throw new IllegalArgumentException("BIOS rows");
      } else {
         this.rows = new String[n];

         for (int i = 0; i < n; i++) {
            this.rows[i] = new net.minecraft.network.FriendlyByteBuf(b).readUtf();
         }
      }
   }

   public static final class Handler implements IMessageHandler<RackBiosFrame, IMessage> {
      public IMessage onMessage(RackBiosFrame f, net.minecraftforge.network.NetworkEvent.Context ctx) {
         Minecraft mc = Minecraft.getInstance();
         mc.execute(() -> {
            if (mc.player != null && mc.player.containerMenu instanceof RackMenu && mc.player.containerMenu.containerId == f.window) {
               ((RackMenu)mc.player.containerMenu).screen = f.rows;
            }
         });
         return null;
      }
   }
}
