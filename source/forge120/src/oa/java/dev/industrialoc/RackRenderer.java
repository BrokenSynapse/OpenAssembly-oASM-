package dev.industrialoc;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;

public final class RackRenderer implements BlockEntityRenderer<RackTile> {
      @Override public void render(RackTile block,float partial,com.mojang.blaze3d.vertex.PoseStack matrices, net.minecraft.client.renderer.MultiBufferSource source,int light,int overlay){
         var state=new MonitorState();MonitorState.pushWorld(matrices);
         try{render(block,0,0,0,partial,-1,1);}
         finally{MonitorState.popMatrix();state.restore();}
      }

   static void rect(BufferBuilder b, double x, double y, double X, double Y, double z, int rgb) {
      for (double[] v : new double[][]{{x, y}, {X, y}, {X, Y}, {x, Y}}) {
         b.vertex(v[0], v[1], z).color(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, 255).endVertex();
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
      Block var11 = var1.getLevel().getBlockState(var1.getBlockPos()).getBlock();
      boolean var12 = var11 instanceof DesktopCaseBlock;
      if (var11 == IndustrialOC.RACK || var12) {
         MonitorState.pushMatrix();
         MonitorState.translate(var2, var4, var6);
         
         
         com.mojang.blaze3d.systems.RenderSystem.disableCull();
         MonitorState.pushMatrix();
         MonitorState.translate(0.5, 0.0, 0.5);
         Direction var13 = (Direction)var1.getLevel().getBlockState(var1.getBlockPos()).getValue(FacingHardwareBlock.FACING);
         MonitorState.rotate(
            var13 == Direction.EAST ? -90.0F : (var13 == Direction.WEST ? 90.0F : (var13 == Direction.SOUTH ? 180.0F : 0.0F)), 0.0F, 1.0F, 0.0F
         );
         MonitorState.translate(-0.5, 0.0, -0.5);
         Tesselator var14 = Tesselator.getInstance();
         BufferBuilder var15 = var14.getBuilder();
         com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
      var15.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
         Desk.panel(var12);
         MonitorState.scale(1.0, 0.25, 1.0);
         RackPanel.inlet(var15, var12, var1);

         for (RackBlade var19 : var1.blades) {
            if (var19 != null) {
               RackPanel.draw(var15, var19, var12);
            }
         }

         var14.end();
         MonitorState.popMatrix();
         

         for (PatchLinks.Link var21 : var1.visible) {
            if (var21.a.port < 16
               && !var21.externalEthernet()
               && (var21.a.pos.equals(var1.getBlockPos()) || !var1.getLevel().hasChunkAt(var21.a.pos))) {
               com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
      var15.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
               CableMesh.rack(var15, var21, var1);
               var14.end();
            }
         }

         
         com.mojang.blaze3d.systems.RenderSystem.enableCull();
         
         
         MonitorState.popMatrix();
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
