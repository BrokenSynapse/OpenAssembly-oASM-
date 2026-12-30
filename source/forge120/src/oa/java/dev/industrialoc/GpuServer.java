package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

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

public final class GpuServer extends PoweredHardware {
   public GpuServer(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(GpuServer.class),bp,state);}
   static final int SLOTS = 16;
   private Node bus;
   private CompoundTag busData;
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
         GpuServer.this.setChanged();
      }
   };

   @Override
   ItemStackHandler inventory() {
      return this.inventory;
   }

   @Override
   boolean accepts(int slot, ItemStack stack) {
      if (stack.isEmpty()) {
         return false;
      } else if (stack.getItem() instanceof GraphicsCard) {
         return true;
      } else {
         DriverItem driver = Driver.driverFor(stack);
         ItemInfo item = Items.get(stack);
         return driver != null && "card".equals(driver.slot(stack)) && item != null && item.name().toLowerCase(Locale.ROOT).startsWith("graphicscard");
      }
   }

   public Node node() {
      if (this.bus == null && this.level != null && !this.level.isClientSide) {
         this.bus = Network.newNode(this, Visibility.None).create();
         if (this.busData != null) {
            this.bus.loadData(this.busData);
         }
      }

      return this.bus;
   }

   private void saveCard(int slot) {
      if (this.cards[slot] != null && this.mounted[slot] != null && !this.mounted[slot].isEmpty()) {
         DriverItem driver = Driver.driverFor(this.mounted[slot]);
         if (driver != null) {
            this.cards[slot].saveData(driver.dataTag(this.mounted[slot]));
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
                     proxy.loadData(driver.dataTag(stack));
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
         this.busData = new CompoundTag();
         this.bus.saveData(this.busData);
         this.bus.remove();
         this.bus = null;
      }

      this.changed = true;
   }

   @Override
   public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag tag) {
      super.writeData(tag);

      for (int i = 0; i < 16; i++) {
         this.saveCard(i);
      }

      tag.put("Cards", this.inventory.serializeNBT());
      if (this.bus != null) {
         CompoundTag data = new CompoundTag();
         this.bus.saveData(data);
         tag.put("Bus", data);
      } else if (this.busData != null) {
         tag.put("Bus", this.busData);
      }

      return tag;
   }

   @Override
   public void load(CompoundTag tag) {
      super.load(tag);
      if (tag.contains("Cards", 10)) {
         this.inventory.deserializeNBT(tag.getCompound("Cards"));
      }

      this.busData = tag.contains("Bus", 10) ? tag.getCompound("Bus") : null;
      this.changed = true;
   }
}
