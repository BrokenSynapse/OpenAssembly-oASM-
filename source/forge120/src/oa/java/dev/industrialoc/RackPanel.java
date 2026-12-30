package dev.industrialoc;

import com.mojang.blaze3d.vertex.BufferBuilder;

final class RackPanel {
   static final int BLACK = 659738;
   static final int GRAPHITE = 2108218;
   static final int EDGE = 5399158;
   static final int SILVER = 10332858;

   static void face(BufferBuilder var0, RackFace var1, double var2, int var4, boolean var5) {
      double var6 = 0.25 * var1.units - 0.016;
      double var8 = var6 / (30 * var1.units);

      for (RackFace.Part var11 : var1.parts) {
         double var12 = 0.943 - 0.886 * var11.x() / 448.0;
         double var14 = var2 + var6 - var8 * var11.y();
         double var16 = var12 - 0.886 * var11.w() / 448.0;
         double var18 = var14 - var8 * var11.h();
         double var20 = -0.004 - var11.layer() * 0.0013;
         int var22 = var11.indicator() != 0 && (var11.indicator() == -1 ? !var5 : (var4 & var11.indicator()) == 0) ? 3490640 : var11.color();

         for (int var23 = 0; var23 < 4; var23++) {
            var0.vertex(var23 != 1 && var23 != 2 ? var16 : var12, var23 >= 2 ? var14 : var18, var20)
               .color(var22 >> 16, var22 >> 8 & 0xFF, var22 & 0xFF, 255)
               .endVertex();
         }
      }
   }

   static void inlet(BufferBuilder var0, boolean var1, RackTile var2) {
      if (!var1) {
         double var3 = SizedRack.inletX(var2);
         double var5 = 0.25;
         if (!SizedRack.occupiedBase(var2)) {
            face(var0, RackFace.POWER, 0.008, 0, var2.baseLive);
            cover(var0, 0.492, true);
            RackRenderer.rect(var0, 0.057, 0.008, 0.943, 0.492, 1.003, 2108218);
            RackRenderer.rect(var0, 0.06, 0.458, 0.94, 0.485, 1.004, 5399158);
            RackRenderer.rect(var0, 0.06, 0.012, 0.94, 0.038, 1.004, 659738);

            for (int var7 = 0; var7 < 2; var7++) {
               double var8 = 0.095 + var7 * 0.27;
               RackRenderer.rect(var0, var8, 0.076, var8 + 0.242, 0.425, 1.005, 5399158);

               for (int var10 = 0; var10 < 12; var10++) {
                  RackRenderer.rect(var0, var8 + 0.007 + var10 * 0.019, 0.1, var8 + 0.02 + var10 * 0.019, 0.401, 1.006, 659738);
               }
            }

            RackRenderer.rect(var0, 0.651, 0.095, 0.729, 0.406, 1.005, 659738);
            RackRenderer.rect(var0, 0.663, 0.13, 0.717, 0.374, 1.006, 5399158);
            RackRenderer.rect(var0, 0.672, 0.285, 0.708, 0.35, 1.007, var2.baseLive ? 6939051 : 2108218);

            for (double var15 : new double[]{0.07, 0.895}) {
               RackRenderer.rect(var0, var15, 0.206, var15 + 0.019, 0.282, 1.007, 10332858);
            }
         }

         RackRenderer.rect(var0, var3 - 0.044, var5 - 0.14, var3 + 0.044, var5 + 0.14, 1.011, 5399158);
         RackRenderer.rect(var0, var3 - 0.039, var5 - 0.119, var3 + 0.039, var5 + 0.07, 1.012, 659738);
         RackRenderer.rect(var0, var3 - 0.033, var5 + 0.07, var3 + 0.033, var5 + 0.095, 1.012, 659738);
         RackRenderer.rect(var0, var3 - 0.026, var5 + 0.095, var3 + 0.026, var5 + 0.119, 1.012, 659738);

         for (int var13 = -1; var13 <= 1; var13++) {
            RackRenderer.rect(
               var0,
               var3 + var13 * 0.021 - 0.003,
               var5 - 0.068 + (var13 == 0 ? 0.056 : 0.0),
               var3 + var13 * 0.021 + 0.003,
               var5 + 0.001 + (var13 == 0 ? 0.056 : 0.0),
               1.014,
               10332858
            );
         }
      }
   }

