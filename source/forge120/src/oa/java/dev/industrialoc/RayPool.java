package dev.industrialoc;



import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.lang.ProcessBuilder.Redirect;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicLong;

final class RayPool {
   static final int TILES = 540;
   static final int LIMIT = Math.max(1, IocClock.workerThreads);
   private static final ExecutorService pool = new ThreadPoolExecutor(LIMIT, LIMIT, 30L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64), var0 -> {
      Thread var1 = new Thread(var0, "RedBench WASM");
      var1.setDaemon(true);
      return var1;
   });
   private final Queue<RayPool.Tile> finished = new ConcurrentLinkedQueue<>();
   private final Set<Process> running = ConcurrentHashMap.newKeySet();
   private static final int[] ORDER = spiral();
   private int cursor;
   private final AtomicIntegerArray active;
   private final PriorityQueue<Integer> ready;
   private final long[] assigned;
   final long[] budget;
   final long[] used;
   final byte[] image = new byte[259200];
   private volatile boolean cancelled;
   private int count;
   private static Path kernel;
   private static Path shaderKernel;
   private static Path renderer;
   private static Path nativeShader;
   final long shaderPeak;
   final int bandwidth;
   final int warp;
   private long pendingSlots;
   private long totalInstructions;
   final String title;
   volatile boolean nativeUsed;
   private boolean first = true;
   private static final double GAS_SCALE = 594.6;

   private static int[] spiral() {
      int[] var0 = new int[540];
      int var1 = 14;
      int var2 = 8;
      int var3 = 1;
      int var4 = 0;
      int var5 = 0;

      for (int var6 = 1; var5 < 540; var6++) {
         for (int var7 = 0; var7 < 2; var7++) {
            for (int var8 = 0; var8 < var6; var8++) {
               if (var1 >= 0 && var1 < 30 && var2 >= 0 && var2 < 18) {
                  var0[var5++] = var2 * 30 + var1;
               }

               var1 += var3;
               var2 += var4;
            }

            int var9 = var3;
            var3 = -var4;
            var4 = var9;
         }
      }

      return var0;
   }

   private synchronized int take() {
      if (!this.cancelled && this.cursor != 540) {
         int var1 = this.ready.remove();
         this.active.set(var1, ORDER[this.cursor++] + 1);
         return var1;
      } else {
         return -1;
      }
   }

   private synchronized void complete(RayPool.Tile var1) {
      this.assigned[var1.lane] = this.assigned[var1.lane] + var1.gas;
      this.active.set(var1.lane, 0);
      this.ready.add(var1.lane);
      this.finished.add(var1);
   }

   private static synchronized Path nativeShader(Path var0) throws IOException {
      if (nativeShader == null) {
         Path var6;
         try (InputStream var1 = RayPool.class.getResourceAsStream("/assets/industrialoc/wasm/redbench-shader.exe")) {
            if (var1 != null) {
               var6 = Files.createTempFile(var0, "redbench-shader-", ".exe");
               var6.toFile().deleteOnExit();
               Files.copy(var1, var6, StandardCopyOption.REPLACE_EXISTING);
               nativeShader = var6;
               return nativeShader;
            }

            var6 = null;
         }

         return var6;
      } else {
         return nativeShader;
      }
   }

   static synchronized Path renderer(Path var0) throws IOException {
      if (renderer == null) {
         try (InputStream var1 = RayPool.class.getResourceAsStream("/assets/industrialoc/wasm/redbench-renderer.exe")) {
            if (var1 == null) {
               throw new IOException("Missing RedBench interpreter");
            }

            Path var2 = Files.createTempFile(var0, "redbench-", ".exe");
            var2.toFile().deleteOnExit();
            Files.copy(var1, var2, StandardCopyOption.REPLACE_EXISTING);
            renderer = var2;
         }
      }

      return renderer;
   }

   static synchronized Path extract(Path var0) throws IOException {
      return extract(var0, false);
   }

   static synchronized Path extract(Path var0, boolean var1) throws IOException {
      if ((var1 ? shaderKernel : kernel) == null) {
         try (InputStream var2 = RayPool.class.getResourceAsStream("/assets/industrialoc/wasm/redbench-" + (var1 ? "shader" : "kernel") + ".wasm")) {
            if (var2 == null) {
               throw new IOException("Missing RedBench kernel");
            }

            Path var3 = Files.createTempFile(var0, "redbench-", ".wasm");
            var3.toFile().deleteOnExit();
            Files.copy(var2, var3, StandardCopyOption.REPLACE_EXISTING);
            if (var1) {
               shaderKernel = var3;
            } else {
               kernel = var3;
            }
         }
      }

      return var1 ? shaderKernel : kernel;
   }

   static void stop(DiskGuest var0) {
      MixedRun.stop(var0);
      TriangleShader.queue.remove(var0);
      SceneGpu.release(var0);
      RayPool var1 = var0.rays;
      var0.rays = null;
      if (var1 != null) {
         var1.cancel();
      }
   }

   static int timedRequest(
      GuestBus var0,
      int var1,
      int var2,
      int var3,
      int var4,
      int var5,
      DiskGuest var6,
      IocClock var7,
      CheckpointWire var8,
      PrintWriter var9,
      long var10,
      long var12
   ) throws IOException {
      if (var2 == 13 && var3 == 52 && var0.continuousInput) {
         return SceneGpu.request(var6, var0.gpu, var3, var4, var5, var8, var9, var10);
      } else {
         if (var2 == 13 && var3 == 49 && var5 == 1346454341 && var0.continuousInput) {
            long var14 = System.nanoTime();
            if (var4 - (int)(var14 / 1000000L) > (var10 - var14) / 1000000L) {
               return (int)(var14 / 1000000L);
            }
         }

         boolean var20 = var2 == 13 && var3 == 5 && var0.continuousInput && LiveScanout.playing(var6);
         if (var20 && var12 > 0L && var7.a > 0L) {
            long var15 = (long)(5.0E7 * (1.0 - (double)var12 / var7.a));
            long var17 = Math.min(var10 - 6000000L, LiveScanout.epochStart(var6, var10) + var15 - 5000000L);
            int var19 = request(var0, var1, var2, var3, var4, var5, var6, var7, var8, var9);
            if (var19 != 0) {
               LiveScanout.waitForFrame(var6, var17, 3000000L);
               LiveScanout.followMotion(var6, var10);
            }

            return var19;
         } else {
            return request(var0, var1, var2, var3, var4, var5, var6, var7, var8, var9);
         }
      }
   }

   static int request(GuestBus var0, int var1, int var2, int var3, int var4, int var5, DiskGuest var6, IocClock var7, CheckpointWire var8, PrintWriter var9) throws IOException {
      if (FastIo.handles(var2, var3)) {
         return FastIo.transfer(var0, var2, var3, var4, var5, var8, var9);
      } else if (var2 != 11 || var3 != 7 && var3 != 11) {
         if (var2 == 8 && var3 == 17 && var4 == 0 && var0.continuousInput) {
            for (int var19 = 0; var19 < 128; var19++) {
               int var11 = var0.request(var1, var2, var3, var4, var5);
               if (var11 == 0) {
                  var11 = LiveScanout.control(var6);
               }

               if (!LiveScanout.ignoreY(var6, var11)) {
                  return var11;
               }
            }

            return 0;
         } else if (var2 == 13 && var3 == 5 && var0.continuousInput) {
            int var18 = var0.request(var1, var2, var3, var4, var5);
            if (var18 != 0) {
               LiveScanout.present(var6, var0.gpu);
            }

            return var18;
         } else if (var2 == 13 && var3 == 47 && var5 == 1229869140) {
            var0.continuousInput = var4 != 0;
            if (var4 == 0) {
               LiveScanout.release(var6);
               SceneGpu.release(var6);
               TriangleShader.queue.remove(var6);
            }

            return 1;
         } else if (var2 == 13 && var3 == 50 && var4 == 0 && var5 == 1447642455 && var0.continuousInput) {
            return LiveScanout.interactiveView(var6);
         } else {
            if (var2 == 13 && var3 == 3 && var4 == 0 && var0.continuousInput && var0.gpu != null && var0.gpu.back == null) {
               IndexedShader.restoreDiscMode(var0.gpu, var0.optical);
            }

            if (var2 == 13 && var3 == 49 && var5 == 1346454341 && var0.continuousInput) {
               long var17 = System.nanoTime();
               int var12 = var4 - (int)(var17 / 1000000L);
               if (var12 >= 1 && var12 <= 10) {
                  long var13 = (var17 / 1000000L + var12) * 1000000L;
                  LiveScanout.waitForFrame(var6, var13, 0L);
                  return (int)(System.nanoTime() / 1000000L);
               } else {
                  return (int)(var17 / 1000000L);
               }
            } else if (var2 == 13 && var3 >= 51 && var3 <= 53) {
               return SceneGpu.request(var6, var0.gpu, var3, var4, var5, var8, var9);
            } else if (var2 == 13 && var3 == 48) {
               return TriangleShader.submit(var6, var0.gpu, var4, var5, var8, var9);
            } else if (var2 == 13 && var3 == 46) {
               return IndexedShader.submit(var0.gpu, var4, var5, var8, var9);
            } else if (var2 == 13 && var3 == 41) {
               return RectList.read(var0.gpu, var4, var5, var8, var9);
            } else if (var2 != 13 || var3 != 40 || var5 != 1380079922) {
               return var0.request(var1, var2, var3, var4, var5);
            } else if (var4 >= 10) {
               return MixedRun.request(var6, var7, var4);
            } else if (var4 == 6) {
               stop(var6);
               return 0;
            } else if (var4 != 1 && var4 != 2 && var4 != 7 && var4 != 8) {
               RayPool var16 = var6.rays;
               if (var16 == null) {
                  return -1;
               } else {
                  return var4 == 3 ? var16.poll(var0.gpu) : (var4 == 4 ? Arrays.hashCode(var16.image) : -1);
               }
            } else {
               stop(var6);
               Path var15 = CaseWasm.assets();
               if (var4 != 7
                  || var0.gpu != null && var0.gpu.width == 480 && var0.gpu.height == 270 && var0.gpu.format == 2 && var0.gpu.request(34, 0, 0) >= 240) {
                  var6.rays = new RayPool(var7, var4, renderer(var15), extract(var15, var4 == 7), var4 == 7 ? var0.gpu : null);
                  return var6.rays.budget.length;
               } else {
                  return -1;
               }
            }
         }
      } else {
         int var10 = var0.request(var1, var2, var3, var4, var5);
         if (var3 == 7 && var4 >= 0 && var4 < var0.optical.bytes.length) {
            FastIo.optical(var0, var4, Math.min(4, var0.optical.bytes.length - var4));
         }

         if (var3 == 11 && var10 == 1) {
            FastIo.optical(var0, var4, 2048);
            var0.diskAccess(var5, 2048, true);
         }

         return var10;
      }
   }

   RayPool(IocClock var1, boolean var2, Path var3, Path var4) {
      this(var1, var2 ? 2 : 1, var3, var4, null);
   }

   RayPool(IocClock var1, int var2, Path var3, Path var4, PixelGpu var5) {
      this.shaderPeak = var5 == null ? 0L : var5.shader.peak;
      this.warp = var5 == null ? 0 : var5.shader.arch.warp;
      this.bandwidth = var5 == null ? 0 : var5.request(26, 0, 0);
      int var6 = Math.max(1, Math.min(540, var2 == 8 ? var1.physicalCores : (var2 == 2 ? var1.logicalThreads : 1)));

      this.title = switch (var2) {
         case 2 -> "CPU / " + var6 + " THREADS";
         case 7 -> "GPU RT / " + var5.request(18, 0, 0) + " GPU" + (var5.shader.remoteCards == 0 ? "" : " + " + var5.shader.remoteCards + " QSFP");
         case 8 -> "CPU / " + var6 + " CORES";
         default -> "CPU / 1 THREAD";
      };
      if (var5 != null) {
         if (this.shaderPeak <= 0L || this.bandwidth <= 0) {
            throw new IllegalArgumentException("No GPU throughput");
         }

         var6 = LIMIT;
      }

      int var7 = Math.max(1, var6 / Math.max(1, var1.physicalCores));
      this.budget = new long[var6];
      this.used = new long[var6];

      for (int var8 = 0; var8 < var6; var8++) {
         this.budget[var8] = var5 == null ? Processor.jobFuel(var1, var7, var7, var8) : this.shaderPeak;
      }

      this.active = new AtomicIntegerArray(var6);
      this.assigned = new long[var6];
      this.ready = new PriorityQueue<>(
         Comparator.<Integer>comparingDouble(var1x -> (double)this.assigned[var1x] / this.budget[var1x]).thenComparingInt(var0 -> var0)
      );

      for (int var10 = 0; var10 < var6; var10++) {
         this.ready.add(var10);
      }

      try {
         for (int var11 = 0; var11 < Math.min(var6, LIMIT); var11++) {
            pool.execute(() -> this.work(var3, var4));
         }
      } catch (RejectedExecutionException var9) {
         this.cancel();
      }
   }

   void cancel() {
      this.cancelled = true;

      for (Process var2 : this.running) {
         var2.destroyForcibly();
      }
   }

   private boolean nativeTiles(Path var1) {
      Process var2;
      try {
         Path var3 = nativeShader(var1);
         if (var3 == null) {
            return false;
         }

         var2 = new ProcessBuilder(var3.toString()).redirectError(Redirect.DISCARD).start();
      } catch (IOException var24) {
         return false;
      }

      this.running.add(var2);
      AtomicLong var25 = new AtomicLong(System.nanoTime());
      watchdog(var2, var25);

      try {
         int var6;
         try (
            InputStream var4 = var2.getInputStream();
            OutputStream var5 = var2.getOutputStream();
         ) {
            while ((var6 = this.take()) >= 0) {
               int var7 = this.active.get(var6) - 1;
               var5.write(new byte[]{(byte)this.warp, (byte)var7, (byte)(var7 >> 8)});
               var5.flush();
               byte[] var8 = var4.readNBytes(484);
               if (var8.length != 484) {
                  throw new IOException("Incomplete shader tile");
               }

               int var9 = ByteBuffer.wrap(var8).order(ByteOrder.LITTLE_ENDIAN).getInt(480);
               if (var9 <= 0) {
                  throw new IOException("Missing shader work");
               }

               this.nativeUsed = true;
               var25.set(System.nanoTime());
               this.complete(new RayPool.Tile(var7, var6, (long)var9, var8));
            }
         } catch (Exception var22) {
            if (!this.cancelled) {
               var22.printStackTrace();
               this.cancel();
            }
         }
      } finally {
         var2.destroyForcibly();
         this.running.remove(var2);
      }

      return true;
   }

   private void work(Path var1, Path var2) {
      if (this.warp == 0 || !this.nativeTiles(var1.getParent())) {
         ProcessBuilder var3 = new ProcessBuilder(var1.toString(), var2.toString(), "0", var2 + ".unused");
         var3.environment().put("IOC_MEMORY_KIB", "1024");
         var3.environment().put("IOC_WORLD_TICKS", "0");
         var3.environment().put("IOC_UPTIME_TICKS", "0");
         var3.redirectError(Redirect.DISCARD);

         try {
            label224: {
               Process var4 = var3.start();
               this.running.add(var4);
               AtomicLong var5 = new AtomicLong(System.nanoTime());
               watchdog(var4, var5);

               try (
                  BufferedReader var6 = var4.inputReader();
                  PrintWriter var7 = new PrintWriter(var4.getOutputStream(), true);
               ) {
                  if (!this.cancelled) {
                     int var8 = 1;
                     var7.println("STEP 1 1 0 32000000");
                     if (!var6.readLine().startsWith("PAUSED 1 13 40 0 0 ")) {
                        throw new IOException("Kernel startup");
                     }

                     int var9;
                     while ((var9 = this.take()) >= 0) {
                        int var10 = this.active.get(var9) - 1;
                        long var11 = 0L;

                        String[] var13;
                        do {
                           var7.println("STEP " + ++var8 + " 1 " + (var10 | this.warp << 16) + " 2000000000");
                           var13 = var6.readLine().split(" ");
                           if (var13.length != 7 || !var13[0].equals("PAUSED")) {
                              throw new IOException("Kernel stopped");
                           }

                           var11 += Long.parseLong(var13[6]);
                        } while (var13[1].equals("0"));

                        int var14 = this.warp == 0 ? 480 : 484;
                        if (!var13[2].equals("13") || !var13[3].equals("40") || !var13[5].equals(var14 + "")) {
                           throw new IOException("Bad tile");
                        }

                        var7.println("DUMP " + var13[4] + " " + var14);
                        byte[] var15 = HexFormat.of().parseHex(var6.readLine());
                        if (var15.length != var14) {
                           throw new IOException("Short tile");
                        }

                        if (this.warp != 0) {
                           var11 = ByteBuffer.wrap(var15).order(ByteOrder.LITTLE_ENDIAN).getInt(480);
                           if (var11 <= 0L) {
                              throw new IOException("Missing shader work");
                           }
                        }

                        var5.set(System.nanoTime());
                        this.complete(new RayPool.Tile(var10, var9, var11, var15));
                     }
                     break label224;
                  }
               } finally {
                  var4.destroyForcibly();
                  this.running.remove(var4);
               }

               return;
            }
         } catch (Exception var28) {
            if (!this.cancelled) {
               var28.printStackTrace();
               this.cancel();
            }
         }
      }
   }

   private static void watchdog(Process var0, AtomicLong var1) {
      CompletableFuture.delayedExecutor(15L, TimeUnit.SECONDS).execute(() -> {
         if (var0.isAlive()) {
            if (System.nanoTime() - var1.get() > TimeUnit.SECONDS.toNanos(15L)) {
               var0.destroyForcibly();
            } else {
               watchdog(var0, var1);
            }
         }
      });
   }

   private void markers(byte[] var1) {
      for (int var2 = 0; var2 < this.active.length(); var2++) {
         int var3 = this.active.get(var2) - 1;
         if (var3 >= 0) {
            for (int var4 = 0; var4 < 4; var4++) {
               for (int var5 = 0; var5 < 7; var5++) {
                  int var6 = var5 < 4 ? var5 : 0;
                  int var7 = var5 < 4 ? 0 : var5 - 3;
                  int var8 = var3 % 30 * 16 + ((var4 & 1) == 0 ? var6 : 15 - var6);
                  int var9 = var3 / 30 * 15 + (var4 < 2 ? var7 : 14 - var7);
                  int var10 = 2 * (var9 * 480 + var8);
                  var1[var10] = -24;
                  var1[var10 + 1] = -3;
               }
            }
         }
      }
   }

   int poll(PixelGpu var1) {
      if (this.cancelled) {
         return -1;
      } else {
         int var2 = this.count;

         for (int var3 = 0; var3 < 54; var3++) {
            RayPool.Tile var4 = this.finished.peek();
            if (var4 == null) {
               break;
            }

            if (this.shaderPeak != 0L) {
               if (var1 == null || var1.format != 2 || var1.width != 480 || var1.height != 270 || var1.request(34, 0, 0) < 240) {
                  return -1;
               }

               if (this.pendingSlots == 0L) {
                  this.pendingSlots = var1.shader.raySlots(var4.gas);
               }

               if (var1.acceleratorBytes < 2400) {
                  break;
               }

               this.pendingSlots = this.pendingSlots - var1.shader.issue(this.pendingSlots);
               if (this.pendingSlots > 0L) {
                  break;
               }

               var1.acceleratorBytes -= 2400;

               for (int var5 = 0; var5 < 240; var5++) {
                  int var6 = var4.data[2 * var5] & 255 | (var4.data[2 * var5 + 1] & 255) << 8;
                  var1.request(31, var5, var6);
               }

               this.totalInstructions = this.totalInstructions + var4.gas;
            }

            this.finished.remove();
            this.used[var4.lane] = this.used[var4.lane] + var4.gas;
            if (this.shaderPeak != 0L) {
               for (int var12 = 0; var12 < 240; var12++) {
                  int var15 = var1.request(32, var12, 0);
                  int var7 = ((var4.id / 30 * 15 + var12 / 16) * 480 + var4.id % 30 * 16 + var12 % 16) * 2;
                  this.image[var7] = (byte)var15;
                  this.image[var7 + 1] = (byte)(var15 >> 8);
               }
            } else {
               for (int var13 = 0; var13 < 15; var13++) {
                  System.arraycopy(var4.data, var13 * 32, this.image, ((var4.id / 30 * 15 + var13) * 480 + var4.id % 30 * 16) * 2, 32);
               }
            }

            this.count++;
         }

         if ((var2 != this.count || this.first) && var1 != null && var1.width == 480 && var1.height == 270 && var1.format == 2 && var1.back != null) {
            var1.writable();
            System.arraycopy(this.image, 0, var1.back, 0, this.image.length);
            if (this.count < 540) {
               this.markers(var1.back);
               String var8 = " " + this.title + "   " + this.count + "/540 ";

               for (int var11 = 0; var11 < var8.length(); var11++) {
                  ColorSurface.cell(var1, var11 + 1, var8.charAt(var11), this.warp != 0 ? 5496037 : 7989165, 725536, 60, 8, 14, 5);
               }
            }

            this.first = false;
            var1.request(5, 0, 0);
         }

         if (this.count < 540) {
            return 0;
         } else if (this.shaderPeak != 0L) {
            double var10 = Math.max((double)this.totalInstructions / var1.shader.traceRate, 1296000.0 / this.bandwidth);
            return Math.max(1, (int)Math.round(500.0 * var10));
         } else {
            double var9 = 0.0;

            for (int var14 = 0; var14 < this.used.length; var14++) {
               var9 = Math.max(var9, 500.0 * this.used[var14] / this.budget[var14] / 594.6);
            }

            return Math.max(1, (int)Math.round(var9));
         }
      }
   }

   private record Tile(int id, int lane, long gas, byte[] data) {
   }
}
