package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerListener;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

import java.util.Arrays;
import java.util.Objects;

final class RackMenu extends ComputerMenus {
   final RackBlade blade;
   final BlockPos panel;
   String[] screen = new String[0];
   private String[] lastScreen;
   int shownRF;
   int shownDemand;
   int shownBoot;
   int shownActive;
   private int lastRF = -1;
   private int lastDemand = -1;
   private int lastBoot = -1;
   private int lastActive = -1;
   static final int CLEAR_CMOS = 9;

   public void broadcastChanges() {
      super.broadcastChanges();
      int rf = this.blade.rack.stored;
      int demand = this.blade.rack.demand();
      int active = ComputeBoard.active(!this.blade.vm.active() && !this.blade.bios.open ? 0 : 1, this.blade);

      if(!owner.level().isClientSide){
         if (rf != this.lastRF) {
            updateSlot(1, rf & 65535);
            updateSlot(2, rf >>> 16);
         }

         if (demand != this.lastDemand) {
            updateSlot(3, demand);
         }

         if (this.blade.boot != this.lastBoot) {
            updateSlot(4, this.blade.boot);
         }

         if (active != this.lastActive) {
            updateSlot(5, active);
         }
      }

      String[] rows = this.panel == null
         ? new String[0]
         : (
            this.blade.bios.open
               ? this.blade.bios.lines()
               : (
                  this.panel == null
                     ? new String[0]
                     : (this.blade.vm.active() ? this.blade.vm.displayTerminal().split("\n", -1) : new String[]{"Chassis powered down. Press Ctrl+1 for BIOS."})
               )
         );
      if (!Arrays.equals((Object[])this.lastScreen, (Object[])rows)) {
         { Player l=owner;
            if (l instanceof ServerPlayer) {
               RackInteractions.NET.sendTo(new RackBiosFrame(this.containerId, rows), (ServerPlayer)l);
            }
         }

         this.lastScreen = rows;
      }

      this.lastRF = rf;
      this.lastDemand = demand;
      this.lastBoot = this.blade.boot;
      this.lastActive = active;
   }

   public void setData(int id, int value) {
      if (id == 1) {
         this.shownRF = this.shownRF & -65536 | value & 65535;
      }

      if (id == 2) {
         this.shownRF = this.shownRF & 65535 | value << 16;
      }

      if (id == 3) {
         this.shownDemand = value;
      }

      if (id == 4) {
         this.shownBoot = value;
      }

      if (id == 5) {
         this.shownActive = value;
      }

      ComputeBoard.sync(this.blade, id, value);
   }

   RackMenu(int window,Player p, RackBlade b) {
      this(window,p, b, null);
   }

   RackMenu(int window,Player p, final RackBlade b, BlockPos monitor) {
      super(window,p);
      this.blade = b;
      this.panel = monitor;
      if (this.panel == null) {
         for (int idx = 0; idx < 63; idx++) { final int i=idx;
            int row = i >= 45 ? 0 : (i >= 43 ? 3 : (i >= 35 ? 2 : (i >= 19 ? 4 + (i - 19) / 8 : (i >= 11 ? 3 : (i >= 3 ? 1 : 0)))));
            int col = i >= 45 ? 6 + i - 45 : (i >= 43 ? 8 + i - 43 : (i >= 35 ? i - 35 : (i >= 19 ? (i - 19) % 8 : (i >= 11 ? i - 11 : (i >= 3 ? i - 3 : i)))));
            this.addSlot(new SlotItemHandler(b.parts, i, StorageLayout.x(63 + 18 * col, i, b), StorageLayout.y(22 + 18 * row, i, b)) {
               {
                  Objects.requireNonNull(RackMenu.this);
               }

               public boolean isActive() {
                  return StorageLayout.visible(b, i);
               }

               public boolean mayPlace(ItemStack s) {
                  return !b.bios.open && !b.vm.active() && b.accepts(i, s) && super.mayPlace(s);
               }

               public boolean mayPickup(Player p) {
                  return !b.bios.open && b.canRemove(i) && super.mayPickup(p);
               }
            });
         }

         for (int r = 0; r < 3; r++) {
            for (int x = 0; x < 9; x++) {
               this.addSlot(new Slot(p.getInventory(), 9 + 9 * r + x, 6 + 18 * x, 159 + 18 * r));
            }
         }

         for (int x = 0; x < 9; x++) {
            this.addSlot(new Slot(p.getInventory(), x, 6 + 18 * x, 217));
         }
      }
   }