   static void sheet(BufferBuilder var0, double var1, double var3, double var5, double var7, double var9, int var11, boolean var12) {
      for (int var13 = 0; var13 < 4; var13++) {
         int var14 = var12 ? 3 - var13 : var13;
         var0.vertex(var1 + (var14 != 1 && var14 != 2 ? 0.0 : var5), var9, var3 + (var14 >= 2 ? var7 : 0.0))
            .color(var11 >> 16, var11 >> 8 & 0xFF, var11 & 0xFF, 255)
            .endVertex();
      }
   }

   static void cover(BufferBuilder var0, double var1, boolean var3) {
      double var4 = var3 ? 0.001 : -0.001;
      sheet(var0, 0.065, 0.004, 0.87, 0.992, var1, var3 ? 3161162 : 2173750, var3);

      for (int var6 = 0; var6 < 2; var6++) {
         double var7 = 0.15 + var6 * 0.38;
         sheet(var0, var7, 0.12, 0.32, 0.76, var1 + var4, 5399158, var3);
         sheet(var0, var7 + 0.008, 0.13, 0.304, 0.74, var1 + 2.0 * var4, 2108218, var3);

         for (int var9 = 0; var9 < 14; var9++) {
            sheet(var0, var7 + 0.027, 0.16 + var9 * 0.048, 0.266, 0.027, var1 + 3.0 * var4, 659738, var3);
         }

         for (double var12 : new double[]{0.055, 0.925}) {
            sheet(var0, 0.09 + var6 * 0.8, var12, 0.018, 0.018, var1 + var4, 10332858, var3);
         }
      }
   }

