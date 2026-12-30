package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;

final class StagedWrites {
   static final int BLOCK = 32768;
   private static final String KEY = "StagedWrites";
   private final byte[][] pages = new byte[32][];
   private final int start;
   private int count;

   private StagedWrites(int var1) {
      this.start = var1;
   }

   static int append(GuestBus var0, int var1, byte[] var2) {
      if (var0.hasDisk && var1 >= 0 && var1 <= var0.diskCapacity - 32768 && var2.length == 32768) {
         if (var0.stagedWrites == null) {
            var0.stagedWrites = new StagedWrites(var1);
         }

         StagedWrites var3 = var0.stagedWrites;
         if (var3.count < var3.pages.length && var1 == var3.start + var3.count * 32768) {
            var0.diskAccess(var1, 32768, true);
            var3.pages[var3.count++] = var2;
            return 32768;
         } else {
            return 0;
         }
      } else {
         return 0;
      }
   }

   static int finish(GuestBus var0, int var1, int var2) {
      StagedWrites var3 = var0.stagedWrites;
      var0.stagedWrites = null;
      if (var3 != null
         && var2 > 0
         && var0.hasDisk
         && var1 >= 0
         && var3.start == var1
         && var2 == var3.count * 32768
         && var1 <= var0.diskCapacity - var2
         && var1 <= var0.blocks().length - var2) {
         if (var0.writes == null) {
            var0.writes = (byte[])var0.blocks().clone();
         }

         for (int var4 = 0; var4 < var3.count; var4++) {
            System.arraycopy(var3.pages[var4], 0, var0.writes, var1 + var4 * 32768, 32768);
         }

         return var2;
      } else {
         return 0;
      }
   }

   void save(NBTTagCompound var1) {
      NBTTagCompound var2 = new NBTTagCompound();
      var2.func_74768_a("Offset", this.start);
      var2.func_74768_a("Count", this.count);

      for (int var3 = 0; var3 < this.count; var3++) {
         var2.func_74773_a("Page" + var3, this.pages[var3]);
      }

      var1.func_74782_a("StagedWrites", var2);
   }

   static StagedWrites restore(NBTTagCompound var0) {
      if (!var0.func_74764_b("StagedWrites")) {
         return null;
      } else {
         NBTTagCompound var1 = var0.func_74775_l("StagedWrites");
         StagedWrites var2 = new StagedWrites(var1.func_74762_e("Offset"));
         var2.count = var1.func_74762_e("Count");
         if (var2.count > 0 && var2.count <= var2.pages.length && var2.start >= 0) {
            for (int var3 = 0; var3 < var2.count; var3++) {
               var2.pages[var3] = var1.func_74770_j("Page" + var3);
               if (var2.pages[var3].length != 32768) {
                  return null;
               }
            }

            return var2;
         } else {
            return null;
         }
      }
   }
}
