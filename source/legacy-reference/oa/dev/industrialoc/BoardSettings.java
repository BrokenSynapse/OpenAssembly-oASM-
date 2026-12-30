package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;

final class BoardSettings {
   private static final String KEY = "OpenAssemblyBIOS";

   static void save(RackBlade var0) {
      if (!StorageLayout.compute(var0) && var0.hasBoard()) {
         NBTTagCompound var1 = new NBTTagCompound();
         var0.bios.save(var1);
         var0.bios.menu.cpu.save(var1);
         var1.func_74768_a("Boot", var0.boot);
         var0.parts.getStackInSlot(0).func_77983_a("OpenAssemblyBIOS", var1);
      }
   }

   static void inserted(RackBlade var0, int var1) {
      if (!StorageLayout.compute(var0)) {
         if ((var1 == 1 || var1 == 2) && !var0.parts.getStackInSlot(var1).func_190926_b()) {
            ComponentTuning.imcBin(var0.parts.getStackInSlot(var1));
         }

         if (var1 == 0) {
            var0.bios.restoreDefaults();
            if (var0.hasBoard()) {
               restore(var0);
            }
         }
      }
   }

   static void restore(RackBlade var0) {
      if (!StorageLayout.compute(var0) && var0.hasBoard()) {
         NBTTagCompound var1 = var0.parts.getStackInSlot(0).func_179543_a("OpenAssemblyBIOS");
         if (var1 == null) {
            var0.bios.menu.cpu.ratioB = var0.bios.ratio;
            save(var0);
         } else {
            boolean var2 = var0.bios.open;
            var0.bios.restoreDefaults();
            var0.bios.load(var1);
            var0.bios.menu.cpu.load(var1, var0.bios.ratio);
            var0.bios.open = var2;
            var0.boot = Math.clamp((long)var1.func_74762_e("Boot"), 0, Math.max(0, var0.slots(19) - 1));
         }
      }
   }
}
