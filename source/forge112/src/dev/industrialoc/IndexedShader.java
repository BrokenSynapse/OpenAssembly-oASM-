package dev.industrialoc;



import java.io.IOException;
import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

final class IndexedShader {
   static final int SIZE = 64000;
   static final int MAX = 262144;

   static void restoreDiscMode(PixelGpu var0, MediaView var1) {
      if (var1 != null && var1.present && var0.capacity >= 155648) {
         byte[] var2 = var1.bytes;
         if (var2.length >= 32840 && "DOOM_OASM_19".equals(new String(var2, 32808, 12, StandardCharsets.US_ASCII))) {
            ByteBuffer var3 = ByteBuffer.wrap(var2).order(ByteOrder.LITTLE_ENDIAN);

            for (int var4 = 0; var4 <= var2.length - 12; var4 += 2048) {
               if (var3.getInt(var4) == 1145132873) {
                  int var5 = var3.getInt(var4 + 4);
                  int var6 = var3.getInt(var4 + 8);
                  if (var5 > 0 && var6 >= 12 && (long)var4 + var6 + 16L * var5 <= var2.length) {
                     for (int var7 = 0; var7 < var5; var7++) {
                        int var8 = var4 + var6 + var7 * 16;
                        if (var3.getLong(var8 + 8) == 21463911580650576L) {
                           int var9 = var3.getInt(var8);
                           if (var9 >= 0 && var9 <= var2.length - var4 - 768 && var3.getInt(var8 + 4) >= 768) {
                              if (var0.request(1, 20971760, 1) == 0) {
                                 return;
                              }

                              int var10 = 0;

                              for (int var11 = var4 + var9; var10 < 256; var11 += 3) {
                                 var0.request(4, var10, (var2[var11] & 255) << 16 | (var2[var11 + 1] & 255) << 8 | var2[var11 + 2] & 255);
                                 var10++;
                              }

                              return;
                           }

                           return;
                        }
                     }

                     return;
                  }

                  return;
               }
            }
         }
      }
   }

   static int submit(PixelGpu var0, int var1, int var2, CheckpointWire var3, PrintWriter var4) throws IOException {
      if (var0 == null
         || var0.shader == null
         || var0.shader.peak == 0L
         || var0.format != 1
         || var0.back == null
         || var0.back.length < 64000
         || var0.capacity < 2 * var0.back.length + 262144) {
         return -1;
      } else if (var2 == 0) {
         return 1;
      } else if (var1 >= 0 && var2 >= 44 && var2 <= 262144 && var1 <= Integer.MAX_VALUE - var2) {
         byte[] var5 = new byte[var2];

         for (int var6 = 0; var6 < var2; var6 += 65536) {
            if (!FastIo.pull(var3, var4, var1 + var6, Math.min(var2 - var6, 65536), var5, var6)) {
               return -1;
            }
         }

         ByteBuffer var11 = ByteBuffer.wrap(var5).order(ByteOrder.LITTLE_ENDIAN);
         int var7 = var11.getInt(0);
         if (var7 >= 0 && var7 <= 2147419647) {
            int var8 = shade(var0, var11, null);
            if (var8 != 1) {
               return var8;
            } else {
               byte[] var9 = new byte[SIZE];
               if (!FastIo.pull(var3, var4, var7, var9.length, var9, 0)) {
                  return -1;
               } else {
                  if(!GameCompute.indexed(var11,var9))shade(var0, var11, var9);
                  if (Boolean.getBoolean("oasm.shaderStats")) {
                     System.out.println("Indexed runs " + var11.getInt(4) + " bytes " + var2 + " slots left " + var0.shader.remaining);
                  }

                  for (int offset = 0; offset < var9.length; offset += 16384) {
                     var4.println("DATA " + (var7 + offset) + " " + HexFormat.of().formatHex(var9, offset, Math.min(var9.length, offset + 16384)));
                     if (!"OK".equals(var3.readLine())) {
                        throw new IOException("Indexed shader readback failed");
                     }
                  }

                  return 1;
               }
            }
         } else {
            return -1;
         }
      } else {
         return -1;
      }
   }

   static int shade(PixelGpu var0, ByteBuffer var1, byte[] var2) {
      int var3 = 0;
      int var4 = var0.shader.arch.warp;
      int var5 = var1.getInt(4);
      int var6 = 8;
      long var7 = 0L;
      if (var5 >= 1 && var5 <= 4096) {
         int var9 = 0;

         while (var9 < var5) {
            if (var6 >= 8 && var6 <= var1.limit() - 36) {
               int var10 = var1.getInt(var6);
               int var11 = var1.getInt(var6 + 4);
               int var12 = var1.getInt(var6 + 8);
               int var13 = var1.getInt(var6 + 12);
               int var14 = var1.getInt(var6 + 16);
               boolean var15 = var12 < 0;
               if (var12 != 0
                  && var12 >= -200
                  && var12 <= 320
                  && var11 >= 0
                  && var11 < 64000
                  && var13 >= 0
                  && var13 <= var1.limit() - (var15 ? 128 : 4096)
                  && var14 >= 0
                  && var14 <= var1.limit() - 256
                  && var10 >= var6 + 36
                  && var10 <= var1.limit()) {
                  var12 = Math.abs(var12);
                  int var16 = var15 ? 320 : 1;
                  if (var11 + (var12 - 1) * var16 >= 64000) {
                     return -1;
                  }

                  var3 += var12;
                  var7 += (var12 + var4 - 1) / var4 * var4 * (var15 ? 8L : 13L);
                  if (var2 != null) {
                     int var17 = var1.getInt(var6 + 20);
                     int var18 = var1.getInt(var6 + 24);
                     int var19 = var1.getInt(var6 + 28);
                     int var20 = var1.getInt(var6 + 32);

                     for (int var21 = 0; var21 < var12; var21 += var4) {
                        for (int var22 = 0; var22 < Math.min(var4, var12 - var21); var22++) {
                           int var23 = var21 + var22;
                           int var24 = var15 ? var17 + var23 * var19 >>> 16 & 127 : var18 + var23 * var20 >>> 10 & 4032 | var17 + var23 * var19 >>> 16 & 63;
                           var2[var11 + var23 * var16] = var1.get(var14 + (var1.get(var13 + var24) & 255));
                        }
                     }
                  }

                  var6 = var10;
                  var9++;
                  continue;
               }

               return -1;
            }

            return -1;
         }

         if (var2 != null) {
            return 1;
         } else {
            var9 = var1.limit() + 128000 + var3 * 3;
            if (var9 <= var0.acceleratorBytes && var3 <= var0.rasterRemaining && var7 <= var0.shader.remaining) {
               var0.shader.issue(var7);
               var0.acceleratorBytes -= var9;
               var0.rasterRemaining -= var3;
               return 1;
            } else {
               return 0;
            }
         }
      } else {
         return -1;
      }
   }
}
