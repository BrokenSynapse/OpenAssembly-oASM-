package dev.industrialoc;

import java.util.Objects;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

final class DiscMenu extends Container {
   static final int GUI = 21;
   final boolean floppy;
   final TileEntity tile;
   int driveFormat;

   DiscMenu(EntityPlayer player, TileEntity tile) {
      this(player, tile, (DiscMenu.Tray)tile);
   }

   DiscMenu(EntityPlayer player, TileEntity tile, final DiscMenu.Tray tray) {
      this.tile = tile;
      boolean var10001 = tile.func_145838_q() == IndustrialOC.FLOPPY || tile.func_145838_q() == IndustrialOC.STACK && tray != tile;
      this.driveFormat = WideSlot.format(tray);
      this.floppy = var10001 | tray instanceof WideSlot;
      InventoryBasic drive = new InventoryBasic("M-Disc Drive", true, 1) {
         private DiscMenu soundMenu;
         private boolean soundLoaded;

         {
            Objects.requireNonNull(DiscMenu.this);
            this.soundMenu = DiscMenu.this;
            this.soundLoaded = tray.medium().func_190926_b() ^ true;
         }

         public ItemStack func_70301_a(int i) {
            return tray.medium();
         }

         public void func_70299_a(int i, ItemStack s) {
            tray.medium(s);
            this.soundLoaded = DriveSounds.slot(this.soundMenu.tile, this.soundMenu.floppy, this.soundLoaded, tray.medium(), this.soundMenu.driveFormat);
         }

         public ItemStack func_70298_a(int i, int n) {
            if (n <= 0) {
               return ItemStack.field_190927_a;
            } else {
               ItemStack s = tray.medium();
               tray.medium(ItemStack.field_190927_a);
               this.soundLoaded = DriveSounds.slot(this.soundMenu.tile, this.soundMenu.floppy, this.soundLoaded, tray.medium(), this.soundMenu.driveFormat);
               return s;
            }
         }

         public int func_70297_j_() {
            return 1;
         }
      };
      this.func_75146_a(new Slot(drive, 0, 80, 35) {
         {
            Objects.requireNonNull(DiscMenu.this);
         }

         public boolean func_75214_a(ItemStack s) {
            return tray.acceptsMedium(s);
         }
      });

      for (int row = 0; row < 3; row++) {
         for (int x = 0; x < 9; x++) {
            this.func_75146_a(new Slot(player.field_71071_by, 9 + 9 * row + x, 8 + 18 * x, 84 + 18 * row));
         }
      }

      for (int x = 0; x < 9; x++) {
         this.func_75146_a(new Slot(player.field_71071_by, x, 8 + 18 * x, 142));
      }
   }

   public boolean func_75145_c(EntityPlayer p) {
      return !this.tile.func_145837_r()
         && p.field_70170_p == this.tile.func_145831_w()
         && p.field_70170_p.func_175625_s(this.tile.func_174877_v()) == this.tile
         && p.func_174831_c(this.tile.func_174877_v()) <= 64.0;
   }

   public ItemStack func_82846_b(EntityPlayer p, int index) {
      if (index >= 0 && index < this.field_75151_b.size()) {
         Slot slot = this.func_75139_a(index);
         ItemStack stack = slot.func_75211_c();
         if (stack.func_190926_b()) {
            return ItemStack.field_190927_a;
         } else {
            ItemStack before = stack.func_77946_l();
            if (index == 0) {
               if (!this.func_75135_a(stack, 1, 37, true)) {
                  return ItemStack.field_190927_a;
               }
            } else {
               Slot tray = this.func_75139_a(0);
               if (tray.func_75216_d() || !tray.func_75214_a(stack)) {
                  return ItemStack.field_190927_a;
               }

               tray.func_75215_d(stack.func_77979_a(1));
            }

            if (stack.func_190926_b()) {
               slot.func_75215_d(ItemStack.field_190927_a);
            } else {
               slot.func_75218_e();
            }

            slot.func_190901_a(p, stack);
            return before;
         }
      } else {
         return ItemStack.field_190927_a;
      }
   }

   public void func_75142_b() {
      super.func_75142_b();
      TrayMotion.menu(this, this.tile, this.floppy, this.func_75139_a(0).func_75211_c(), false);
   }

   public void func_75134_a(EntityPlayer var1) {
      super.func_75134_a(var1);
      TrayMotion.menu(this, this.tile, this.floppy, this.func_75139_a(0).func_75211_c(), true);
   }

   interface Tray {
      default boolean acceptsMedium(ItemStack s) {
         return IndustrialOC.isDisc(s.func_77973_b()) || s.func_77973_b() instanceof ItemRecord;
      }

      ItemStack medium();

      void medium(ItemStack var1);
   }
}
