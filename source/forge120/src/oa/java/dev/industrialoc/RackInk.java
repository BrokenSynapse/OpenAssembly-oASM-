package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;

import java.util.Arrays;

final class RackInk {
   static String caret(String var0, String var1, int var2, CompoundTag var3) {
      int[] var4 = var3.getIntArray("CellFG");
      int[] var5 = var3.getIntArray("CellBG");
      return var2 >= 0 && var2 < var4.length && var2 < var5.length && var4[var2] == 0 && var5[var2] == 16777215 ? var1 : var0;
   }

   private static boolean visible(String var0, String var1, int[] var2, int[] var3) {
      return "Guest".equals(var0) && !var1.isEmpty() && var2.length == var3.length && (var2.length == 2000 || var2.length == 4320);
   }

   static String key(String var0, String var1, String var2, int[] var3, int[] var4) {
      return visible(var1, var2, var3, var4) ? var0 + "\n" + Arrays.hashCode(var3) + ":" + Arrays.hashCode(var4) : var0;
   }

   static void send(CompoundTag var0, String var1, String var2, int[] var3, int[] var4) {
      if (visible(var1, var2, var3, var4)) {
         int var5 = var3.length == 2000 ? 80 : 120;
         String[] var6 = var2.split("\n", -1);
         int var7 = Math.max(0, var6.length - 25);

         while (var7 < var6.length && var6[var7].isEmpty()) {
            var7++;
         }

         int var8 = Math.min(var6.length, var5 == 80 ? 25 : 36) - var7;
         if (var8 > 0) {
            int[] var9 = new int[var8 * 160];

            for (int var10 = 0; var10 < var8; var10++) {
               int var11 = (var10 + var7) * var5;
               System.arraycopy(var3, var11, var9, var10 * 160, 80);
               System.arraycopy(var4, var11, var9, var10 * 160 + 80, 80);
            }

            var0.putIntArray("RackInk", var9);
         }
      }
   }

   static long color(CompoundTag var0, int var1, int var2) {
      if (!var0.contains("RackInk")) {
         return 281474959933440L;
      } else {
         int[] var3 = var0.getIntArray("RackInk");
         int var4 = var1 * 160 + var2;
         return var4 + 80 >= var3.length ? 281474959933440L : (long)(var3[var4] & 16777215) << 24 | var3[var4 + 80] & 16777215;
      }
   }
}
