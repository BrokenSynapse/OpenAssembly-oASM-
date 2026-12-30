package dev.industrialoc;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.RecordItem;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Objects;

final class DiscMenu extends ComputerMenus {
   static final int GUI = 21;
   final boolean floppy;
   final BlockEntity tile;
   int driveFormat;

   DiscMenu(int window,Player player, BlockEntity tile) {
      this(window,player, tile, (DiscMenu.Tray)tile);
   }

   DiscMenu(int window,Player player, BlockEntity tile, final DiscMenu.Tray tray) {
      super(window,player);
      this.tile = tile;
      boolean var10001 = tile.getBlockState().getBlock() == IndustrialOC.FLOPPY || tile.getBlockState().getBlock() == IndustrialOC.STACK && tray != tile;
      this.driveFormat = WideSlot.format(tray);
      this.floppy = var10001 | tray instanceof WideSlot;
      SimpleContainer drive = new SimpleContainer(1) {
         private DiscMenu soundMenu;
         private boolean soundLoaded;

         {
            Objects.requireNonNull(DiscMenu.this);
            this.soundMenu = DiscMenu.this;
            this.soundLoaded = tray.medium().isEmpty() ^ true;
         }

         public ItemStack getItem(int i) {
            return tray.medium();
         }

         public void setItem(int i, ItemStack s) {
            tray.medium(s);
            this.soundLoaded = DriveSounds.slot(this.soundMenu.tile, this.soundMenu.floppy, this.soundLoaded, tray.medium(), this.soundMenu.driveFormat);
         }

         public ItemStack removeItem(int i, int n) {
            if (n <= 0) {
               return ItemStack.EMPTY;
            } else {
               ItemStack s = tray.medium();
               tray.medium(ItemStack.EMPTY);
               this.soundLoaded = DriveSounds.slot(this.soundMenu.tile, this.soundMenu.floppy, this.soundLoaded, tray.medium(), this.soundMenu.driveFormat);
               return s;
            }
         }

         public int getMaxStackSize() {
            return 1;
         }
      };
      this.addSlot(new Slot(drive, 0, 80, 35) {
         {
            Objects.requireNonNull(DiscMenu.this);
         }

         public boolean mayPlace(ItemStack s) {
            return tray.acceptsMedium(s);
         }
      });

      for (int row = 0; row < 3; row++) {
         for (int x = 0; x < 9; x++) {
            this.addSlot(new Slot(player.getInventory(), 9 + 9 * row + x, 8 + 18 * x, 84 + 18 * row));
         }
      }

      for (int x = 0; x < 9; x++) {
         this.addSlot(new Slot(player.getInventory(), x, 8 + 18 * x, 142));
      }
   }

   public boolean stillValid(Player p) {
      return !this.tile.isRemoved()
         && p.level() == this.tile.getLevel()
         && p.level().getBlockEntity(this.tile.getBlockPos()) == this.tile
         && p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(this.tile.getBlockPos())) <= 64.0;
   }

   public ItemStack quickMoveStack(Player p, int index) {
      if (index >= 0 && index < this.slots.size()) {
         Slot slot = this.getSlot(index);
         ItemStack stack = slot.getItem();
         if (stack.isEmpty()) {
            return ItemStack.EMPTY;
         } else {
            ItemStack before = stack.copy();
            if (index == 0) {
               if (!this.moveItemStackTo(stack, 1, 37, true)) {
                  return ItemStack.EMPTY;
               }
            } else {
               Slot tray = this.getSlot(0);
               if (tray.hasItem() || !tray.mayPlace(stack)) {
                  return ItemStack.EMPTY;
               }

               tray.set(stack.split(1));
            }

            if (stack.isEmpty()) {
               slot.set(ItemStack.EMPTY);
            } else {
               slot.setChanged();
            }

            slot.onTake(p, stack);
            return before;
         }
      } else {
         return ItemStack.EMPTY;
      }
   }

   public void broadcastChanges() {
      super.broadcastChanges();
      TrayMotion.menu(this, this.tile, this.floppy, this.getSlot(0).getItem(), false);
   }

   public void removed(Player var1) {
      super.removed(var1);
      TrayMotion.menu(this, this.tile, this.floppy, this.getSlot(0).getItem(), true);
   }

   interface Tray {
      default boolean acceptsMedium(ItemStack s) {
         return IndustrialOC.isDisc(s.getItem()) || s.getItem() instanceof RecordItem;
      }

      ItemStack medium();

      void medium(ItemStack var1);
   }
}
