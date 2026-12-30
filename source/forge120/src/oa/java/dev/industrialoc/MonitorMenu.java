package dev.industrialoc;

import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerListener;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import li.cil.oc.api.machine.Machine;
import li.cil.oc.api.network.Node;

final class MonitorMenu extends ComputerMenus {
   static final int GUI = 5;
   static final int NEXT = 0;
   static final int FIRMWARE = 1;
   static final int POWER = 2;
   static final int COUNT = 0;
   static final int X = 1;
   static final int Y = 2;
   static final int Z = 3;
   static final int MODE = 4;
   static final int RUNNING = 5;
   static final int ISSUED = 6;
   static final int COMPLETED = 7;
   static final int RESULT = 8;
   static final int RESTORES = 9;
   private final int[] fields = new int[10];
   private final IndustrialMonitor panel;
   private final Player viewer;
   private IndustrialCase target;
   private int refresh;

   MonitorMenu(int window,IndustrialMonitor panel, Player viewer) {
      super(window,viewer);
      this.panel = panel;
      this.viewer = viewer;
   }

   int value(int id) {
      return this.fields[id];
   }

   private List<IndustrialCase> connected() {
      List<IndustrialCase> cases = new ArrayList<>();
      IndustrialMonitor origin = this.panel.originMonitor();
      if (origin != null && origin.node() != null && origin.node().network() != null) {
         for (Node node : origin.node().reachableNodes()) {
            if (node.host() instanceof Machine) {
               Machine machine = (Machine)node.host();
               if (machine.host() instanceof IndustrialCase && machine.canInteract(this.viewer.getName().getString())) {
                  IndustrialCase computer = (IndustrialCase)machine.host();
                  if (computer.getLevel() == this.panel.getLevel()
                     && !computer.isRemoved()
                     && this.panel.getLevel().hasChunkAt(computer.getBlockPos())
                     && this.panel.getLevel().getBlockEntity(computer.getBlockPos()) == computer) {
                     cases.add(computer);
                  }
               }
            }
         }

         cases.sort(Comparator.comparing(BlockEntity::getBlockPos));
         return cases;
      } else {
         return cases;
      }
   }

   public boolean stillValid(Player player) {
      return player.level() == this.panel.getLevel()
         && !this.panel.isRemoved()
         && player.level().getBlockEntity(this.panel.getBlockPos()) == this.panel
         && player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(this.panel.getBlockPos())) <= 64.0;
   }

   public boolean clickMenuButton(Player player, int action) {
      if (player == this.viewer && this.stillValid(player)) {
         List<IndustrialCase> cases = this.connected();
         int index = cases.indexOf(this.target);
         if (index < 0) {
            return false;
         } else {
            if (action == 0) {
               this.target = cases.get((index + 1) % cases.size());
            } else if (action == 1 && !this.target.running() && this.target.tier() == 4) {
               this.target.wasm.select();
               this.target.setChanged();
            } else {
               if (action != 2) {
                  return false;
               }

               player.displayClientMessage(Component.literal(this.target.toggle()), true);
            }

            this.refresh = 0;
            this.broadcastChanges();
            return true;
         }
      } else {
         return false;
      }
   }

   public void broadcastChanges() {
      super.broadcastChanges();
      if (!this.panel.getLevel().isClientSide && this.refresh-- <= 0) {
         this.refresh = 4;
         List<IndustrialCase> cases = this.connected();
         if (!cases.contains(this.target)) {
            this.target = cases.size() == 0 ? null : cases.get(0);
         }

         int[] next = new int[this.fields.length];
         next[0] = cases.size();
         if (this.target != null) {
            next[1] = this.target.getBlockPos().getX();
            next[2] = this.target.getBlockPos().getY();
            next[3] = this.target.getBlockPos().getZ();
            next[4] = this.target.wasm.selected() ? (this.target.wasm.smp() ? 2 : 1) : 0;
            next[5] = this.target.statusBits();
            this.target.wasm.monitorReadings(next);
         }

         for (int i = 0; i < this.fields.length; i++) {
            if (this.fields[i] != next[i]) {
               this.fields[i] = next[i];

               if(!owner.level().isClientSide){
                  updateSlot(i * 2, next[i] & 65535);
                  updateSlot(i * 2 + 1, next[i] >>> 16);
               }
            }
         }
      }
   }

   public void setData(int id, int value) {
      int i = id >>> 1;
      if (i < this.fields.length) {
         int shift = (id & 1) * 16;
         this.fields[i] = this.fields[i] & ~(65535 << shift) | (value & 65535) << shift;
      }
   }
}
