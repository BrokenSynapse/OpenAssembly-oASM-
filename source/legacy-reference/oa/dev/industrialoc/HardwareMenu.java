package dev.industrialoc;

import java.util.Objects;
import li.cil.oc.api.internal.Rack;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;
import net.minecraftforge.items.SlotItemHandler;

final class HardwareMenu extends Container {
   private final PoweredHardware hardware;
   private IndustrialRackServer mounted;
   private int status = -1;
   private static final int[][] CASE_SLOTS = new int[][]{
      {7, 34},
      {100, 7},
      {100, 25},
      {124, 7},
      {124, 25},
      {76, 7},
      {76, 25},
      {76, 43},
      {76, 61},
      {100, 25},
      {148, 7},
      {148, 25},
      {26, 34},
      {-30, -30},
      {-30, -30},
      {100, 43},
      {100, 61},
      {124, 43},
      {124, 61},
      {148, 43},
      {148, 61}
   };

   HardwareMenu(EntityPlayer player, final PoweredHardware hardware) {
      this.hardware = hardware;
      if (this.computer()) {
         ((IndustrialCase)hardware).recoverLegacyParts(player);
      }

      for (int i = 0; i < hardware.inventory().getSlots(); i++) {
         final int slot = i;
         this.func_75146_a(
            new SlotItemHandler(hardware.inventory(), slot, this.x(slot), this.y(slot)) {
               {
                  Objects.requireNonNull(HardwareMenu.this);
               }

               public int func_178170_b(ItemStack stack) {
                  return 1;
               }

               public boolean func_111238_b() {
                  return HardwareMenu.this.enabled(slot);
               }

               public boolean func_75214_a(ItemStack stack) {
                  return (HardwareMenu.this.mounted == null || slot != 0) && hardware.accepts(slot, stack);
               }

               public boolean func_82869_a(EntityPlayer player) {
                  return HardwareMenu.this.mounted != null && slot == 0
                     ? false
                     : !(hardware instanceof IndustrialCase)
                        || HardwareMenu.this.status == 0
                        || HardwareMenu.this.status == -1 && !((IndustrialCase)hardware).running();
               }
            }
         );
      }

      for (int row = 0; row < 3; row++) {
         for (int column = 0; column < 9; column++) {
            this.func_75146_a(new Slot(player.field_71071_by, column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
         }
      }

      for (int i = 0; i < 9; i++) {
         this.func_75146_a(new Slot(player.field_71071_by, i, 8 + i * 18, 142));
      }
   }

   boolean computer() {
      return this.hardware instanceof IndustrialCase;
   }

   boolean enabled(int slot) {
      return !this.computer() || ((IndustrialCase)this.hardware).enabled(slot);
   }

   int tier() {
      return this.computer() ? ((IndustrialCase)this.hardware).tier() : 0;
   }

   int slots() {
      return this.hardware.inventory().getSlots();
   }

   int status() {
      return this.status;
   }

   int x(int slot) {
      return this.computer() ? CASE_SLOTS[slot][0] : 16 + slot % 8 * 18;
   }

   int y(int slot) {
      return this.computer() ? CASE_SLOTS[slot][1] : 34 + slot / 8 * 18;
   }

   public boolean func_75140_a(EntityPlayer player, int button) {
      if (!this.computer() || !this.func_75145_c(player)) {
         return false;
      } else if (button == 1) {
         IndustrialCase computer = (IndustrialCase)this.hardware;
         if (!computer.machine().canInteract(player.func_70005_c_())) {
            return false;
         } else {
            computer.resetSetup();
            player.func_146105_b(new TextComponentString("CMOS cleared. BIOS defaults restored."), true);
            return true;
         }
      } else if (button != 0) {
         return false;
      } else {
         player.func_146105_b(new TextComponentString(((IndustrialCase)this.hardware).toggle()), true);
         return true;
      }
   }

   public void func_75142_b() {
      super.func_75142_b();
      int now = this.computer() ? ((IndustrialCase)this.hardware).statusBits() : 0;
      if (now != this.status) {
         this.status = now;

         for (IContainerListener listener : this.field_75149_d) {
            listener.func_71112_a(this, 0, this.status);
         }
      }
   }

   public void func_75137_b(int id, int value) {
      if (id == 0) {
         this.status = value;
      }
   }

   public ItemStack func_82846_b(EntityPlayer player, int index) {
      return ItemStack.field_190927_a;
   }

   public boolean func_75145_c(EntityPlayer player) {
      if (this.mounted != null) {
         return this.mounted.accessible(player);
      } else {
         BlockPos pos = this.hardware.func_174877_v();
         return player.field_70170_p.func_175667_e(pos)
            && player.field_70170_p.func_175625_s(pos) == this.hardware
            && player.func_70092_e(pos.func_177958_n() + 0.5, pos.func_177956_o() + 0.5, pos.func_177952_p() + 0.5) <= 64.0;
      }
   }

   static final class Handler implements IGuiHandler {
      public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
         if (id >= 70 && id <= 72) {
            return WideSlot.menu(id, player, world, x, y, z);
         } else if (id >= 200 && id < 232) {
            BlockPos panel = new BlockPos(x, y, z);
            if (IndustrialOC.panelBlock(world.func_180495_p(panel).func_177230_c()) != IndustrialOC.MONITOR) {
               return null;
            } else {
               RackTile rack = RackTile.linked(world, panel);
               RackBlade blade = rack == null ? null : rack.at(id - 200);
               return blade != null && !blade.isSwitch() ? new RackMenu(player, blade, panel) : null;
            }
         } else if (id >= 100 && id < 132) {
            TileEntity rack = world.func_175625_s(new BlockPos(x, y, z));
            if (!(rack instanceof RackTile)) {
               return null;
            } else {
               RackBlade b = ((RackTile)rack).at(id - 100);
               return b != null && !b.isSwitch() ? new RackMenu(player, b) : null;
            }
         } else {
            TileEntity tile = world.func_175625_s(new BlockPos(x, y, z));
            if (id == 22 && tile instanceof PairedDrive) {
               return new DiscMenu(player, tile, ((PairedDrive)tile).floppy);
            } else if (id == 21 && tile instanceof DiscMenu.Tray) {
               return new DiscMenu(player, tile);
            } else if (id == 5 && tile instanceof IndustrialMonitor) {
               return new MonitorMenu((IndustrialMonitor)tile, player);
            } else if (id >= 1 && id <= 4 && tile instanceof Rack rack) {
               int slot = id - 1;
               if (!(rack.getMountable(slot) instanceof IndustrialRackServer server)) {
                  if (!world.field_72995_K) {
                     return null;
                  }

                  server = new IndustrialRackServer(rack, slot, new ItemStack(IndustrialOC.BOARD));
               }

               HardwareMenu menu = new HardwareMenu(player, server.computer);
               menu.mounted = server;
               return menu;
            } else {
               return id == 0 && tile instanceof PoweredHardware ? new HardwareMenu(player, (PoweredHardware)tile) : null;
            }
         }
      }

      public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
         Object menu = this.getServerGuiElement(id, player, world, x, y, z);
         if (menu instanceof RackMenu) {
            return new RackScreen((RackMenu)menu);
         } else if (menu instanceof DiscMenu) {
            return new DiscScreen((DiscMenu)menu);
         } else if (menu instanceof MonitorMenu) {
            return new MonitorDiagnostics((MonitorMenu)menu);
         } else {
            return menu instanceof HardwareMenu ? new HardwareScreen((HardwareMenu)menu) : null;
         }
      }
   }
}
