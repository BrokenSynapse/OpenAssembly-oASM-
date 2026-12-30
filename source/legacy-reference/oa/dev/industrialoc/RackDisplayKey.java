package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

public final class RackDisplayKey implements IMessage {
   BlockPos panel;
   char c;
   int key;
   boolean setup;

   public RackDisplayKey() {
   }

   RackDisplayKey(BlockPos p, char c, int k, boolean s) {
      this.panel = p;
      this.c = c;
      this.key = k;
      this.setup = s;
   }

   public void fromBytes(ByteBuf b) {
      this.panel = WorldPosition.read(b);
      this.c = b.readChar();
      this.key = b.readUnsignedByte();
      this.setup = b.readBoolean();
   }

   public void toBytes(ByteBuf b) {
      WorldPosition.write(b, this.panel);
      b.writeChar(this.c);
      b.writeByte(this.key);
      b.writeBoolean(this.setup);
   }

   public static final class Handler implements IMessageHandler<RackDisplayKey, IMessage> {
      public IMessage onMessage(RackDisplayKey m, MessageContext ctx) {
         EntityPlayerMP p = ctx.getServerHandler().field_147369_b;
         p.func_71121_q()
            .func_152344_a(
               () -> {
                  if (!(p.func_174831_c(m.panel) > 64.0)
                     && p.field_70170_p.func_175667_e(m.panel)
                     && IndustrialOC.panelBlock(p.field_70170_p.func_180495_p(m.panel).func_177230_c()) == IndustrialOC.MONITOR) {
                     RackBlade b = Ps2.key(VgaCable.source(p.field_70170_p, m.panel), m);
                     if (b != null) {
                        if (m.setup && m.key == 2) {
                           if (b.vm.active()) {
                              b.power();
                           }

                           if (!b.bios.open) {
                              b.power(true);
                           }
                        } else {
                           if (b.bios.open) {
                              if (b.bios.optical) {
                                 if (m.key == 28 || m.key == 156) {
                                    b.bios.submit(b.bios.line);
                                    b.bios.line = "";
                                 } else if (m.key == 14 && !b.bios.line.isEmpty()) {
                                    b.bios.line = b.bios.line.substring(0, b.bios.line.length() - 1);
                                 } else if (m.c >= ' ' && m.c < 127 && b.bios.line.length() < 80) {
                                    b.bios.line = b.bios.line + m.c;
                                 }
                              } else {
                                 b.bios.menu.key(m.key, b.bios);
                              }

                              b.markChanged();
                           } else if (HybridTasks.keyboard(b.vm, b, m, p)) {
                              if (m.setup && Screens.control(b.vm, CaseWasm.chord(m.key))) {
                                 b.markChanged();
                                 return;
                              }

                              char c = m.setup && m.key == 33 ? 6 : m.c;
                              b.vm.key(c, m.key, true);
                              b.vm.key(c, m.key, false);
                              RackVideo.requestInputFlush(p.field_70170_p, m.panel);
                           }
                        }
                     }
                  }
               }
            );
         return null;
      }
   }
}
