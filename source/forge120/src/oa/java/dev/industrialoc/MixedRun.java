package dev.industrialoc;



import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.ProcessBuilder.Redirect;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

final class MixedRun {
   private static final Semaphore slots = new Semaphore(RayPool.LIMIT);
   private final List<MixedRun.Worker> workers = new ArrayList<>();
   private final int lanes;
   private final int hosts;
   final int[] profile;
   final int local;
   final int remote;
   final double fraction;
   private final double cpuNsPerGas;
   private final long memoryNs;
   private volatile boolean closed;
   long debt;
   int digest;
   int frame;
   private boolean reserved;

   static void stop(DiskGuest var0) {
      MixedRun var1 = var0.mixed;
      var0.mixed = null;
      if (var1 != null) {
         var1.close();
      }
   }

   static long debit(long var0, DiskGuest var2) {
      MixedRun var3 = var2.mixed;
      if (var3 != null && var0 > 0L) {
         long var4 = Math.min(var0, var3.debt);
         var3.debt -= var4;
         return var0 - var4;
      } else {
         return var0;
      }
   }

   static int request(DiskGuest var0, IocClock var1, int var2) {
      try {
         if (var2 == 14) {
            stop(var0);
            return 0;
         } else if (var2 != 10 && var2 != 11) {
            MixedRun var5 = var0.mixed;
            if (var5 != null && !var5.closed) {
               return switch (var2) {
                  case 12 -> var5.advance(var1);
                  case 13 -> var5.digest;
                  default -> -1;
                  case 15 -> var5.profile[0];
                  case 16 -> var5.profile[1];
                  case 17 -> var5.local;
                  case 18 -> var5.remote;
                  case 19 -> (int)Math.round(var5.fraction * 1000.0);
                  case 20 -> (int)(var5.memoryNs / 1000L);
               };
            } else {
               return -1;
            }
         } else {
            RayPool.stop(var0);
            MixedRun var3 = new MixedRun(var1, var2 == 11);
            var0.mixed = var3;
            var3.start();
            return var3.lanes;
         }
      } catch (Exception var4) {
         stop(var0);
         var4.printStackTrace();
         return -1;
      }
   }

   MixedRun(IocClock var1, boolean var2) {
      this.lanes = var2 ? Bounds.clamp((long)var1.logicalThreads, 1, 256) : 1;
      this.hosts = Math.min(this.lanes, RayPool.LIMIT);
      int var3 = Math.max(1, var1.physicalCores);
      int var4 = Math.max(1, this.lanes / var3);
      double var5 = 0.0;
      double var7 = var1.baseFuel > 0L && var1.dramProfile != null ? (double)var1.baseFuel / var1.a : 1.0;

      for (int var9 = 0; var9 < this.lanes; var9++) {
         int var10 = (255 - var9) / this.lanes + 1;
         long var11 = Processor.jobFuel(var1, var4, var4, var9);
         var5 = Math.max(var5, 5.0E7 * var10 / (256.0 * var11 * var7));
      }

      this.cpuNsPerGas = var5;
      this.profile = var1.dramProfile == null ? new int[5] : var1.dramProfile;
      this.local = this.profile[4];
      boolean var18 = this.profile[1] > 0 && this.profile[3] > 0;
      this.remote = var18 ? (int)Math.round(this.local * 1.6) : 0;
      double var19 = var18 ? (double)this.profile[2] / (this.profile[2] + this.profile[3]) : 1.0;
      this.fraction = var18 && this.lanes > 1 ? 0.125 + 0.75 * Math.abs(0.5 - var19) : 0.0;
      double var12 = this.lanes == 1 ? 1.0 : var19;
      double var14 = this.profile[0] > 0 ? 5.24288E8 * var12 / this.profile[0] : 0.0;
      if (var18) {
         var14 = Math.max(var14, 5.24288E8 * (1.0 - var12) / this.profile[1]);
      }

      double var16 = 65536.0 * (this.local + (this.remote - this.local) * this.fraction) / Math.min(var3, this.lanes);
      this.memoryNs = Math.round(Math.max(var14, var16));
   }

   private void start() throws IOException {
      synchronized (this) {
         if (this.closed || !slots.tryAcquire(this.hosts)) {
            throw new IOException("Mixed workers busy");
         }

         this.reserved = true;
         Path var2 = CaseWasm.assets();
         Path var3 = RayPool.extract(var2);
         CompletableFuture.delayedExecutor(30L, TimeUnit.SECONDS).execute(this::close);

         for (int var4 = 0; var4 < this.hosts; var4++) {
            MixedRun.Worker var5 = new MixedRun.Worker(var2, var3);
            this.workers.add(var5);
            var5.send(0);
         }
      }

      for (int var1 = 0; var1 < this.hosts; var1++) {
         MixedRun.Worker var9 = this.workers.get(var1);
         var9.receive(40, 0);
         var9.send(65536 + this.hosts * 256 + var1);
      }

      for (MixedRun.Worker var10 : this.workers) {
         var10.receive(41, 0);
      }
   }

   private int advance(IocClock var1) throws IOException {
      for (MixedRun.Worker var3 : this.workers) {
         var3.send(1);
      }

      long var6 = 0L;
      this.digest = 0;

      for (MixedRun.Worker var5 : this.workers) {
         var6 += var5.receive(41, 1);
         this.digest = this.digest ^ var5.sum;
      }

      this.debt = this.debt + Math.round((var6 * this.cpuNsPerGas + this.memoryNs) * var1.a / 5.0E7);
      return ++this.frame;
   }

   private synchronized void close() {
      if (!this.closed) {
         this.closed = true;

         for (MixedRun.Worker var2 : this.workers) {
            var2.process.destroyForcibly();
         }

         if (this.reserved) {
            slots.release(this.hosts);
         }
      }
   }

   private static final class Worker {
      final Process process;
      final BufferedReader in;
      final PrintWriter out;
      int tick;
      int sum;

      Worker(Path var1, Path var2) throws IOException {
         ProcessBuilder var3 = new ProcessBuilder(var1.resolve("industrial-worker.exe").toString(), var2.toString(), "0", var2 + ".unused");
         var3.environment().put("IOC_WORLD_TICKS", "0");
         var3.environment().put("IOC_UPTIME_TICKS", "0");
         var3.redirectError(Redirect.DISCARD);
         this.process = var3.start();
         this.in = this.process.inputReader();
         this.out = new PrintWriter(this.process.getOutputStream(), true);
      }

      void send(int var1) {
         this.out.println("STEP " + ++this.tick + " 1 " + var1 + " 2000000000");
      }

      long receive(int var1, int var2) throws IOException {
         String var3 = this.in.readLine();
         if (var3 != null && var3.startsWith("PAUSED 1 13 " + var1 + " ")) {
            String[] var4 = var3.split(" ");
            if (Integer.parseInt(var4[5]) != var2) {
               throw new IOException("Unexpected frame");
            } else {
               this.sum = Integer.parseUnsignedInt(var4[4]);
               return Long.parseLong(var4[6]);
            }
         } else {
            throw new IOException("Mixed worker stopped: " + var3);
         }
      }
   }
}
