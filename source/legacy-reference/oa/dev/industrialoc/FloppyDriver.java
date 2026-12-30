package dev.industrialoc;

import li.cil.oc.api.Driver;
import li.cil.oc.api.driver.DriverItem;
import li.cil.oc.api.fs.FileSystem;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.ManagedEnvironment;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

final class FloppyDriver implements DriverItem {
   static void install() {
      Driver.add(new FloppyDriver());
   }

   public boolean worksWith(ItemStack var1) {
      return var1 != null && var1.func_77973_b() instanceof FloppyMedia;
   }

   public int tier(ItemStack var1) {
      return 0;
   }

   public String slot(ItemStack var1) {
      return "floppy";
   }

   public NBTTagCompound dataTag(ItemStack var1) {
      return var1.func_190925_c("oc:data");
   }

   public ManagedEnvironment createEnvironment(ItemStack var1, EnvironmentHost var2) {
      if (var2 != null && var2.world() != null && var2.world().field_72995_K) {
         return null;
      } else {
         int var3 = ((FloppyMedia)var1.func_77973_b()).format;
         FileSystem var4 = li.cil.oc.api.FileSystem.fromSaveDirectory(FloppyMedia.identity(var1).toString(), FloppyMedia.KIB[var3] * 1024L);
         if (var4 == null) {
            return null;
         } else {
            if (FloppyMedia.locked(var1)) {
               var4 = li.cil.oc.api.FileSystem.asReadOnly(var4);
            }

            return li.cil.oc.api.FileSystem.asManagedEnvironment(var4, FloppyMedia.SIZE[var3] + " in floppy", var2, null);
         }
      }
   }
}
