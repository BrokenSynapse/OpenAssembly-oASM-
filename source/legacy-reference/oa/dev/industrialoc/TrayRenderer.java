package dev.industrialoc;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.Map.Entry;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

final class TrayRenderer {
   private final BufferBuilder b;
   private final double x;
   private final double y;
   private final double z;
   private final double light;
   private final int dx;
   private final int dz;
   private static final int[] METAL = new int[]{10332347, 11716304, 12639707, 14539216, 13286876, 11318987, 9541555, 9940415};
   private static final int N = 32;
   private static final double[] U = new double[33];
   private static final double[] V = new double[33];

   static void render(float var0) {
      if (!TrayMotion.visible.isEmpty() || !TrayMotion.moving.isEmpty()) {
         Minecraft var1 = Minecraft.func_71410_x();
         WorldClient var2 = var1.field_71441_e;
         Entity var3 = var1.func_175606_aa();
         if (var2 != null && var3 != null) {
            double var4 = var3.field_70142_S + (var3.field_70165_t - var3.field_70142_S) * var0;
            double var6 = var3.field_70137_T + (var3.field_70163_u - var3.field_70137_T) * var0;
            double var8 = var3.field_70136_U + (var3.field_70161_v - var3.field_70136_U) * var0;
            Tessellator var10 = Tessellator.func_178181_a();
            BufferBuilder var11 = null;
            ArrayList var12 = new ArrayList();
            double var13 = (float)var2.func_82737_E() + var0;

            for (int var15 = 0; var15 < 2; var15++) {
               boolean var16 = var15 == 1;
               Iterator var17 = (var16 ? TrayMotion.moving : TrayMotion.visible).entrySet().iterator();

               while (var17.hasNext()) {
                  Entry var18 = (Entry)var17.next();
                  TileEntity var19 = (TileEntity)var18.getKey();
                  TrayMotion.Slide var20 = (TrayMotion.Slide)var18.getValue();
                  double var21 = var20.extension(var13);
                  if (var19 != null && var19.func_145831_w() == var2 && !var20.finished(var13)) {
                     BlockPos var23 = var19.func_174877_v();
                     if (var2.func_175667_e(var23) && var2.func_175625_s(var23) == var19) {
                        IBlockState var24 = var2.func_180495_p(var23);
                        Block var25 = var24.func_177230_c();
                        int var26 = var16 ? WideDrive.diskBit(var20.label) : 2;
                        if (var25 instanceof WideDrive var27
                           ? (var27.mask & var26) == 0
                           : var25 != IndustrialOC.STACK && var25 != (var16 ? IndustrialOC.FLOPPY : IndustrialOC.CDROM)) {
                           var17.remove();
                        } else if (!(var21 <= 0.0)) {
                           EnumFacing var38 = (EnumFacing)var24.func_177229_b(FacingHardwareBlock.FACING);
                           int var28 = Math.clamp((long)var2.func_175671_l(var23.func_177972_a(var38)), 0, 15);
                           if (var11 == null) {
                              GlStateManager.func_179090_x();
                              GlStateManager.func_179140_f();
                              GlStateManager.func_179129_p();
                              GlStateManager.func_179132_a(true);
                              var11 = var10.func_178180_c();
                              var11.func_181668_a(7, DefaultVertexFormats.field_181706_f);
                           }

                           double var29 = var25 instanceof WideDrive var31 ? var31.bottom(var24, var26) : (var16 ? floppyHeight(var24) : height(var24));
                           TrayRenderer var39 = new TrayRenderer(
                              var11,
                              var38,
                              var23.func_177958_n() + 0.5 - var4,
                              var23.func_177956_o() + var29 - var6,
                              var23.func_177952_p() + 0.5 - var8,
                              0.19 + 0.054 * var28
                           );
                           if (var16) {
                              var39.floppy(var21, var20.label);
                           } else {
                              int var32 = var20.label;
                              var39.draw(var21, var32);
                              if (var32 > 0 && var32 < TrayMotion.ITEMS.length) {
                                 var12.add(() -> var39.printedFace(var1, var10, var21, var32));
                              }
                           }
                        }
                     } else {
                        var17.remove();
                     }
                  } else {
                     var17.remove();
                  }
               }
            }

            if (var11 != null) {
               var10.func_78381_a();
            }

            if (!var12.isEmpty()) {
               GlStateManager.func_179098_w();
               GlStateManager.func_179141_d();

               try {
                  for (Runnable var37 : var12) {
                     var37.run();
                  }
               } finally {
                  GlStateManager.func_179090_x();
               }
            }
         } else {
            TrayMotion.visible.clear();
            TrayMotion.moving.clear();
         }
      }
   }

   static double height(IBlockState var0) {
      return DriveStack.lift(var0) + (var0.func_177230_c() == IndustrialOC.STACK && var0.func_177229_b(DriveBlock.HIGH) ? 0.09375 : 0.0);
   }

