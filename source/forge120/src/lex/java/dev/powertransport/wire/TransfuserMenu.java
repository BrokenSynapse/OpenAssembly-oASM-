package dev.powertransport.wire;

import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Direction;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;


final class TransfuserMenu extends AbstractContainerMenu {
   private final ItemTransfuserTile tile;
   private final Direction mount;
   private final SimpleContainer ghosts = new SimpleContainer(32);
   private int mode = -1;
   private int status = -1;

   TransfuserMenu(int id,Player player, ItemTransfuserTile tile) {
      super(SuperconductingWire.PORT_MENU.get(),id);
      this.tile = tile;
      this.mount = tile.mountedFace();

      for (int slot = 0; slot < 32; slot++) {
         this.addSlot(new Slot(this.ghosts, slot, 17 + slot % 8 * 18, 66 + slot / 8 * 18) {
            public boolean mayPlace(ItemStack stack) {
               return false;
            }

            public boolean mayPickup(Player player) {
               return false;
            }
         });
      }

      for (int row = 0; row < 3; row++) {
         for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(player.getInventory(), column + row * 9 + 9, 8 + column * 18, 154 + row * 18));
         }
      }

      for (int i = 0; i < 9; i++) {
         this.addSlot(new Slot(player.getInventory(), i, 8 + i * 18, 212));
      }

      addDataSlot(new DataSlot(){public int get(){return player.level().isClientSide?mode:tile.filterMode();}public void set(int v){mode=v;}});
      addDataSlot(new DataSlot(){public int get(){return player.level().isClientSide?status:tile.statusCode();}public void set(int v){status=v;}});
      if (!player.level().isClientSide) {
         this.refresh();
      }
   }

   int mode() {
      return this.mode;
   }

   int status() {
      return this.status;
   }

   private void refresh() {
      for (int i = 0; i < 32; i++) {
         ItemStack rule = this.tile.rule(i);
         if (!ItemStack.matches(this.ghosts.getItem(i), rule)) {
            this.ghosts.setItem(i, rule.copy());
         }
      }
   }

   public void broadcastChanges(){ if(!tile.getLevel().isClientSide)refresh();super.broadcastChanges(); }

   public boolean clickMenuButton(Player player, int choice) {
      if (this.stillValid(player) && choice >= 0 && choice <= 4) {
         if (choice == 3) {
            ItemTransfuserBlock.selectIntake(player, this.tile);
         } else if (choice == 4) {
            ItemTransfuserBlock.selectOutput(player, this.tile);
         } else {
            this.tile.setFilterMode(choice);
         }

         this.broadcastChanges();
         return true;
      } else {
         return false;
      }
   }

   public void clicked(int slot, int button, ClickType type, Player player) {
      if (slot >= 0 && slot < 32) {
         if (!player.level().isClientSide && this.stillValid(player) && type == ClickType.PICKUP) {
            this.tile.setRule(slot, button == 1 ? ItemStack.EMPTY : getCarried());
            this.broadcastChanges();
         }

         return;
      } else {
         super.clicked(slot, button, type, player);
      }
   }

   public ItemStack quickMoveStack(Player player, int slot) {
      return ItemStack.EMPTY;
   }

   public boolean stillValid(Player player){
      BlockPos pos=tile.getBlockPos();
      return player.level().getBlockEntity(pos) instanceof ItemTransfuserTile host && host.port(mount)==tile && player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<=64;
   }
}
