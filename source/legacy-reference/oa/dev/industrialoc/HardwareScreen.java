package dev.industrialoc;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class HardwareScreen extends GuiContainer {
   private static final ResourceLocation SLOT = new ResourceLocation("opencomputers", "textures/gui/slot.png");
   private final HardwareMenu menu;

   HardwareScreen(HardwareMenu menu) {
      super(menu);
      this.menu = menu;
      this.field_146999_f = 176;
      this.field_147000_g = 166;
   }

   public void func_73866_w_() {
      super.func_73866_w_();
      if (this.menu.computer()) {
         this.field_146292_n.add(new GuiButton(1, this.field_147003_i + 6, this.field_147009_r + 54, 63, 16, "Clear CMOS"));
         this.field_146292_n.add(new GuiButton(0, this.field_147003_i + 46, this.field_147009_r + 34, 20, 18, "I"));
      }
   }

   protected void func_146284_a(GuiButton button) {
      this.field_146297_k.field_71442_b.func_78756_a(this.menu.field_75152_c, button.field_146127_k);
   }

   public void func_73863_a(int mouseX, int mouseY, float partialTicks) {
      this.func_146276_q_();

      for (GuiButton button : this.field_146292_n) {
         if (button.field_146127_k == 0) {
            button.field_146124_l = this.menu.tier() > 0;
            button.field_146126_j = this.menu.status() > 0 ? "§aI" : "O";
         }
      }

      super.func_73863_a(mouseX, mouseY, partialTicks);
      this.func_191948_b(mouseX, mouseY);
   }

   protected void func_146979_b(int x, int y) {
      String title = this.menu.computer()
         ? (
            this.menu.tier() == 0
               ? "Case"
               : (
                  this.menu.func_75139_a(0).func_75211_c().func_77973_b() == IndustrialOC.S370
                     ? "Socket Z"
                     : (this.menu.func_75139_a(0).func_75211_c().func_77973_b() == IndustrialOC.BOARD ? "Socket S2" : "Server T" + this.menu.tier())
               )
         )
         : "GPU Server";
      this.field_146289_q.func_78276_b(title, 8, 8, 4210752);
      this.field_146289_q.func_78276_b(I18n.func_135052_a("container.inventory", new Object[0]), 8, 73, 4210752);
   }

   protected void func_146976_a(float partialTicks, int mouseX, int mouseY) {
      GlStateManager.func_179131_c(1.0F, 1.0F, 1.0F, 1.0F);
      func_73734_a(this.field_147003_i, this.field_147009_r, this.field_147003_i + this.field_146999_f, this.field_147009_r + this.field_147000_g, -13158601);
      func_73734_a(
         this.field_147003_i + 1, this.field_147009_r + 1, this.field_147003_i + this.field_146999_f - 2, this.field_147009_r + this.field_147000_g - 2, -1
      );
      func_73734_a(
         this.field_147003_i + 3,
         this.field_147009_r + 3,
         this.field_147003_i + this.field_146999_f - 3,
         this.field_147009_r + this.field_147000_g - 3,
         -3750202
      );
      GlStateManager.func_179131_c(1.0F, 1.0F, 1.0F, 1.0F);
      if (this.menu.computer() && this.menu.tier() > 0) {
         this.field_146297_k.func_110434_K().func_110577_a(new ResourceLocation("opencomputers", "textures/gui/server.png"));
         this.func_73729_b(this.field_147003_i + 71, this.field_147009_r + 4, 71, 4, 100, 78);
      }

      for (int i = 0; i < this.menu.slots(); i++) {
         if (this.menu.enabled(i)) {
            int x = this.menu.x(i);
            int y = this.menu.y(i);
            this.field_146297_k.func_110434_K().func_110577_a(SLOT);
            this.slot(x, y);
            if (!this.menu.func_75139_a(i).func_75216_d()) {
               String icon = this.menu.computer() ? IndustrialCase.SLOTS[i] : "card";
               if (i == 0 && this.menu.computer()) {
                  icon = "rack_mountable";
               }

               if (icon.equals("component_bus")) {
                  icon = "component_bus";
               }

               this.field_146297_k.func_110434_K().func_110577_a(new ResourceLocation("opencomputers", "textures/icons/" + icon + ".png"));
               func_146110_a(this.field_147003_i + x, this.field_147009_r + y, 0.0F, 0.0F, 16, 16, 16.0F, 16.0F);
            }
         }
      }

      this.field_146297_k.func_110434_K().func_110577_a(SLOT);

      for (int row = 0; row < 3; row++) {
         for (int col = 0; col < 9; col++) {
            this.slot(8 + col * 18, 84 + row * 18);
         }
      }

      for (int col = 0; col < 9; col++) {
         this.slot(8 + col * 18, 142);
      }
   }

   private void slot(int x, int y) {
      x += this.field_147003_i;
      y += this.field_147009_r;
      func_146110_a(x - 1, y - 1, 0.0F, 0.0F, 18, 18, 18.0F, 18.0F);
   }
}
