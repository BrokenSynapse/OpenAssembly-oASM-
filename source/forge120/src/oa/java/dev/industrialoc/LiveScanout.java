package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.locks.LockSupport;

final class LiveScanout {
   private static final Map<DiskGuest, LiveScanout> feeds = new WeakHashMap<>();
   private final String id = UUID.randomUUID().toString();
   private volatile LiveScanout.Frame latest;
   private PixelDisplay display;
   final LiveScanout.Controls controls = new LiveScanout.Controls();
   private static final byte[] DOOM = "DOOM needs a display with 160 KiB".getBytes(StandardCharsets.US_ASCII);
   private static final Map<byte[], Boolean> legacy = new WeakHashMap<>();
   private boolean horizontalOnly;
   private long lastMotion;
   private long publishedMotion;
   private boolean game;
   private boolean interactive;
   private volatile long lastView;
   private volatile Thread waiter;
   private long budget = 40000000L;
   private byte[] font;
   private boolean indexedScene;
   private final LiveScanout.Pacer pacer = new LiveScanout.Pacer();

   static boolean doom(byte[] var0) {
      int var1 = var0.length - DOOM.length;

      for (int var2 = 0; var2 <= var1; var2++) {
         if (var0[var2] == DOOM[0] && Arrays.equals(var0, var2, var2 + DOOM.length, DOOM, 0, DOOM.length)) {
            return true;
         }
      }

      return false;
   }

   static void program(DiskGuest var0, byte[] var1) {
      boolean var2;
      synchronized (legacy) {
         var2 = legacy.computeIfAbsent(var1, LiveScanout::doom);
      }

      feed(var0).horizontalOnly = var2;
   }

   static boolean ignoreY(DiskGuest var0, int var1) {
      return (var1 & 1358888960) == 1090322432 && feed(var0).horizontalOnly;
   }

   static int control(DiskGuest var0) {
      LiveScanout var1 = feed(var0);
      int var2 = var1.controls.read();
      if (var2 >>> 16 == 16638 || var2 >>> 16 == 16637) {
         var1.lastMotion = System.nanoTime();
      }

      return var2;
   }

   static int interactiveView(DiskGuest var0) {
      LiveScanout var1 = feed(var0);
      var1.game = true;
      var1.font = null;
      int var2 = var1.controls.takeX();
      if (var2 != 0) {
         var1.lastMotion = System.nanoTime();
      }

      return 1090387968 | var2 & 65535;
   }

   static void waitForFrame(DiskGuest var0, long var1, long var3) {
      LiveScanout var5 = feed(var0);
      if (var1 - System.nanoTime() > var3) {
         var5.waiter = Thread.currentThread();

         long var6;
         try {
            while ((var6 = var1 - System.nanoTime()) > var3 && !Thread.currentThread().isInterrupted()) {
               LockSupport.parkNanos(var6);
            }
         } finally {
            var5.waiter = null;
         }
      }
   }

   static long epochBudget(DiskGuest var0) {
      LiveScanout var1 = feed(var0);
      boolean var2 = var1.lastView != 0L && System.nanoTime() - var1.lastView < 250000000L;
      return var1.budget = var1.interactive && var2 ? (var1.indexedScene ? 38000000L : 35000000L) : 40000000L;
   }

   static long epochStart(DiskGuest var0, long var1) {
      return var1 - feed(var0).budget;
   }

   static void followMotion(DiskGuest var0, long var1) {
      LiveScanout var3 = feed(var0);
      long var4 = System.nanoTime();
      if (var3.lastMotion != 0L && var4 - var3.lastMotion < 10000000L && var4 - var3.lastView < 12000000L) {
         var3.controls.nextSample(var3.lastMotion, Math.min(var3.lastMotion + 9000000L, var1 - 6000000L));
      }
   }

   static boolean playing(DiskGuest var0) {
      LiveScanout var1 = feed(var0);
      return var1.game && var1.lastView != 0L && System.nanoTime() - var1.lastView < 250000000L;
   }

   static void triangle(DiskGuest var0, boolean var1, byte[] var2) {
      LiveScanout var3 = feed(var0);
      var3.game = var1;
      var3.indexedScene = var1;
      var3.font = var2;
   }

   static synchronized LiveScanout feed(DiskGuest var0) {
      return feeds.computeIfAbsent(var0, var0x -> new LiveScanout());
   }

   static void bind(DiskGuest var0, CompoundTag var1) {
      if (var0 != null) {
         LiveScanout var2 = feed(var0);
         var2.controls.connected(var1.getInt("Ps2Inputs"));
         var1.putString("LocalVideo", var2.id);
      }
   }

