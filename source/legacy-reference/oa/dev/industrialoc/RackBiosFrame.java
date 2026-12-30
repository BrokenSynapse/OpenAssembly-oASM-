package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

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
         ByteBufUtils.writeUTF8String(b, this.rows[i].substring(0, Math.min(80, this.rows[i].length())));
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
            this.rows[i] = ByteBufUtils.readUTF8String(b);
         }
      }
   }

   public static final class Handler implements IMessageHandler<RackBiosFrame, IMessage> {
      public IMessage onMessage(RackBiosFrame f, MessageContext ctx) {
         Minecraft mc = Minecraft.func_71410_x();
         mc.func_152344_a(() -> {
            if (mc.field_71439_g != null && mc.field_71439_g.field_71070_bA instanceof RackMenu && mc.field_71439_g.field_71070_bA.field_75152_c == f.window) {
               ((RackMenu)mc.field_71439_g.field_71070_bA).screen = f.rows;
            }
         });
         return null;
      }
   }
}
