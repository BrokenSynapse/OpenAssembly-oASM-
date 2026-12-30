package dev.industrialoc;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

final class DiscScreen extends MachineScreen {
   private static final ResourceLocation TEXTURE = new ResourceLocation("textures/gui/container/dispenser.png");
   private static final float BACKDROP_ALPHA = 0.32F;
   private int backdrop, pixelWidth, pixelHeight;

   DiscScreen(DiscMenu menu) {
      super(menu);
   }

   protected void drawGuiContainerBackgroundLayer(float ticks, int mx, int my) {
      RenderSystem.setShaderColor(1, 1, 1, 1);
      texture=TEXTURE;
      this.drawTexturedModalRect(this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);

      for (int i = 0; i < 3; i++) {
         this.drawTexturedModalRect(this.leftPos + 61 + i * 18, this.topPos + 16, 34, 16, 18, 54);
      }

      this.drawTexturedModalRect(this.leftPos + 79, this.topPos + 34, 79, 34, 18, 18);
   }

   private void labels() {
      String title = I18n.get(
         (((DiscMenu)this.menu).floppy ? WideSlot.label(IndustrialOC.FLOPPY, ((DiscMenu)this.menu).driveFormat) : IndustrialOC.CDROM)
               .getDescriptionId(),
         new Object[0]
      );
      text(title, leftPos + (imageWidth - font.width(title)) / 2, topPos + 6, 0x252525);
      text(I18n.get("container.inventory"), leftPos + 8, topPos + 72, 0x252525);
   }

   // Item renderers can force opaque shaders. Blend the unobscured scene back
   // over the finished container once, including its slots, before drawing text.
   // Only copy the panel rectangle, entirely on the GPU.
   private boolean captureBackdrop() {
      var window = minecraft.getWindow();
      double scale = window.getGuiScale();
      int x = (int)Math.round(leftPos * scale);
      int y = window.getHeight() - (int)Math.round((topPos + imageHeight) * scale);
      int w = (int)Math.round(imageWidth * scale);
      int h = (int)Math.round(imageHeight * scale);
      if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > window.getWidth() || y + h > window.getHeight()) return false;
      graphics.flush();
      int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
      try {
         if (backdrop == 0) backdrop = TextureUtil.generateTextureId();
         if (w != pixelWidth || h != pixelHeight) {
            TextureUtil.prepareImage(NativeImage.InternalGlFormat.RGB, backdrop, 0, w, h);
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            pixelWidth = w;
            pixelHeight = h;
         }
         RenderSystem.bindTexture(backdrop);
         GlStateManager._glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, x, y, w, h);
      } finally {
         RenderSystem.bindTexture(bound);
      }
      return true;
   }

   @Override
   public void drawScreen(int x, int y, float t) {
      boolean captured = captureBackdrop();
      super.drawScreen(x, y, t);
      graphics.flush();
      if (captured) {
         MonitorState state = new MonitorState();
         try {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1, 1, 1, BACKDROP_ALPHA);
            RenderSystem.setShaderTexture(0, backdrop);
            MonitorState.image(leftPos, topPos, 0, 1, 1, -1, imageWidth, imageHeight, 1, 1);
         } finally {
            state.restore();
         }
      }
      labels();
      this.renderHoveredToolTip(x, y);
   }

   @Override
   public void removed() {
      if (backdrop != 0) {
         TextureUtil.releaseTextureId(backdrop);
         backdrop = pixelWidth = pixelHeight = 0;
      }
      super.removed();
   }
}
