package dev.industrialoc;



import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;

final class MotorMixer {
   static final int RATE = 32000;
   static final int BUFFER = 2400;
   private static final int CROSS = 4000;
   private static final MotorMixer.Take BROWN = MotorMixer.Take.load("brown");
   private static final MotorMixer.Take X30K = MotorMixer.Take.load("x30k");
   private static final MotorMixer.Take REX = MotorMixer.Take.load("rex");
   private final ArrayList<MotorMixer.Voice> voices = new ArrayList<>();
   private long frame;
   private float gain = 1.0F;
   private final float[] mix = new float[4800];

   synchronized MotorMixer.Voice add(boolean var1, int var2, boolean var3) {
      return add(var1 ? DriveSounds.REX : DriveSounds.BROWN, var2, var3);
   }

   synchronized MotorMixer.Voice add(int kind, int var2, boolean var3) {
      long var4 = this.frame;
      if (!var3) {
         for (MotorMixer.Voice var7 : this.voices) {
            if (var7.park == Long.MAX_VALUE && var7.fade == Long.MAX_VALUE) {
               var4 = Math.max(var4, var7.start + 8000L);
            }
         }
      }

      MotorMixer.Voice var8 = new MotorMixer.Voice(kind == DriveSounds.X30K ? X30K : kind == DriveSounds.REX ? REX : BROWN, var2, var3, var4);
      this.voices.add(var8);
      return var8;
   }

   synchronized void stop(MotorMixer.Voice var1, boolean var2) {
      if (var1.start >= this.frame) {
         this.voices.remove(var1);
      } else if (var2 && !(var1.cursor < var1.take.loop)) {
         long var3 = this.frame;

         for (MotorMixer.Voice var6 : this.voices) {
            if (var6.park != Long.MAX_VALUE) {
               var3 = Math.max(var3, var6.park + 3200L);
            }
         }

         var1.park = var3;
      } else {
         var1.fade = Math.min(var1.fade, this.frame);
      }
   }

   synchronized boolean empty() {
      return this.voices.isEmpty();
   }

   synchronized byte[] render() {
      Arrays.fill(this.mix, 0.0F);
      double var1 = 0.0;
      Iterator var3 = this.voices.iterator();

      while (var3.hasNext()) {
         MotorMixer.Voice var4 = (MotorMixer.Voice)var3.next();
         if (var4.start < this.frame + 2400L) {
            var1 += (var4.left * var4.left + var4.right * var4.right) * 0.5;
            if (!var4.mix(this.frame, this.mix)) {
               var3.remove();
            }
         }
      }

      this.frame += 2400L;
      float var10 = (float)(0.46 / Math.sqrt(Math.max(1.0, var1)));
      float var5 = (var10 - this.gain) / 2400.0F;
      ByteBuffer var6 = ByteBuffer.allocate(9600).order(ByteOrder.LITTLE_ENDIAN);

      for (int var7 = 0; var7 < this.mix.length; var7++) {
         if ((var7 & 1) == 0) {
            this.gain += var5;
         }

         double var8 = this.mix[var7] * this.gain;
         if (Math.abs(var8) > 0.59) {
            var8 = Math.copySign(0.59 + 0.26 * Math.tanh((Math.abs(var8) - 0.59) / 0.26), var8);
         }

         var6.putShort((short)Math.round(32767.0 * var8 * DriveSounds.HDD_GAIN));
      }

      this.gain = var10;
      return var6.array();
   }

   private record Take(int loop, int end, float[] data) {
      static MotorMixer.Take load(String var0) {
         String var1 = "/assets/industrialoc/sounds/drives/" + var0 + ".motor";

         try {
            MotorMixer.Take var12;
            try (InputStream var2 = MotorMixer.class.getResourceAsStream(var1)) {
               if (var2 == null) {
                  throw new IOException("Missing " + var1);
               }

               ByteBuffer var3 = ByteBuffer.wrap(var2.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
               int var4 = var3.getInt();
               int var5 = var3.getInt();
               int var6 = var3.getInt();
               if (var4 <= 0 || var5 <= var4 || var6 < 4000 || 2L * (var5 + var6) != var3.remaining()) {
                  throw new IOException("Invalid motor data " + var1);
               }

               float[] var7 = new float[var5 + var6];

               for (int var8 = 0; var8 < var7.length; var8++) {
                  var7[var8] = var3.getShort() / 32768.0F;
               }

               var12 = new MotorMixer.Take(var4, var5, var7);
            }

            return var12;
         } catch (IOException var11) {
            throw new UncheckedIOException(var11);
         }
      }

      float sample(double var1) {
         int var3 = (int)var1;
         int var4 = var3 + 1 == this.end ? this.loop : var3 + 1;
         float var5 = this.data[var3];
         return var5 + (float)(var1 - var3) * (this.data[var4] - var5);
      }
   }

   static final class Voice {
      final MotorMixer.Take take;
      final double speed;
      final long start;
      long park = Long.MAX_VALUE;
      long fade = Long.MAX_VALUE;
      double cursor;
      double down;
      volatile float left;
      volatile float right;
      private float l;
      private float r;

      private Voice(MotorMixer.Take var1, int var2, boolean var3, long var4) {
         this.take = var1;
         this.start = var4;
         double var6 = Integer.toUnsignedLong(var2) * 0.618033988749895;
         this.speed = var2 == 0 ? 1.0 : 1.0 + (var6 - Math.floor(var6) - 0.5) * 0.003;
         if (var3) {
            this.cursor = var1.loop + Math.floorMod(var2 * 7919, var1.end - var1.loop);
         }
      }

      private boolean mix(long var1, float[] var3) {
         float var4 = (this.left - this.l) / 2400.0F;
         float var5 = (this.right - this.r) / 2400.0F;
         int var6 = 0;

         while (var6 < 2400) {
            if (var1 >= this.start) {
               float var7 = this.take.sample(this.cursor);
               this.cursor = this.cursor + this.speed;
               if (this.cursor >= this.take.end) {
                  this.cursor = this.cursor - (this.take.end - this.take.loop);
               }

               if (var1 >= this.park) {
                  if (this.take.end + this.down >= this.take.data.length - 1) {
                     return false;
                  }

                  float var8 = this.take.sample(this.take.end + this.down);
                  if (this.down < 4000.0) {
                     double var9 = this.down * 3.9269908169872416E-4;
                     var7 = (float)(var7 * Math.cos(var9) + var8 * Math.sin(var9));
                  } else {
                     var7 = var8;
                  }

                  this.down = this.down + this.speed;
               }

               if (var1 >= this.fade) {
                  if (var1 - this.fade >= 2400L) {
                     return false;
                  }

                  var7 *= 1.0F - (float)(var1 - this.fade) / 2400.0F;
               }

               this.l += var4;
               this.r += var5;
               var3[var6 * 2] = var3[var6 * 2] + var7 * this.l;
               var3[var6 * 2 + 1] = var3[var6 * 2 + 1] + var7 * this.r;
            }

            var6++;
            var1++;
         }

         return true;
      }
   }
}
