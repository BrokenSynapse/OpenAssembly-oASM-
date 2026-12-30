package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
final class WindowSlide {
   private WindowSlide() {
   }

   static WindowSlide.Frame frame(int w, int h, int direction, double progress, boolean departing) {
      double eased = progress * progress * (3.0 - 2.0 * progress);
      double edge = departing ? eased : 1.0 - eased;
      double scale = 1.0 - 0.24 * edge;
      int width = Math.max(1, (int)Math.round(w * scale));
      int height = Math.max(1, (int)Math.round(h * scale));
      int x = (w - width) / 2 + (int)Math.round((departing ? -1 : 1) * direction * w * 0.9 * edge);
      return new WindowSlide.Frame(x, (h - height) / 2, width, height);
   }

   static WindowSlide.Frame incoming(PixelDisplay display, int w, int h) {
      return display.outgoingWindow() == null ? new WindowSlide.Frame(0, 0, w, h) : frame(w, h, display.slideDirection(), display.slideProgress(), false);
   }

   static boolean draw(PixelDisplay display, int x, int y, int w, int h, WindowSlide.Paint paint) {
      display.watchWindow();
      PixelDisplay outgoing = display.outgoingWindow();
      if (outgoing != null && w > 0 && h > 0) {
         double progress = display.slideProgress();
         int direction = display.slideDirection();
         Minecraft mc = Minecraft.func_71410_x();
         int factor = new ScaledResolution(mc).func_78325_e();
         GL11.glPushAttrib(524288);

         try {
            GL11.glEnable(3089);
            GL11.glScissor(x * factor, mc.field_71440_d - (y + h) * factor, w * factor, h * factor);
            Gui.func_73734_a(x, y, x + w, y + h, -16777216);
            paint.draw(outgoing, translate(frame(w, h, direction, progress, true), x, y), true);
            paint.draw(display, translate(frame(w, h, direction, progress, false), x, y), false);
         } finally {
            GL11.glPopAttrib();
         }

         return true;
      } else {
         return false;
      }
   }

   private static WindowSlide.Frame translate(WindowSlide.Frame frame, int x, int y) {
      return new WindowSlide.Frame(frame.x + x, frame.y + y, frame.width, frame.height);
   }

   record Frame(int x, int y, int width, int height) {
      boolean contains(int px, int py) {
         return px >= this.x && px < this.x + this.width && py >= this.y && py < this.y + this.height;
      }
   }

   interface Paint {
      void draw(PixelDisplay var1, WindowSlide.Frame var2, boolean var3);
   }
}
