package dev.industrialoc;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayDeque;
import java.util.WeakHashMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

final class InstallIo {
   private static final WeakHashMap<Future<?>, InstallIo> active = new WeakHashMap<>();
   private static final int READ = 0;
   private static final int WRITE = 1;
   private static final int DISC = 2;
   private final ArrayDeque<InstallIo.Span> queue = new ArrayDeque<>();
   private final BootDrive.Model model;
   private final int lanes;
   private long start;
   private int cursor;
   private boolean started;
   final DriveSounds.Activity activity = new DriveSounds.Activity();

   static boolean ready(Future<?> var0, CaseWasm var1, ItemStack var2, byte[] var3) {
      if (!var0.isDone()) {
         return false;
      } else if (!var0.isCancelled() && var2 != null && var3 != null && var2.getItem() instanceof BootDrive var4) {
         BlockEntity machine = var1.hardware instanceof RackBlade blade ? blade.rack : (var1.hardware instanceof BlockEntity tile ? tile : null);
         BlockEntity source = NetBoot.soundSource(var2, machine);
         ItemStack disk = NetBoot.soundDisk(var2);
         InstallIo var13 = active.get(var0);
         if (var13 == null) {
            Object var6;
            try {
               var6 = var0.get();
            } catch (InterruptedException var11) {
               Thread.currentThread().interrupt();
               return true;
            } catch (CancellationException | ExecutionException var12) {
               return true;
            }

            byte[] var7 = var6 instanceof InstallIo.Image var9
               ? var9.blocks()
               : (var6 instanceof InstallationCD.Reply var8 && var8.code == 0 ? var8.writes : null);
            if (var7 == null || var7.length == 0) {
               return true;
            }

            boolean ready = disk == var2 ? DriveSounds.localInstallReady(source, disk) : DriveSounds.arrayReady(source, disk);
            if (!ready) return false;

            var13 = new InstallIo(var4.driveModel, StripedDrive.lanes(disk), var3, var7, System.nanoTime());
            var13.activity.pageOffset = NetBoot.soundOffset(var2);
            active.put(var0, var13);
         }

         boolean var14 = var13.advance(System.nanoTime());
         DriveSounds.flushStorage(var13.activity, source, disk);
         if (var13.activity.pending.getAndSet(0) != 0) {
            DriveSounds.opticalTransfer(DriveSounds.of(var1.root()).optical, !var13.started);
            var13.started = true;
         }

         if (var14) {
            active.remove(var0);
         }

         return var14;
      } else {
         return true;
      }
   }

   private static int dataAt(byte[] var0) {
      if (var0.length >= 512 && var0[510] == 85 && var0[511] == -86 && var0[466] == -37) {
         long var1 = 512L * BootDrive.word(var0, 470);
         return var1 >= 1536L && var1 <= 2147483647L ? (int)var1 : 0;
      } else {
         return 0;
      }
   }

   InstallIo(BootDrive.Model var1, int var2, byte[] var3, byte[] var4, long var5) {
      this.model = var1;
      this.lanes = Math.max(1, var2);
      this.start = var5;
      int var7 = dataAt(var3);
      int var8 = dataAt(var4);
      boolean var9 = var7 > 0 && var8 > 0;
      int var10 = var9 ? Math.min(var8, var4.length) : var4.length;
      if (var3.length > 0) {
         this.disk(0, 0, Math.min(var3.length, var9 ? var7 : 512));
      }

      int var11 = (var10 + 2047) / 2048;
      this.queue.add(new InstallIo.Span(2, 0, var10, FastIo.discTime(2048L * var11, true)));
      if (var9) {
         boolean var12 = var4.length > 784 && (var4[777] == 66 || var4[777] == 80);
         if (var7 != var8 || var3.length != var4.length || var12) {
            this.disk(0, var7, var3.length - var7);
            this.disk(1, var8, var4.length - var8);
         }
      }

      this.disk(1, 0, var10);
   }

   private void disk(int var1, int var2, int var3) {
      if (var3 > 0) {
         int var4 = var1 == 1 ? Math.min(FastIo.writeBurst(model, lanes), var3) : var3;
         this.span(var1, var2, var4, var1);
         if (var3 > var4) {
            this.span(var1, var2 + var4, var3 - var4, 6);
         }
      }
   }

   private void span(int var1, int var2, int var3, int var4) {
      double var5 = 1024.0 * (var4 == WRITE ? FastIo.burstRate(model) : FastIo.rate(model, var4)) * this.lanes;
      long var7 = (long)Math.ceil(var3 * 1.0E9 / var5);
      this.queue.add(new InstallIo.Span(var1, var2, var3, var7));
   }

   boolean advance(long var1) {
      while (!this.queue.isEmpty()) {
         InstallIo.Span var3 = this.queue.getFirst();
         long var4 = Math.max(0L, var1 - this.start);
         int var6 = var4 >= var3.duration ? var3.bytes : (int)(var3.bytes * ((double)var4 / var3.duration));
         if (var6 > this.cursor) {
            if (var3.op == 2) {
               this.activity.signal(0, 1);
            } else if (DriveSounds.kind(this.model) >= 0) {
               int var7 = var3.address + this.cursor;
               boolean var8 = this.cursor == 0 && var7 != 65536 || var7 >>> 17 != var3.address + var6 - 1 >>> 17;
               this.activity.touch(var7, var6 - this.cursor, this.lanes, null);
               this.activity.disk(this.model, var3.op == 1, model != BootDrive.Model.X30K && var8, var6 - this.cursor);
            }
         }

         if (var6 < var3.bytes) {
            this.cursor = var6;
            return false;
         }

         this.start = this.start + var3.duration;
         this.cursor = 0;
         this.queue.removeFirst();
      }

      return true;
   }

   interface Image {
      byte[] blocks();
   }

   private record Span(int op, int address, int bytes, long duration) {
   }
}
