package dev.industrialoc;



final class ColorSurface {
   private static int index(int var0) {
      return var0 >> 16 & 224 | var0 >> 11 & 28 | var0 >> 6 & 3;
   }

   private static int palette(int var0) {
      return (var0 >> 5) * 255 / 7 << 16 | (var0 >> 2 & 7) * 255 / 7 << 8 | (var0 & 3) * 85;
   }

   static int[] colors(int[] var0, int var1) {
      if (var1 == 3) {
         return var0;
      } else {
         int[] var2 = new int[var0.length];

         for (int var3 = 0; var3 < var0.length; var3++) {
            int var4 = var0[var3];
            int var5 = TerminalGlyphs.rgb565(var4);
            var2[var3] = var1 == 1 ? palette(index(var4)) : (var5 >>> 11) * 255 / 31 << 16 | (var5 >> 5 & 63) * 255 / 63 << 8 | (var5 & 31) * 255 / 31;
         }

         return var2;
      }
   }

   static int open(PixelGpu var0, int var1, int var2, int var3) {
      int var4 = var0.request(var1, var2, var3);
      if (var4 != 0 && var3 == 1) {
         for (int var5 = 0; var5 < 256; var5++) {
            var0.palette[var5] = palette(var5);
         }

         var0.publishedPalette = var0.palette;
      }

      return var4;
   }

   private static void pixel(PixelGpu var0, int var1, int var2, int var3, int var4) {
      int var5 = var2;
      if (var4 == 0) {
         var5 = var3;
      } else if (var4 != 255) {
         int var6 = ((var2 >> 16 & 0xFF) * var4 + (var3 >> 16 & 0xFF) * (255 - var4) + 127) / 255;
         int var7 = ((var2 >> 8 & 0xFF) * var4 + (var3 >> 8 & 0xFF) * (255 - var4) + 127) / 255;
         int var8 = ((var2 & 0xFF) * var4 + (var3 & 0xFF) * (255 - var4) + 127) / 255;
         var5 = var6 << 16 | var7 << 8 | var8;
      }

      int var9 = var1 * var0.format;
      if (var0.format == 1) {
         var0.back[var9] = (byte)index(var5);
      } else {
         if (var0.format == 2) {
            var5 = TerminalGlyphs.rgb565(var5);
         }

         var0.back[var9] = (byte)var5;
         var0.back[var9 + 1] = (byte)(var5 >> 8);
         if (var0.format == 3) {
            var0.back[var9 + 2] = (byte)(var5 >> 16);
         }
      }
   }

   static void cell(PixelGpu var0, int var1, char var2, int var3, int var4, int var5, int var6, int var7, int var8) {
      var0.writable();
      byte[] var9 = TerminalGlyphs.sizedMask(var2, var6, var7);
      int var10 = (var8 + var1 / var5 * var7) * var0.width + var1 % var5 * var6;

      for (int var11 = 0; var11 < var7; var11++) {
         for (int var12 = 0; var12 < var6; var12++) {
            pixel(var0, var10 + var11 * var0.width + var12, var3, var4, var9[var11 * var6 + var12] & 255);
         }
      }
   }

   static void art(PixelGpu var0, byte[] var1, int var2, int var3, int var4, int var5) {
      int var6 = 1;

      for (int var7 = 32; var7 < var1.length - 1; var7++) {
         if (var1[var7] == 10) {
            var6++;
         }
      }

      int var22 = Math.min(var0.width, var4 * TerminalGlyphs.width(var5));
      int var8 = Resolution.artHeight(TerminalGlyphs.height(var5), var0.width, var0.height);
      int var9 = Math.max(4, Math.min(var8 * var3 / var6, var22 * 9 / 400));
      int var10 = Math.max(2, (var9 * 5 + 4) / 9);
      int var11 = 0;
      int var12 = 4 + var2 * var8;
      var0.writable();

      for (int var13 = 32; var13 < var1.length; var13++) {
         char var14 = (char)(var1[var13] & 255);
         if (var14 == '\n') {
            var11 = 0;
            var12 += var9;
         } else {
            int var15 = Math.max(0, (var22 - 80 * var10) / 2) + var11++ * var10;
            int var16 = " .:-=+*#%@".indexOf(var14);
            if (var16 > 0 && var15 + var10 <= var22) {
               int var17 = (var1[2 + var16 * 3] & 255) << 16 | (var1[3 + var16 * 3] & 255) << 8 | var1[4 + var16 * 3] & 255;
               byte[] var18 = TerminalGlyphs.sizedMask(var14, var10, var9);

               for (int var19 = Math.max(0, 4 - var12); var19 < var9 && var12 + var19 < Math.min(var0.height, 4 + 25 * var8); var19++) {
                  for (int var20 = 0; var20 < var10; var20++) {
                     int var21 = var18[var19 * var10 + var20] & 255;
                     if (var21 != 0) {
                        pixel(var0, (var12 + var19) * var0.width + var15 + var20, var17, 0, var21);
                     }
                  }
               }
            }
         }
      }
   }
}