   static void present(DiskGuest var0, PixelGpu var1) {
      if (var1 != null && var1.front != null && (var1.format == 1 || var1.format == 2) && var1.front.length == var1.width * var1.height * var1.format) {
         LiveScanout var2 = feed(var0);
         var2.latest = new LiveScanout.Frame(var1.sequence, var1.front, var1.publishedPalette, var1.width, var1.height);
         long var3 = System.nanoTime();
         synchronized (var2.pacer) {
            var2.pacer.offer(var2.latest, var3, var2.game, var1.format == 1 ? var2.font : null);
            if (var2.game && var2.lastMotion != var2.publishedMotion) {
               var2.pacer.immediate();
            }
         }

         var2.publishedMotion = var2.lastMotion;
         var2.interactive = var2.game;
         var2.game = false;
         var2.font = null;
      }
   }

   static synchronized LiveScanout lookup(CompoundTag var0) {
      if (!var0.getBoolean("GameInput")) {
         return null;
      } else {
         String var1 = var0.getString("LocalVideo");

         for (LiveScanout var3 : feeds.values()) {
            if (var3.id.equals(var1)) {
               return var3;
            }
         }

         return null;
      }
   }

   LiveScanout.Frame current() {
      return this.latest;
   }

   static PixelDisplay view(PixelDisplay var0) {
      if (var0 != null && var0.f == 1) {
         LiveScanout var1 = lookup(var0.guiText);
         return var1 == null ? var0 : var1.display(var0);
      } else {
         return var0;
      }
   }

   PixelDisplay display(PixelDisplay var1) {
      this.lastView = System.nanoTime();
      LiveScanout.Frame var3 = this.pacer.poll(this.lastView);
      Thread var4 = this.waiter;
      if (var4 != null) {
         LockSupport.unpark(var4);
      }

      if (var3 == null) {
         return var1;
      } else {
         if (this.display == null) {
            this.display = new PixelDisplay();
         }

         PixelDisplay var5 = this.display;
         var5.w = var3.width;
         var5.h = var3.height;
         var5.f = var3.pixels.length / (var3.width * var3.height);
         var5.revision = var3.sequence;
         var5.pixels = var3.pixels;
         var5.palette = var3.palette;
         return var5;
      }
   }

   static synchronized void release(DiskGuest var0) {
      feeds.remove(var0);
   }

   static final class Controls {
      private int x;
      private int y;
      private int mask = -1;
      volatile int ports;
      private volatile long sampled;
      private volatile Thread reader;

      synchronized void connected(int var1) {
         if (this.ports != var1) {
            this.ports = var1;
            this.release();
         }
      }

      synchronized void sample(int var1, int var2, int var3, boolean var4) {
         boolean var5 = (this.ports & 2) != 0;
         this.update(var5 ? var1 : 0, var5 ? var2 : 0, Desk.buttons(var3, this.ports), var4);
      }

      synchronized void update(int var1, int var2, int var3, boolean var4) {
         this.x = Bounds.clamp((long)this.x + var1, -32767, 32767);
         this.y = Bounds.clamp((long)this.y + var2, -32767, 32767);
         if (var4) {
            this.mask = var3;
         }

         this.sampled = System.nanoTime();
         Thread var5 = this.reader;
         if (var5 != null) {
            LockSupport.unpark(var5);
         }
      }

      void nextSample(long var1, long var3) {
         if (this.sampled <= var1) {
            this.reader = Thread.currentThread();

            try {
               long var5 = var3 - System.nanoTime();
               if (var5 > 0L && this.sampled <= var1) {
                  LockSupport.parkNanos(var5);
               }
            } finally {
               this.reader = null;
            }
         }
      }

      synchronized void release() {
         this.x = this.y = this.mask = 0;
      }

      synchronized int takeX() {
         int var1 = this.x;
         this.x = 0;
         return var1;
      }

      synchronized int read() {
         if (this.mask >= 0) {
            int var2 = this.mask;
            this.mask = -1;
            return 1090453504 | var2;
         } else if (this.x != 0) {
            return 1090387968 | this.takeX() & 65535;
         } else if (this.y != 0) {
            int var1 = this.y;
            this.y = 0;
            return 1090322432 | var1 & 65535;
         } else {
            return 0;
         }
      }
   }

   record Frame(int sequence, byte[] pixels, int[] palette, int width, int height) {
      Frame(int var1, byte[] var2, int[] var3) {
         this(var1, var2, var3, 320, 240);
      }
   }

   static final class Pacer {
      final ArrayDeque<LiveScanout.Pacer.Sample> waiting = new ArrayDeque<>(2);
      LiveScanout.Frame shown;
      private byte[] overlay;
      long arrived;
      long deadline;
      long drawn;
      long window;
      long worst;
      long period = 16666667L;
      long previousPoll;
      long pollPeriod;
      int count;
      int fps;
      int peakMs;

