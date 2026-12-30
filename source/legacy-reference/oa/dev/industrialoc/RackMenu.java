package dev.industrialoc;

import java.util.Arrays;
import java.util.Objects;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.SlotItemHandler;

final class RackMenu extends Container {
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

   public void func_75142_b() {
      super.func_75142_b();
      int rf = this.blade.rack.stored;
      int demand = this.blade.rack.demand();
      int active = ComputeBoard.active(!this.blade.vm.active() && !this.blade.bios.open ? 0 : 1, this.blade);

      for (IContainerListener listener : this.field_75149_d) {
         if (rf != this.lastRF) {
            listener.func_71112_a(this, 1, rf & 65535);
            listener.func_71112_a(this, 2, rf >>> 16);
         }

         if (demand != this.lastDemand) {
            listener.func_71112_a(this, 3, demand);
         }

         if (this.blade.boot != this.lastBoot) {
            listener.func_71112_a(this, 4, this.blade.boot);
         }

         if (active != this.lastActive) {
            listener.func_71112_a(this, 5, active);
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
         for (IContainerListener l : this.field_75149_d) {
            if (l instanceof EntityPlayerMP) {
               RackInteractions.NET.sendTo(new RackBiosFrame(this.field_75152_c, rows), (EntityPlayerMP)l);
            }
         }

         this.lastScreen = rows;
      }

      this.lastRF = rf;
      this.lastDemand = demand;
      this.lastBoot = this.blade.boot;
      this.lastActive = active;
   }

   public void func_75137_b(int id, int value) {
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

   RackMenu(EntityPlayer p, RackBlade b) {
      this(p, b, null);
   }

   RackMenu(EntityPlayer p, final RackBlade b, BlockPos monitor) {
      this.blade = b;
      this.panel = monitor;
      if (this.panel == null) {
         for (final int i = 0; i < 63; i++) {
            int row = i >= 45 ? 0 : (i >= 43 ? 3 : (i >= 35 ? 2 : (i >= 19 ? 4 + (i - 19) / 8 : (i >= 11 ? 3 : (i >= 3 ? 1 : 0)))));
            int col = i >= 45 ? 6 + i - 45 : (i >= 43 ? 8 + i - 43 : (i >= 35 ? i - 35 : (i >= 19 ? (i - 19) % 8 : (i >= 11 ? i - 11 : (i >= 3 ? i - 3 : i)))));
            this.func_75146_a(new SlotItemHandler(b.parts, i, StorageLayout.x(63 + 18 * col, i, b), StorageLayout.y(22 + 18 * row, i, b)) {
               {
                  Objects.requireNonNull(RackMenu.this);
               }

               public boolean func_111238_b() {
                  return StorageLayout.visible(b, i);
               }

               public boolean func_75214_a(ItemStack s) {
                  return !b.bios.open && !b.vm.active() && b.accepts(i, s) && super.func_75214_a(s);
               }

               public boolean func_82869_a(EntityPlayer p) {
                  return !b.bios.open && b.canRemove(i) && super.func_82869_a(p);
               }
            });
         }

         for (int r = 0; r < 3; r++) {
            for (int x = 0; x < 9; x++) {
               this.func_75146_a(new Slot(p.field_71071_by, 9 + 9 * r + x, 6 + 18 * x, 159 + 18 * r));
            }
         }

         for (int x = 0; x < 9; x++) {
            this.func_75146_a(new Slot(p.field_71071_by, x, 6 + 18 * x, 217));
         }
      }
   }

   public boolean func_75145_c(EntityPlayer p) {
      return !this.blade.rack.func_145837_r()
         && p.field_70170_p == this.blade.rack.func_145831_w()
         && (
            this.panel == null
               ? p.func_174831_c(this.blade.rack.func_174877_v()) <= 64.0
               : p.func_174831_c(this.panel) <= 64.0
                  && IndustrialOC.panelBlock(p.field_70170_p.func_180495_p(this.panel).func_177230_c()) == IndustrialOC.MONITOR
                  && RackTile.linked(p.field_70170_p, this.panel) == this.blade.rack
         )
         && (p.field_70170_p.field_72995_K || this.blade.rack.at(this.blade.bay) == this.blade);
   }

   public boolean func_75140_a(EntityPlayer p, int action) {
      if (action != 0 && StorageLayout.compute(this.blade)) {
         return false;
      } else if (!Ps2.menu(this, action)) {
         return false;
      } else if (!this.func_75145_c(p)) {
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
         this.blade.rack.func_70296_d();
         return true;
      } else {
         return false;
      }
   }

   public ItemStack func_82846_b(EntityPlayer p, int index) {
      if (this.panel != null) {
         return ItemStack.field_190927_a;
      } else {
         Slot slot = (Slot)this.field_75151_b.get(index);
         if (slot.func_75216_d() && slot.func_82869_a(p)) {
            ItemStack stack = slot.func_75211_c();
            ItemStack before = stack.func_77946_l();
            if (index < 63) {
               if (!this.func_75135_a(stack, 63, this.field_75151_b.size(), true)) {
                  return ItemStack.field_190927_a;
               }
            } else {
               boolean moved = false;

               for (int i = 0; i < 63; i++) {
                  if (((Slot)this.field_75151_b.get(i)).func_75214_a(stack) && !((Slot)this.field_75151_b.get(i)).func_75216_d()) {
                     ((Slot)this.field_75151_b.get(i)).func_75215_d(stack.func_77979_a(1));
                     moved = true;
                     break;
                  }
               }

               if (!moved) {
                  return ItemStack.field_190927_a;
               }
            }

            if (stack.func_190926_b()) {
               slot.func_75215_d(ItemStack.field_190927_a);
            } else {
               slot.func_75218_e();
            }

            slot.func_190901_a(p, stack);
            return before;
         } else {
            return ItemStack.field_190927_a;
         }
      }
   }
}
