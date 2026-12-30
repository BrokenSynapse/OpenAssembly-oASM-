package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class NativeTray extends BlockEntity implements RecordDeck.Port {
   public NativeTray(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(NativeTray.class),bp,state);}
   private final RecordDeck audio = new RecordDeck();
   ItemStack disc = ItemStack.EMPTY;
   boolean open;

   @Override
   public RecordDeck deck() {
      return this.audio;
   }

   @Override
   public void setDoorOpen(boolean value) {
      this.open = value;
      this.setChanged();
   }

   @Override
   public boolean doorOpen() {
      return this.open;
   }

   public void tick() {
      this.audio.tick(this);
   }

   public void onChunkUnloaded() {
      if (this.level != null && !this.level.isClientSide) {
         AudioWire.silence(this, this.audio);
      }

      super.onChunkUnloaded();
   }

   public void setRemoved() {
      if (this.level != null && !this.level.isClientSide) {
         AudioWire.silence(this, this.audio);
      }

      super.setRemoved();
   }

   public ClientboundBlockEntityDataPacket getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this,ignored->this.audio.save());
   }

   public void onDataPacket(Connection manager, ClientboundBlockEntityDataPacket pkt) {
      this.audio.load(pkt.getTag());
   }

   @Override
   public ItemStack medium() {
      return this.disc;
   }

   @Override
   public void medium(ItemStack stack) {
      this.audio.reset();
      this.disc = stack;
      this.open = false;
      this.audio.sync(this);
   }

   public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag n) {
      super.saveAdditional(n);
      n.put("Audio", this.audio.save());
      n.put("Disc", this.disc.save(new CompoundTag()));
      n.putBoolean("TrayOpen", this.open);
      return n;
   }

   public void load(CompoundTag n) {
      super.load(n);
      this.audio.load(n.getCompound("Audio"));
      this.disc = ItemStack.of(n.getCompound("Disc"));
      this.open = n.getBoolean("TrayOpen");
   }
}