   static void draw(BufferBuilder var0, RackBlade var1, boolean var2) {
      int var3 = var1.height();
      boolean var4 = var1.isSwitch();
      double var5 = var1.bay * 0.25 + 0.008;
      double var7 = (var1.bay + var3) * 0.25 - 0.008;
      double var9 = (var7 + var5) / 2.0;
      String var11 = var4 ? HardwareItems.spec(var1.module.getItem(), "Module") : "";
      if (!var2) {
         int var12 = Ports.mask(var1) >>> 9 & 63;
         if (!var4 && var1.panelMask == 0) {
            var12 = var1.slots(19);
         }

         RackFace var13 = var4
            ? RackFace.module(var11)
            : (
               var3 == 1
                  ? RackFace.SERVER
                  : (
                     var3 == 2
                        ? RackFace.STORAGE
                        : (StorageLayout.large(var1) ? RackFace.VAULT : (StorageLayout.compute(var1) ? RackFace.COMPUTE : RackFace.GENERAL))
                  )
            );
         face(var0, var13, var5, var1.driveMask, var1.rack.baseLive);
         int var14 = var13 == RackFace.VAULT ? 32 : (var13 == RackFace.STORAGE ? 16 : (var13 == RackFace.GENERAL ? 8 : (var13 == RackFace.SERVER ? 4 : 0)));

         for (int var15 = var12; var15 < var14; var15++) {
            int var16 = var14 == 8 ? 2 : (var14 == 4 ? 4 : 8);
            int var17 = var16 == 2 ? 97 : (var16 == 4 ? 77 : 43);
            int var18 = var14 == 32 ? 28 : (var14 == 16 ? 26 : (var14 == 8 ? 27 : 24));
            double var19 = (var7 - var5) / (30 * var3);
            double var21 = 0.943 - 0.886 * ((var14 >= 16 ? 21 : 22) + var15 % var16 * var17) / 448.0;
            double var23 = var7 - var19 * ((var14 == 32 ? 5 : (var14 == 16 ? 4 : (var14 == 8 ? 6 : 3))) + var15 / var16 * var18);
            double var25 = var21 - 0.886 * (var17 - 1) / 448.0;
            RackRenderer.rect(var0, var25, var23 - (var18 - 1) * var19, var21, var23, -0.014, 659738);
            RackRenderer.rect(var0, var25 + 0.004, var23 - (var18 - 3) * var19, var21 - 0.004, var23 - 2.0 * var19, -0.015, 2108218);
            RackRenderer.rect(var0, var25 + 0.012, var23 - 7.0 * var19, var21 - 0.012, var23 - 5.0 * var19, -0.016, 5399158);
         }

         cover(var0, var7, true);
         cover(var0, var5, false);
         RackRenderer.rect(var0, 0.057, var5, 0.943, var7, 1.003, 2108218);
         RackRenderer.rect(var0, 0.06, var7 - 0.012, 0.94, var7, 1.0035, var13.accent);
         RackRenderer.rect(var0, 0.06, var5, 0.94, var5 + 0.01, 1.0035, 659738);
         if (var4) {
            int var36 = var11.equals("fabric") ? 4 : (var11.isEmpty() ? 0 : 1);
            if (var36 > 0) {
               RackRenderer.rect(var0, 0.092, var5 + 0.015, 0.097 + 0.1 * var36, var7 - 0.015, 1.0036, var13.accent);
            }

            for (int var41 = 0; var41 < 8; var41++) {
               double var45 = 0.15 + var41 * 0.1;
               int var50 = var11.equals("rca_box") && var41 > 0 ? (var41 % 2 == 0 ? 14043970 : 12502991) : 5399158;
               RackRenderer.rect(var0, var45 - 0.045, var5 + 0.021, var45 + 0.045, var7 - 0.021, 1.0038, var50);
            }
         } else {
            for (double var48 : new double[]{0.064, 0.895}) {
               for (int var20 = 0; var20 < var3 * 3; var20++) {
                  RackRenderer.rect(var0, var48, var5 + 0.021 + var20 * 0.078, var48 + 0.04, var5 + 0.06 + var20 * 0.078, 1.005, 659738);
               }
            }
         }
      }

      if (var4) {
         for (int var28 = 0; var28 < 8; var28++) {
            int var32 = switch (var11) {
               case "gateway" -> var28 == 0 ? 2 : 3;
               case "router" -> var28 == 0 ? 2 : 1;
               case "fabric" -> var28 < 4 ? 3 : 1;
               case "trs_box" -> var28 == 0 ? 6 : 4;
               case "rca_box" -> var28 == 0 ? 6 : 5;
               default -> 1;
            };
            socket(var0, null, new Backplane.Jack(var28, 0.15 + 0.1 * var28, var9 / 4.0, 0.05, 0.025), var32);
         }
      } else {
         Backplane var27 = Backplane.of(var1);

         for (Backplane.Plate var33 : var27.artwork) {
            int var38 = var33.flags();
            boolean var43 = (var38 & 32) != 0;
            int var47 = (var38 & 16) != 0 ? 16757326 : ((var38 & 3) != 0 ? 7118847 : ((var38 & 8) != 0 ? 5561036 : ((var38 & 4) != 0 ? 8967799 : 5399158)));
            double var49 = var33.x() - var33.width() / 2.0;
            double var51 = var33.y() - var33.height() / 2.0;
            double var22 = var33.width();
            double var24 = var33.height();
            rear(var0, var27, var49, var51, var22, var24, 1.003, 659738);
            rear(var0, var27, var49 + 0.003, var51 + 0.002, var22 - 0.006, var24 - 0.004, 1.004, var43 ? 5399158 : 2108218);
            rear(var0, var27, var49 + 0.004, var51 + var24 - 0.005, var22 - 0.008, 0.003, 1.005, var43 ? 10332858 : 5399158);
            rear(var0, var27, var49 + 0.009, var51 + var24 * 0.2, 0.007, var24 * 0.6, 1.006, var43 ? var47 : 5399158);
            rear(var0, var27, var49 + var22 - 0.017, var51 + var24 * 0.4, 0.008, var24 * 0.2, 1.006, 10332858);
            if ((var38 & 143) == 0) {
               for (int var26 = 0; var26 < 8; var26++) {
                  rear(var0, var27, var49 + var22 * (0.26 + var26 * 0.062), var51 + var24 * 0.28, var22 * 0.039, var24 * 0.42, 1.006, 659738);
               }
            }

            if ((var38 & 16) != 0) {
               rear(var0, var27, var49 + var22 - 0.029, var51 + var24 * 0.32, 0.008, var24 * 0.36, 1.007, var47);
            }
         }

         for (Backplane.Jack var34 : var27.sockets) {
            socket(var0, var27, var34, var27.styles.getOrDefault(var34.port(), 0));
         }

         for (Backplane.Jack var44 : var27.ps2) {
            if (var44 != null) {
               socket(var0, null, var44, var44.port() == 60 ? 10 : 11);
            }
         }
      }
   }

