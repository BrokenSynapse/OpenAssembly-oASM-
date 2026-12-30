package dev.industrialoc;

import java.util.Objects;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

public final class PairedDrive extends OcFloppyTray implements RecordDeck.Port {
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
   private ItemStack optical = ItemStack.field_190927_a;
   private final RecordDeck deck = new RecordDeck();
   private boolean open;

   @Override
   public RecordDeck deck() {
      return this.deck;
   }

   @Override
   public void setDoorOpen(boolean value) {
      this.open = value;
      this.func_70296_d();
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
      return IndustrialOC.isDisc(s.func_77973_b()) || s.func_77973_b() instanceof ItemRecord;
   }

   void restoreOptical(NBTTagCompound n) {
      this.open = n.func_74767_n("TrayOpen");
      this.optical = new ItemStack(n.func_74775_l("Disc"));
      this.deck.load(n.func_74775_l("Audio"));
   }

   public void writeToNBTForServer(NBTTagCompound n) {
      super.writeToNBTForServer(n);
      n.func_74757_a("TrayOpen", this.open);
      n.func_74782_a("Disc", this.optical.serializeNBT());
      n.func_74782_a("Audio", this.deck.save());
   }

   public void readFromNBTForServer(NBTTagCompound n) {
      super.readFromNBTForServer(n);
      this.restoreOptical(n);
   }
}