   static double floppyHeight(IBlockState var0) {
      return DriveStack.lift(var0) + (var0.func_177230_c() == IndustrialOC.STACK && !var0.func_177229_b(DriveBlock.HIGH) ? 0.09375 : 0.0);
   }

   TrayRenderer(BufferBuilder var1, EnumFacing var2, double var3, double var5, double var7, double var9) {
      this.b = var1;
      this.x = var3;
      this.y = var5;
      this.z = var7;
      this.light = var9;
      this.dx = var2.func_82601_c();
      this.dz = var2.func_82599_e();
   }

   private void point(double var1, double var3, double var5, int var7, double var8) {
      double var10 = this.light * var8;
      this.b
         .func_181662_b(
            this.x + (this.dx * (8.0 - var5) - this.dz * var1) / 16.0, this.y + var3 / 16.0, this.z + (this.dz * (8.0 - var5) + this.dx * var1) / 16.0
         )
         .func_181669_b((int)((var7 >> 16 & 0xFF) * var10), (int)((var7 >> 8 & 0xFF) * var10), (int)((var7 & 0xFF) * var10), 255)
         .func_181675_d();
   }

   private void wall(double var1, double var3, double var5, double var7, double var9, double var11, int var13, double var14) {
      this.point(var1, var9, var3, var13, var14);
      this.point(var5, var9, var7, var13, var14);
      this.point(var5, var11, var7, var13, var14);
      this.point(var1, var11, var3, var13, var14);
   }

   private void box(double var1, double var3, double var5, double var7, double var9, double var11, int var13) {
      this.wall(var1, var5, var7, var5, var3, var9, var13, 0.86);
      this.wall(var1, var11, var7, var11, var3, var9, var13, 0.72);
      this.wall(var1, var11, var1, var5, var3, var9, var13, 0.68);
      this.wall(var7, var11, var7, var5, var3, var9, var13, 0.68);

      for (int var14 = 0; var14 < 2; var14++) {
         double var15 = var14 == 0 ? var3 : var9;
         double var17 = var14 == 0 ? 0.54 : 1.0;
         this.point(var1, var15, var5, var13, var17);
         this.point(var7, var15, var5, var13, var17);
         this.point(var7, var15, var11, var13, var17);
         this.point(var1, var15, var11, var13, var17);
      }
   }

   private void printedFace(Minecraft var1, Tessellator var2, double var3, int var5) {
      ResourceLocation var6 = new ResourceLocation("industrialoc", "textures/items/" + TrayMotion.ITEMS[var5] + ".png");
      var1.func_110434_K().func_110577_a(var6);
      this.b.func_181668_a(7, DefaultVertexFormats.field_181709_i);
      this.artwork(var3, var5);
      var2.func_78381_a();
   }

   void artwork(double var1, int var3) {
      double var4 = 5.305 - 4.68 * var1 + 2.34;
      double var6 = var3 <= 2 ? 2.0898876404494384 : (var3 == 13 ? 1.9415448851774533 : 2.017353579175705);
      int var8 = (int)(this.light * 255.0);

      for (int var9 = 0; var9 < 32; var9++) {
         for (int var10 = 0; var10 < 4; var10++) {
            int var11 = var10 < 2 ? var9 : var9 + 1;
            double var12 = var10 != 0 && var10 != 3 ? 1.86 : 0.21;
            double var14 = var12 * U[var11];
            double var16 = var12 * V[var11];
            this.b
               .func_181662_b(
                  this.x + (this.dx * (8.0 - var4 - var16) - this.dz * var14) / 16.0,
                  this.y + 0.053875,
                  this.z + (this.dz * (8.0 - var4 - var16) + this.dx * var14) / 16.0
               )
               .func_187315_a(0.5 - var14 / (2.0 * var6), 0.5 - var16 / (2.0 * var6))
               .func_181669_b(var8, var8, var8, 255)
               .func_181675_d();
         }
      }
   }

   private void ring(double var1, double var3, double var5, double var7, int var9) {
      for (int var10 = 0; var10 < 32; var10++) {
         int var11 = var9 < 0 ? METAL[var10 >> 1 & 7] : var9;
         this.point(U[var10] * var5, var3, var1 + V[var10] * var5, var11, 1.0);
         this.point(U[var10] * var7, var3, var1 + V[var10] * var7, var11, 1.0);
         this.point(U[var10 + 1] * var7, var3, var1 + V[var10 + 1] * var7, var11, 1.0);
         this.point(U[var10 + 1] * var5, var3, var1 + V[var10 + 1] * var5, var11, 1.0);
      }
   }

