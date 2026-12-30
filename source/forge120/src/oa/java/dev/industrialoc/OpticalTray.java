package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import li.cil.oc.api.Network;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.Visibility;
import li.cil.oc.api.prefab.TileEntityEnvironment;

public final class OpticalTray extends TileEntityEnvironment implements RecordDeck.Port {
   private final RecordDeck audio = new RecordDeck();
   boolean trayOpen;
   ItemStack disc = ItemStack.EMPTY;

   @Override
   public RecordDeck deck() {
      return this.audio;
   }

   @Override
   public void setDoorOpen(boolean value) {
      this.trayOpen = value;
      this.setChanged();
   }

   @Override
   public boolean doorOpen() {
      return this.trayOpen;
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
      this.trayOpen = false;
      this.audio.sync(this);
   }

   public OpticalTray(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(OpticalTray.class),bp,state);
      this.node = Network.newNode(this, Visibility.Network).withComponent("cdrom").create();
   }

   @Callback(doc = "function():number,number,number -- Logical free bytes, remaining recordable bytes, total bytes.")
   public Object[] space(Context context, Arguments args) {
      try {
         MDisc state = MDisc.inspect(this.disc);
         return new Object[]{state.logicalFree(), state.recordable(), state.capacity};
      } catch (IOException var4) {
         return new Object[]{null, var4.getMessage()};
      }
   }

   public void load(CompoundTag tag) {
      super.load(tag);
      this.audio.load(tag.getCompound("Audio"));
      this.trayOpen = tag.getBoolean("TrayOpen");
      this.disc = ItemStack.of(tag.getCompound("Disc"));
   }

   public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag tag) {
      super.saveAdditional(tag);
      tag.put("Audio", this.audio.save());
      tag.putBoolean("TrayOpen", this.trayOpen);
      tag.put("Disc", this.disc.save(new CompoundTag()));
      return tag;
   }
}
