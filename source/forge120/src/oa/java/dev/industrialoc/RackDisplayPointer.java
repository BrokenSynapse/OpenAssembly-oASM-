package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

import io.netty.buffer.ByteBuf;

public final class RackDisplayPointer implements IMessage {
   static final int K9_FOCUS = 8, K9_APP = 9;
   private BlockPos panel;
   private int kind;
   private int x;
   private int y;
   private int button;

   public RackDisplayPointer() {
   }

   RackDisplayPointer(BlockPos panel, int kind, int x, int y, int button) {
      this.panel = panel;
      this.kind = kind;
      this.x = x;
      this.y = y;
      this.button = button;
   }

   public void toBytes(ByteBuf data) {
      WorldPosition.write(data, this.panel);
      data.writeByte(this.kind);
      if (kind >= 4) data.writeShort(x).writeShort(y);
      else data.writeByte(x).writeByte(y);
      data.writeByte(button);
   }

   public void fromBytes(ByteBuf data) {
      this.panel = WorldPosition.read(data);
      this.kind = data.readUnsignedByte();
      this.x = kind >= 4 ? data.readUnsignedShort() : data.readUnsignedByte();
      this.y = kind >= 4 ? data.readUnsignedShort() : data.readUnsignedByte();
      this.button = data.readUnsignedByte();
   }

   public static final class Handler implements IMessageHandler<RackDisplayPointer, IMessage> {
      public IMessage onMessage(RackDisplayPointer msg, net.minecraftforge.network.NetworkEvent.Context ctx) {
         boolean pixels = msg.kind >= 4;
         if (msg.kind==K9_APP?msg.button<=2:msg.kind == K9_FOCUS ? msg.button == 0 && msg.x <= 6 && msg.y <= 6 : msg.button <= 1 && (pixels ? msg.kind <= 7 && msg.x < PixelGpu.MAX_WIDTH && msg.y < PixelGpu.MAX_HEIGHT
                  : msg.x >= 1 && msg.x <= 120 && msg.y >= 1 && msg.y <= 36)) {
            ServerPlayer player = ctx.getSender();
            player.getServer()
               .execute(
                  () -> {
                     if (!(player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(msg.panel)) > 64.0)
                        && player.level().hasChunkAt(msg.panel)
                        && IndustrialOC.panelBlock(player.level().getBlockState(msg.panel).getBlock()) == IndustrialOC.MONITOR) {
                        RackBlade blade = Ps2.pointer(VgaCable.source(player.level(), msg.panel));
                        if (blade != null) {
                           if (!pixels) BiosSetup.pointer(blade, msg.kind, msg.x, msg.y, msg.button);
                           if (!blade.bios.open && Screens.input(blade.vm, blade, msg.panel)) {
                              if(msg.kind==K9_APP){
                                 if(blade.vm.desktopCommand(msg.x<<16|msg.y,msg.button)){
                                    blade.markChanged();
                                    RackVideo.requestInputFlush(player.level(),msg.panel);
                                 }
                                 return;
                              }
                              if (msg.kind == K9_FOCUS) {
                                 if (HybridTasks.focus(blade.vm,player,msg.panel.asLong(),msg.x,msg.y)) {
                                    blade.markChanged();
                                    RackVideo.requestInputFlush(player.level(),msg.panel);
                                 }
                                 return;
                              }
                              boolean desktop=blade.vm.desktopFocused();
                              if (pixels != (desktop||blade.vm.playerFocused()||blade.vm.desktop()&&blade.vm.focused!=0)) return;
                              if (desktop && msg.kind == 4 && msg.button == 0) {
                                 blade.vm.pendingLaunch = new HybridTasks.Pending(blade.vm.focused, player, msg.panel.asLong(), System.nanoTime(), null);
                              }
                              blade.vm.panelPointer(msg.panel, msg.kind, msg.x, msg.y, msg.button);
                              RackVideo.requestInputFlush(player.level(), msg.panel);
                           }
                        }
                     }
                  }
               );
            return null;
         } else {
            return null;
         }
      }
   }
}
