package dev.industrialoc;



import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;

final class PoolImage {
   private static final int MAGIC = 1330664193;
   private static final int HEADER = 512;

   static int size(int var0, int var1) {
      return switch (var1) {
         case 1 -> var0;
         case 2, 4, 8 -> Math.max(0, (var0 - 512) / var1 / 512) * 512;
         default -> 0;
      };
   }

   static byte[] read(byte[] var0, int var1, int var2, int var3) throws IOException {
      return edit(var0, var1, var2, var3, null);
   }

   static byte[] edit(byte[] var0, int var1, int var2, int var3, byte[] var4) throws IOException {
      int var5 = size(var1, var2);
      if (var5 > 0 && var3 >= 0 && var3 < var2 && var0.length <= var1 && (var4 == null || var4.length <= var5)) {
         if (var2 == 1) {
            return var4 == null ? var0 : var4;
         } else {
            if (var0.length == 0) {
               if (var4 == null) {
                  return var0;
               }

               var0 = ByteBuffer.allocate(512).putInt(1330664193).putInt(var2).array();
            }

            ByteBuffer var6 = ByteBuffer.wrap(var0);
            if (var0.length >= 512 && var6.getInt() == 1330664193 && var6.getInt() == var2) {
               int var7 = 0;
               int var8 = 0;
               int var9 = 512;

               for (int var10 = 0; var10 < var2; var10++) {
                  int var11 = var6.getInt();
                  if (var11 < 0 || var11 > var5 || var11 > var0.length - var9) {
                     throw new IOException("Invalid pool extent");
                  }

                  if (var10 == var3) {
                     var7 = var9;
                     var8 = var9 + var11;
                  }

                  var9 += var11;
               }

               if (var9 != var0.length) {
                  throw new IOException("Unexpected trailing pool data");
               } else if (var4 == null) {
                  return Arrays.copyOfRange(var0, var7, var8);
               } else {
                  ByteBuffer var12 = ByteBuffer.allocate(var0.length - (var8 - var7) + var4.length);
                  var12.put(var0, 0, var7).put(var4).put(var0, var8, var0.length - var8).putInt(8 + var3 * 4, var4.length);
                  return var12.array();
               }
            } else {
               throw new IOException("Invalid pool header");
            }
         }
      } else {
         throw new IOException("Invalid pool partition size");
      }
   }
}
