package dev.industrialoc;



import java.io.EOFException;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.HexFormat;

final class RectList {
   static int read(PixelGpu var0, int var1, int var2, CheckpointWire var3, PrintWriter var4) throws IOException {
      if (var0 != null && var0.format == 2 && var2 > 0 && var2 <= 4096 && var2 % 10 == 0) {
         var4.println("DUMP " + Integer.toUnsignedString(var1) + " " + var2);
         String var5 = var3.readLine();
         if (var5 == null) {
            throw new EOFException("Rectangle transfer interrupted");
         } else {
            return var5.length() != var2 * 2 ? -1 : draw(var0, HexFormat.of().parseHex(var5));
         }
      } else {
         return -1;
      }
   }

   private static int word(byte[] var0, int var1) {
      return var0[var1] & 0xFF | (var0[var1 + 1] & 0xFF) << 8;
   }

   static int draw(PixelGpu var0, byte[] var1) {
      if (var0.format == 2 && var1.length != 0 && var1.length <= 4096 && var1.length % 10 == 0) {
         for (int var2 = 0; var2 < var1.length; var2 += 10) {
            int var3 = word(var1, var2);
            int var4 = word(var1, var2 + 2);
            int var5 = word(var1, var2 + 4);
            int var6 = word(var1, var2 + 6);
            if (var5 == 0 || var6 == 0 || var3 + var5 > var0.width || var4 + var6 > var0.height) {
               return -1;
            }

            if (var0.request(12, var3 << 16 | var4, var5 << 16 | var6) == 0) {
               return -1;
            }

            if (var0.request(13, word(var1, var2 + 8), 0) == 0) {
               return var2;
            }
         }

         return var1.length;
      } else {
         return -1;
      }
   }
}
