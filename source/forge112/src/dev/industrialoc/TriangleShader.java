package dev.industrialoc;



import java.io.IOException;
import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

class TriangleShader {
   static final int HEADER = 32936;
   final int W;
   final int H;
   final float focal;
   final byte[] color;
   final byte[] tables;
   final float[] depth;
   final ByteBuffer p;
   final int tableOffset;
   int atlas;
   int tests;
   int shaded;
   int reads;
   long shaderWork;
   static final Map<DiskGuest, TriangleShader.Pending> queue = Collections.synchronizedMap(new WeakHashMap<>());
   int next;
   final TriangleShader.V[] poly = new TriangleShader.V[4];
   int work;
   private TileBatch deviceBatch;
   int textureWidth = 64;
   int textureHeight = 64;

   TriangleShader(byte[] var1) {
      this(var1, 320, 240, null);
   }

   TriangleShader(byte[] var1, int var2, int var3, byte[] var4) {
      this.W = var2;
      this.H = var3;
      this.focal = Math.min(var2 * 0.5F, var3 * 0.6666667F);
      this.color = new byte[var2 * var3];
      this.depth = new float[var2 * var3];
      this.tables = var4 == null ? var1 : var4;
      this.tableOffset = var4 == null ? 168 : 0;
      this.p = ByteBuffer.wrap(var1).order(ByteOrder.LITTLE_ENDIAN);
   }

   static boolean indexed(PixelGpu var0) {
      return var0.format == 1
         && var0.width >= 320
         && var0.height >= 240
         && var0.width <= 1280
         && var0.height <= 960
         && var0.back != null
         && var0.back.length == var0.width * var0.height;
   }

   static int submit(DiskGuest var0, PixelGpu var1, int var2, int var3, CheckpointWire var4, PrintWriter var5) throws IOException {
      if (var1 == null || var1.shader == null || var1.shader.peak == 0L) {
         return -1;
      } else if (!indexed(var1)) {
         queue.remove(var0);
         return -2;
      } else {
         TriangleShader.Pending var6 = queue.get(var0);
         if (var6 == null) {
            if (var2 < 0 || var3 < 32936 || var3 > 2233512 || var2 > Integer.MAX_VALUE - var3) {
               return -3;
            }

            if (var3 + 4 * var1.back.length > var1.request(9, 0, 0)) {
               return -4;
            }

            if (var1.acceleratorBytes <= 0 || var1.rasterRemaining <= 0) {
               return 0;
            }

            byte[] var7 = new byte[var3];

            for (int var8 = 0; var8 < var3; var8 += 65536) {
               if (!FastIo.pull(var4, var5, var2 + var8, Math.min(var3 - var8, 65536), var7, var8)) {
                  return -5;
               }
            }

            var6 = new TriangleShader.Pending(new TriangleShader(var7, var1.width, var1.height, null), var3);
         }

         int var9 = var6.finish(var1);
         if (var9 == 0) {
            queue.put(var0, var6);
         } else {
            queue.remove(var0);
         }

         if (var9 == 1) {
            LiveScanout.triangle(var0, var6.game, var6.font);
         }

         return var9;
      }
   }

   boolean render() {
      int var1;
      do {
         var1 = this.slice();
      } while (var1 == 0);

      return var1 == 1;
   }

   int slice() {
      this.work = 0;
      int var1 = this.p.getInt(0);
      int var2 = this.p.getInt(4);
      if (var1 >= 0 && var1 <= 18000 && var2 >= 0 && var2 <= 256) {
         this.atlas = 32936 + var1 * 64;
         if (this.p.limit() != this.atlas + var2 * 4096) {
            return -6;
         } else {
            this.p.position(32936 + 64 * this.next);

            for (TriangleShader.V[] var3 = new TriangleShader.V[3]; this.next < var1; this.next++) {
               if (this.work >= 1500000) {
                  return 0;
               }

               int var4 = this.p.getInt();
               if ((var4 & 0xFF) >= var2) {
                  return -7;
               }

               for (int var5 = 0; var5 < 3; var5++) {
                  var3[var5] = new TriangleShader.V(this.p.getFloat(), this.p.getFloat(), this.p.getFloat(), this.p.getFloat(), this.p.getFloat());
               }

               this.emit(var3[0], var3[1], var3[2], var4, this.p.array(), this.atlas + (var4 & 0xFF) * 4096);
            }

            return this.hud();
         }
      } else {
         return -6;
      }
   }