   static void socket(BufferBuilder var0, Backplane var1, Backplane.Jack var2, int var3) {
      SocketSize var4 = SocketSize.of(var2.port());
      boolean var5 = var4 == SocketSize.VGA;
      boolean var6 = var4 == SocketSize.ETHERNET;
      double var7 = var4.w;
      double var9 = var4.h;
      if (var3 >= 2) {
         var7 = var3 == 6 ? 0.096 : (var3 == 3 ? 0.057 : 0.032);
         var9 = var3 == 3 ? 0.028 : 0.032;
      }

      double var11 = var2.x() - var7 * 0.5;
      double var13 = var2.y() - var9 * 0.5;
      if (var3 != 10 && var3 != 11) {
         if (var3 != 2 && var3 != 4 && var3 != 5 && var3 != 8 && var3 != 9) {
            rear(var0, var1, var11, var13, var7, var9, 1.007, 10332858);
            if (var3 == 3 || var3 == 6) {
               rear(var0, var1, var11 + 0.003, var13 + 0.003, var7 - 0.006, var9 - 0.006, 1.008, var3 == 3 ? 659738 : 8536872);
               if (var3 == 3) {
                  rear(var0, var1, var11 + 0.005, var13 + 0.004, var7 - 0.01, 0.004, 1.009, 4515535);
                  rear(var0, var1, var11 + 0.005, var13 + var9 - 0.009, var7 - 0.01, 0.003, 1.009, 10054364);
               } else {
                  for (int var25 = 0; var25 < 15; var25++) {
                     rear(var0, var1, var11 + 0.01 + 0.01 * (var25 % 8) + var25 / 8 * 0.005, var13 + 0.008 + var25 / 8 * 0.012, 0.005, 0.005, 1.009, 659738);
                  }
               }
            } else if (var3 >= 2) {
               rear(var0, var1, var11 + 0.002, var13 + 0.002, var7 - 0.004, var9 - 0.004, 1.008, 659738);
               rear(var0, var1, var11 + 0.005, var13 + 0.009, var7 - 0.01, 0.017, 1.009, 2108218);
               rear(var0, var1, var11 + 0.009, var13 + 0.005, var7 - 0.018, 0.004, 1.009, 10495783);
            } else if (var5) {
               rear(var0, var1, var11 + var7 * 0.23, var13 + var9 * 0.07, var7 * 0.54, var9 * 0.86, 1.008, 2444216);

               for (int var35 : new int[]{1, 11}) {
                  rear(var0, var1, var11 + var35 * var7 / 12.0 - var7 * 0.032, var13 + var9 * 0.36, var7 * 0.064, var9 * 0.28, 1.009, 659738);
               }

               for (int var23 = 0; var23 < 3; var23++) {
                  for (int var30 = 0; var30 < 5; var30++) {
                     rear(
                        var0,
                        var1,
                        var11 + var7 * (0.267 + var30 * 0.098 + var23 % 2 * 0.033),
                        var13 + var9 * (0.17 + var23 * 0.25),
                        var7 * 0.045,
                        var9 * 0.14,
                        1.009,
                        659738
                     );
                  }
               }
            } else {
               rear(var0, var1, var11 + var7 * 0.09, var13 + var9 * 0.12, var7 * 0.82, var9 * 0.68, 1.008, 659738);
               rear(var0, var1, var11 + var7 * 0.34, var13 + var9 * 0.76, var7 * 0.32, var9 * 0.14, 1.009, 659738);
               int var24 = var6 ? 8 : 6;

               for (int var31 = 0; var31 < var24; var31++) {
                  rear(var0, var1, var11 + var7 * (0.16 + 0.69 * var31 / var24), var13 + var9 * 0.14, var7 * 0.35 / var24, var9 * 0.22, 1.009, 16041055);
               }

               if (var6) {
                  rear(var0, var1, var11 + var7 * 0.12, var13 + var9 * 0.81, var7 * 0.15, var9 * 0.12, 1.01, 7404453);
               } else {
                  rear(var0, var1, var11 + var7 * 0.19, var13 + var9 * 0.47, var7 * 0.62, var9 * 0.14, 1.009, 5399158);
               }
            }
         } else {
            int var21 = switch (var3) {
               case 4 -> 14464613;
               case 5 -> 14170421;
               default -> 10332858;
               case 8 -> 6706566;
               case 9 -> 16764467;
            };

            for (int var27 = 0; var27 < 7; var27++) {
               double var33 = Math.sqrt(1.0 - Math.pow((var27 - 3) / 3.5, 2.0));
               rear(var0, var1, var11 + var7 * (1.0 - var33) / 2.0, var13 + var27 * var9 / 7.0, var7 * var33, var9 / 7.0, 1.007, var21);
               if (var27 > 0 && var27 < 6) {
                  rear(
                     var0,
                     var1,
                     var11 + var7 * (1.0 - 0.75 * var33) / 2.0,
                     var13 + var27 * var9 / 7.0,
                     var7 * 0.75 * var33,
                     var9 / 7.0,
                     1.008,
                     var3 != 5 && var3 != 9 ? 659738 : 10332858
                  );
               }
            }

            if (var3 == 8) {
               for (int var28 = 0; var28 < 4; var28++) {
                  rear(var0, var1, var11 + 0.01 + 0.009 * (var28 % 2), var13 + 0.01 + 0.007 * (var28 / 2), 0.003, 0.003, 1.009, 10332858);
               }

               rear(var0, var1, var11 + 0.014, var13 + 0.022, 0.004, 0.004, 1.009, var21);
            } else if (var3 != 4) {
               rear(var0, var1, var11 + 0.013, var13 + 0.013, 0.006, 0.006, 1.009, 659738);
            }
         }
      } else {
         int var15 = var3 == 10 ? 11634126 : 7715937;
         rear(var0, null, var11 - 0.004, var13 - 0.004, 0.04, 0.04, 1.006, 659738);

         for (int var16 = 0; var16 < 9; var16++) {
            double var17 = 0.016 * Math.sqrt(1.0 - Math.pow((var16 - 4) / 4.5, 2.0));
            rear(var0, null, var2.x() - var17, var13 + var16 * var9 / 9.0, var17 * 2.0, var9 / 9.0, 1.007, 10332858);
            if (var16 > 0 && var16 < 8) {
               rear(var0, null, var2.x() - 0.82 * var17, var13 + var16 * var9 / 9.0, var17 * 1.64, var9 / 9.0, 1.008, var15);
            }
         }

         for (int var26 = 0; var26 < 3; var26++) {
            for (int var20 : new int[]{-1, 1}) {
               rear(var0, null, var2.x() + var20 * (var26 == 1 ? 0.009 : 0.006) - 0.002, var13 + 0.008 + var26 * 0.006, 0.004, 0.004, 1.009, 659738);
            }
         }

         rear(var0, null, var2.x() - 0.002, var13 + 0.018, 0.004, 0.009, 1.009, 659738);
      }
   }

   static void rear(BufferBuilder var0, Backplane var1, double var2, double var4, double var6, double var8, double var10, int var12) {
      if (var1 != null && var1.vertical) {
         double var13 = 0.44 + var2 - 0.5;
         RackRenderer.rect(var0, 0.5 - var4 - var8, 4.0 * var13, 0.5 - var4, 4.0 * (var13 + var6), var10, var12);
      } else {
         RackRenderer.rect(var0, var2, 4.0 * var4, var2 + var6, 4.0 * (var4 + var8), var10, var12);
      }
   }
}
