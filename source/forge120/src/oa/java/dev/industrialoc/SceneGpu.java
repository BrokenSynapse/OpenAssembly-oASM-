package dev.industrialoc;



import java.io.IOException;
import java.io.PrintWriter;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

final class SceneGpu {
   static final int MAGIC = 1330073649;
   static final int MAX_DRAW = 768000;
   private static final Map<DiskGuest, SceneGpu> guests = Collections.synchronizedMap(new WeakHashMap<>());
   private final Map<Integer, ByteBuffer> buffers = new HashMap<>();
   private int used;
   private int writing = -1;
   private int written;
   private TriangleShader.Pending pending;
   private SceneDraw draw;

   static void release(DiskGuest var0) {
      guests.remove(var0);
   }

   static ByteBuffer le(byte[] var0) {
      return ByteBuffer.wrap(var0).order(ByteOrder.LITTLE_ENDIAN);
   }

   static int request(DiskGuest var0, PixelGpu var1, int var2, int var3, int var4, CheckpointWire var5, PrintWriter var6) throws IOException {
      return request(var0, var1, var2, var3, var4, var5, var6, Long.MAX_VALUE);
   }

   static int request(DiskGuest var0, PixelGpu var1, int var2, int var3, int var4, CheckpointWire var5, PrintWriter var6, long var7) throws IOException {
      if (var1 == null || var1.shader == null || var1.shader.peak == 0L) {
         return -1;
      } else if (var2 == 51 && var3 == 0) {
         if (var4 == 0) {
            return 1330073649;
         } else if (var4 != 1) {
            return -3;
         } else {
            release(var0);
            return 1;
         }
      } else if (!TriangleShader.indexed(var1)) {
         return -2;
      } else if (var3 <= 0 || var4 <= 0 || var3 > Integer.MAX_VALUE - var4) {
         return -3;
      } else if (var2 == 53) {
         return menu(var1, var3, var4, var5, var6);
      } else {
         int var9 = var1.request(9, 0, 0) - 4 * var1.back.length;
         if (var2 != 51) {
            SceneGpu var15 = guests.get(var0);
            if (var15 == null || var15.writing != -1) {
               return -8;
            } else if (var4 >= 224 && var4 <= 768000) {
               if (var15.used + var4 > var9) {
                  return -4;
               } else {
                  int var16;
                  try {
                     if (var15.pending == null) {
                        if (var1.acceleratorBytes <= 0 || var1.rasterRemaining <= 0) {
                           return 0;
                        }

                        if (var15.draw == null || var15.draw.W != var1.width || var15.draw.H != var1.height) {
                           var15.draw = new SceneDraw(var1.width, var1.height, var15.buffers);
                        }

                        SceneDraw var17 = var15.draw;

                        for (int var13 = 0; var13 < var4; var13 += 65536) {
                           if (!FastIo.pull(var5, var6, var3 + var13, Math.min(var4 - var13, 65536), var17.p.array(), var13)) {
                              return -5;
                           }
                        }

                        var17.begin(var4);
                        var15.pending = new TriangleShader.Pending(var17, var4);
                     }

                     var16 = var15.pending.finish(var1, var7);
                  } catch (IllegalArgumentException | BufferUnderflowException | IndexOutOfBoundsException var14) {
                     var16 = -6;
                  }

                  if (var16 == 0 && var15.pending.resume) {
                     return 2;
                  } else {
                     if (var16 == 1) {
                        LiveScanout.triangle(var0, var15.pending.game, var15.pending.font);
                     }

                     if (var16 != 0) {
                        var15.pending = null;
                     }

                     return var16;
                  }
               }
            } else {
               return -3;
            }
         } else if (var4 != 20) {
            return -3;
         } else {
            byte[] var10 = new byte[20];
            if (!FastIo.pull(var5, var6, var3, 20, var10, 0)) {
               return -5;
            } else {
               ByteBuffer var11 = le(var10);
               SceneGpu var12 = guests.computeIfAbsent(var0, var0x -> new SceneGpu());
               return var12.upload(var1, var9, var11.getInt(), var11.getInt(), var11.getInt(), var11.getInt(), var11.getInt(), var5, var6);
            }
         }
      }
   }

   int upload(PixelGpu var1, int var2, int var3, int var4, int var5, int var6, int var7, CheckpointWire var8, PrintWriter var9) throws IOException {
      if (this.pending == null
         && var3 >= 0
         && var3 < 8704
         && var4 > 0
         && var7 >= 1
         && var7 <= 65536
         && var5 >= 0
         && var5 <= var4 - var7
         && var6 > 0
         && var6 <= Integer.MAX_VALUE - var7
         && (var3 != 0 || var4 == 32768)) {
         if (var4 <= var2 && (var5 != 0 || this.used <= var2 - var4)) {
            if (var7 > var1.acceleratorBytes) {
               return 0;
            } else {
               if (var5 == 0) {
                  if (this.writing != -1 || this.buffers.containsKey(var3)) {
                     return -3;
                  }

                  this.buffers.put(var3, le(new byte[var4]));
                  this.used += var4;
                  this.written = 0;
                  this.writing = var3;
               }

               if (var3 != this.writing || var5 != this.written || this.buffers.get(var3).capacity() != var4) {
                  return -8;
               } else if (!FastIo.pull(var8, var9, var6, var7, this.buffers.get(var3).array(), var5)) {
                  return -5;
               } else {
                  var1.acceleratorBytes -= var7;
                  this.written += var7;
                  if (this.written == var4) {
                     this.writing = -1;
                  }

                  return 1;
               }
            }
         } else {
            return -4;
         }
      } else {
         return -3;
      }
   }

   static int menu(PixelGpu var0, int var1, int var2, CheckpointWire var3, PrintWriter var4) throws IOException {
      if (var2 != 76800) {
         return -3;
      } else if (var0.acceleratorBytes < var2) {
         return 0;
      } else {
         byte[] var5 = new byte[var2];
         if (FastIo.pull(var3, var4, var1, 65536, var5, 0) && FastIo.pull(var3, var4, var1 + 65536, var2 - 65536, var5, 65536)) {
            var0.acceleratorBytes -= var2;
            var0.writable();
            int var6 = Math.min(var0.width, var0.height * 4 / 3);
            int var7 = Math.min(var0.height, var0.width * 3 / 4);
            Arrays.fill(var0.back, (byte)0);

            for (int var8 = 0; var8 < var7; var8++) {
               int var9 = (var8 + (var0.height - var7) / 2) * var0.width + (var0.width - var6) / 2;
               int var10 = var8 * 240 / var7 * 320;

               for (int var11 = 0; var11 < var6; var11++) {
                  var0.back[var9 + var11] = var5[var10 + var11 * 320 / var6];
               }
            }

            return 1;
         } else {
            return -5;
         }
      }
   }
}
