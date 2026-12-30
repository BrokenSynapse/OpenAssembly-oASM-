package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class NativePanel extends BlockEntity implements RackVideo.Receiver {
   public NativePanel(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(NativePanel.class),bp,state);}
   final RackVideo signal = new RackVideo();

   @Override
   public RackVideo video() {
      return this.signal;
   }

   public void tick() {
      if (!this.level.isClientSide) {
         this.signal.tick(this);
      }
   }

   public CompoundTag getUpdateTag() {
      CompoundTag n = super.getUpdateTag();
      n.put("Video", this.signal.pixels.packet());
      return CrtDesk.update(n, this);
   }

   public void handleUpdateTag(CompoundTag n) {
      CrtDesk.receive(this, n);
      super.handleUpdateTag(n);
      this.signal.pixels.receive(n.getCompound("Video"));
   }

   public void onDataPacket(Connection m, ClientboundBlockEntityDataPacket p) {
      if (!CrtDesk.receive(this, p.getTag())) {
         this.signal.pixels.receive(p.getTag());
      }
   }

   public ClientboundBlockEntityDataPacket getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this,ignored->this.getUpdateTag());
   }
}
