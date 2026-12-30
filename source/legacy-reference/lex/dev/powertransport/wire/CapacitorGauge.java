package dev.powertransport.wire;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.EnumFacing.Axis;
import org.lwjgl.opengl.GL11;

final class CapacitorGauge extends TileEntitySpecialRenderer<CapacitorTile> {
   private static final ResourceLocation[] MOLTEN_FILL = new ResourceLocation[5];

   public void render(CapacitorTile bank, double x, double y, double z, float partialTicks, int damage, float alpha) {
      if (!bank.gaugeParts.isEmpty()) {
         boolean texture = GL11.glIsEnabled(3553);
         int previousTexture = GL11.glGetInteger(32873);
         boolean lighting = GL11.glIsEnabled(2896);
         boolean cull = GL11.glIsEnabled(2884);
         int textureUnit = GL11.glGetInteger(34016);
         GlStateManager.func_179138_g(OpenGlHelper.field_77476_b);
         boolean lightmap = GL11.glIsEnabled(3553);
         GlStateManager.func_179090_x();
         GlStateManager.func_179138_g(textureUnit);
         GlStateManager.func_179094_E();
         GlStateManager.func_179090_x();
         GlStateManager.func_179140_f();
         GlStateManager.func_179129_p();

         try {
            GlStateManager.func_179137_b(x + 0.5, y + 0.5, z + 0.5);
            double scroll = ((float)(bank.func_145831_w().func_82737_E() % 120L) + partialTicks) / 120.0;

            for (CapacitorTile.GaugePart part : bank.gaugeParts) {
               GlStateManager.func_179094_E();

               try {
                  this.drawPart(part, scroll, MOLTEN_FILL[bank.tier()]);
               } finally {
                  GlStateManager.func_179121_F();
               }
            }
         } finally {
            GlStateManager.func_179144_i(previousTexture);
            if (texture) {
               GlStateManager.func_179098_w();
            }

            if (lighting) {
               GlStateManager.func_179145_e();
            }

            if (cull) {
               GlStateManager.func_179089_o();
            }

            GlStateManager.func_179138_g(OpenGlHelper.field_77476_b);
            if (lightmap) {
               GlStateManager.func_179098_w();
            }

            GlStateManager.func_179138_g(textureUnit);
            GlStateManager.func_179121_F();
         }
      }
   }

   private void drawPart(CapacitorTile.GaugePart part, double scroll, ResourceLocation texture) {
      EnumFacing face = part.face;
      switch (face) {
         case NORTH:
            GlStateManager.func_179114_b(180.0F, 0.0F, 1.0F, 0.0F);
            break;
         case EAST:
            GlStateManager.func_179114_b(90.0F, 0.0F, 1.0F, 0.0F);
            break;
         case WEST:
            GlStateManager.func_179114_b(-90.0F, 0.0F, 1.0F, 0.0F);
            break;
         case UP:
            GlStateManager.func_179114_b(-90.0F, 1.0F, 0.0F, 0.0F);
            break;
         case DOWN:
            GlStateManager.func_179114_b(90.0F, 1.0F, 0.0F, 0.0F);
      }

      BufferBuilder buffer = Tessellator.func_178181_a().func_178180_c();
      buffer.func_181668_a(7, DefaultVertexFormats.field_181706_f);
      this.band(buffer, face, part.direction, -0.092, part.from, 0.092, part.to, 0.501, 4869202);
      this.band(buffer, face, part.direction, -0.07, part.from, 0.07, part.to, 0.502, 1578778);
      Tessellator.func_178181_a().func_78381_a();
      if (!(part.fill <= part.from)) {
         GlStateManager.func_179098_w();

         try {
            Minecraft.func_71410_x().func_110434_K().func_110577_a(texture);
            GlStateManager.func_179131_c(1.0F, 1.0F, 1.0F, 1.0F);
            buffer.func_181668_a(7, DefaultVertexFormats.field_181709_i);
            this.moltenVertex(buffer, part, -0.056, part.from, 0.0, scroll);
            this.moltenVertex(buffer, part, 0.056, part.from, 1.0, scroll);
            this.moltenVertex(buffer, part, 0.056, part.fill, 1.0, scroll);
            this.moltenVertex(buffer, part, -0.056, part.fill, 0.0, scroll);
            Tessellator.func_178181_a().func_78381_a();
         } finally {
            GlStateManager.func_179090_x();
         }
      }
   }

   private void moltenVertex(BufferBuilder buffer, CapacitorTile.GaugePart part, double cross, double progress, double u, double scroll) {
      EnumFacing up = this.localUp(part.face);
      boolean vertical = part.direction.func_176740_k() == up.func_176740_k();
      EnumFacing positive = vertical ? up : this.localRight(part.face);
      double along = part.direction == positive ? progress - 0.5 : 0.5 - progress;
      double x = vertical ? cross : along;
      double y = vertical ? along : cross;
      buffer.func_181662_b(x, y, 0.503).func_187315_a(u, progress - scroll).func_181669_b(255, 255, 255, 255).func_181675_d();
   }

   private EnumFacing localUp(EnumFacing face) {
      return face == EnumFacing.UP ? EnumFacing.NORTH : (face == EnumFacing.DOWN ? EnumFacing.SOUTH : EnumFacing.UP);
   }

   private EnumFacing localRight(EnumFacing face) {
      return face.func_176740_k() == Axis.Y ? EnumFacing.EAST : face.func_176735_f();
   }

   private void band(BufferBuilder buffer, EnumFacing face, EnumFacing direction, double low, double start, double high, double end, double z, int color) {
      EnumFacing localUp = this.localUp(face);
      if (direction.func_176740_k() == localUp.func_176740_k()) {
         if (direction == localUp) {
            this.quad(buffer, low, start - 0.5, high, end - 0.5, z, color);
         } else {
            this.quad(buffer, low, 0.5 - end, high, 0.5 - start, z, color);
         }
      } else {
         boolean forward = direction == this.localRight(face);
         double left = forward ? start - 0.5 : 0.5 - end;
         double right = forward ? end - 0.5 : 0.5 - start;
         this.quad(buffer, left, low, right, high, z, color);
      }
   }

   private void quad(BufferBuilder buffer, double left, double bottom, double right, double top, double z, int color) {
      int r = color >> 16;
      int g = color >> 8 & 0xFF;
      int b = color & 0xFF;
      buffer.func_181662_b(left, bottom, z).func_181669_b(r, g, b, 255).func_181675_d();
      buffer.func_181662_b(right, bottom, z).func_181669_b(r, g, b, 255).func_181675_d();
      buffer.func_181662_b(right, top, z).func_181669_b(r, g, b, 255).func_181675_d();
      buffer.func_181662_b(left, top, z).func_181669_b(r, g, b, 255).func_181675_d();
   }

   static {
      for (int i = 0; i < MOLTEN_FILL.length; i++) {
         MOLTEN_FILL[i] = new ResourceLocation("superconductingwire", "textures/blocks/capacitor_molten_fill" + (i == 0 ? "" : "_" + (i + 1)) + ".png");
      }
   }
}
