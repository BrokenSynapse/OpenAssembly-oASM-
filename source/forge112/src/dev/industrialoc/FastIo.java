package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.item.ItemStack;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.concurrent.locks.LockSupport;

final class FastIo {
   static final long DISC_RATE = 1572864L;
   static final long SEEK_NS = 7000000L;

   static void configure(IocClock var0, ProcessBuilder var1) {
      int var2 = var0.dramProfile == null ? 0 : var0.dramProfile[0];
      if (var2 > 0) {
         var1.environment().put("IOC_RAM_COST", Long.toString(Math.max(1L, Math.round(var0.a * 1024.0 / (var2 * 50000.0)))));
      }
   }

   static void restore(GuestBus var0, NBTTagCompound var1) {
      var0.removableReply = var1.func_74770_j("RmReply");
      var0.stagedWrites = StagedWrites.restore(var1);
      var0.continuousInput = var1.func_74767_n("GameInput");
      var0.opticalHead = var1.func_74764_b("OpticalHead") ? var1.func_74762_e("OpticalHead") : -1;
   }

   static void save(GuestBus var0, NBTTagCompound var1) {
      if (var0.removableReply != null && var0.removableReply.length > 0) {
         var1.func_74773_a("RmReply", var0.removableReply);
      } else {
         var1.func_82580_o("RmReply");
      }

      if (var0.stagedWrites != null) {
         var0.stagedWrites.save(var1);
      } else {
         var1.func_82580_o("StagedWrites");
      }

      var1.func_74768_a("OpticalHead", var0.opticalHead);
      if (var0.continuousInput) {
         var1.func_74757_a("GameInput", true);
      }
   }

   static boolean handles(int var0, int var1) {
      return var0 == 13 && (var1 == 7 || var1 == 45)
         || var0 == 9 && (var1 == 19 || var1 == 23 || var1 == 24 || var1 == 25 || var1 == 27)
         || (var0 == 9 || var0 == 11) && (var1 == 15 || var1 == 21);
   }

   static void waitUntil(long var0) {
      long var2;
      while ((var2 = var0 - System.nanoTime()) > 0L && !Thread.currentThread().isInterrupted()) {
         LockSupport.parkNanos(var2);
      }
   }

   static long discTime(long var0, boolean var2) {
      return var0 * 1000000000L / 1572864L + (var2 ? 7000000L : 0L);
   }

   static void opticalBoot(NBTTagCompound var0, byte[] var1) {
      if (var0.func_74767_n("OpticalBootPending") && !var0.func_74764_b("Image")) {
         long var2 = (var1.length + 2047L) / 2048L;
         waitUntil(System.nanoTime() + discTime(var2 * 2048L, true));
      }
   }

   static void optical(GuestBus var0, int var1, int var2) {
      boolean var3 = var0.opticalHead >= 0 && var1 != var0.opticalHead && var1 / 2048 != (var0.opticalHead - 1) / 2048;
      if (var0.mechanics != null && var2 > 0) {
         var0.mechanics.signal(0, var3 ? 4 : 1);
      }

      long var4 = System.nanoTime();
      long var6 = discTime(var2, var3);
      var0.opticalDue = deadline(var4, var0.opticalDue, var6);
      var0.opticalHead = var1 + var2;
      waitUntil(var0.opticalDue);
      if (Boolean.getBoolean("oasm.opticalStats")) {
         System.out.println("Optical read " + var1 + " " + var2 + " " + var6 + " " + (System.nanoTime() - var4));
      }
   }

   static long deadline(long var0, long var2, long var4) {
      return var2 != 0L && var0 - var2 <= 3000000L ? var2 + var4 : var0 + var4;
   }

   static double rate(BootDrive.Model var0, int var1) {
      if (var0 == BootDrive.Model.SSD) return GuestBus.SSD_RATES[var1];
      if (var0 == BootDrive.Model.VELOCIREX || var0 == BootDrive.Model.X30K) {
         double rex = GuestBus.BROWN_RATES[var1] * GuestBus.REX_SCALE[var1];
         boolean random = Magtech.randomProfile(var1);
         return var0 == BootDrive.Model.X30K ? rex * (random ? 3 : 6) : rex;
      }
      return GuestBus.BROWN_RATES[var1];
   }

