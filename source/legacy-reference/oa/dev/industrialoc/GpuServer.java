package dev.industrialoc;

import java.util.Locale;
import java.util.Objects;
import li.cil.oc.api.Driver;
import li.cil.oc.api.Items;
import li.cil.oc.api.Network;
import li.cil.oc.api.detail.ItemInfo;
import li.cil.oc.api.driver.DriverItem;
import li.cil.oc.api.network.Component;
import li.cil.oc.api.network.ManagedEnvironment;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Visibility;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.ItemStackHandler;

public final class GpuServer extends PoweredHardware {
   static final int SLOTS = 16;
   private Node bus;
   private NBTTagCompound busData;
   private final ManagedEnvironment[] cards = new ManagedEnvironment[16];
   private final ItemStack[] mounted = new ItemStack[16];
   private boolean changed = true;
   private final ItemStackHandler inventory = new ItemStackHandler(16) {
      {
         Objects.requireNonNull(GpuServer.this);
      }

      public int getSlotLimit(int slot) {
         return 1;
      }

      public boolean isItemValid(int slot, ItemStack stack) {
         return GpuServer.this.accepts(slot, stack);
      }

      public void setStackInSlot(int slot, ItemStack stack) {
         GpuServer.this.saveCard(slot);
         super.setStackInSlot(slot, stack);
      }

      public ItemStack extractItem(int slot, int amount, boolean simulate) {
         if (!simulate && amount > 0) {
            GpuServer.this.saveCard(slot);
         }

         return super.extractItem(slot, amount, simulate);
      }

      protected void onContentsChanged(int slot) {
         GpuServer.this.changed = true;
         GpuServer.this.func_70296_d();
      }
   };

   @Override
   ItemStackHandler inventory() {
      return this.inventory;
   }

   @Override
   boolean accepts(int slot, ItemStack stack) {
      if (stack.func_190926_b()) {
         return false;
      } else if (stack.func_77973_b() instanceof GraphicsCard) {
         return true;
      } else {
         DriverItem driver = Driver.driverFor(stack);
         ItemInfo item = Items.get(stack);
         return driver != null && "card".equals(driver.slot(stack)) && item != null && item.name().toLowerCase(Locale.ROOT).startsWith("graphicscard");
      }
   }

   public Node node() {
      if (this.bus == null && this.field_145850_b != null && !this.field_145850_b.field_72995_K) {
         this.bus = Network.newNode(this, Visibility.None).create();
         if (this.busData != null) {
            this.bus.load(this.busData);
         }
      }

      return this.bus;
   }

   private void saveCard(int slot) {
      if (this.cards[slot] != null && this.mounted[slot] != null && !this.mounted[slot].func_190926_b()) {
         DriverItem driver = Driver.driverFor(this.mounted[slot]);
         if (driver != null) {
            this.cards[slot].save(driver.dataTag(this.mounted[slot]));
         }
      }
   }

   private void clearCard(int slot) {
      if (this.cards[slot] != null) {
         this.saveCard(slot);
         this.cards[slot].node().remove();
      }

      this.cards[slot] = null;
      this.mounted[slot] = null;
   }

   @Override
   void updateHardware() {
      if (this.changed) {
         for (int i = 0; i < 16; i++) {
            ItemStack stack = this.inventory.getStackInSlot(i);
            if (this.mounted[i] != stack) {
               this.clearCard(i);
               if (this.accepts(i, stack)) {
                  DriverItem driver = Driver.driverFor(stack);
                  ManagedEnvironment card = driver.createEnvironment(stack, this);
                  if (card != null && card.node() instanceof Component && "gpu".equals(((Component)card.node()).name())) {
                     RemoteGpu proxy = new RemoteGpu(card);
                     proxy.load(driver.dataTag(stack));
                     this.cards[i] = proxy;
                     this.node().connect(proxy.node());
                     proxy.connectCard();
                     this.mounted[i] = stack;
                  }
               }
            }
         }

         this.changed = false;
      }

      for (ManagedEnvironment card : this.cards) {
         if (card != null && card.canUpdate()) {
            card.update();
         }
      }
   }

   @Override
   void disconnectHardware() {
      for (int i = 0; i < 16; i++) {
         this.clearCard(i);
      }

      if (this.bus != null) {
         this.busData = new NBTTagCompound();
         this.bus.save(this.busData);
         this.bus.remove();
         this.bus = null;
      }

      this.changed = true;
   }

   @Override
   public NBTTagCompound func_189515_b(NBTTagCompound tag) {
      super.func_189515_b(tag);

      for (int i = 0; i < 16; i++) {
         this.saveCard(i);
      }

      tag.func_74782_a("Cards", this.inventory.serializeNBT());
      if (this.bus != null) {
         NBTTagCompound data = new NBTTagCompound();
         this.bus.save(data);
         tag.func_74782_a("Bus", data);
      } else if (this.busData != null) {
         tag.func_74782_a("Bus", this.busData);
      }

      return tag;
   }

   @Override
   public void func_145839_a(NBTTagCompound tag) {
      super.func_145839_a(tag);
      if (tag.func_150297_b("Cards", 10)) {
         this.inventory.deserializeNBT(tag.func_74775_l("Cards"));
      }

      this.busData = tag.func_150297_b("Bus", 10) ? tag.func_74775_l("Bus") : null;
      this.changed = true;
   }
}
