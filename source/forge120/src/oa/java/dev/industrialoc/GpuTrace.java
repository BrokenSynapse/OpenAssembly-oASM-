package dev.industrialoc;



final class GpuTrace {
   static int dispatch(PixelGpu var0, int var1, int var2) {
      if (var0.format == 2 && var0.back != null && var1 >= 0 && var1 < var0.width * var0.height && var2 >= 1 && var2 <= 16 && var2 * 3 <= var0.compute.length) {
         long var3 = var0.shader.raySlots(5L * var2 * 36L + 192L);
         int var5 = 2 + 12 * var2;
         int var6 = Math.min(
            Math.min((int)Math.min(2147483647L, var0.shader.remaining / var3), var0.acceleratorBytes / var5), Math.min(8192, var0.width * var0.height - var1)
         );
         if (var6 == 0) {
            return 0;
         } else {
            GpuTrace.Ball[] var7 = new GpuTrace.Ball[var2];

            for (int var8 = 0; var8 < var2; var8++) {
               int var9 = var0.compute[3 * var8];
               int var10 = var0.compute[3 * var8 + 1];
               double var11 = (var10 & 65535) / 256.0;
               var7[var8] = new GpuTrace.Ball((var9 >> 16) / 256.0, (short)var9 / 256.0, (var10 >> 16) / 256.0, var11 * var11, var0.compute[3 * var8 + 2]);
            }

            var0.shader.issue(var6 * var3);
            var0.acceleratorBytes -= var6 * var5;
            var0.writable();
            var0.mixedGraphics = true;

            for (int var16 = var1; var16 < var1 + var6; var16++) {
               double var17 = (2 * (var16 % var0.width) + 1 - var0.width) * 0.52 / var0.height;
               double var18 = (var0.height - 2 * (var16 / var0.width) - 1) * 0.52 / var0.height - 0.19;
               double var13 = 1.0 / Math.sqrt(1.0 + var17 * var17 + var18 * var18);
               int var15 = trace(var7, var17 * var13, var18 * var13, var13);
               var0.back[2 * var16] = (byte)var15;
               var0.back[2 * var16 + 1] = (byte)(var15 >> 8);
            }

            return var6;
         }
      } else {
         return -1;
      }
   }

   static int trace(GpuTrace.Ball[] var0, double var1, double var3, double var5) {
      double var7 = 0.0;
      double var9 = 2.35;
      double var11 = 0.0;
      double var13 = 0.0;
      double var15 = 0.0;
      double var17 = 0.0;
      double var19 = 1.0;

      for (int var21 = 0; var21 < 3; var21++) {
         GpuTrace.Ball var22 = null;
         double var23 = var3 < -1.0E-4 ? -var9 / var3 : 1000000.0;

         for (GpuTrace.Ball var28 : var0) {
            double var29 = var28.hit(var7, var9, var11, var1, var3, var5);
            if (var29 < var23) {
               var22 = var28;
               var23 = var29;
            }
         }

         if (var23 > 80.0) {
            double var48 = 1.0 / (1.0 + 110.0 * var3 * var3);
            double var50 = 0.0;
            if (var21 > 0 && var3 > 0.18 && var3 < 0.58) {
               double var52 = Math.abs(var1);
               if (var52 > 0.35 && var52 < 0.42) {
                  var50 = 0.85;
               }

               if (var52 < 0.28 && var3 > 0.5 && var3 < 0.55) {
                  var50 = 0.55;
               }
            }

            var13 += var19 * (11.0 + 131.0 * var48 + 230.0 * var50);
            var15 += var19 * (14.0 + 56.0 * var48 + 230.0 * var50);
            var17 += var19 * (43.0 + 151.0 * var48 + 210.0 * var50);
            break;
         }

         var7 += var23 * var1;
         var9 += var23 * var3;
         var11 += var23 * var5;
         double var47 = 0.0;
         double var49 = 1.0;
         double var51 = 0.0;
         double var31 = 0.28;
         int var33;
         if (var22 == null) {
            var33 = (((int)Math.floor(var7) ^ (int)Math.floor(var11)) & 1) == 0 ? 3552858 : 1381937;
            if (Math.abs(var7 - Math.rint(var7)) < 0.012 || Math.abs(var11 - Math.rint(var11)) < 0.012) {
               var33 = 9459102;
            }

            if (var23 > 16.0) {
               var33 = 4010854;
            }
         } else {
            double var34 = 1.0 / Math.sqrt(var22.r2);
            var47 = (var7 - var22.x) * var34;
            var49 = (var9 - var22.y) * var34;
            var51 = (var11 - var22.z) * var34;
            var33 = var22.tint;
            var31 = (var33 >>> 24) / 255.0;
         }

         var7 += var47 * 0.001;
         var9 += var49 * 0.001;
         var11 += var51 * 0.001;
         double var53 = var1 * var47 + var3 * var49 + var5 * var51;
         var1 -= 2.0 * var53 * var47;
         var3 -= 2.0 * var53 * var49;
         var5 -= 2.0 * var53 * var51;
         double var36 = Math.max(0.0, -0.48 * var47 + 0.8 * var49 - 0.36 * var51);
         if (var36 > 0.0 && var21 < 2) {
            for (GpuTrace.Ball var41 : var0) {
               if (var41.hit(var7, var9, var11, -0.48, 0.8, -0.36) < 80.0) {
                  var36 = 0.0;
                  break;
               }
            }
         }

         double var54 = var36 == 0.0 ? 0.0 : Math.max(0.0, -0.48 * var1 + 0.8 * var3 - 0.36 * var5);

         for (int var55 = 0; var55 < 6; var55++) {
            var54 *= var54;
         }

         double var56 = Math.max(0.0, 0.8 * var47 + 0.25 * var49 + 0.54 * var51);
         double var42 = (0.26 + var36 * 0.94) * (1.0 - var31 * 0.72);
         var13 += var19 * ((var33 >> 16 & 0xFF) * var42 + var54 * 240.0 + var56 * 9.0);
         var15 += var19 * ((var33 >> 8 & 0xFF) * var42 + var54 * 239.0 + var56 * 86.0);
         var17 += var19 * ((var33 & 0xFF) * var42 + var54 * 216.0 + var56 * 113.0);
         var19 *= var31 + (0.95 - var31) * Math.pow(Math.max(0.0, 1.0 + var53), 5.0);
      }

      return Math.min(255, (int)var13) >> 3 << 11 | Math.min(255, (int)var15) >> 2 << 5 | Math.min(255, (int)var17) >> 3;
   }

   private record Ball(double x, double y, double z, double r2, int tint) {
      double hit(double var1, double var3, double var5, double var7, double var9, double var11) {
         var1 -= this.x;
         var3 -= this.y;
         var5 -= this.z;
         double var13 = var1 * var7 + var3 * var9 + var5 * var11;
         double var15 = var1 * var1 + var3 * var3 + var5 * var5 - this.r2;
         if (!(var13 >= 0.0) && !(var13 * var13 < var15)) {
            double var17 = -var13 - Math.sqrt(var13 * var13 - var15);
            return var17 > 1.0E-4 ? var17 : Double.POSITIVE_INFINITY;
         } else {
            return Double.POSITIVE_INFINITY;
         }
      }
   }
}