   static long seekNanos(BootDrive.Model model) {
      if (model == BootDrive.Model.SSD) return 90_000L;
      if (model == BootDrive.Model.X30K) return Magtech.SEEK;
      return model == BootDrive.Model.VELOCIREX ? 3_800_000L : 6_500_000L;
   }

   static int writeBurst(BootDrive.Model model, int lanes) {
      return model == BootDrive.Model.X30K ? lanes * Magtech.CACHE : 65536;
   }

   static double burstRate(BootDrive.Model model) {
      return rate(model == BootDrive.Model.X30K ? BootDrive.Model.SSD : model, 1);
   }

   static void disk(GuestBus var0, int var1, int var2, boolean var3) {
      boolean var4 = var0.diskHead < 0 || var0.diskHead == var1;
      boolean var5 = var0.diskHead >= 0 && var3 != var0.lastWrite;
      var0.mixedBytes = var5 ? 8192 : Math.max(0, var0.mixedBytes - var2);
      var0.sequentialWriteBytes = var4 && var3 ? Math.min(65536, var0.sequentialWriteBytes + var2) : 0;
      int var6 = var0.mixedBytes > 0 ? (var4 ? 4 : 5) : (var0.sequentialWriteBytes >= 65536 ? 6 : (var4 ? 0 : 2) + (var3 ? 1 : 0));
      int mechanicalBytes = var2;
      boolean seeking = !var4;
      double var9 = rate(var0.driveModel, var6);
      long var11 = Math.round(var2 * 1.0E9 / (1024.0 * var9 * Math.max(1, var0.diskLanes)));
      boolean var13 = !var4 && (var0.diskHead - 1) / 1024 != var1 / 1024;
      long var14 = var13 ? seekNanos(var0.driveModel) : 0L;
      BootDrive.Model var16 = var0.driveModel;
      boolean var17 = var0.readCache != null && var0.readCache.access(var1, var2, var3);
      if (var17) {
         StripedDrive.ReadCache var18 = var0.readCache;
         ItemStack var19 = var18.slot(var1 / 4096) < var18.firstPages ? var18.disk : var18.second;
         BootDrive.Model var20 = ((BootDrive)var19.func_77973_b()).driveModel;
         var16 = var20;
         int var22 = var4 ? 0 : 2;
         double var23 = rate(var20, var22);
         int var25 = var18.second != null && var2 > 4096 ? 2 : 1;
         long var26 = Math.round(var2 * 1.0E9 / (1024.0 * var23 * var25));
         if (var13) {
            var26 = Math.max(var26, seekNanos(var20));
         }

         var11 = Math.min(Math.max(var14, var11), var26);
         var14 = 0L;
      } else if (var16 == BootDrive.Model.X30K && var2 > 0 && var1 >= 0) {
         if (var0.magtech == null) var0.magtech = new Magtech(Math.max(1, var0.diskLanes));
         Magtech.Transfer transfer = var0.magtech.access(var1, var2, var3, var6, System.nanoTime());
         var11 = transfer.nanos();
         var14 = 0L;
         mechanicalBytes = transfer.mechanical();
         seeking = transfer.seek();
      }

      if (var0.mechanics != null && mechanicalBytes > 0 && var0.hasDisk) {
         boolean var28 = var0.diskHead < 0 || var13 || var1 > 0 && var4 && var1 - 1 >>> 17 != var1 + var2 - 1 >>> 17;
         if (DriveSounds.kind(var16) >= 0) {
            var0.mechanics.touch(var1, var2, var0.diskLanes, var17 ? var0.readCache : null);
         }

         var0.mechanics.disk(var16, var3, var16 == BootDrive.Model.X30K ? seeking : var28, mechanicalBytes);
      }

      long var29 = System.nanoTime();
      var0.diskCompletion = deadline(var29, var0.diskCompletion, Math.max(var14, var11));
      var0.diskHead = var1 + var2;
      var0.lastWrite = var3;
      waitUntil(var0.diskCompletion);
   }

