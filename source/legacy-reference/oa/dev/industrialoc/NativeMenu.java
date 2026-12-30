package dev.industrialoc;

import java.util.Objects;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;
import net.minecraftforge.items.SlotItemHandler;

final class NativeMenu extends Container {
   final NativeCase host;
   final BlockPos panel;
   final boolean terminal;
   static final int[] SLOTS = new int[]{0, 1, 2, 3, 4, 17, 18, 5, 6, 7, 8, 10, 12};

   NativeMenu(final NativeCase host, BlockPos panel, EntityPlayer player, boolean terminal) {
      this.host = host;
      this.panel = panel;
      this.terminal = terminal;
      if (!terminal) {
         for (int i = 0; i < SLOTS.length; i++) {
            final int slot = SLOTS[i];
            this.func_75146_a(new SlotItemHandler(host.parts, slot, 8 + 23 * (i % 7), 25 + 32 * (i / 7)) {
               {
                  Objects.requireNonNull(NativeMenu.this);
               }

               public boolean func_111238_b() {
                  return host.parts.getStackInSlot(0).func_77973_b() != IndustrialOC.S370 || slot != 2 && slot != 18 && slot != 8;
               }

               public boolean func_75214_a(ItemStack s) {
                  return !host.vm.active() && host.parts.isItemValid(slot, s) && super.func_75214_a(s);
               }

               public boolean func_82869_a(EntityPlayer p) {
                  return !host.vm.active() && super.func_82869_a(p);
               }
            });
         }

         for (int row = 0; row < 3; row++) {
            for (int x = 0; x < 9; x++) {
               this.func_75146_a(new Slot(player.field_71071_by, 9 + 9 * row + x, 8 + 18 * x, 97 + 18 * row));
            }
         }

         for (int x = 0; x < 9; x++) {
            this.func_75146_a(new Slot(player.field_71071_by, x, 8 + 18 * x, 155));
         }
      }
   }

   public boolean func_75145_c(EntityPlayer p) {
      return p.field_70170_p == this.host.func_145831_w()
         && !this.host.func_145837_r()
         && p.func_174831_c(this.panel) <= 64.0
         && NativeHardwareBlock.computer(p.field_70170_p, this.panel) == this.host;
   }

   public boolean func_75140_a(EntityPlayer p, int code) {
      if (this.terminal && !Ps2.keyboard(this.host)) {
         return false;
      } else if (!this.func_75145_c(p)) {
         return false;
      } else if (!this.terminal) {
         if (code != 1) {
            return false;
         } else {
            this.host.clearCMOS();
            p.func_146105_b(new TextComponentString("CMOS cleared. BIOS defaults restored."), true);
            return true;
         }
      } else {
         int action = code & 0xFF;
         if (action == 128 || action == 129) {
            int delta = action == 129 ? 1 : -1;
            if ("bios".equals(this.host.mode)) {
               this.host.biosScale = Math.max(1, Math.min(4, this.host.biosScale + delta));
               this.host
                  .func_145831_w()
                  .func_184138_a(
                     this.host.func_174877_v(),
                     this.host.func_145831_w().func_180495_p(this.host.func_174877_v()),
                     this.host.func_145831_w().func_180495_p(this.host.func_174877_v()),
                     2
                  );
            } else {
               this.host.pixelTextScale = Math.max(-1, Math.min(4, this.host.pixelTextScale + delta));
            }

            this.host.func_70296_d();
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

   public ItemStack func_82846_b(EntityPlayer p, int i) {
      return ItemStack.field_190927_a;
   }

   static final class Handler implements IGuiHandler {
      public Object getServerGuiElement(int id, EntityPlayer p, World w, int x, int y, int z) {
         if (id >= 70 && id <= 72) {
            return WideSlot.menu(id, p, w, x, y, z);
         } else if (id >= 200 && id < 232) {
            BlockPos panel = new BlockPos(x, y, z);
            if (IndustrialOC.panelBlock(w.func_180495_p(panel).func_177230_c()) != IndustrialOC.MONITOR) {
               return null;
            } else {
               RackTile rack = RackTile.linked(w, panel);
               RackBlade blade = rack == null ? null : rack.at(id - 200);
               return blade != null && !blade.isSwitch() ? new RackMenu(p, blade, panel) : null;
            }
         } else if (id >= 100 && id < 132) {
            TileEntity rack = w.func_175625_s(new BlockPos(x, y, z));
            if (!(rack instanceof RackTile)) {
               return null;
            } else {
               RackBlade b = ((RackTile)rack).at(id - 100);
               return b != null && !b.isSwitch() ? new RackMenu(p, b) : null;
            }
         } else {
            BlockPos pos = new BlockPos(x, y, z);
            if (id == 21 && w.func_175625_s(pos) instanceof DiscMenu.Tray) {
               return new DiscMenu(p, w.func_175625_s(pos));
            } else {
               NativeCase host = NativeHardwareBlock.computer(w, pos);
               return host == null ? null : new NativeMenu(host, pos, p, id == 3);
            }
         }
      }

      public Object getClientGuiElement(int id, EntityPlayer p, World w, int x, int y, int z) {
         Object menu = this.getServerGuiElement(id, p, w, x, y, z);
         if (menu instanceof RackMenu) {
            return new RackScreen((RackMenu)menu);
         } else if (menu instanceof DiscMenu) {
            return new DiscScreen((DiscMenu)menu);
         } else {
            return menu == null ? null : new NativeClient.Screen((NativeMenu)menu);
         }
      }
   }
}
