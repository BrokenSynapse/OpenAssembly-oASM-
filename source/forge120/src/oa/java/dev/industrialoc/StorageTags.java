package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.List;

final class StorageTags {
   static CompoundTag view(ItemStack var0) {
      CompoundTag var1 = var0.getTag();
      if (var1 == null) {
         return null;
      } else {
         CompoundTag var2 = new CompoundTag();

         for (String var4 : var1.getAllKeys()) {
            if (!var4.equals("IndustrialBlockData") && !var4.startsWith("IndustrialSystemPartition")) {
               if (var4.equals("OpenAssemblyRaid0")) {
                  CompoundTag var5 = StripedDrive.member(var0);
                  if (var5 != null) {
                     CompoundTag var6 = new CompoundTag();

                     for (String var8 : var5.getAllKeys()) {
                        if (!var8.equals("Stripes")) {
                           var6.put(var8, var5.get(var8));
                        }
                     }

                     var2.put(var4, var6);
                  }
               } else {
                  var2.put(var4, var1.get(var4));
               }
            }
         }

         return var2;
      }
   }

   static void describe(ItemStack var0, List<String> var1) {
      if (var0.getItem() instanceof BootDrive) {
         CompoundTag var2 = StripedDrive.member(var0);
         if (var2 != null) {
            var1.add("RAID 0 member " + (var2.getInt("Index") + 1) + " / " + StripedDrive.width(var2));
         }

         if (StripedDrive.cacheDisk(var0)) {
            var1.add("Assigned read cache (Vault R16i)");
         }

         int var3 = NetBoot.partitionCount(var0);
         if (var3 != 0) {
            var1.add("QSFP pool / " + Math.abs(var3) + " boot disk" + (Math.abs(var3) > 1 ? "s" : "") + (var3 < 0 ? " (offline)" : ""));
         }
      }
   }
}
