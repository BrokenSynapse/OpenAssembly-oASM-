package dev.industrialoc;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;

final class DiscScreen extends GuiContainer {
   private static final ResourceLocation TEXTURE = new ResourceLocation("textures/gui/container/dispenser.png");

   DiscScreen(DiscMenu menu) {
      super(menu);
   }

   protected void func_146976_a(float ticks, int mx, int my) {
      // Let the tray animation remain visible under a centered inventory.
      GlStateManager.func_179147_l();
      GlStateManager.func_179112_b(770,771);
      GlStateManager.func_179131_c(1.0F, 1.0F, 1.0F, 0.68F);
      this.field_146297_k.func_110434_K().func_110577_a(TEXTURE);
      this.func_73729_b(this.field_147003_i, this.field_147009_r, 0, 0, this.field_146999_f, this.field_147000_g);

      for (int i = 0; i < 3; i++) {
         this.func_73729_b(this.field_147003_i + 61 + i * 18, this.field_147009_r + 16, 34, 16, 18, 54);
      }

      this.func_73729_b(this.field_147003_i + 79, this.field_147009_r + 34, 79, 34, 18, 18);
      GlStateManager.func_179131_c(1.0F,1.0F,1.0F,1.0F);
      GlStateManager.func_179084_k();
   }

   protected void func_146979_b(int mx, int my) {
      String title = I18n.func_135052_a(
         (((DiscMenu)this.field_147002_h).floppy ? WideSlot.label(IndustrialOC.FLOPPY, ((DiscMenu)this.field_147002_h).driveFormat) : IndustrialOC.CDROM)
               .func_149739_a()
            + ".name",
         new Object[0]
      );
      this.field_146289_q.func_78276_b(title, (this.field_146999_f - this.field_146289_q.func_78256_a(title)) / 2, 6, 4210752);
      this.field_146289_q.func_78276_b(I18n.func_135052_a("container.inventory", new Object[0]), 8, 72, 4210752);
   }

   public void func_73863_a(int x, int y, float t) {
      super.func_73863_a(x, y, t);
      this.func_191948_b(x, y);
   }

}
