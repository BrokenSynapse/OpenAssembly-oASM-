package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class ClientWorker {
   // Each active game owns a serial executor. A slow import or disk read
   // in another title cannot hold up this game's frames or Cerberus.
   private final ThreadPoolExecutor pool;
   final GameCompute compute;
   static ThreadPoolExecutor gameExecutor(String title) {
      ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 1, 10L, TimeUnit.SECONDS,
         new ArrayBlockingQueue<>(1), task -> {
            Thread thread = new Thread(task, "OAsm game - " + title);
            thread.setDaemon(true);
            return thread;
         });
      executor.allowCoreThreadTimeOut(true);
      return executor;
   }
   private final DiskGuest runner = TaskMemory.privateGuest();
   private final KeyboardInput keys = new KeyboardInput();
   private final HybridTasks.App app;
   private final byte[] scratch = new byte[0];
   private final Callable<PlayerAssets> media;
   PrivateImport importing;
   GameMedia.Client floppy;
   final DriveSounds.Activity io = new DriveSounds.Activity();
   volatile boolean waitingForDisk;
   private PlayerAssets localDisk;
   private Magtech magtech;
   final GameAudio audio = new GameAudio();
   volatile Map<Integer, PlayerAssets.Clip> clips = Map.of();
   volatile boolean finished;
   int startSkill = -1;

   int continuation() {
      int code = state.getInt("Exit");
      return finished && failure == null && code >= 0x4f410100 && code <= 0x4f410104 ? code & 7 : -1;
   }
   private byte[] program;
   private long ticks;
   private volatile boolean busy;
   private volatile boolean stopped;
   volatile Exception failure;
   private volatile CompoundTag state;
   private final PixelDisplay screen = new PixelDisplay();
   private CompoundTag drawn;
   private static final String[] BLOCKED = new String[]{
      "Writes", "RmOp", "PeripheralCall0", "PeripheralCall1", "MediaCommand", "OsUpgrade", "TaskOp", "SpawnOffset", "SpawnImage"
   };

   ClientWorker(HybridTasks.App var1, CompoundTag var2) {
      this(var1, var2, null);
   }

   ClientWorker(HybridTasks.App var1, CompoundTag var2, Callable<PlayerAssets> var3) {
      this.app = var1;
      this.compute = new GameCompute(var1==HybridTasks.QUAKE || var1==HybridTasks.DOOM);
      this.pool = gameExecutor(var1.name());
      this.media = var3;
      this.state = var2 == null ? new CompoundTag() : var2;
      this.ticks = this.state.getLong("PrivateTicks");
      if (var2 != null) {
         this.controls(0);
      }
   }

   private static byte[] program(HybridTasks.App var0) throws IOException {
      if (var0 != HybridTasks.app(var0.id()) && var0 != HybridTasks.CAMPAIGN && var0 != HybridTasks.RUST) {
         throw new IOException("Unsupported private application");
      } else {
         byte[] var2;
         try (InputStream var1 = ClientWorker.class.getResourceAsStream("/assets/industrialoc/private/" + var0.module())) {
            if (var1 == null) {
               throw new IOException("Missing local application");
            }

            var2 = var1.readAllBytes();
         }

         return var2;
      }
   }

   void key(char var1, int var2) {
      if (var2 >= 1 && var2 <= 252) {
         synchronized (this.keys) {
            if (this.keys.length() <= 254) {
               char var4 = var2 != 28 && var2 != 156 ? var1 : 13;
               this.keys.appendEvent(var1, 1073741824 | var2 << 16 | var4);
               this.keys.appendEvent('\u0000', 1610612736 | var2 << 16 | var4);
            }
         }
      }
   }

   void controls(int var1) {
      LiveScanout.feed(this.runner).controls.update(0, 0, var1, true);
   }

   LiveScanout input(int var1) {
      if (this.app != HybridTasks.PACK && !this.stopped) {
         LiveScanout var2 = LiveScanout.feed(this.runner);
         var2.controls.connected(var1 & 3);
         return var2;
      } else {
         return null;
      }
   }

   void submit(ClientGrant var1) {
      if (!this.busy && !this.stopped && !this.finished && this.failure == null) {
         this.busy = true;

         try {
            pool.execute(() -> {
               try {
                  if (!this.stopped) {
                     this.step(var1);
                  }
               } catch (Exception var6) {
                  if (!this.stopped) {
                     this.failure = var6;
                  }
               } finally {
                  this.busy = false;
               }
            });
         } catch (RejectedExecutionException var3) {
            this.busy = false;
         }
      }
   }

   void step(ClientGrant var1) throws Exception {
      if (this.app.id() == var1.app && !this.stopped && var1.fuel > 0L && var1.bandwidth > 0 && var1.raster > 0) {
         if (this.program == null) {
            if (this.app != HybridTasks.PACK) {
               this.localDisk = this.importing == null ? this.media.call() : this.importing.advance(System.nanoTime(), this.floppy == null || var1.diskReady);
               if (this.localDisk == null) {
                  return;
               }

               if (this.importing != null && !Arrays.equals(this.importing.fingerprint, this.state.getByteArray("MediaFingerprint"))) {
                  this.state = new CompoundTag();
                  this.ticks = 0L;
               }

               byte[] args = this.localDisk.setup.clone();
               if (startSkill >= 0 && args.length == 12) args[1] = (byte)(startSkill + 1);
               this.state.putByteArray("ProgramArgs", args);
               this.clips = this.localDisk.effects();
               this.audio.localEffects = this.clips.keySet();
            }

            this.program = program(this.app);
         }

         if (!this.stopped) {
            if (floppy != null && !floppy.resume(state)) return;
            if (waitingForDisk && !var1.diskReady) return;
            IocClock var2 = new IocClock(++this.ticks, this.ticks, 1, 0, 1, this.app.ramKiB());
            var2.a = var2.b = Bounds.clamp(var1.fuel, 1L, IocClock.maxCoreFuel);
            var2.logicalThreads = var2.physicalCores = 1;
            var2.linkedCards = var2.linkLimit = 1;
            var2.videoBytes = this.app.vramBytes();
            var2.graphicsBandwidth = Math.max(1, var1.bandwidth);
            var2.rasterSamples = Math.max(1, var1.raster);
            var2.diskCapacity = 0;
            if (this.localDisk != null) {
               var2.audio = this.audio;
               var2.diskCapacity = this.localDisk.capacity();
               var2.driveModel = BootDrive.Model.SSD;
               if (floppy != null && importing != null) {
                  var2.driveModel = importing.request.model();
                  var2.diskLanes = importing.request.lanes();
                  if (var2.driveModel == BootDrive.Model.X30K) {
                     if (magtech == null) magtech = new Magtech(var2.diskLanes);
                     var2.magtech = magtech;
                  }
                  var2.mechanics = io;
               }
               var2.osMode = this.app == HybridTasks.QUAKE ? var1.mode : 1 + Resolution.tubeMode(MonitorModes.defaultIndex(true));
               if (this.app == HybridTasks.QUAKE) {
                  var2.videoBytes = Math.min(this.app.vramBytes(), var1.video);
                  var2.linkedCards = var1.cards;
                  var2.linkLimit = var1.limit;
                  var2.additionalGpuPercent = var1.extraGpu;
               }
            }

            KeyboardInput var3 = this.keys.copy();
            CompoundTag var4;
            compute.enter();
            try {
               var4 = runner.epoch(state,program,localDisk==null?scratch:localDisk.disk,1,var3,scratch,false,MediaView.NONE,var2);
            } finally {compute.leave();}
            if (this.localDisk != null) {
               waitingForDisk = var4.contains("NasOp");
               if (var4.contains("RmOp")) {
                  if (floppy != null) floppy.begin(var4.getByteArray("RmOp"), app);
                  var4.remove("RmOp");
                  var4.remove("RmReply");
                  var4.putInt("Reply", -4);
               }

               if (var4.contains("Writes")) {
                  this.localDisk.commit(var4.getByteArray("Writes"));
                  var4.remove("Writes");
               }
            }

            for (String var8 : BLOCKED) {
               if (var4.contains(var8)) {
                  throw new IOException("Unsupported private guest service");
               }
            }

            this.keys.consume(Bounds.clamp((long)var4.getInt("Consumed"), 0, var3.length()));
            var4.putLong("PrivateTicks", this.ticks);
            if (this.importing != null) {
               var4.putByteArray("MediaFingerprint", this.importing.fingerprint);
            }

            this.state = var4;
            this.finished = var4.getBoolean("Halted");
         }
      } else {
         throw new IOException("Invalid private task budget");
      }
   }

   String loading() {
      if (this.app == HybridTasks.PACK || this.stopped || LiveScanout.feed(this.runner).current() != null) {
         return null;
      } else if (this.importing != null && this.importing.status != null) {
         return this.importing.status;
      } else {
         String var1 = this.state.getString("TextCells").trim();
         return var1.isEmpty() ? "Opening local game..." : "Loading  /  " + var1;
      }
   }

   PixelDisplay view(PixelDisplay var1) {
      if (this.app != HybridTasks.PACK && !this.stopped) {
         LiveScanout var2 = LiveScanout.feed(this.runner);
         if (var2.current() != null) {
            return var2.display(var1);
         }
      }

      CompoundTag var7 = this.state.getCompound("Graphics");
      if (var7 == this.drawn) {
         return this.screen;
      } else {
         int var3 = var7.getInt("W");
         int var4 = var7.getInt("H");
         int format = var7.getInt("F");
         if (var3 > 0 && var4 > 0 && (format == 1 || format == 2)) {
            byte[] var5 = var7.getByteArray(var7.contains("Front") ? "Front" : "Back");
            int[] var6 = var7.getIntArray(var7.contains("VisiblePalette") ? "VisiblePalette" : "Palette");
            if (var5.length == (long)var3 * var4 * format && (format == 2 || var6.length == 256)) {
               this.screen.pixels = var5;
               this.screen.palette = var6;
               this.screen.w = var3;
               this.screen.h = var4;
               this.screen.f = format;
               this.screen.revision++;
               this.drawn = var7;
               return this.screen;
            } else {
               return var1;
            }
         } else {
            return var1;
         }
      }
   }

   CompoundTag close() {
      this.stopped = true;
      this.pool.shutdown();
      this.compute.close();
      this.runner.retire();
      return this.state;
   }
}