   void floppy(double var1, int var3) {
      boolean var4 = var3 == 0;
      double var5 = Desk.floppyWidth(var3) * 16.0;
      double var7 = Desk.floppyHeight(var3) * 16.0;
      double var9 = var4 ? 3.55 : (var3 == 1 ? 5.25 : 8.08);
      double var11 = var9 * 0.5;
      double var13 = 8.0 - var5 * 0.5 - 0.035;
      double var15 = var13 - var9 * var1;
      double var17 = var4 ? 0.90375 : var7 * 0.63;
      double var19 = var4 ? 0.043 : 0.024;
      double var21 = var17 + var19;
      double var23 = var15 + var9;
      int var25 = var4 ? 2377850 : 2236715;
      this.box(-var11, var17 - var19, var15, var11, var21, var23, var25);
      double var26 = var15 + var9 * 0.065;
      double var28 = var15 + var9 * (var4 ? 0.56 : 0.255);
      double var30 = -var11 * 0.82;
      double var32 = var4 ? var11 * 0.82 : var11 * 0.22;
      this.box(var30, var21 + 0.001, var26, var32, var21 + 0.006, var28, 15065553);
      this.box(var30, var21 + 0.007, var26, var32, var21 + 0.011, var26 + 0.04 * var9, var4 ? 3311805 : 10506038);

      for (int var34 = 0; var34 < (var4 ? 3 : 2); var34++) {
         double var35 = var28 - (0.035 + var34 * (var4 ? 0.105 : 0.055)) * var9;
         this.box(var30 + 0.06, var21 + 0.007, var35, var32 - 0.06, var21 + 0.011, var35 + 0.015, 9215403);
      }

      if (var4) {
         this.box(-var11 * 0.57, var21 + 0.001, var23 - 0.32 * var9, var11 * 0.57, var21 + 0.009, var23, 12239816);
         this.box(-var11 * 0.37, var21 + 0.01, var23 - 0.27 * var9, -var11 * 0.12, var21 + 0.014, var23 - 0.025 * var9, 3225664);

         for (int var37 : new int[]{-1, 1}) {
            this.box(var37 * var11 * 0.91 - 0.065, var21 + 0.001, var26, var37 * var11 * 0.91 + 0.065, var21 + 0.009, var26 + 0.18, 1053985);
         }
      } else {
         double var39 = var15 + var11;
         this.ring(var39, var21 + 0.004, 0.19 * var11, 0.28 * var11, 11639410);
         this.ring(var39, var21 + 0.006, 0.0, 0.19 * var11, 526863);
         this.box(-0.067 * var11, var21 + 0.001, var39 + 0.37 * var11, 0.067 * var11, var21 + 0.008, var39 + 0.89 * var11, 789261);
         this.box(-0.014 * var11, var21 + 0.009, var39 + 0.43 * var11, 0.014 * var11, var21 + 0.013, var39 + 0.84 * var11, 7562323);
         this.box(0.84 * var11, var21 + 0.001, var15 + 0.28 * var9, var11, var21 + 0.009, var15 + 0.34 * var9, 591880);
      }
   }

   void draw(double var1, int var3) {
      double var4 = 5.305 - 4.68 * var1;
      double var6 = var4 + 2.34;
      this.wall(-2.38, 5.312, 2.38, 5.312, 0.52, 1.286, 592656, 1.0);
      this.box(-2.16, 0.657, var4 + 0.1, 2.16, 0.798, 5.318, 3159100);

      for (int var11 : new int[]{-1, 1}) {
         double var12 = var11 * 2.095;
         this.box(var12 - 0.085, 0.65, var4 + 0.08, var12 + 0.085, 0.98, 5.32, 2237738);
         this.box(var12 - 0.034, 0.981, var4 + 0.28, var12 + 0.034, 0.995, 5.325, 5462115);
      }

      this.ring(var6, 0.801, 0.0, 1.94, 1448222);
      this.ring(var6, 0.809, 1.94, 2.0, 4804182);
      this.ring(var6, 0.814, 0.0, 0.29, 658192);
      this.ring(var6, 0.82, 0.29, 0.38, 3751236);
      if (var3 > 0) {
         this.ring(var6, 0.851, 0.21, 1.87, -1);
         this.ring(var6, 0.857, 0.21, 0.27, 14541543);
      }

      this.box(-2.35, 0.555, var4, 2.35, 1.253, var4 + 0.13, 3553600);
      this.box(-2.325, 1.208, var4 - 0.009, 2.325, 1.24, var4 + 0.003, 11777203);

      for (int var14 = -2; var14 <= 2; var14++) {
         double var15 = var14 * 0.13125;
         this.box(var15 - 0.036, 0.8025, var4 - 0.012, var15 + 0.036, var14 % 2 == 0 ? 0.998 : 0.926, var4 + 0.003, 12239301);
      }
   }

   static {
      for (int var0 = 0; var0 <= 32; var0++) {
         U[var0] = Math.cos(var0 * 2 * Math.PI / 32.0);
         V[var0] = Math.sin(var0 * 2 * Math.PI / 32.0);
      }
   }
}
