package dev.industrialoc;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

final class Numa {
   static String summary(RackBlade var0) {
      String var1 = HardwareItems.displayName(var0.parts.getStackInSlot(0));
      if (var0.parts.getStackInSlot(2).func_190926_b()) {
         return var1 + "   |   Single socket active";
      } else {
         int[] var2 = banks(var0.parts, var0);
         return var1 + "   |   NUMA   A: " + var2[0] + " KiB   B: " + var2[1] + " KiB";
      }
   }

   static String nativeError(ItemStackHandler var0, BiosSetup.Field var1) {
      return var1 == BiosSetup.Field.EEPROM ? check(var0, null) : null;
   }

   static String rackError(RackBios var0, BiosSetup.Field var1) {
      if (var1 == BiosSetup.Field.RAID && !Ports.raid(var0.blade)) {
         return "Install a Vault RAID controller.";
      } else {
         if ((var1 == BiosSetup.Field.DISK || var1 == BiosSetup.Field.OPTICAL) && NetBoot.selected(var0.blade)) {
            if (NetBoot.drive(var0.blade).func_190926_b()) {
               return "QSFP disk offline or busy. Press N to choose a disk.";
            }
         } else if (var1 == BiosSetup.Field.DISK) {
            String var2 = Ports.bootError(var0.blade);
            if (var2 != null) {
               return var2;
            }
         }

         return var1 != BiosSetup.Field.DISK && var1 != BiosSetup.Field.OPTICAL && var1 != BiosSetup.Field.EEPROM ? null : var0.menu.post.check(var0, var1);
      }
   }

   static String check(ItemStackHandler var0, RackBlade var1) {
      if (var0.getStackInSlot(2).func_190926_b()) {
         return null;
      } else if (var0.getStackInSlot(1).func_190926_b()) {
         return "POST: Install CPU A first.";
      } else {
         int[] var2 = banks(var0, var1);
         if (var2[0] == 0) {
            return "POST: CPU A needs local RAM. Populate the first DIMM bank.";
         } else {
            return var2[1] == 0 ? "POST: CPU B needs local RAM. Populate the second DIMM bank." : null;
         }
      }
   }

   static int addressable(RackBlade blade) {
      int[] nodes = banks(blade.parts, blade);
      return nodes[0] + nodes[1];
   }

   // The dual-socket bridges provide their own addressing for enabled DIMMs.
   // On conventional boards the catalog maximum covers all supported sockets.
   static int socketKiB(int installed, int maximum, int sockets, boolean bridge) {
      return bridge || maximum <= 0 ? installed : Math.min(installed, maximum / Math.max(1, sockets));
   }

   private static int[] banks(ItemStackHandler var0, RackBlade var1) {
      int[] var2 = new int[2];
      int var3 = var1 == null ? 4 : var1.slots(3) + var1.slots(35);
      int var4 = var1 != null && var1.catalogBoard() ? var1.dimmBankSize() : (var3 + 1) / 2;

      for (int var5 = 0; var5 < var3; var5++) {
         int var6 = var1 == null ? (var5 < 2 ? 3 + var5 : 15 + var5) : (var5 < 8 ? 3 + var5 : 27 + var5);
         ItemStack var7 = var0.getStackInSlot(var6);
         if (!var7.func_190926_b() && (var1 == null || var1.slotEnabled(var6))) {
            int var8 = HardwareItems.kibibytes(var7.func_77973_b(), "Capacity");
            var2[var5 < var4 ? 0 : 1] = var2[var5 < var4 ? 0 : 1]
               + (var8 > 0 ? var8 : (var7.func_77973_b() == IndustrialOC.BUFFERED ? 8192 : (var7.func_77973_b() == IndustrialOC.RAM_PLUS ? 4096 : 2048)));
         }
      }

      if (var1 != null && var1.catalogBoard()) {
         for (int var9 = 0; var9 < 2; var9++) {
            ItemStack var10 = var0.getStackInSlot(1 + var9);
            if (var10.func_190926_b()) {
               var2[var9] = 0;
            } else {
               int var11 = HardwareItems.kibibytes(
                  var10.func_77973_b(), "Memory Maximum (Across Maximum Supported CPUs. Divide this by how many CPUs are present)"
               );
               var2[var9] = socketKiB(var2[var9], var11, (int)HardwareItems.number(var10.func_77973_b(), "CPU Slots", 1.0), var1.overrideCpuLimits());
            }
         }
      }

      return var2;
   }

   static double factor(int var0, int var1) {
      double var2 = 0.125 + 0.75 * Math.abs(var0 - var1) / (2.0 * Math.max(1, var0 + var1));
      return 1.0 / (1.0 + 0.25 * var2 * 0.6);
   }

   static void adjust(IocClock var0, ItemStackHandler var1, RackBlade var2) {
      boolean var3 = !var1.getStackInSlot(2).func_190926_b();
      int[] var4 = banks(var1, var2);
      if (var2 != null && var2.catalogBoard()) {
         RackBios var5 = var2.bios;
         ComponentTuning var6 = var5.menu.cpu.components;
         int var7 = ComponentTuning.memory(var5, var6.dram, var6.cas).cl();
         double var8 = var5.actualMemoryRate();
         if (var8 > 0.0 && var7 > 0) {
            var0.dramProfile = new int[]{
               (int)Math.round(ComponentTuning.bandwidth(var2, 1)),
               var3 ? (int)Math.round(ComponentTuning.bandwidth(var2, 2)) : 0,
               var4[0],
               var3 ? var4[1] : 0,
               30 + (int)Math.round(1000.0 * var7 / var8)
            };
         }
      }

      if (var3) {
         double var10 = factor(var4[0], var4[1]);
         var0.a = Math.max(1L, Math.round(var0.a * var10));
         var0.b = Math.max(1L, Math.round(var0.b * var10));
      }
   }
}
