package dev.industrialoc;

import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.lwjgl.input.Keyboard;

public final class NativeClient {
   @SubscribeEvent
   public static void hardwareTooltip(ItemTooltipEvent event) {
      HardwareItems.appendSpecs(event.getItemStack(), event.getToolTip());
   }

   @SubscribeEvent
   public static void models(ModelRegistryEvent event) {
      ClientRegistry.bindTileEntitySpecialRenderer(RackTile.class, new RackRenderer());
      ClientRegistry.bindTileEntitySpecialRenderer(PanelIO.Port.class, new ControlRenderer());
      ClientRegistry.bindTileEntitySpecialRenderer(GaugeDisplay.Port.class, new ControlRenderer());
      ClientRegistry.bindTileEntitySpecialRenderer(NativePanel.class, new RackDisplayScreen.NativeRenderer());

      for (Item item : ForgeRegistries.ITEMS.getValuesCollection()) {
         if (item.getRegistryName() != null && "industrialoc".equals(item.getRegistryName().func_110624_b())) {
            ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
         }
      }
   }

   static final class Screen extends GuiContainer {
      final NativeMenu menu;

      Screen(NativeMenu menu) {
         super(menu);
         this.menu = menu;
         this.field_146999_f = 176;
         this.field_147000_g = 177;
      }

      public void func_73866_w_() {
         if (this.menu.terminal) {
            this.sizePanel();
         }

         super.func_73866_w_();
         Keyboard.enableRepeatEvents(true);
         if (!this.menu.terminal) {
            this.field_146292_n.add(new GuiButton(1, this.field_147003_i + 8, this.field_147009_r + 76, 76, 17, "Clear CMOS"));
         }
      }

      protected void func_146284_a(GuiButton button) {
         if (!this.menu.terminal && button.field_146127_k == 1) {
            this.field_146297_k.field_71442_b.func_78756_a(this.menu.field_75152_c, 1);
         }
      }

      private void sizePanel() {
         int innerHeight = this.menu.host.pixels.w > 0 ? this.menu.host.pixels.panelHeight() : 720;
         double scale = Math.min((this.field_146294_l - 18) / 1280.0, (double)(this.field_146295_m - 18) / innerHeight);
         this.field_146999_f = 6 + (int)(1280.0 * scale);
         this.field_147000_g = 6 + (int)(innerHeight * scale);
         this.field_147003_i = (this.field_146294_l - this.field_146999_f) / 2;
         this.field_147009_r = (this.field_146295_m - this.field_147000_g) / 2;
      }

      public void func_73863_a(int x, int y, float t) {
         if (this.menu.terminal) {
            this.sizePanel();
         }

         super.func_73863_a(x, y, t);
      }

      public void func_146281_b() {
         Keyboard.enableRepeatEvents(false);
         super.func_146281_b();
      }

