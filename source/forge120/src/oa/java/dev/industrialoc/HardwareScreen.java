package dev.industrialoc;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
final class HardwareScreen extends MachineScreen {
   private static final ResourceLocation SLOT = new ResourceLocation("opencomputers", "textures/gui/slot.png");
   private final HardwareMenu menu;

   HardwareScreen(HardwareMenu menu) {
      super(menu);
      this.menu = menu;
      this.imageWidth = 176;
      this.imageHeight = 166;
   }

   public void initGui() {
      super.initGui();
      if (this.menu.computer()) {
         this.buttonList.add(new Button(1, this.leftPos + 6, this.topPos + 54, 63, 16, "Clear CMOS"));
         this.buttonList.add(new Button(0, this.leftPos + 46, this.topPos + 34, 20, 18, "I"));
      }
   }

   protected void actionPerformed(Button button) {
      this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, button.id);
   }

   public void drawScreen(int mouseX, int mouseY, float partialTicks) {
      this.drawDefaultBackground();

      for (Button button : this.buttonList) {
         if (button.id == 0) {
            button.active = this.menu.tier() > 0;
            button.setMessage(net.minecraft.network.chat.Component.literal(this.menu.status() > 0 ? "§aI" : "O"));
         }
      }

      super.drawScreen(mouseX, mouseY, partialTicks);
      this.renderHoveredToolTip(mouseX, mouseY);
   }

   protected void drawGuiContainerForegroundLayer(int x, int y) {
      String title = this.menu.computer()
         ? (
            this.menu.tier() == 0
               ? "Case"
               : (
                  this.menu.getSlot(0).getItem().getItem() == IndustrialOC.S370
                     ? "Socket Z"
                     : (this.menu.getSlot(0).getItem().getItem() == IndustrialOC.BOARD ? "Socket S2" : "Server T" + this.menu.tier())
               )
         )
         : "GPU Server";
      text(title, 8, 8, 4210752);
      text(I18n.get("container.inventory", new Object[0]), 8, 73, 4210752);
   }

   protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
      com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      drawRect(this.leftPos, this.topPos, this.leftPos + this.imageWidth, this.topPos + this.imageHeight, -13158601);
      drawRect(
         this.leftPos + 1, this.topPos + 1, this.leftPos + this.imageWidth - 2, this.topPos + this.imageHeight - 2, -1
      );
      drawRect(
         this.leftPos + 3,
         this.topPos + 3,
         this.leftPos + this.imageWidth - 3,
         this.topPos + this.imageHeight - 3,
         -3750202
      );
      com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      if (this.menu.computer() && this.menu.tier() > 0) {
         texture=new ResourceLocation("opencomputers", "textures/gui/server.png");
         this.drawTexturedModalRect(this.leftPos + 71, this.topPos + 4, 71, 4, 100, 78);
      }

      for (int i = 0; i < this.menu.slots(); i++) {
         if (this.menu.enabled(i)) {
            int x = this.menu.x(i);
            int y = this.menu.y(i);
            texture=SLOT;
            this.slot(x, y);
            if (!this.menu.getSlot(i).hasItem()) {
               String icon = this.menu.computer() ? IndustrialCase.SLOTS[i] : "card";
               if (i == 0 && this.menu.computer()) {
                  icon = "rack_mountable";
               }

               if (icon.equals("component_bus")) {
                  icon = "component_bus";
               }

               texture=new ResourceLocation("opencomputers", "textures/icons/" + icon + ".png");
               drawModalRectWithCustomSizedTexture(this.leftPos + x, this.topPos + y, 0.0F, 0.0F, 16, 16, 16.0F, 16.0F);
            }
         }
      }

      texture=SLOT;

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
      x += this.leftPos;
      y += this.topPos;
      drawModalRectWithCustomSizedTexture(x - 1, y - 1, 0.0F, 0.0F, 18, 18, 18.0F, 18.0F);
   }
}
