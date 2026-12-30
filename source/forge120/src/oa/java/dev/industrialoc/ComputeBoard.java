package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map.Entry;

final class ComputeBoard {
   static boolean accepts(RackBlade var0, int var1, ItemStack var2) {
      return !var0.computeOn && StorageLayout.gpuBank(var1) && !var2.isEmpty() && var2.getItem() instanceof GraphicsCard;
   }

   static boolean removable(RackBlade var0, int var1) {
      return !var0.computeOn && !var0.parts.getStackInSlot(var1).isEmpty();
   }

   static int draw(RackBlade var0) {
      return 16 + 16 * StorageLayout.populated(var0);
   }

   static int load(RackBlade var0) {
      return var0.computeOn ? draw(var0) : 0;
   }

   static String power(RackBlade var0) {
      if (var0.computeOn) {
         var0.computeOn = false;
         var0.markChanged();
         return "VB16 offline";
      } else if (StorageLayout.recovery(var0)) {
         return "Remove old non-GPU components first";
      } else {
         int var1 = StorageLayout.populated(var0);
         if (var1 == 0) {
            return "Install at least one GPU";
         } else if (var0.rack.stored < (long)var0.rack.demand() + draw(var0)) {
            return "Insufficient rack power";
         } else {
            var0.computeOn = true;
            var0.markChanged();
            return "VB16 online / " + var1 + " GPU" + (var1 == 1 ? "" : "s") + " / QSFP";
         }
      }
   }

   static void tick(RackBlade var0) {
      if (var0.computeOn && !var0.rack.powered) {
         var0.computeOn = false;
         var0.markChanged();
      }
   }

   static void restore(RackBlade var0) {
      if (StorageLayout.compute(var0)) {
         var0.bios.open = false;
         if (var0.vm.active()) {
            var0.vm.power();
         }

         CompoundTag var1 = var0.module.getTagElement("Chassis");
         var0.computeOn = var1 != null && var1.getBoolean("VB16Online") && !StorageLayout.recovery(var0) && StorageLayout.populated(var0) > 0;
      }
   }

   static ItemStack save(ItemStack var0, RackBlade var1) {
      if (StorageLayout.compute(var1)) {
         var0.getOrCreateTagElement("Chassis").putBoolean("VB16Online", var1.computeOn);
      }

      return var0;
   }

   static int active(int var0, RackBlade var1) {
      return StorageLayout.compute(var1) ? (var1.computeOn ? 1 : 0) : var0;
   }

   static void buttons(RackBlade var0, List<?> var1) {
      if (StorageLayout.compute(var0) && var1.size() > 1) {
         var1.subList(1, var1.size()).clear();
      }
   }

   static void sync(RackBlade var0, int var1, int var2) {
      if (var1 == 5 && StorageLayout.compute(var0)) {
         var0.computeOn = var2 == 1;
      }
   }

   static String line(RackMenu var0, int var1) {
      RackBlade var2 = var0.blade;
      if (var1 == 7) {
         return var0.shownRF + " RF / " + var0.shownDemand + " RF/t";
      } else if (var1 == 0) {
         return "4U  /  Tiamat VB16 GEB  /  " + (var2.computeOn ? "ON" : "OFF");
      } else if (var1 == 1) {
         return StorageLayout.recovery(var2) ? "" : "Fixed board   /   Rack power   /   Headless";
      } else if (var1 == 2) {
         return StorageLayout.recovery(var2) ? "" : "Connect QSFP to a host for shader compute.";
      } else if (var1 == 3) {
         return "GPU 1-8";
      } else if (var1 == 4) {
         return "GPU 9-16";
      } else if (var1 == 5) {
         return StorageLayout.recovery(var2) ? "Remove old parts before powering on" : StorageLayout.label(var2);
      } else {
         return "Inventory";
      }
   }

   static ComputeBoard.Pool pool(RackBlade var0) {
      int var1 = 0;
      long var2 = 0L;
      long var4 = 0L;
      long var6 = 0L;

      for (Entry var9 : NetBoot.peers(var0).entrySet()) {
         RackBlade var10 = (RackBlade)var9.getKey();
         if (var10.computeOn && StorageLayout.compute(var10)) {
            int var11 = 1;

            for (RackBlade var13 : NetBoot.peers(var10).keySet()) {
               if (var13 != var0 && !StorageLayout.compute(var13) && var13.vm.active()) {
                  var11++;
               }
            }

            long var22 = 0L;
            long var14 = 0L;
            long var16 = 0L;

            for (int var18 = 0; var18 < 16; var18++) {
               ItemStack var19 = var10.parts.getStackInSlot(StorageLayout.gpuSlot(var18));
               if (var19.getItem() instanceof GraphicsCard var20) {
                  ShaderEngine var23 = new ShaderEngine(var20.vram, 100.0, 100.0, 1, var20.linkLimit, var20.additionalPercent, var20.bandwidth);
                  var1++;
                  var22 += var23.peak;
                  var14 += var23.traceRate;
                  var16 += var20.bandwidth;
               }
            }

            var2 += var22 / var11;
            var4 += var14 / var11;
            var6 += Math.min(((Integer)var9.getValue()).intValue() * 6250L, var16 / var11);
         }
      }

      return var1 == 0 ? null : new ComputeBoard.Pool(var1, var2, var4, var6);
   }

   static void configure(IocClock var0, RackBlade var1) {
      var0.remote = pool(var1);
      if (var0.remote != null) {
         var0.gpuReport = (var0.gpuReport == null ? "Local" : var0.gpuReport) + " + VB16 QSFP (" + var0.remote.cards + " GPUs)";
      }
   }

   static void attach(PixelGpu var0, IocClock var1) {
      if (var1.remote != null && var0 != null && var0.shader != null) {
         var0.shader.attach(var1.remote);
      }
   }

   record Pool(int cards, long peak, long trace, long bytes) {
   }
}
