package dev.industrialoc;

import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

final class StorageTags {
   static NBTTagCompound view(ItemStack var0) {
      NBTTagCompound var1 = var0.func_77978_p();
      if (var1 == null) {
         return null;
      } else {
         NBTTagCompound var2 = new NBTTagCompound();

         for (String var4 : var1.func_150296_c()) {
            if (!var4.equals("IndustrialBlockData") && !var4.startsWith("IndustrialSystemPartition")) {
               if (var4.equals("OpenAssemblyRaid0")) {
                  NBTTagCompound var5 = StripedDrive.member(var0);
                  if (var5 != null) {
                     NBTTagCompound var6 = new NBTTagCompound();

                     for (String var8 : var5.func_150296_c()) {
                        if (!var8.equals("Stripes")) {
                           var6.func_74782_a(var8, var5.func_74781_a(var8));
                        }
                     }

                     var2.func_74782_a(var4, var6);
                  }
               } else {
                  var2.func_74782_a(var4, var1.func_74781_a(var4));
               }
            }
         }

         return var2;
      }
   }

   static void describe(ItemStack var0, List<String> var1) {
      if (var0.func_77973_b() instanceof BootDrive) {
         NBTTagCompound var2 = StripedDrive.member(var0);
         if (var2 != null) {
            var1.add("RAID 0 member " + (var2.func_74762_e("Index") + 1) + " / " + StripedDrive.width(var2));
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
