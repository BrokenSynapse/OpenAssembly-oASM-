package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;


public final class NativeClient {
   @SubscribeEvent
   public static void hardwareTooltip(ItemTooltipEvent event) {
      var lines=new java.util.ArrayList<String>();HardwareItems.appendSpecs(event.getItemStack(),lines);lines.forEach(t->event.getToolTip().add(net.minecraft.network.chat.Component.literal(t)));
   }

   static final class Screen extends MachineScreen {
      final NativeMenu menu;

      Screen(NativeMenu menu) {
         super(menu);
         this.menu = menu;
         this.imageWidth = 176;
         this.imageHeight = 177;
      }

      public void initGui() {
         if (this.menu.terminal) {
            this.sizePanel();
         }

         super.initGui();
         
         if (!this.menu.terminal) {
            this.buttonList.add(new Button(1, this.leftPos + 8, this.topPos + 76, 76, 17, "Clear CMOS"));
         }
      }

      protected void actionPerformed(Button button) {
         if (!this.menu.terminal && button.id == 1) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, 1);
         }
      }

      private void sizePanel() {
         int innerHeight = this.menu.host.pixels.w > 0 ? this.menu.host.pixels.panelHeight() : 720;
         double scale = Math.min((this.width - 18) / 1280.0, (double)(this.height - 18) / innerHeight);
         this.imageWidth = 6 + (int)(1280.0 * scale);
         this.imageHeight = 6 + (int)(innerHeight * scale);
         this.leftPos = (this.width - this.imageWidth) / 2;
         this.topPos = (this.height - this.imageHeight) / 2;
      }

      public void drawScreen(int x, int y, float t) {
         if (this.menu.terminal) {
            this.sizePanel();
         }

         super.drawScreen(x, y, t);
      }

      public void removed() {
         
         super.removed();
      }

      private final java.util.Set<Integer> held=new java.util.HashSet<>();
   private int pending;
   @Override public boolean keyReleased(int key,int scan,int mods){
      held.remove(key);
      pending=0;
      return true;
   }
   @Override public boolean keyPressed(int key,int scan,int mods){
      if(!this.menu.terminal)return super.keyPressed(key,scan,mods);
      int code=DeskControls.code(key);
      DeskControls.repeating=!held.add(key);
      pending=0;
      if(key==256 && hasShiftDown()){onClose();return true;}
      if(!hasControlDown() && !hasAltDown() && (key==32 || org.lwjgl.glfw.GLFW.glfwGetKeyName(key,scan)!=null)){
          pending=code;
      }else if(code!=0)keyTyped((char)0,code);
      return true;
   }
   @Override public boolean charTyped(char c,int mods){
      if(!hasControlDown()&&!hasAltDown())keyTyped(c,pending);
      return true;
   }
   protected void keyTyped(char c, int key) {
         if (this.menu.terminal && key != (hasShiftDown()?1:-1)) {
            int editorKey = hasControlDown() && key == 33 ? 152 : (key >= 59 && key <= 68 ? 140 + key - 59 : (key == 87 ? 150 : (key == 88 ? 151 : 0)));
            if (editorKey != 0) {
               if (!DeskControls.isRepeatEvent()) {
                  this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, editorKey);
               }
            } else {
               int chord = hasControlDown() ? CaseWasm.chord(key) : 0;
               if (chord != 0) {
                  if (!DeskControls.isRepeatEvent()) {
                     this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, chord);
                  }
               } else {
                  int value = hasControlDown() && key == 3
                     ? 128
                     : (
                        hasControlDown() && key == 4
                           ? 129
                           : (
                              hasControlDown() && key == 2
                                 ? 1
                                 : (
                                    hasControlDown() && key == 32
                                       ? 4
                                       : (
                                          key != 28 && key != 156
                                             ? (
                                                key == 14
                                                   ? 8
                                                   : (key == 15 ? 9 : (key == 200 ? 16 : (key == 208 ? 14 : (key == 203 ? 2 : (key == 205 ? 6 : c)))))
                                             )
                                             : 10
                                       )
                                 )
                           )
                     );
                  if (value > 0 && (value < 127 || value == 128 || value == 129)) {
                     Minecraft.getInstance().gameMode.handleInventoryButtonClick(this.menu.containerId, value);
                  }
               }
            }
         } else {
            onClose();
         }
      }

      protected void drawGuiContainerBackgroundLayer(float t, int mx, int my) {
         drawRect(this.leftPos, this.topPos, this.leftPos + this.imageWidth, this.topPos + this.imageHeight, -15460583);
         if (this.menu.terminal) {
            if (WindowSlide.draw(
               this.menu.host.pixels,
               this.leftPos + 3,
               this.topPos + 3,
               this.imageWidth - 6,
               this.imageHeight - 6,
               (image, frame, departing) -> {
                  drawRect(frame.x(), frame.y(), frame.x() + frame.width(), frame.y() + frame.height(), -16777216);
                  if (departing) {
                     PixelRenderer.drawDeparting(image, frame.x(), frame.y(), frame.width(), frame.height());
                  } else {
                     PixelRenderer.draw(image, frame.x(), frame.y(), frame.width(), frame.height());
                  }
               }
            )) {
               return;
            }

            if (TerminalTexture.draw(this.menu.host.pixels, this.leftPos + 3, this.topPos + 3, this.imageWidth - 6, this.imageHeight - 6)
               )
             {
               return;
            }

            if (PixelRenderer.draw(this.menu.host.pixels, this.leftPos + 3, this.topPos + 3, this.imageWidth - 6, this.imageHeight - 6)) {
               return;
            }

            float zoom = this.menu.host.guiBiosScale > 0 ? 0.5F + 0.25F * this.menu.host.guiBiosScale : 1.0F;
            if (this.menu.host.guiBiosScale > 0) {
               zoom = Math.min((this.imageWidth - 6.0F) / 490.0F, (this.imageHeight - 6.0F) / (25 * this.font.lineHeight + 10))
                  * Math.min(1.0F, 0.8F + 0.1F * this.menu.host.guiBiosScale);
            }

            MonitorState.pushMatrix();
            MonitorState.translate(this.leftPos, this.topPos, 0.0F);
            MonitorState.scale(zoom, zoom, 1.0F);
            String[] lines = this.menu.host.display.split("\n", -1);
            int rows = (int)((this.imageHeight - 16) / zoom / this.font.lineHeight);
            int y = 5;

            for (int i = this.menu.host.guiBiosScale > 0 ? 0 : Math.max(0, lines.length - rows); i < lines.length; i++) {
               int x = 5;

               for (int j = 0; j < lines[i].length() && x + 6 < this.imageWidth / zoom; j++) {
                  int cell = i * 80 + j;
                  boolean styled = j < 80 && cell < this.menu.host.screenFg.length && cell < this.menu.host.screenBg.length;
                  if (styled) {
                     drawRect(x, y, x + 6, y + this.font.lineHeight, 0xFF000000 | this.menu.host.screenBg[cell]);
                  }

                  text(String.valueOf(lines[i].charAt(j)), x, y, styled ? this.menu.host.screenFg[cell] : 16777215);
                  x += 6;
               }

               y += this.font.lineHeight;
            }

            MonitorState.popMatrix();
         } else {
            String[] labels = new String[]{"Board", "CPU A", "CPU B", "RAM", "RAM", "RAM", "RAM", "Card", "Card", "Card", "Card", "HDD", "ROM"};

            for (int i = 0; i < labels.length; i++) {
               if (this.menu.getSlot(i).isActive()) {
                  text(labels[i], this.leftPos + 7 + i % 7 * 23, this.topPos + 13 + i / 7 * 32, 15658734);
               }
            }

            for (Slot slot : this.menu.slots) {
               if (slot.isActive()) {
                  drawRect(
                     this.leftPos + slot.x - 1,
                     this.topPos + slot.y - 1,
                     this.leftPos + slot.x + 17,
                     this.topPos + slot.y + 17,
                     -11446695
                  );
               }
            }
         }
      }
   }
}