   void emit(TriangleShader.V var1, TriangleShader.V var2, TriangleShader.V var3, int var4, byte[] var5, int var6) {
      float var7 = this.W * 0.5F;
      float var8 = this.H * 0.5F;
      if (var1.z >= 1.0F && var2.z >= 1.0F && var3.z >= 1.0F) {
         this.triangle(var1.project(var7, var8, this.focal), var2.project(var7, var8, this.focal), var3.project(var7, var8, this.focal), var4, var5, var6);
      } else {
         int var9 = 0;
         TriangleShader.V var10 = var3;

         for (int var11 = 0; var11 < 3; var11++) {
            TriangleShader.V var12 = var11 == 0 ? var1 : (var11 == 1 ? var2 : var3);
            if (var10.z >= 1.0F != var12.z >= 1.0F) {
               this.poly[var9++] = var10.near(var12).project(var7, var8, this.focal);
            }

            if (var12.z >= 1.0F) {
               this.poly[var9++] = var12.project(var7, var8, this.focal);
            }

            var10 = var12;
         }

         for (int var13 = 2; var13 < var9; var13++) {
            this.triangle(this.poly[0], this.poly[var13 - 1], this.poly[var13], var4, var5, var6);
         }
      }
   }

   int hud() {
      if(deviceBatch!=null)deviceBatch.finish(this);
      int var1 = Math.min(this.W / 320, this.H / 240);
      int var2 = this.H / 2 * this.W + this.W / 2;

      for (int var3 = -3 * var1; var3 <= 3 * var1; var3++) {
         if (var3 != 0) {
            this.color[var2 + var3] = 15;
            this.color[var2 + var3 * this.W] = 15;
         }
      }

      Arrays.fill(this.color, (this.H - 12 * var1) * this.W, this.H * this.W, (byte)2);
      this.text(8, 6 * var1, this.H - 10 * var1, var1);
      this.text(88, 8 * var1, 16 * var1, var1);
      return 1;
   }

   void text(int var1, int var2, int var3, int var4) {
      for (int var5 = 0; var5 < 79 && var3 <= this.H - 8 * var4; var5++) {
         int var6 = this.p.get(var1 + var5) & 255;
         if (var6 == 0) {
            break;
         }

         if (var6 == 10 || var2 > this.W - 8 * var4) {
            var3 += 9 * var4;
            var2 = 8 * var4;
            if (var3 > this.H - 8 * var4) {
               break;
            }

            if (var6 == 10) {
               continue;
            }
         }

         int var7 = this.tableOffset + 16384 + (var6 >> 4) * 1024 + (var6 & 15) * 8;

         for (int var8 = 0; var8 < 8 * var4; var8++) {
            for (int var9 = 0; var9 < 8 * var4; var9++) {
               byte var10 = this.tables[var7 + var8 / var4 * 128 + var9 / var4];
               if (var10 != 0) {
                  this.color[(var3 + var8) * this.W + var2 + var9] = var10;
               }
            }
         }

         var2 += 8 * var4;
      }
   }

   boolean triangle(TriangleShader.V var1, TriangleShader.V var2, TriangleShader.V var3, int var4, byte[] var5, int var6) {
      int var7 = Math.max(0, (int)Math.min(var1.x, Math.min(var2.x, var3.x)));
      int var8 = Math.min(this.W - 1, (int)Math.max(var1.x, Math.max(var2.x, var3.x)));
      int var9 = Math.max(0, (int)Math.min(var1.y, Math.min(var2.y, var3.y)));
      int var10 = Math.min(this.H - 1, (int)Math.max(var1.y, Math.max(var2.y, var3.y)));
      if (var7 <= var8 && var9 <= var10) {
         float var11 = var2.x - var1.x;
         float var12 = var2.y - var1.y;
         float var13 = var3.x - var1.x;
         float var14 = var3.y - var1.y;
         float var15 = var11 * var14 - var12 * var13;
         if (Math.abs(var15) < 1.0E-4F) {
            return true;
         } else {
            this.work += (var8 - var7 + 1) * (var10 - var9 + 1);
            float var16 = 1.0F / var15;
            if(deviceBatch!=null&&deviceBatch.append(this,var1,var2,var3,var4,var5,var6,var7,var8,var9,var10,var16))return true;
            int var17 = this.tableOffset + (var4 & 16128);

            for (int var18 = var9; var18 <= var10; var18++) {
               for (int var19 = var7; var19 <= var8; var19++) {
                  float var20 = var19 + 0.5F - var1.x;
                  float var21 = var18 + 0.5F - var1.y;
                  float var22 = (var20 * var14 - var21 * var13) * var16;
                  float var23 = (var21 * var11 - var20 * var12) * var16;
                  float var24 = 1.0F - var22 - var23;
                  if (!(var22 < 0.0F) && !(var23 < 0.0F) && !(var24 < 0.0F)) {
                     this.tests++;
                     int var25 = var18 * this.W + var19;
                     float var26 = var24 * var1.z + var22 * var2.z + var23 * var3.z;
                     float var27 = var26 + ((var4 & 65536) != 0 ? 2 : 0);
                     if (!(var27 <= this.depth[var25])) {
                        this.depth[var25] = var27;
                        this.shaded++;
                        int var28 = (int)Math.floor((var24 * var1.u + var22 * var2.u + var23 * var3.u) / var26);
                        int var29 = (int)Math.floor((var24 * var1.v + var22 * var2.v + var23 * var3.v) / var26);
                        int var30 = var5[var6 + ((var28 & 63) * this.textureWidth >> 6) + this.textureWidth * ((var29 & 63) * this.textureHeight >> 6)] & 255;
                        this.color[var25] = this.tables[var17 + var30];
                     }
                  }
               }
            }

            return true;
         }
      } else {
         return true;
      }
   }

