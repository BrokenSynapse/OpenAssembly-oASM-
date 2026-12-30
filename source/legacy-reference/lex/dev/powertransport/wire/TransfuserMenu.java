package dev.powertransport.wire;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;

final class TransfuserMenu extends Container {
   private final ItemTransfuserTile tile;
   private final EnumFacing mount;
   private final InventoryBasic ghosts = new InventoryBasic("Filters", false, 32);
   private int mode = -1;
   private int status = -1;

   private TransfuserMenu(EntityPlayer player, ItemTransfuserTile tile) {
      this.tile = tile;
      this.mount = tile.mountedFace();

      for (int slot = 0; slot < 32; slot++) {
         this.func_75146_a(new Slot(this.ghosts, slot, 17 + slot % 8 * 18, 66 + slot / 8 * 18) {
            public boolean func_75214_a(ItemStack stack) {
               return false;
            }

            public boolean func_82869_a(EntityPlayer player) {
               return false;
            }
         });
      }

      for (int row = 0; row < 3; row++) {
         for (int column = 0; column < 9; column++) {
            this.func_75146_a(new Slot(player.field_71071_by, column + row * 9 + 9, 8 + column * 18, 154 + row * 18));
         }
      }

      for (int i = 0; i < 9; i++) {
         this.func_75146_a(new Slot(player.field_71071_by, i, 8 + i * 18, 212));
      }

      if (!player.field_70170_p.field_72995_K) {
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
         if (!ItemStack.func_77989_b(this.ghosts.func_70301_a(i), rule)) {
            this.ghosts.func_70299_a(i, rule.func_77946_l());
         }
      }
   }

   public void func_75132_a(IContainerListener listener) {
      super.func_75132_a(listener);
      listener.func_71112_a(this, 0, this.tile.filterMode());
      listener.func_71112_a(this, 1, this.tile.statusCode());
   }

   public void func_75142_b() {
      this.refresh();
      super.func_75142_b();
      int current = this.tile.filterMode();
      if (current != this.mode) {
         this.mode = current;

         for (IContainerListener listener : this.field_75149_d) {
            listener.func_71112_a(this, 0, this.mode);
         }
      }

      int currentStatus = this.tile.statusCode();
      if (currentStatus != this.status) {
         this.status = currentStatus;

         for (IContainerListener listener : this.field_75149_d) {
            listener.func_71112_a(this, 1, this.status);
         }
      }
   }

   public void func_75137_b(int id, int value) {
      if (id == 0) {
         this.mode = value;
      }

      if (id == 1) {
         this.status = value;
      }
   }

   public boolean func_75140_a(EntityPlayer player, int choice) {
      if (this.func_75145_c(player) && choice >= 0 && choice <= 4) {
         if (choice == 3) {
            ItemTransfuserBlock.selectIntake(player, this.tile);
         } else if (choice == 4) {
            ItemTransfuserBlock.selectOutput(player, this.tile);
         } else {
            this.tile.setFilterMode(choice);
         }

         this.func_75142_b();
         return true;
      } else {
         return false;
      }
   }

   public ItemStack func_184996_a(int slot, int button, ClickType type, EntityPlayer player) {
      if (slot >= 0 && slot < 32) {
         if (!player.field_70170_p.field_72995_K && this.func_75145_c(player) && type == ClickType.PICKUP) {
            this.tile.setRule(slot, button == 1 ? ItemStack.field_190927_a : player.field_71071_by.func_70445_o());
            this.func_75142_b();
         }

         return ItemStack.field_190927_a;
      } else {
         return super.func_184996_a(slot, button, type, player);
      }
   }

   public ItemStack func_82846_b(EntityPlayer player, int slot) {
      return ItemStack.field_190927_a;
   }

   public boolean func_75145_c(EntityPlayer player) {
      BlockPos pos = this.tile.func_174877_v();
      TileEntity host = player.field_70170_p.func_175667_e(pos) ? player.field_70170_p.func_175625_s(pos) : null;
      return !this.tile.func_145837_r()
         && host instanceof ItemTransfuserTile
         && ((ItemTransfuserTile)host).port(this.mount) == this.tile
         && player.func_70092_e(pos.func_177958_n() + 0.5, pos.func_177956_o() + 0.5, pos.func_177952_p() + 0.5) <= 64.0;
   }

   static final class Handler implements IGuiHandler {
      public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
         TileEntity tile = world.func_175625_s(new BlockPos(x, y, z));
         if (id == 6 && tile instanceof CapacitorTile) {
            return new CapacitorMenu((CapacitorTile)tile);
         } else if (id >= 0 && id < 6 && tile instanceof ItemTransfuserTile) {
            ItemTransfuserTile port = ((ItemTransfuserTile)tile).port(EnumFacing.func_82600_a(id));
            return port == null ? null : new TransfuserMenu(player, port);
         } else {
            return null;
         }
      }

      public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
         Object menu = this.getServerGuiElement(id, player, world, x, y, z);
         if (menu instanceof CapacitorMenu) {
            return new CapacitorScreen((CapacitorMenu)menu);
         } else {
            return menu instanceof TransfuserMenu ? new TransfuserScreen((TransfuserMenu)menu) : null;
         }
      }
   }
}
