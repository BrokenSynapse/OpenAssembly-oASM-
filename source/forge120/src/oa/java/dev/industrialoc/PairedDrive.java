package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.RecordItem;

import java.util.Objects;

public final class PairedDrive extends OcFloppyTray implements RecordDeck.Port {
   public PairedDrive(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(bp,state);}
   final DiscMenu.Tray floppy = new DiscMenu.Tray() {
      {
         Objects.requireNonNull(PairedDrive.this);
      }

      @Override
      public ItemStack medium() {
         return PairedDrive.super.medium();
      }

      @Override
      public void medium(ItemStack s) {
         PairedDrive.super.medium(s);
      }

      @Override
      public boolean acceptsMedium(ItemStack s) {
         return PairedDrive.super.acceptsMedium(s);
      }
   };
   private ItemStack optical = ItemStack.EMPTY;
   private final RecordDeck deck = new RecordDeck();
   private boolean open;

   @Override
   public RecordDeck deck() {
      return this.deck;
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

   @Override
   public ItemStack medium() {
      return this.optical;
   }

   @Override
   public void medium(ItemStack s) {
      this.deck.reset();
      this.open = false;
      this.optical = s;
      this.deck.sync(this);
   }

   @Override
   public boolean acceptsMedium(ItemStack s) {
      return IndustrialOC.isDisc(s.getItem()) || s.getItem() instanceof RecordItem;
   }

   void restoreOptical(CompoundTag n) {
      this.open = n.getBoolean("TrayOpen");
      this.optical = ItemStack.of(n.getCompound("Disc"));
      this.deck.load(n.getCompound("Audio"));
   }

   @Override
   public void saveForServer(CompoundTag n) {
      super.saveForServer(n);
      n.putBoolean("TrayOpen", this.open);
      n.put("Disc", this.optical.serializeNBT());
      n.put("Audio", this.deck.save());
   }

   @Override
   public void loadForServer(CompoundTag n) {
      super.loadForServer(n);
      this.restoreOptical(n);
   }
}