   public boolean stillValid(Player p) {
      return !this.blade.rack.isRemoved()
         && p.level() == this.blade.rack.getLevel()
         && (
            this.panel == null
               ? p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(this.blade.rack.getBlockPos())) <= 64.0
               : p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(this.panel)) <= 64.0
                  && IndustrialOC.panelBlock(p.level().getBlockState(this.panel).getBlock()) == IndustrialOC.MONITOR
                  && RackTile.linked(p.level(), this.panel) == this.blade.rack
         )
         && (p.level().isClientSide || this.blade.rack.at(this.blade.bay) == this.blade);
   }

   public boolean clickMenuButton(Player p, int action) {
      if (action != 0 && StorageLayout.compute(this.blade)) {
         return false;
      } else if (!Ps2.menu(this, action)) {
         return false;
      } else if (!this.stillValid(p)) {
         return false;
      } else if (action == 9 && this.panel == null && !this.blade.isSwitch()) {
         this.blade.clearCmos();
         ServerRack.say(p, "CMOS cleared. Stock settings restored.");
         return true;
      } else if (action == 0) {
         ServerRack.say(p, this.blade.power());
         return true;
      } else if (this.panel != null && !this.blade.bios.open) {
         if (action == 2) {
            if (this.blade.vm.active()) {
               this.blade.power();
            }

            ServerRack.say(p, this.blade.power(true));
         } else if (this.blade.vm.active()) {
            if (action == 3) {
               this.blade.vm.key('\r', 28, true);
            } else if (action == 4) {
               this.blade.vm.key('\b', 14, true);
            } else if (action >= 32 && action <= 126) {
               this.blade.vm.key((char)action, 0, true);
            }
         }

         return true;
      } else if (this.blade.bios.open && action >= 2) {
         if (action == 2) {
            this.blade.bios.show();
         } else if (this.blade.bios.optical) {
            if (action == 3) {
               this.blade.bios.submit(this.blade.bios.line);
               this.blade.bios.line = "";
            } else if (action == 4 && !this.blade.bios.line.isEmpty()) {
               this.blade.bios.line = this.blade.bios.line.substring(0, this.blade.bios.line.length() - 1);
            } else if (action >= 32 && action <= 126 && this.blade.bios.line.length() < 80) {
               this.blade.bios.line = this.blade.bios.line + (char)action;
            }
         } else if (action <= 8) {
            this.blade.bios.menu.key(new int[]{0, 0, 0, 28, 14, 203, 205, 200, 208}[action], this.blade.bios);
         }

         this.blade.markChanged();
         return true;
      } else if (action == 1 && !this.blade.bios.open && !this.blade.vm.active() && this.blade.slots(19) > 0) {
         this.blade.boot = (this.blade.boot + 1) % this.blade.slots(19);
         ServerRack.say(p, "Boot bay " + (1 + this.blade.boot));
         this.blade.rack.setChanged();
         return true;
      } else {
         return false;
      }
   }

   public ItemStack quickMoveStack(Player p, int index) {
      if (this.panel != null) {
         return ItemStack.EMPTY;
      } else {
         Slot slot = (Slot)this.slots.get(index);
         if (slot.hasItem() && slot.mayPickup(p)) {
            ItemStack stack = slot.getItem();
            ItemStack before = stack.copy();
            if (index < 63) {
               if (!this.moveItemStackTo(stack, 63, this.slots.size(), true)) {
                  return ItemStack.EMPTY;
               }
            } else {
               boolean moved = false;

               for (int i = 0; i < 63; i++) {
                  if (((Slot)this.slots.get(i)).mayPlace(stack) && !((Slot)this.slots.get(i)).hasItem()) {
                     ((Slot)this.slots.get(i)).set(stack.split(1));
                     moved = true;
                     break;
                  }
               }

               if (!moved) {
                  return ItemStack.EMPTY;
               }
            }

            if (stack.isEmpty()) {
               slot.set(ItemStack.EMPTY);
            } else {
               slot.setChanged();
            }

            slot.onTake(p, stack);
            return before;
         } else {
            return ItemStack.EMPTY;
         }
      }
   }
}
