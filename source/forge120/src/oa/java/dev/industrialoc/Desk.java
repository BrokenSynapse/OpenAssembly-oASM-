package dev.industrialoc;

import com.mojang.blaze3d.platform.GlStateManager;

public final class Desk {
   public static final double SCALE = 0.625;
   public static final double DRIVE = 0.375;
   public static final int BIG = 8;
   public static final int MEDIUM = 4;
   public static final int OPTICAL = 2;
   public static final int SMALL = 1;
   public static final int DAC = 16;
   public static final double DAC_HEIGHT = 0.15;
   public static final double CRT_BACK = 0.17;
   public static final double CRT_RISE = 0.06542969F;
   public static final double CHAIR_SEAT = 0.415625;
   public static final double INPUT_Z = -0.361875;
   public static final double MOUSE_X = 0.40375;
   public static final int PS2 = 60;
   public static final double SPEAKER_X = 0.402;
   public static final double SPEAKER_Z = 0.21700000000000003;
   public static final double SPEAKER_SCALE = 0.72;
   static final double COS = Math.cos(Math.toRadians(5.0));
   static final double SIN = Math.sin(Math.toRadians(5.0));
   public static final double TOWER_X = 11.1;
   public static final double TOWER_Y = 2.35;
   public static final double CRT_X = 10.5;
   public static final double CRT_Y = 5.55;
   public static final double MINI_X = 6.4;
   public static final double MINI_Y = 13.44;

   public static double floppyWidth(int var0) {
      return (var0 == 2 ? 10.5 : (var0 == 1 ? 6.45 : 4.5)) / 16.0;
   }

   public static double floppyHeight(int var0) {
      return (var0 == 2 ? 4.0 : (var0 == 1 ? 1.85 : 1.5)) / 16.0;
   }

   public static int[] layers(int var0, boolean var1) {
      int[] var2 = new int[Integer.bitCount(var0) + (var1 ? 1 : 0)];
      int var3 = 0;
      if ((var0 & 8) != 0) {
         var2[var3++] = 8;
      }

      if (var1) {
         var2[var3++] = 16;
      }

      for (int var4 = 4; var4 != 0; var4 >>= 1) {
         if ((var0 & var4) != 0) {
            var2[var3++] = var4;
         }
      }

      return var2;
   }

   public static double layerHeight(int var0) {
      return switch (var0) {
         case 4 -> floppyHeight(1);
         case 8 -> floppyHeight(2);
         case 16 -> 0.15;
         default -> 0.09375;
      };
   }

   public static double layerWidth(int var0) {
      return switch (var0) {
         case 2 -> 0.328125;
         case 4 -> floppyWidth(1);
         case 8 -> floppyWidth(2);
         case 16 -> 0.525;
         default -> floppyWidth(0);
      };
   }

   public static String driveId(int var0) {
      return switch (var0) {
         case 1 -> "floppy_drive";
         case 2 -> "cdrom";
         case 4 -> "floppy_drive_525";
         case 8 -> "floppy_drive_8";
         case 16 -> "trs_box";
         default -> "drive_stack_" + var0;
      };
   }

   public static double screenHeight(boolean var0) {
      return var0 ? 0.35339355F : 0.5;
   }

   public static int buttons(int var0, int var1) {
      return ((var1 & 1) != 0 ? var0 & 16383 : 0) | ((var1 & 2) != 0 ? var0 & 16384 | (var0 & 32768) >>> 8 : 0);
   }

   static double speakerX(int var0, double var1, double var3) {
      int var5 = var0 == 0 ? 1 : -1;
      return var5 * 0.402 + 0.72 * (COS * var1 + var5 * SIN * var3);
   }

   static double speakerZ(int var0, double var1, double var3) {
      return 0.21700000000000003 + 0.72 * (COS * var3 - (var0 == 0 ? 1 : -1) * SIN * var1);
   }

   public static double dacX(int var0) {
      return var0 == 0 ? 4.95 : 6.2 + 0.78 * (var0 - 1);
   }

   static int dacHit(double var0) {
      for (int var2 = 0; var2 <= 7; var2++) {
         if (Math.abs(var0 - dacX(var2)) < (var2 == 0 ? 0.72 : 0.4)) {
            return var2;
         }
      }

      return -1;
   }

   public static double axis(double var0) {
      return 0.5 + (var0 - 0.5) * 0.625;
   }

   static double width(RackBlade var0, double var1) {
      return var0.height() == 16 ? axis(var1) : var1;
   }

   static double height(RackBlade var0, double var1) {
      return var0.height() == 16 ? var1 * 0.625 : var1;
   }

   static double depth(double var0, RackBlade var2) {
      return var2.height() == 16 ? var0 * 0.625 : var0;
   }

   static int hit(RackBlade var0, double var1, double var3) {
      if (var0.height() == 16) {
         var1 = 0.5 + (var1 - 0.5) / 0.625;
         var3 /= 0.625;
      }

      return Backplane.of(var0).hit(var1, var3);
   }

   static void panel(boolean var0) {
      if (var0) {
         float var1 = (float)axis(0.0);
         MonitorState.translate(var1, 0.0F, var1);
         MonitorState.scale(0.625F, 0.625F, 0.625F);
      }
   }
}
