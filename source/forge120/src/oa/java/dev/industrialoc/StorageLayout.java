package dev.industrialoc;

import net.minecraft.world.item.ItemStack;

final class StorageLayout {
   static boolean compute(RackBlade var0) {
      return var0.module != null && !var0.module.isEmpty() && "Tiamat VB16 GEB".equals(HardwareItems.spec(var0.module.getItem(), "Embedded Board"));
   }

   static int gpuSlot(int var0) {
      return var0 < 8 ? 11 + var0 : 47 + var0 - 8;
   }

   static boolean gpuBank(int var0) {
      return var0 >= 11 && var0 < 19 || var0 >= 47 && var0 < 55;
   }

   static boolean visible(RackBlade var0, int var1) {
      return compute(var0)
         ? gpuBank(var1) || !var0.parts.getStackInSlot(var1).isEmpty()
         : var1 == 0 || bay(var1) >= 0 || var1 - group(var1) < var0.layoutSlots(group(var1));
   }

   static int computeSlots(int var0) {
      return var0 != 11 && var0 != 47 ? 0 : 8;
   }

   static int populated(RackBlade var0) {
      int var1 = 0;

      for (int var2 = 0; var2 < 16; var2++) {
         if (var0.parts.getStackInSlot(gpuSlot(var2)).getItem() instanceof GraphicsCard) {
            var1++;
         }
      }

      return var1;
   }

   static boolean recovery(RackBlade var0) {
      for (int var1 = 0; var1 < 63; var1++) {
         ItemStack var2 = var0.parts.getStackInSlot(var1);
         if (!var2.isEmpty() && (!gpuBank(var1) || !(var2.getItem() instanceof GraphicsCard))) {
            return true;
         }
      }

      return false;
   }

   static int slot(int var0) {
      return var0 < 16 ? 19 + var0 : 47 + var0 - 16;
   }

   static int bay(int var0) {
      return var0 >= 47 ? 16 + var0 - 47 : (var0 >= 19 && var0 < 35 ? var0 - 19 : -1);
   }

   static boolean large(RackBlade var0) {
      return "32".equals(HardwareItems.spec(var0.module.getItem(), "Drive Bays"));
   }

   static int group(int var0) {
      return var0 >= 47 ? 47 : (var0 >= 45 ? 45 : (var0 >= 43 ? 43 : (var0 >= 35 ? 35 : (var0 >= 19 ? 19 : (var0 >= 11 ? 11 : (var0 >= 3 ? 3 : 1))))));
   }

   static int inputGroup(int var0) {
      return var0 == 47 ? 19 : var0;
   }

   static int x(int var0, int var1, RackBlade var2) {
      return compute(var2) && var1 >= 47 && var1 < 55 ? 91 + 18 * (var1 - 47) : x(var0, var1);
   }

   static int y(int var0, int var1, RackBlade var2) {
      return compute(var2) && var1 >= 47 && var1 < 55 ? 94 : y(var0, var1);
   }

   static int x(int var0, int var1) {
      int var2 = bay(var1);
      return var2 < 0 ? var0 + 28 : 172 + 18 * (var2 % 8);
   }

   static int y(int var0, int var1) {
      int var2 = bay(var1);
      return var2 < 0 ? var0 : 159 + 18 * (var2 / 8);
   }

   static int exposed(RackBlade var0) {
      return large(var0) ? 16 : 0;
   }

   static boolean removable(boolean var0, RackBlade var1, int var2) {
      if (var0 && var2 == 0 && large(var1)) {
         for (int var3 = 47; var3 < 63; var3++) {
            if (!var1.parts.getStackInSlot(var3).isEmpty()) {
               return false;
            }
         }
      }

      return var0;
   }

   static ItemStack disk(RackBlade var0, int var1) {
      return var1 >= 0 && var1 < var0.slots(19) ? var0.parts.getStackInSlot(slot(var1)) : ItemStack.EMPTY;
   }

   static int power(int var0, RackBlade var1) {
      long var2 = var0;

      for (int var4 = 16; var4 < var1.slots(19); var4++) {
         if (!disk(var1, var4).isEmpty()) {
            var2 += 4L;
         }
      }

      return (int)Math.min(2147483647L, var2);
   }

   static String label(RackBlade var0) {
      if (compute(var0)) {
         return "QSFP 100G  /  " + populated(var0) + " of 16 GPUs";
      } else {
         int var1 = var0.slots(19);
         int var2 = (int)HardwareItems.number(var0.module.getItem(), "Drive Bays", var1);
         return "Storage  " + var1 + "/" + var2 + " usable";
      }
   }
}
