package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.SlotItemHandler;

import java.util.Objects;

final class NativeMenu extends ComputerMenus {
   final NativeCase host;
   final BlockPos panel;
   final boolean terminal;
   static final int[] SLOTS = new int[]{0, 1, 2, 3, 4, 17, 18, 5, 6, 7, 8, 10, 12};

   NativeMenu(int window,final NativeCase host, BlockPos panel, Player player, boolean terminal) {
      super(window,player);
      this.host = host;
      this.panel = panel;
      this.terminal = terminal;
      if (!terminal) {
         for (int i = 0; i < SLOTS.length; i++) {
            final int slot = SLOTS[i];
            this.addSlot(new SlotItemHandler(host.parts, slot, 8 + 23 * (i % 7), 25 + 32 * (i / 7)) {
               {
                  Objects.requireNonNull(NativeMenu.this);
               }

               public boolean isActive() {
                  return host.parts.getStackInSlot(0).getItem() != IndustrialOC.S370 || slot != 2 && slot != 18 && slot != 8;
               }

               public boolean mayPlace(ItemStack s) {
                  return !host.vm.active() && host.parts.isItemValid(slot, s) && super.mayPlace(s);
               }

               public boolean mayPickup(Player p) {
                  return !host.vm.active() && super.mayPickup(p);
               }
            });
         }

         for (int row = 0; row < 3; row++) {
            for (int x = 0; x < 9; x++) {
               this.addSlot(new Slot(player.getInventory(), 9 + 9 * row + x, 8 + 18 * x, 97 + 18 * row));
            }
         }

         for (int x = 0; x < 9; x++) {
            this.addSlot(new Slot(player.getInventory(), x, 8 + 18 * x, 155));
         }
      }
   }

   public boolean stillValid(Player p) {
      return p.level() == this.host.getLevel()
         && !this.host.isRemoved()
         && p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(this.panel)) <= 64.0
         && NativeHardwareBlock.computer(p.level(), this.panel) == this.host;
   }

   public boolean clickMenuButton(Player p, int code) {
      if (this.terminal && !Ps2.keyboard(this.host)) {
         return false;
      } else if (!this.stillValid(p)) {
         return false;
      } else if (!this.terminal) {
         if (code != 1) {
            return false;
         } else {
            this.host.clearCMOS();
            p.displayClientMessage(Component.literal("CMOS cleared. BIOS defaults restored."), true);
            return true;
         }
      } else {
         int action = code & 0xFF;
         if (action == 128 || action == 129) {
            int delta = action == 129 ? 1 : -1;
            if ("bios".equals(this.host.mode)) {
               this.host.biosScale = Math.max(1, Math.min(4, this.host.biosScale + delta));
               this.host
                  .getLevel()
                  .sendBlockUpdated(
                     this.host.getBlockPos(),
                     this.host.getLevel().getBlockState(this.host.getBlockPos()),
                     this.host.getLevel().getBlockState(this.host.getBlockPos()),
                     2
                  );
            } else {
               this.host.pixelTextScale = Math.max(-1, Math.min(4, this.host.pixelTextScale + delta));
            }

            this.host.setChanged();
            return true;
         } else if (action >= 130 && action <= 133 && this.host.mode.equals("disk")) {
            this.host.vm.taskControl(action);
            return true;
         } else if (action >= 140 && action <= 152 && this.host.mode.equals("disk")) {
            int scan = action <= 149 ? action - 81 : (action <= 151 ? action - 63 : 33);
            char c = (char)(action == 152 ? 6 : 0);
            this.host.vm.key(c, scan, true);
            this.host.vm.key(c, scan, false);
            return true;
         } else if (code >= 0 && code < 127) {
            this.host.input(code);
            return true;
         } else {
            return false;
         }
      }
   }

   public ItemStack quickMoveStack(Player p, int i) {
      return ItemStack.EMPTY;
   }

   static final class Handler {
      public ComputerMenus getServerGuiElement(int window,int id, Player p, Level w, int x, int y, int z) {
         if (id >= 70 && id <= 72) {
            return WideSlot.menu(window,id, p, w, x, y, z);
         } else if (id >= 200 && id < 232) {
            BlockPos panel = new BlockPos(x, y, z);
            if (IndustrialOC.panelBlock(w.getBlockState(panel).getBlock()) != IndustrialOC.MONITOR) {
               return null;
            } else {
               RackTile rack = RackTile.linked(w, panel);
               RackBlade blade = rack == null ? null : rack.at(id - 200);
               return blade != null && !blade.isSwitch() ? new RackMenu(window,p, blade, panel) : null;
            }
         } else if (id >= 100 && id < 132) {
            BlockEntity rack = w.getBlockEntity(new BlockPos(x, y, z));
            if (!(rack instanceof RackTile)) {
               return null;
            } else {
               RackBlade b = ((RackTile)rack).at(id - 100);
               return b != null && !b.isSwitch() ? new RackMenu(window,p, b) : null;
            }
         } else {
            BlockPos pos = new BlockPos(x, y, z);
            if (id == 21 && w.getBlockEntity(pos) instanceof DiscMenu.Tray) {
               return new DiscMenu(window,p, w.getBlockEntity(pos));
            } else {
               NativeCase host = NativeHardwareBlock.computer(w, pos);
               return host == null ? null : new NativeMenu(window,host, pos, p, id == 3);
            }
         }
      }

   }
}
