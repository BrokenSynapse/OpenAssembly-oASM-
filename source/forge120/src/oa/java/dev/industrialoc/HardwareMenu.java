package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerListener;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.SlotItemHandler;

import java.util.Objects;
import li.cil.oc.api.internal.Rack;

final class HardwareMenu extends ComputerMenus {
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

   HardwareMenu(int window,Player player, final PoweredHardware hardware) {
      super(window,player);
      this.hardware = hardware;
      if (this.computer()) {
         ((IndustrialCase)hardware).recoverLegacyParts(player);
      }

      for (int i = 0; i < hardware.inventory().getSlots(); i++) {
         final int slot = i;
         this.addSlot(
            new SlotItemHandler(hardware.inventory(), slot, this.x(slot), this.y(slot)) {
               {
                  Objects.requireNonNull(HardwareMenu.this);
               }

               public int getMaxStackSize(ItemStack stack) {
                  return 1;
               }

               public boolean isActive() {
                  return HardwareMenu.this.enabled(slot);
               }

               public boolean mayPlace(ItemStack stack) {
                  return (HardwareMenu.this.mounted == null || slot != 0) && hardware.accepts(slot, stack);
               }

               public boolean mayPickup(Player player) {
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
            this.addSlot(new Slot(player.getInventory(), column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
         }
      }

      for (int i = 0; i < 9; i++) {
         this.addSlot(new Slot(player.getInventory(), i, 8 + i * 18, 142));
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

   public boolean clickMenuButton(Player player, int button) {
      if (!this.computer() || !this.stillValid(player)) {
         return false;
      } else if (button == 1) {
         IndustrialCase computer = (IndustrialCase)this.hardware;
         if (!computer.machine().canInteract(player.getName().getString())) {
            return false;
         } else {
            computer.resetSetup();
            player.displayClientMessage(Component.literal("CMOS cleared. BIOS defaults restored."), true);
            return true;
         }
      } else if (button != 0) {
         return false;
      } else {
         player.displayClientMessage(Component.literal(((IndustrialCase)this.hardware).toggle()), true);
         return true;
      }
   }

   public void broadcastChanges() {
      super.broadcastChanges();
      int now = this.computer() ? ((IndustrialCase)this.hardware).statusBits() : 0;
      if (now != this.status) {
         this.status = now;

         if(!owner.level().isClientSide){
            updateSlot(0, this.status);
         }
      }
   }

   public void setData(int id, int value) {
      if (id == 0) {
         this.status = value;
      }
   }

   public ItemStack quickMoveStack(Player player, int index) {
      return ItemStack.EMPTY;
   }

   public boolean stillValid(Player player) {
      if (this.mounted != null) {
         return this.mounted.accessible(player);
      } else {
         BlockPos pos = this.hardware.getBlockPos();
         return player.level().hasChunkAt(pos)
            && player.level().getBlockEntity(pos) == this.hardware
            && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
      }
   }

   static final class Handler {
      public ComputerMenus getServerGuiElement(int window,int id, Player player, Level world, int x, int y, int z) {
         if (id >= 70 && id <= 72) {
            return WideSlot.menu(window,id, player, world, x, y, z);
         } else if (id >= 200 && id < 232) {
            BlockPos panel = new BlockPos(x, y, z);
            if (IndustrialOC.panelBlock(world.getBlockState(panel).getBlock()) != IndustrialOC.MONITOR) {
               return null;
            } else {
               RackTile rack = RackTile.linked(world, panel);
               RackBlade blade = rack == null ? null : rack.at(id - 200);
               return blade != null && !blade.isSwitch() ? new RackMenu(window,player, blade, panel) : null;
            }
         } else if (id >= 100 && id < 132) {
            BlockEntity rack = world.getBlockEntity(new BlockPos(x, y, z));
            if (!(rack instanceof RackTile)) {
               return null;
            } else {
               RackBlade b = ((RackTile)rack).at(id - 100);
               return b != null && !b.isSwitch() ? new RackMenu(window,player, b) : null;
            }
         } else {
            BlockEntity tile = world.getBlockEntity(new BlockPos(x, y, z));
            if (id == 22 && tile instanceof PairedDrive) {
               return new DiscMenu(window,player, tile, ((PairedDrive)tile).floppy);
            } else if (id == 21 && tile instanceof DiscMenu.Tray) {
               return new DiscMenu(window,player, tile);
            } else if (id == 5 && tile instanceof IndustrialMonitor) {
               return new MonitorMenu(window,(IndustrialMonitor)tile, player);
            } else if (id >= 1 && id <= 4 && tile instanceof Rack rack) {
               int slot = id - 1;
               IndustrialRackServer server=rack.getMountable(slot) instanceof IndustrialRackServer mounted?mounted:null;
               if (server==null) {
                  if (!world.isClientSide) {
                     return null;
                  }

                  server = new IndustrialRackServer(rack, slot, new ItemStack(IndustrialOC.BOARD));
               }

               HardwareMenu menu = new HardwareMenu(window,player, server.computer);
               menu.mounted = server;
               return menu;
            } else {
               return id == 0 && tile instanceof PoweredHardware ? new HardwareMenu(window,player, (PoweredHardware)tile) : null;
            }
         }
      }

   }
}
