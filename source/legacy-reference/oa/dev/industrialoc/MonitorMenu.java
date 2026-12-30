package dev.industrialoc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import li.cil.oc.api.machine.Machine;
import li.cil.oc.api.network.Node;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextComponentString;

final class MonitorMenu extends Container {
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
   private final EntityPlayer viewer;
   private IndustrialCase target;
   private int refresh;

   MonitorMenu(IndustrialMonitor panel, EntityPlayer viewer) {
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
               if (machine.host() instanceof IndustrialCase && machine.canInteract(this.viewer.func_70005_c_())) {
                  IndustrialCase computer = (IndustrialCase)machine.host();
                  if (computer.func_145831_w() == this.panel.func_145831_w()
                     && !computer.func_145837_r()
                     && this.panel.func_145831_w().func_175667_e(computer.func_174877_v())
                     && this.panel.func_145831_w().func_175625_s(computer.func_174877_v()) == computer) {
                     cases.add(computer);
                  }
               }
            }
         }

         cases.sort(Comparator.comparing(TileEntity::func_174877_v));
         return cases;
      } else {
         return cases;
      }
   }

   public boolean func_75145_c(EntityPlayer player) {
      return player.field_70170_p == this.panel.func_145831_w()
         && !this.panel.func_145837_r()
         && player.field_70170_p.func_175625_s(this.panel.func_174877_v()) == this.panel
         && player.func_174831_c(this.panel.func_174877_v()) <= 64.0;
   }

   public boolean func_75140_a(EntityPlayer player, int action) {
      if (player == this.viewer && this.func_75145_c(player)) {
         List<IndustrialCase> cases = this.connected();
         int index = cases.indexOf(this.target);
         if (index < 0) {
            return false;
         } else {
            if (action == 0) {
               this.target = cases.get((index + 1) % cases.size());
            } else if (action == 1 && !this.target.running() && this.target.tier() == 4) {
               this.target.wasm.select();
               this.target.func_70296_d();
            } else {
               if (action != 2) {
                  return false;
               }

               player.func_146105_b(new TextComponentString(this.target.toggle()), true);
            }

            this.refresh = 0;
            this.func_75142_b();
            return true;
         }
      } else {
         return false;
      }
   }

   public void func_75142_b() {
      super.func_75142_b();
      if (!this.panel.func_145831_w().field_72995_K && this.refresh-- <= 0) {
         this.refresh = 4;
         List<IndustrialCase> cases = this.connected();
         if (!cases.contains(this.target)) {
            this.target = cases.size() == 0 ? null : cases.get(0);
         }

         int[] next = new int[this.fields.length];
         next[0] = cases.size();
         if (this.target != null) {
            next[1] = this.target.func_174877_v().func_177958_n();
            next[2] = this.target.func_174877_v().func_177956_o();
            next[3] = this.target.func_174877_v().func_177952_p();
            next[4] = this.target.wasm.selected() ? (this.target.wasm.smp() ? 2 : 1) : 0;
            next[5] = this.target.statusBits();
            this.target.wasm.monitorReadings(next);
         }

         for (int i = 0; i < this.fields.length; i++) {
            if (this.fields[i] != next[i]) {
               this.fields[i] = next[i];

               for (IContainerListener listener : this.field_75149_d) {
                  listener.func_71112_a(this, i * 2, next[i] & 65535);
                  listener.func_71112_a(this, i * 2 + 1, next[i] >>> 16);
               }
            }
         }
      }
   }

   public void func_75137_b(int id, int value) {
      int i = id >>> 1;
      if (i < this.fields.length) {
         int shift = (id & 1) * 16;
         this.fields[i] = this.fields[i] & ~(65535 << shift) | (value & 65535) << shift;
      }
   }
}