   static final class Pending {
      int samples;
      int traffic;
      boolean resume;
      boolean started;
      final int width;
      final int height;
      long slots;
      final byte[] image;
      final boolean game;
      final boolean stats;
      final byte[] font;
      TriangleShader raster;

      Pending(TriangleShader var1, int var2) {
         this.width = var1.W;
         this.height = var1.H;
         this.image = var1.color;
         this.traffic = var2;
         this.raster = var1;
         if(GameCompute.active()!=null){
            if(var1.deviceBatch==null)var1.deviceBatch=new TileBatch();
            var1.deviceBatch.begin(width,height);
         }else var1.deviceBatch=null;
         this.game = var1.p.get(8) == 72 && var1.p.get(9) == 80 && var1.p.get(10) == 32;
         this.stats = this.game && var1.p.get(42) == 70 && var1.p.get(43) == 80 && var1.p.get(44) == 83;
         this.font = this.stats ? Arrays.copyOfRange(var1.tables, var1.tableOffset + 16384, var1.tableOffset + 32768) : null;
      }

      int finish(PixelGpu var1) {
         return this.finish(var1, Long.MAX_VALUE);
      }

      int finish(PixelGpu var1, long var2) {
         if (TriangleShader.indexed(var1) && this.width == var1.width && this.height == var1.height) {
            this.resume = false;
            long var4 = System.nanoTime();

            while (true) {
               if (this.raster != null && this.samples == 0 && this.slots == 0L && (!this.started || this.traffic == 0)) {
                  this.started = true;
                  TriangleShader var6 = this.raster;
                  var6.tests = var6.shaded = var6.reads = 0;
                  var6.shaderWork = 0L;
                  int var7 = var6.next;
                  int var8 = var6.slice();
                  if (var8 < 0) {
                     return var8;
                  }

                  this.samples = var6.tests;
                  this.traffic = this.traffic + var6.reads + 4 * var6.tests + 7 * var6.shaded;
                  this.slots = var6.shaderWork + 80L * (var6.next - var7) + 9L * var6.tests + 22L * var6.shaded;
                  if (var8 == 1) {
                     this.raster = null;
                  }
               }

               int var9 = Math.min(this.samples, var1.rasterRemaining);
               int var10 = Math.min(this.traffic, var1.acceleratorBytes);
               this.samples -= var9;
               this.traffic -= var10;
               var1.rasterRemaining -= var9;
               var1.acceleratorBytes -= var10;
               this.slots = this.slots - var1.shader.issue(this.slots);
               if (this.samples + this.traffic + this.slots > 0L) {
                  return 0;
               }

               if (this.raster == null || var1.rasterRemaining > 0 && var1.acceleratorBytes > 0) {
                  if (this.raster == null || System.nanoTime() < var2 && System.nanoTime() - var4 < 12000000L) {
                     if (this.raster == null) {
                        if (var1.copyBack) {
                           var1.back = (byte[])this.image.clone();
                           var1.copyBack = false;
                        } else {
                           System.arraycopy(this.image, 0, var1.back, 0, this.image.length);
                        }

                        return 1;
                     }
                     continue;
                  }

                  this.resume = true;
                  return 0;
               }

               return 0;
            }
         } else {
            return -2;
         }
      }
   }

   record V(float x, float y, float z, float u, float v) {
      TriangleShader.V near(TriangleShader.V var1) {
         float var2 = (1.0F - this.z) / (var1.z - this.z);
         return new TriangleShader.V(
            this.x + var2 * (var1.x - this.x), this.y + var2 * (var1.y - this.y), 1.0F, this.u + var2 * (var1.u - this.u), this.v + var2 * (var1.v - this.v)
         );
      }

      TriangleShader.V project(float var1, float var2, float var3) {
         float var4 = 1.0F / this.z;
         return new TriangleShader.V(var1 + var3 * this.x * var4, var2 + var3 * this.y * var4, var4, this.u * var4, this.v * var4);
      }
   }
}
