package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;

final class BoardSettings {
   private static final String KEY = "OpenAssemblyBIOS";

   static void save(RackBlade var0) {
      if (!StorageLayout.compute(var0) && var0.hasBoard()) {
         CompoundTag var1 = new CompoundTag();
         var0.bios.save(var1);
         var0.bios.menu.cpu.save(var1);
         var1.putInt("Boot", var0.boot);
         var0.parts.getStackInSlot(0).addTagElement("OpenAssemblyBIOS", var1);
      }
   }

   static void inserted(RackBlade var0, int var1) {
      if (!StorageLayout.compute(var0)) {
         if ((var1 == 1 || var1 == 2) && !var0.parts.getStackInSlot(var1).isEmpty()) {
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
         CompoundTag var1 = var0.parts.getStackInSlot(0).getTagElement("OpenAssemblyBIOS");
         if (var1 == null) {
            var0.bios.menu.cpu.ratioB = var0.bios.ratio;
            save(var0);
         } else {
            boolean var2 = var0.bios.open;
            var0.bios.restoreDefaults();
            var0.bios.load(var1);
            var0.bios.menu.cpu.load(var1, var0.bios.ratio);
            var0.bios.open = var2;
            var0.boot = Bounds.clamp((long)var1.getInt("Boot"), 0, Math.max(0, var0.slots(19) - 1));
         }
      }
   }
}
