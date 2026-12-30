package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

import io.netty.buffer.ByteBuf;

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
      public IMessage onMessage(RackDisplayKey m, net.minecraftforge.network.NetworkEvent.Context ctx) {
         ServerPlayer p = ctx.getSender();
         p.getServer()
            .execute(
               () -> {
                  if (!(p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(m.panel)) > 64.0)
                     && p.level().hasChunkAt(m.panel)
                     && IndustrialOC.panelBlock(p.level().getBlockState(m.panel).getBlock()) == IndustrialOC.MONITOR) {
                     RackBlade b = Ps2.key(VgaCable.source(p.level(), m.panel), m);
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
                              b.vm.panelKey(m.panel, c, m.key);
                              RackVideo.requestInputFlush(p.level(), m.panel);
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
