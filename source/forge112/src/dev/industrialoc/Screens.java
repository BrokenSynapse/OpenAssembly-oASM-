package dev.industrialoc;

import net.minecraft.util.math.BlockPos;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.tileentity.TileEntity;

import java.util.Map.Entry;

final class Screens {
   static void configure(CaseWasm vm,IocClock clock) {
      if(clock.osMode<=0)return;
      TileEntity panel=output(vm);
      MonitorModes.configure(clock,panel,panel!=null && panel.func_145838_q()==IndustrialOC.CRT);
   }

   // Look up the selected VGA output, falling back to the first wired port.
   static TileEntity output(CaseWasm vm) {
      if(!(vm.hardware instanceof RackBlade blade)||blade.rack==null)return null;
      World world=blade.rack.func_145831_w();
      if(world==null||world.field_72995_K)return null;
      CaseWasm host=blade.vm;
      int target=host.desk==null?0:host.desk.location.getOrDefault(vm.taskId,host.desk.input);
      int first=Integer.MAX_VALUE;
      BlockPos panel=null;
      for(PatchLinks.Link link:PatchLinks.get(world).wires){
         PatchLinks.End src=link.a;
         if(link.b.bay!=-2||src.port>=0||src.bay!=blade.bay||!blade.id.equals(src.id)||!world.func_175667_e(link.b.pos))continue;
         int port=-src.port;
         if(port==target || port<first){panel=link.b.pos;first=port;}
         if(port==target)break;
      }
      return panel==null?null:world.func_175625_s(VgaCable.origin(world,panel));
   }

   static void save(CaseWasm var0, NBTTagCompound var1) {
      if (var0.desk != null) {
         var0.desk.save(var1);
      }

      HybridTasks.filterSave(var0, var1);
   }

   static void load(CaseWasm var0, NBTTagCompound var1) {
      if (var1.func_74764_b("MonitorTasks")) {
         var0.desk = MonitorDesk.load(var1);
      }
   }

   private static int select(RackBlade var0, BlockPos var1) {
      CaseWasm var2 = var0.vm;
      World var3 = var0.rack.func_145831_w();
      PatchLinks.Link var4 = VgaCable.link(var3, var1);
      if (var4 != null && var4.a.port < 0 && var2.diskBoot()) {
         int var5 = -var4.a.port;
         Backplane var6 = Backplane.of(var0);
         int var7 = 0;

         for (PatchLinks.Link var9 : PatchLinks.get(var3).wires) {
            PatchLinks.End var10 = var9.a;
            if (var9.b.bay == -2
               && var10.port < 0
               && var10.port >= -var6.video
               && var0.id.equals(var10.id)
               && var0.bay == var10.bay
               && var10.pos.equals(var4.a.pos)) {
               var7 |= 1 << -var10.port;
            }
         }

         if (Integer.bitCount(var7) < 2) {
            var2.desk = null;
            return 0;
         } else {
            if (var2.desk == null) {
               var2.desk = new MonitorDesk();
            }

            var2.desk.update(var7, var2.jobs.keySet(), var2.focused);
            return var5;
         }
      } else {
         return 0;
      }
   }

   static boolean input(CaseWasm var0, RackBlade var1, BlockPos var2) {
      if (!var0.active()) {
         return false;
      } else {
         int var3 = select(var1, var2);
         if (var3 == 0) {
            return true;
         } else {
            int var4 = var0.desk.selected(var3);
            if (var4 < 0) {
               return false;
            } else {
               var0.desk.input = var3;
               var0.desk.lastFocus = var0.focused = var4;
               return true;
            }
         }
      }
   }

   static boolean control(CaseWasm var0, int var1) {
      MonitorDesk var2 = var0.desk;
      if (var2 != null) {
         if (var1 < 130 || var1 > 135) {
            return false;
         } else if (var1 == 133) {
            return var0.taskControl(var1);
         } else {
            int var3 = var2.input;
            int var4;
            if (var1 == 132) {
               if (var2.location.getOrDefault(0, -1) != var3) {
                  return true;
               }

               var2.front.put(var3, 0);
               var4 = 0;
            } else if (var1 >= 134) {
               var4 = var2.move(var3, var1 == 134 ? 1 : -1);
            } else {
               var4 = var2.cycle(var3, var1 == 131 ? 1 : -1);
            }

            if (var4 >= 0) {
               var0.focused = var4;
            }

            var2.lastFocus = var0.focused;
            var0.focusChanged = true;
            return true;
         }
      } else {
         return var1 == 134 || var1 == 135 || var0.taskControl(var1);
      }
   }

   static NBTTagCompound image(CaseWasm var0, RackBlade var1, TileEntity var2) {
      int var3 = select(var1, var2.func_174877_v());
      var0.panelTask = var3 == 0 ? var0.focused : var0.desk.selected(var3);
      if (var0.panelTask < 0) {
         return null;
      } else {
         CaseWasm var4 = var0.jobs.getOrDefault(var0.panelTask, var0);
         NBTTagCompound var5 = var3 == 0 ? var0.scanout() : var4.localScanout();
         // A K9 launch forks a short-lived wrapper. Do not switch the
         // physical display to its empty text console during the handoff.
         if (var4 != var0 && var4.clientJob == null && var0.desktop()
            && var0.pendingLaunch != null && var0.pendingLaunch.task() == var4.taskId
            && (var5 == null || var5.func_74762_e("W") == 0)) return var0.localScanout();
         if (var5 != null && var4.desktop()) {
            NBTTagCompound view = var5.func_74775_l("GuiText");
            view.func_74757_a("K9", true);
            var5.func_74782_a("GuiText", view);
         }
         if (var5 != null && var4.diskCommitted.func_74767_n("GameInput")) {
            NBTTagCompound var6 = var5.func_74775_l("GuiText");
            var6.func_74757_a("GameInput", true);
            var6.func_74768_a("Ps2Inputs", Ps2.devices(var1));
            LiveScanout.bind(var4.diskWorker, var6);
            var5.func_74782_a("GuiText", var6);
         }

         return var5;
      }
   }

   static String text(CaseWasm var0) {
      if (var0.panelTask < 0) {
         return "Display ready\n\nCtrl+Up or Ctrl+Down moves a program here from another display.";
      } else {
         int var1 = var0.focused;

         String var2;
         try {
            var0.focused = var0.panelTask;
            var2 = var0.displayTerminal();
         } finally {
            var0.focused = var1;
         }

         return var2;
      }
   }

   static int[] colors(CaseWasm var0, boolean var1) {
      if (var0.panelTask < 0) {
         return new int[0];
      } else {
         int var2 = var0.focused;

         int[] var3;
         try {
            var0.focused = var0.panelTask;
            var3 = var0.cellColors(var1);
         } finally {
            var0.focused = var2;
         }

         return var3;
      }
   }
}
