package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;

final class Resolution {
   static final int MAX_HEIGHT = 1440;
   static final int[] WIDTHS = new int[]{0, 480, 640, 800, 960, 1024, 1120, 1152, 1280, 1440, 1600, 1920, 2160};
   static final int[] RATIOS = new int[]{9, 10, 12};
   static final String[] NAMES = new String[]{"16:9", "16:10", "4:3"};

   static int tubeMode(int var0) {
      return 2 * WIDTHS.length + var0 % WIDTHS.length;
   }

   static int height(int var0, int var1) {
      return var0==2160 && var1==2 ? 1440 : var0 * RATIOS[var1] / 16;
   }

   static int request(int var0, int var1, int var2) {
      return var0 == 1 && var1 == 0 ? var2 : var1;
   }

   static int report(int var0, int var1, int var2) {
      if (var1 == 10) {
         return pack(PixelGpu.MAX_WIDTH, MAX_HEIGHT);
      } else {
         return var1 == 15 && var2 != 0 ? var2 : var0;
      }
   }

   static int pack(int var0, int var1) {
      return var0 << 16 | var1;
   }

   static int width(int var0) {
      return var0 >>> 16;
   }

   static int height(int var0) {
      return var0 & 65535;
   }

   static int choose(int var0, int var1, int var2) {
      return choose(var0, var1, var2, 2);
   }

   static int bytes(int var0, int var1, int var2) {
      return 2 * var0 * var1 * var2 + 2048;
   }

   static int depth(int var0, int var1, int var2, int var3) {
      int var4 = height(480, var0 / WIDTHS.length);
      int var5 = var3 == 0 ? 2 : var3;

      while (var5 > 1 && bytes(480, var4, var5) + 4L * var2 > var1) {
         var5--;
      }

      return var5;
   }

   static int choose(int var0, int var1, int var2, int var3) {
      int var4 = var0 / WIDTHS.length;
      int var5 = var0 % WIDTHS.length;
      int var6 = var5 > 0 ? WIDTHS[var5] : (var1 < 1048576 ? 480 : (var1 <= 4194304 ? 960 : (var1 <= 12582912 ? 1120 : 1280)));

      for (int var7 = WIDTHS.length - 1; var7 > 0; var7--) {
         int var8 = WIDTHS[var7];
         int var9 = height(var8, var4);
         if (var8 <= var6 && var9 <= (var5 == 0 ? 720 : MAX_HEIGHT) && bytes(var8, var9, var3) + 4L * var2 <= var1) {
            return pack(var8, var9);
         }
      }

      return pack(480, height(480, var4));
   }

   static int capacity(RackBlade var0) {
      int var1 = HardwareItems.kibibytes(var0.renderCard(), "Storage / VRAM Capacity");
      return var1 > 0 ? var1 * 1024 : (Backplane.of(var0).video > 0 ? 786432 : 4194304);
   }

   static int viewport(int var0, RackVideo var1, boolean var2) {
      int var3 = 16;
      int var4 = 9;
      if (var1 != null && var1.pixels.w > 0 && var1.pixels.h > 0) {
         var3 = var1.pixels.w;
         var4 = var1.pixels.h;
      }

      return var2 ? var0 * var3 / var4 : var0 * var4 / var3;
   }

   static void configure(IocClock var0, RackBlade var1) {
      var0.osDepth = var1.bios.menu.cpu.depth;
      var0.osMode = 1 + MonitorModes.defaultIndex(false);
      if (var0.displayRoute == 0 && Backplane.of(var1).video > 0) {
         var0.displayRoute = 2;
         var0.displayReport = "Excel VGA console";
         if (var0.videoBytes == 0) {
            var0.videoBytes = 786432;
            var0.graphicsBandwidth = 655360;
            var0.rasterSamples = 163840;
            var0.linkedCards = var0.linkLimit = 1;
            var0.gpuReport = var0.displayReport;
         }
      }
   }

   static int select(IocClock var0, NBTTagCompound var1) {
      if (var0.osMode == 0) {
         return pack(1280, 720);
      } else {
         int var2 = var1.func_74775_l("Graphics").func_74759_k("Compute").length;
         return choose(var0.osMode - 1, var0.videoBytes, var2, format(var0, var1));
      }
   }

   static int format(IocClock var0, NBTTagCompound var1) {
      return var0.osMode == 0 ? 2 : depth(var0.osMode - 1, var0.videoBytes, var1.func_74775_l("Graphics").func_74759_k("Compute").length, var0.osDepth);
   }

   static int scale(IocClock var0, int var1) {
      return var0.osMode == 0 ? var0.pixelScale : width(var1) / 160 - 4;
   }

   static int previous(int var0, NBTTagCompound var1, int var2, int var3) {
      NBTTagCompound var4 = var1.func_74775_l("Graphics");
      return var4.func_74762_e("F") == var3 && pack(var4.func_74762_e("W"), var4.func_74762_e("H")) == var2 ? var0 : -99;
   }

   static int metric(int var0, int var1, boolean var2, int var3, int var4, int var5) {
      if (var2) {
         int var6 = width(var1) / var3;
         int var7 = height(var1) / var4;

         return switch (var5) {
            case 0 -> var6;
            case 1 -> var7;
            case 2 -> var3 == 120 ? 0 : (width(var1) - var3 * var6) / 2;
            default -> var3 == 120 ? 0 : (height(var1) - var4 * var7) / 2;
         };
      } else {
         return var5 == 1 && var0 >= 0 && width(var1) == 80 * cellWidthForHeight(var0) ? (height(var1) - 4) / 25 : var0;
      }
   }

   static int boundary(int var0, int var1, int var2) {
      return (var0 * var1 + var2 - 1) / var2;
   }

   static int grid(int var0, int var1, int var2, int var3, int var4) {
      int var5 = var4 == 0 ? var0 % var1 : var0 / var1;
      int var6 = var4 == 0 ? var1 : var2;
      int var7 = boundary(var5, var3, var6);
      int var8 = boundary(var5 + 1, var3, var6) - var7;
      return var7 - var5 * var8 << 16 | var8;
   }

   static int extent(int var0, int var1, int var2) {
      return var1 == 120 ? var2 : var0;
   }

   static int cellWidthForHeight(int var0) {
      return switch (var0) {
         case 10 -> 6;
         default -> 0;
         case 13 -> 8;
         case 16 -> 10;
         case 20 -> 12;
         case 24 -> 14;
         case 27 -> 16;
      };
   }

   static int artHeight(int var0, int var1, int var2) {
      return var1 == 80 * cellWidthForHeight(var0) ? (var2 - 4) / 25 : var0;
   }
}