   static boolean pull(CheckpointWire var0, PrintWriter var1, int var2, int var3, byte[] var4, int var5) throws IOException {
      var1.println("GETB " + Integer.toUnsignedString(var2) + " " + var3);
      String var6 = var0.readLine();
      if ("INVALID".equals(var6)) {
         return false;
      } else if (!"BYTES".equals(var6)) {
         throw new IOException("Invalid transfer header");
      } else {
         var0.input.readFully(var4, var5, var3);
         return true;
      }
   }

   private static boolean mediaOperation(int var0) {
      return switch (var0) {
         case 1, 2, 15, 19, 21, 23, 24, 25 -> true;
         default -> false;
      };
   }

   static boolean defer(GuestBus var0, int var1, int var2, int var3, int var4, NBTTagCompound var5) {
      if (var1 == 9 && mediaOperation(var2) && var0.hasDisk && var0.mechanics != null && var0.mechanics.arrayCold && DriveSounds.kind(var0.driveModel) >= 0) {
         if (var3 >= 0 && (var2 != 1 && var2 != 2 || (var3 & 3) == 0 && var3 <= var0.diskCapacity - 4) && (var2 != 24 || var4 != 0)) {
            if (var2 == 1 || var2 == 15 || var2 == 21) {
               int var6 = var2 == 1 ? 4 : Math.min(var2 == 21 ? 16384 : 1024, var0.blocks().length - var3);
               if (var6 <= 0 || var0.readCache != null && var0.readCache.contains(var3, var6)
                     || var0.magtech != null && var0.magtech.contains(var3, var6)) {
                  return false;
               }
            }

            var5.func_74768_a("NasOp", var2);
            var5.func_74768_a("NasA", var3);
            var5.func_74768_a("NasB", var4);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   static int resume(GuestBus var0, NBTTagCompound var1, int var2, CheckpointWire var3, PrintWriter var4) throws IOException {
      int var5 = var1.func_74762_e("NasOp");
      if (var5 == 0) {
         return var2;
      } else if (mediaOperation(var5) && var0.hasDisk) {
         int var6 = var1.func_74762_e("NasA");
         int var7 = var1.func_74762_e("NasB");
         var0.diskHead = -1;
         var0.diskCompletion = System.nanoTime() + seekNanos(var0.driveModel);
         return var5 != 1 && var5 != 2 ? transfer(var0, 9, var5, var6, var7, var3, var4) : var0.request(0, 9, var5, var6, var7);
      } else {
         throw new IOException("Invalid pending network I/O");
      }
   }

   static int transfer(GuestBus var0, int var1, int var2, int var3, int var4, CheckpointWire var5, PrintWriter var6) throws IOException {
      if (var1 == 9 && var2 == 27) {
         if (var4 > 0 && var0.removableReply != null && var0.removableReply.length == var4) {
            var6.println("DATA " + Integer.toUnsignedString(var3) + " " + HexFormat.of().formatHex(var0.removableReply));
            if (!"OK".equals(var5.readLine())) {
               throw new IOException("Invalid removable buffer");
            } else {
               var0.removableReply = null;
               return var4;
            }
         } else {
            return 0;
         }
      } else if (var1 == 13) {
         PixelGpu var13 = var0.gpu;
         if (var13 == null
            || var13.back == null
            || var4 <= 0
            || var4 > (var2 == 7 ? 4096 : 65536)
            || var13.offset < 0
            || var13.offset > var13.back.length - var4) {
            return 0;
         } else if (var2 == 45 && var4 > var13.acceleratorBytes) {
            return 0;
         } else {
            var13.writable();
            if (!pull(var5, var6, var3, var4, var13.back, var13.offset)) {
               return 0;
            } else {
               var13.offset += var4;
               var13.mixedGraphics = true;
               if (var2 == 45) {
                  var13.acceleratorBytes -= var4;
               }

               return var4;
            }
         }
      } else if (var1 == 9 && var2 == 23) {
         byte[] var12 = new byte[32768];
         return pull(var5, var6, var4, var12.length, var12, 0) ? StagedWrites.append(var0, var3, var12) : 0;
      } else if (var1 == 9 && var2 == 24) {
         return StagedWrites.finish(var0, var3, var4);
      } else if (var1 == 9 && var2 == 25) {
         if (var0.hasDisk && var0.stagedWrites == null && var3 >= 1040 && var3 <= 16384 && (var3 & 7) == 0) {
            byte[] var11 = new byte[var3];
            if (!pull(var5, var6, var4, var3, var11, 0)) {
               return 0;
            } else {
               byte[] var15 = compact(var0.blocks(), var11, var0.diskCapacity);
               if (var15 == null) {
                  return 0;
               } else {
                  boolean var9 = var15.length < var0.blocks().length;
                  var0.writes = var15;
                  var0.diskAccess(0, 512, true);
                  if (var9 && var0.mechanics != null) {
                     var0.mechanics.signal(DriveSounds.kind(var0.driveModel), 8);
                  }

                  return 1;
               }
            }
         } else {
            return 0;
         }
      } else if (var2 == 19) {
         byte[] var10 = new byte[1024];
         if (!pull(var5, var6, var4, 1024, var10, 0)) {
            return 0;
         } else {
            int var14 = var0.writeBlock(var3, var10);
            if (var14 == 1024
               && var0.mechanics != null
               && var10[156] == 68
               && var10[8] == 0
               && new String(var10, 0, 8, StandardCharsets.US_ASCII).equals(".deleted")
               && new String(var10, 257, 5, StandardCharsets.US_ASCII).equals("ustar")) {
               var0.mechanics.signal(DriveSounds.kind(var0.driveModel), 8);
            }

            return var14;
         }
      } else {
         byte[] var7 = var1 == 9 ? var0.blocks() : var0.optical.bytes;
         if (var3 >= 0 && var3 < var7.length) {
            int var8 = Math.min(var2 == 21 ? 16384 : 1024, var7.length - var3);
            if (var1 == 9) {
               var0.diskAccess(var3, var8, false);
            } else {
               optical(var0, var3, var8);
            }

            var6.println("DATA " + Integer.toUnsignedString(var4) + " " + HexFormat.of().formatHex(var7, var3, var3 + var8));
            if (!"OK".equals(var5.readLine())) {
               throw new IOException("Invalid guest read buffer");
            } else {
               return var8;
            }
         } else {
            return 0;
         }
      }
   }

   static byte[] compact(byte[] var0, byte[] var1, int var2) {
      ByteBuffer var3 = ByteBuffer.wrap(var1).order(ByteOrder.LITTLE_ENDIAN);
      var3.position(1024);
      if (var3.get() != var0.length) {
         return null;
      } else {
         int var4 = var3.get();
         int var5 = 0;
         if (var4 >= 1024 && var4 <= var0.length && var4 <= var2) {
            byte[] var6 = new byte[var4];

            while (var3.hasRemaining()) {
               int var7 = var3.get();
               int var8 = var3.get();
               if (var8 <= 0 || (var8 & 511) != 0 || var8 > var4 - var5) {
                  return null;
               }

               if (var7 >= 0) {
                  if ((var7 & 511) != 0 || var7 > var0.length - var8) {
                     return null;
                  }

                  System.arraycopy(var0, var7, var6, var5, var8);
               } else if (var7 != -1 && var7 != -2) {
                  if (var7 != -3) {
                     return null;
                  }
               } else {
                  if (var8 != 512) {
                     return null;
                  }

                  System.arraycopy(var1, (-var7 - 1) * 512, var6, var5, var8);
               }

               var5 += var8;
            }

            return var5 == var4 ? var6 : null;
         } else {
            return null;
         }
      }
   }
}
