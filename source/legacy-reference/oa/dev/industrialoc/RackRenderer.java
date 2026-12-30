package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;

public final class RackRenderer extends TileEntitySpecialRenderer<RackTile> {
   static void rect(BufferBuilder b, double x, double y, double X, double Y, double z, int rgb) {
      for (double[] v : new double[][]{{x, y}, {X, y}, {X, Y}, {x, Y}}) {
         b.func_181662_b(v[0], v[1], z).func_181669_b(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, 255).func_181675_d();
      }
   }

   static void ethernet(BufferBuilder b, double x, double y) {
      rect(b, x - 0.033, y - 0.077, x + 0.033, y + 0.077, 1.004, 10198946);
      rect(b, x - 0.027, y - 0.059, x + 0.027, y + 0.042, 1.006, 1185046);
      rect(b, x - 0.012, y + 0.04, x + 0.012, y + 0.058, 1.007, 1185046);

      for (int i = 0; i < 8; i++) {
         double k = x - 0.022 + i * 0.006;
         rect(b, k, y - 0.052, k + 0.0025, y - 0.022, 1.008, 11440739);
      }

      rect(b, x - 0.028, y + 0.047, x - 0.016, y + 0.065, 1.008, 13017930);
      rect(b, x + 0.016, y + 0.047, x + 0.028, y + 0.065, 1.008, 6464360);
   }

   static void vga(BufferBuilder b, double x, double y) {
      rect(b, x - 0.053, y - 0.028, x + 0.053, y + 0.028, 1.004, 11909049);

      for (double side : new double[]{-0.045, 0.045}) {
         rect(b, x + side - 0.003, y - 0.012, x + side + 0.003, y + 0.012, 1.006, 3487545);
      }

      for (int i = 0; i < 6; i++) {
         double half = 0.027 + 0.0014 * i;
         double low = y - 0.057 + i * 0.019;
         rect(b, x - half - 0.003, low, x + half + 0.003, low + 0.019, 1.006, 12304065);
         rect(b, x - half, low + 0.002, x + half, low + 0.019, 1.008, 2713754);
      }

      for (int row = 0; row < 3; row++) {
         for (int col = 0; col < 5; col++) {
            double a = x - 0.022 + 0.009 * col + row % 2 * 0.004;
            double h = y - 0.037 + row * 0.026;
            rect(b, a, h, a + 0.004, h + 0.012, 1.009, 1054754);
         }
      }
   }

   private void oasm$render(RackTile var1, double var2, double var4, double var6, float var8, int var9, float var10) {
      Block var11 = var1.func_145831_w().func_180495_p(var1.func_174877_v()).func_177230_c();
      boolean var12 = var11 instanceof DesktopCaseBlock;
      if (var11 == IndustrialOC.RACK || var12) {
         GlStateManager.func_179094_E();
         GlStateManager.func_179137_b(var2, var4, var6);
         GlStateManager.func_179090_x();
         GlStateManager.func_179140_f();
         GlStateManager.func_179129_p();
         GlStateManager.func_179094_E();
         GlStateManager.func_179137_b(0.5, 0.0, 0.5);
         EnumFacing var13 = (EnumFacing)var1.func_145831_w().func_180495_p(var1.func_174877_v()).func_177229_b(FacingHardwareBlock.FACING);
         GlStateManager.func_179114_b(
            var13 == EnumFacing.EAST ? -90.0F : (var13 == EnumFacing.WEST ? 90.0F : (var13 == EnumFacing.SOUTH ? 180.0F : 0.0F)), 0.0F, 1.0F, 0.0F
         );
         GlStateManager.func_179137_b(-0.5, 0.0, -0.5);
         Tessellator var14 = Tessellator.func_178181_a();
         BufferBuilder var15 = var14.func_178180_c();
         var15.func_181668_a(7, DefaultVertexFormats.field_181706_f);
         Desk.panel(var12);
         GlStateManager.func_179139_a(1.0, 0.25, 1.0);
         RackPanel.inlet(var15, var12, var1);

         for (RackBlade var19 : var1.blades) {
            if (var19 != null) {
               RackPanel.draw(var15, var19, var12);
            }
         }

         var14.func_78381_a();
         GlStateManager.func_179121_F();
         GlStateManager.func_187441_d(3.0F);

         for (PatchLinks.Link var21 : var1.visible) {
            if (var21.a.port < 16
               && !var21.externalEthernet()
               && (var21.a.pos.equals(var1.func_174877_v()) || !var1.func_145831_w().func_175667_e(var21.a.pos))) {
               var15.func_181668_a(7, DefaultVertexFormats.field_181706_f);
               CableMesh.rack(var15, var21, var1);
               var14.func_78381_a();
            }
         }

         GlStateManager.func_187441_d(1.0F);
         GlStateManager.func_179089_o();
         GlStateManager.func_179145_e();
         GlStateManager.func_179098_w();
         GlStateManager.func_179121_F();
      }
   }

   public void render(RackTile var1, double var2, double var4, double var6, float var8, int var9, float var10) {
      MonitorState var11 = new MonitorState();

      try {
         this.oasm$render(var1, var2, var4, var6, var8, var9, var10);
      } finally {
         var11.restore();
      }
   }
}
