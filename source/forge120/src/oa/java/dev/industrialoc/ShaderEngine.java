package dev.industrialoc;



final class ShaderEngine {
   final ShaderArch arch;
   final int mhz;
   long peak;
   long traceRate;
   int remoteCards;
   long remoteBytes;
   long remaining;

   void attach(ComputeBoard.Pool var1) {
      if (this.remoteCards == 0) {
         this.remoteCards = var1.cards();
         this.peak = this.peak + var1.peak();
         this.remaining = this.remaining + var1.peak();
         this.traceRate = this.traceRate + var1.trace();
         this.remoteBytes = var1.bytes();
      }
   }

   ShaderEngine(int var1, double var2, double var4, int var6, int var7, int var8, int var9) {
      this.arch = ShaderArch.identify(var1, var9, var7);
      this.mhz = (int)Math.round(this.arch.mhz * var2 / 100.0);
      double var10 = 1.0 + (Math.max(1, Math.min(var6, var7)) - 1) * var8 / 100.0;
      this.peak = this.remaining = var1 == 0 ? 0L : Math.round(this.arch.cores * this.mhz * 50000.0 * var10);
      double var12 = this.arch.latency * var2 / Math.max(1.0, var4);
      this.traceRate = Math.round(this.peak / (1.0 + var12 / (96 * this.arch.warps)));
   }

   long issue(long var1) {
      long var3 = Math.min(var1, this.remaining);
      this.remaining -= var3;
      return var3;
   }

   long raySlots(long var1) {
      return (long)Math.ceil(var1 * ((double)this.peak / this.traceRate));
   }

   static int dispatch(PixelGpu var0, int var1, int var2, int var3) {
      ShaderEngine var4 = var0.shader;
      if (var4.peak <= 0L) {
         return 0;
      } else if (var1 == 43) {
         return switch (var2) {
            case 0 -> var4.arch.ordinal() + 1;
            case 1 -> var4.arch.cores;
            case 2 -> var4.mhz;
            case 3 -> var4.arch.warp;
            case 4 -> var4.arch.warps;
            case 5 -> var4.arch.latency;
            case 6 -> (int)Math.min(2147483647L, var4.peak / 50000L);
            case 7 -> (int)Math.min(2147483647L, var4.remaining / 1000L);
            case 8 -> var4.remoteCards;
            default -> 0;
         };
      } else {
         boolean var5 = var1 == 44;
         if (var2 >= (var5 ? 2 : 0) && var3 > 0 && var3 <= var0.compute.length - var2) {
            int var6 = var4.arch.warp;
            long var7 = (var3 + var6 - 1L) / var6 * var6 * (var5 ? 1 : 6);
            long var9 = 8L * var3 + (var5 ? 8 : 0);
            if (var9 <= var0.acceleratorBytes + var4.remoteBytes && var7 <= var4.remaining) {
               if (var0.copyCompute) {
                  var0.compute = (int[])var0.compute.clone();
                  var0.copyCompute = false;
               }

               var4.issue(var7);
               long var11 = Math.min(var9, var4.remoteBytes);
               var4.remoteBytes -= var11;
               var0.acceleratorBytes = (int)(var0.acceleratorBytes - (var9 - var11));
               if (var5) {
                  float var13 = Float.intBitsToFloat(var0.compute[0]);
                  float var14 = Float.intBitsToFloat(var0.compute[1]);

                  for (int var15 = var2; var15 < var2 + var3; var15++) {
                     var0.compute[var15] = Float.floatToRawIntBits(Math.fma(Float.intBitsToFloat(var0.compute[var15]), var13, var14));
                  }
               } else {
                  for (int var16 = var2; var16 < var2 + var3; var16++) {
                     int var17 = var0.compute[var16];
                     var17 ^= var17 << 13;
                     var17 ^= var17 >>> 17;
                     var0.compute[var16] = var17 ^ var17 << 5;
                  }
               }

               return 1;
            } else {
               return 0;
            }
         } else {
            return 0;
         }
      }
   }
}