      protected void func_73869_a(char c, int key) throws IOException {
         if (this.menu.terminal && key != (Keyboard.isKeyDown(42) | Keyboard.isKeyDown(54)) * 2 - 1) {
            int editorKey = func_146271_m() && key == 33 ? 152 : (key >= 59 && key <= 68 ? 140 + key - 59 : (key == 87 ? 150 : (key == 88 ? 151 : 0)));
            if (editorKey != 0) {
               if (!Keyboard.isRepeatEvent()) {
                  this.field_146297_k.field_71442_b.func_78756_a(this.menu.field_75152_c, editorKey);
               }
            } else {
               int chord = func_146271_m() ? CaseWasm.chord(key) : 0;
               if (chord != 0) {
                  if (!Keyboard.isRepeatEvent()) {
                     this.field_146297_k.field_71442_b.func_78756_a(this.menu.field_75152_c, chord);
                  }
               } else {
                  int value = func_146271_m() && key == 3
                     ? 128
                     : (
                        func_146271_m() && key == 4
                           ? 129
                           : (
                              func_146271_m() && key == 2
                                 ? 1
                                 : (
                                    func_146271_m() && key == 32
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
                     Minecraft.func_71410_x().field_71442_b.func_78756_a(this.menu.field_75152_c, value);
                  }
               }
            }
         } else {
            super.func_73869_a(c, key);
         }
      }

      protected void func_146976_a(float t, int mx, int my) {
         func_73734_a(this.field_147003_i, this.field_147009_r, this.field_147003_i + this.field_146999_f, this.field_147009_r + this.field_147000_g, -15460583);
         if (this.menu.terminal) {
            if (WindowSlide.draw(
               this.menu.host.pixels,
               this.field_147003_i + 3,
               this.field_147009_r + 3,
               this.field_146999_f - 6,
               this.field_147000_g - 6,
               (image, frame, departing) -> {
                  func_73734_a(frame.x(), frame.y(), frame.x() + frame.width(), frame.y() + frame.height(), -16777216);
                  if (departing) {
                     PixelRenderer.drawDeparting(image, frame.x(), frame.y(), frame.width(), frame.height());
                  } else {
                     PixelRenderer.draw(image, frame.x(), frame.y(), frame.width(), frame.height());
                  }
               }
            )) {
               return;
            }

            if (TerminalTexture.draw(this.menu.host.pixels, this.field_147003_i + 3, this.field_147009_r + 3, this.field_146999_f - 6, this.field_147000_g - 6)
               )
             {
               return;
            }

            if (PixelRenderer.draw(this.menu.host.pixels, this.field_147003_i + 3, this.field_147009_r + 3, this.field_146999_f - 6, this.field_147000_g - 6)) {
               return;
            }

            float zoom = this.menu.host.guiBiosScale > 0 ? 0.5F + 0.25F * this.menu.host.guiBiosScale : 1.0F;
            if (this.menu.host.guiBiosScale > 0) {
               zoom = Math.min((this.field_146999_f - 6.0F) / 490.0F, (this.field_147000_g - 6.0F) / (25 * this.field_146289_q.field_78288_b + 10))
                  * Math.min(1.0F, 0.8F + 0.1F * this.menu.host.guiBiosScale);
            }

            GlStateManager.func_179094_E();
            GlStateManager.func_179109_b(this.field_147003_i, this.field_147009_r, 0.0F);
            GlStateManager.func_179152_a(zoom, zoom, 1.0F);
            String[] lines = this.menu.host.display.split("\n", -1);
            int rows = (int)((this.field_147000_g - 16) / zoom / this.field_146289_q.field_78288_b);
            int y = 5;

            for (int i = this.menu.host.guiBiosScale > 0 ? 0 : Math.max(0, lines.length - rows); i < lines.length; i++) {
               int x = 5;

               for (int j = 0; j < lines[i].length() && x + 6 < this.field_146999_f / zoom; j++) {
                  int cell = i * 80 + j;
                  boolean styled = j < 80 && cell < this.menu.host.screenFg.length && cell < this.menu.host.screenBg.length;
                  if (styled) {
                     func_73734_a(x, y, x + 6, y + this.field_146289_q.field_78288_b, 0xFF000000 | this.menu.host.screenBg[cell]);
                  }

                  this.field_146289_q.func_78276_b(String.valueOf(lines[i].charAt(j)), x, y, styled ? this.menu.host.screenFg[cell] : 16777215);
                  x += 6;
               }

               y += this.field_146289_q.field_78288_b;
            }

            GlStateManager.func_179121_F();
         } else {
            String[] labels = new String[]{"Board", "CPU A", "CPU B", "RAM", "RAM", "RAM", "RAM", "Card", "Card", "Card", "Card", "HDD", "ROM"};

            for (int i = 0; i < labels.length; i++) {
               if (this.menu.func_75139_a(i).func_111238_b()) {
                  this.field_146289_q.func_78276_b(labels[i], this.field_147003_i + 7 + i % 7 * 23, this.field_147009_r + 13 + i / 7 * 32, 15658734);
               }
            }

            for (Slot slot : this.menu.field_75151_b) {
               if (slot.func_111238_b()) {
                  func_73734_a(
                     this.field_147003_i + slot.field_75223_e - 1,
                     this.field_147009_r + slot.field_75221_f - 1,
                     this.field_147003_i + slot.field_75223_e + 17,
                     this.field_147009_r + slot.field_75221_f + 17,
                     -11446695
                  );
               }
            }
         }
      }
   }
}