      synchronized void offer(LiveScanout.Frame var1, long var2, boolean var4, byte[] var5) {
         LiveScanout.Frame var6 = this.waiting.isEmpty() ? this.shown : this.waiting.getLast().frame;
         if (var6 != null && (var6.width != var1.width || var6.height != var1.height)) {
            this.waiting.clear();
            this.shown = null;
            this.arrived = this.deadline = this.drawn = this.window = this.worst = this.count = this.fps = this.peakMs = 0;
         }

         if (!var4) {
            this.waiting.clear();
            this.shown = var1;
            this.arrived = this.deadline = this.drawn = this.window = this.worst = this.count = this.fps = this.peakMs = 0;
         } else {
            if (this.arrived != 0L && var2 - this.arrived < 100000000L) {
               this.period = Bounds.clamp((this.period * 7L + var2 - this.arrived) / 8L, 3000000L, 20000000L);
            } else {
               this.waiting.clear();
               this.deadline = 0L;
               this.period = 16666667L;
            }

            this.arrived = var2;
            if (this.waiting.size() == 2) {
               this.waiting.removeFirst();
            }

            this.waiting.addLast(new LiveScanout.Pacer.Sample(var1, var2, var5));
         }
      }

      synchronized void immediate() {
         while (this.waiting.size() > 1) {
            this.waiting.removeFirst();
         }

         this.deadline = 0L;
      }

      synchronized LiveScanout.Frame poll(long var1) {
         long var3 = var1 - this.previousPoll;
         this.previousPoll = var1;
         if (var3 > 0L && var3 < 50000000L) {
            this.pollPeriod = this.pollPeriod == 0L ? var3 : (this.pollPeriod * 3L + var3) / 4L;
         }

         if (this.waiting.isEmpty()) {
            return this.shown;
         } else {
            while (this.waiting.size() > 1 && var1 - this.waiting.getFirst().time > 20000000L) {
               this.waiting.removeFirst();
            }

            boolean var5 = this.pollPeriod < this.period * 3L / 4L || this.deadline - var1 > this.pollPeriod / 2L;
            if (this.shown != null && this.waiting.size() == 1 && var1 < this.deadline && var5 && var1 - this.waiting.getFirst().time < 20000000L) {
               return this.shown;
            } else {
               LiveScanout.Pacer.Sample var6 = this.waiting.removeFirst();
               LiveScanout.Frame var7 = var6.frame;
               if (this.shown != null && this.shown.sequence == var7.sequence) {
                  return this.shown;
               } else {
                  this.deadline = var1 + this.period - Bounds.clamp(var1 - this.deadline, 0L, this.period / 4L);
                  if (this.drawn != 0L) {
                     this.worst = Math.max(this.worst, var1 - this.drawn);
                     this.count++;
                     if (var1 - this.window >= 1000000000L) {
                        this.fps = (int)Math.round(this.count * 1.0E9 / (var1 - this.window));
                        this.peakMs = (int)Math.min(999L, (this.worst + 500000L) / 1000000L);
                        this.count = 0;
                        this.window = var1;
                        this.worst = 0L;
                     }
                  } else {
                     this.window = var1;
                  }

                  this.drawn = var1;
                  if (var6.font != null) {
                     if (this.overlay == null || this.overlay.length != var7.pixels.length) {
                        this.overlay = new byte[var7.pixels.length];
                     }

                     byte[] var8 = this.overlay;
                     System.arraycopy(var7.pixels, 0, var8, 0, var8.length);
                     String var9 = this.fps == 0 ? "VIEW -- FPS  -- MS PEAK" : "VIEW " + this.fps + " FPS  " + this.peakMs + " MS PEAK";
                     int var10 = Math.min(var7.width / 320, var7.height / 240);

                     for (int var11 = 0; var11 < 8 * var10; var11++) {
                        int var12 = (3 * var10 + var11) * var7.width + var7.width - (var9.length() * 8 + 4) * var10;
                        Arrays.fill(var8, var12 - 2 * var10, var12 + (var9.length() * 8 + 2) * var10, (byte)2);

                        for (int var13 = 0; var13 < var9.length(); var13++) {
                           char var14 = var9.charAt(var13);
                           int var15 = (var14 >> 4) * 1024 + (var14 & 15) * 8 + var11 / var10 * 128;

                           for (int var16 = 0; var16 < 8 * var10; var16++) {
                              byte var17 = var6.font[var15 + var16 / var10];
                              if (var17 != 0) {
                                 var8[var12 + var13 * 8 * var10 + var16] = var17;
                              }
                           }
                        }
                     }

                     var7 = new LiveScanout.Frame(var7.sequence, var8, var7.palette, var7.width, var7.height);
                  }

                  return this.shown = var7;
               }
            }
         }
      }

      record Sample(LiveScanout.Frame frame, long time, byte[] font) {
      }
   }
}
