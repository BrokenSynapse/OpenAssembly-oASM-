package dev.industrialoc;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

final class TerminalTexture extends Gui {
   private static final ResourceLocation ID = new ResourceLocation("industrialoc", "dynamic/terminal_rows");
   private static Scanout texture;
   private static int width;
   private static int height;
   private static int scale;
   private static NBTTagCompound previous;
   private static IntBuffer upload;
   private static final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);

   private static boolean oasm$draw(PixelDisplay panel, int x, int y, int w, int h) {
      NBTTagCompound t = panel.guiText;
      int size = t.func_74762_e("Scale");
      if (size >= -1 && size <= 4 && panel.w == 1280 && panel.h == 720 && t.func_74779_i("Cells").length() == 2000) {
         int[] fg = t.func_74759_k("FG");
         int[] bg = t.func_74759_k("BG");
         if (fg.length == 2000 && bg.length == 2000) {
            Minecraft mc = Minecraft.func_71410_x();
            GL11.glGetFloat(2982, matrix);
            float mx = Math.abs(matrix.get(0));
            float my = Math.abs(matrix.get(5));
            GL11.glGetFloat(2983, matrix);
            float px = mx * Math.abs(matrix.get(0)) * mc.field_71443_c / 2.0F;
            float py = my * Math.abs(matrix.get(5)) * mc.field_71440_d / 2.0F;
            if (!(px <= 0.0F) && !(py <= 0.0F)) {
               int cw = Math.max(1, Math.min(64, Math.min(Math.round(TerminalGlyphs.width(size) * w * px / 1280.0F), (int)(w * px / 80.0F))));
               int ch = Math.max(
                  1, Math.min(100, Math.min(Math.round(TerminalGlyphs.height(size) * h * py / 720.0F), (int)(h * py * 0.9944444444444445 / 25.0)))
               );
               if (texture == null || scale != size || width != 80 * cw || height != 25 * ch) {
                  if (texture != null) {
                  }

                  scale = size;
                  width = 80 * cw;
                  height = 25 * ch;
                  if (width > Minecraft.func_71369_N() || height > Minecraft.func_71369_N()) {
                     texture = null;
                     return false;
                  }

                  texture = Scanout.resize(texture, width, height);
                  texture.filter(false, false);
                  upload = BufferUtils.createIntBuffer(width * ch);
                  previous = null;
               }

               texture.bind();
               if (t != previous) {
                  String cells = t.func_74779_i("Cells");
                  String old = previous == null ? "" : previous.func_74779_i("Cells");
                  int[] oldFg = previous == null ? null : previous.func_74759_k("FG");
                  int[] oldBg = previous == null ? null : previous.func_74759_k("BG");

                  for (int row = 0; row < 25; row++) {
                     int start = row * 80;
                     boolean dirty = previous == null;

                     for (int col = 0; col < 80 && !dirty; col++) {
                        int i = start + col;
                        dirty = cells.charAt(i) != old.charAt(i) || fg[i] != oldFg[i] || bg[i] != oldBg[i];
                     }

                     if (dirty) {
                        upload.clear();

                        for (int col = 0; col < 80; col++) {
                           int i = start + col;
                           char c = cells.charAt(i);
                           int ink = fg[i];
                           int paper = bg[i];
                           byte[] mask = TerminalGlyphs.sizedMask(c, cw, ch);

                           for (int yy = 0; yy < ch; yy++) {
                              for (int xx = 0; xx < cw; xx++) {
                                 int a = mask[yy * cw + xx] & 255;
                                 int rgb = a == 0 ? paper : (a == 255 ? ink : mix(ink, paper, a));
                                 upload.put(yy * width + col * cw + xx, 0xFF000000 | rgb);
                              }
                           }
                        }

                        texture.rows(3553, 0, 0, row * ch, width, ch, 32993, 33639, upload);
                     }
                  }

                  previous = t;
               }

               MonitorState.panel(x, y, x + w, y + h, -16777216);
               GlStateManager.func_179131_c(1.0F, 1.0F, 1.0F, 1.0F);
               texture.bind();
               GlStateManager.func_179094_E();
               GlStateManager.func_179109_b(x, y + Math.round(4 * h * py / 720.0F) / py, 0.0F);
               GlStateManager.func_179152_a(1.0F / px, 1.0F / py, 1.0F);
               MonitorState.image(0, 0, 0.0F, 0.0F, width, height, width, height, width, height);
               GlStateManager.func_179121_F();
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static int mix(int f, int b, int a) {
      int r = ((f >> 16 & 0xFF) * a + (b >> 16 & 0xFF) * (255 - a) + 127) / 255;
      int g = ((f >> 8 & 0xFF) * a + (b >> 8 & 0xFF) * (255 - a) + 127) / 255;
      return r << 16 | g << 8 | ((f & 0xFF) * a + (b & 0xFF) * (255 - a) + 127) / 255;
   }

   static boolean draw(PixelDisplay var0, int var1, int var2, int var3, int var4) {
      MonitorState var5 = new MonitorState();

      boolean var10000;
      try {
         var10000 = oasm$draw(var0, var1, var2, var3, var4);
      } finally {
         var5.restore();
      }

      return var10000;
   }
}
