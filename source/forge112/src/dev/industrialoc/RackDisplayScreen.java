package dev.industrialoc;


import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;

import java.io.IOException;
import org.lwjgl.input.Mouse;


final class RackDisplayScreen extends GuiScreen implements GameInput.Sink {
   final BlockPos panel;
   private static final ResourceLocation BORDER = new ResourceLocation("opencomputers", "textures/gui/borders.png");
   private int dragButton = -1;
   private int lastX;
   private int lastY;
   private long pointerWindow;

   RackDisplayScreen(BlockPos p) {
      this.panel = p;
   }

   static void open(BlockPos p) {
      Minecraft.func_71410_x().func_147108_a(new RackDisplayScreen(p));
   }

   public boolean func_73868_f() {
      return false;
   }

   private void oasm$drawScreen(int x, int y, float dt) {
      
      int w = this.displayWidth();
      int h = Math.max(1, viewport(w,false));
      int left = (this.field_146294_l - w) / 2;
      int top = (this.field_146295_m - h) / 2;
      MonitorState.pushMatrix();
      MonitorState.translate(left, top, 0.0F);
      if (Loader.isModLoaded("opencomputers")) {
         field_146297_k.func_110434_K().func_110577_a(BORDER);
         net.minecraft.client.renderer.GlStateManager.func_179131_c(1.0F, 1.0F, 1.0F, 1.0F);
         int[] xs = new int[]{-8, -1, w + 1, w + 8};
         int[] ys = new int[]{-8, -1, h + 1, h + 8};
         int[] uv = new int[]{0, 7, 9, 16};

         for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
               MonitorState.image(
                  xs[col], ys[row], uv[col], uv[row], uv[col + 1] - uv[col], uv[row + 1] - uv[row], xs[col + 1] - xs[col], ys[row + 1] - ys[row], 16.0F, 16.0F
               );
            }
         }
      } else {
         MonitorState.panel(-8, -8, w + 8, h + 8, -9934744);
         MonitorState.panel(-6, -6, w + 6, h + 6, -5592406);
         MonitorState.panel(-3, -3, w + 3, h + 3, -13092808);
      }

      MonitorState.popMatrix();
      RackVideo var10000 = RackVideo.at(this.field_146297_k.field_71441_e, this.panel);
      GameInput.frame(this, var10000);
      RackVideo video = var10000;
      if (video == null
         || !WindowSlide.draw(
            video.pixels, left, top, w, h, (image, frame, departing) -> drawAt(image, frame.x(), frame.y(), frame.width(), frame.height(), departing)
         )) {
         drawAt(video == null ? null : video.pixels, left, top, w, h, false);
         if(gesture!=null&&video!=null){
            PixelDisplay p=video.pixels;
            if(p.w>0&&p.h>0&&p.guiText.func_74763_f("SlideSerial")==pointerWindow){
               var fit=tube()?new PixelRenderer.View(0,0,w,h):PixelRenderer.fit(w,h,p.w,p.h);
               gesture.draw(left+fit.x(),top+fit.y(),fit.width(),fit.height(),lastX,lastY,p.w,p.h);
            }
         }
      }
   }

   private final java.util.Set<Integer> held=new java.util.HashSet<>();
   private int pending;
   private WindowGesture gesture;
   private double wheel;
   protected void func_73869_a(char c, int key) {
      if (!PrivateDesktop.key(this, c, key)) {
         if (key == (func_146272_n()?1:-1)) {
            field_146297_k.func_147108_a(null);
         } else if (!func_146271_m() || CaseWasm.chord(key) == 0 || !org.lwjgl.input.Keyboard.isRepeatEvent()) {
            RackInteractions.NET.sendToServer(new RackDisplayKey(this.panel, c, key, func_146271_m()));
         }
      }
   }

   boolean tube(){
      return field_146297_k.field_71441_e.func_180495_p(panel).func_177230_c()==IndustrialOC.CRT;
   }

   private int viewport(int size,boolean width){
      if(tube())return width?size*4/3:size*3/4;
      return Resolution.viewport(size,RackVideo.at(field_146297_k.field_71441_e,panel),width);
   }

   private int displayWidth() {
      return Math.max(
         1,
         Math.min(
            this.field_146294_l * 9 / 10 - 16,
            viewport(this.field_146295_m * 9 / 10 - 16,true)
         )
      );
   }

   private boolean pointer(int kind, int x, int y, int button) {
      int w = this.displayWidth();
      int h = Math.max(1, viewport(w,false));
      int localX = x - (this.field_146294_l - w) / 2;
      int localY = y - (this.field_146295_m - h) / 2;
      RackVideo video = RackVideo.at(this.field_146297_k.field_71441_e, this.panel);
      if (video == null) {
         return false;
      } else {
         PixelDisplay pixels = video.pixels;
         if (pixels.guiText.func_74779_i("RackMode").equals("BIOS") && kind == 0 && localX >= 0 && localX < w && localY >= 0 && localY < h) {
            RackInteractions.NET.sendToServer(new RackDisplayPointer(this.panel, 0, pointerCell(localX, w, 80), pointerCell(localY, h, 25), button));
            return true;
         } else {
            long window = pixels.guiText.func_74763_f("SlideSerial");
            if ((kind == 1 || kind == 2) && this.pointerWindow != window) {
               return false;
            } else {
               WindowSlide.Frame incoming = WindowSlide.incoming(pixels, w, h);
               if ((kind == 0 || kind == 3) && !incoming.contains(localX, localY)) {
                  return false;
               } else {
                  localX -= incoming.x();
                  localY -= incoming.y();
                  w = incoming.width();
                  h = incoming.height();
                  if ((pixels.guiText.func_74767_n("K9")||RecordTracks.player(pixels.palette)) && pixels.w > 0 && pixels.h > 0) {
                     PixelRenderer.View fit = tube()?new PixelRenderer.View(0,0,w,h):PixelRenderer.fit(w,h,pixels.w,pixels.h);
                     int px = Math.floorDiv((localX - fit.x()) * pixels.w, fit.width());
                     int py = Math.floorDiv((localY - fit.y()) * pixels.h, fit.height());
                     if ((kind == 0 || kind == 3) && (px < 0 || py < 0 || px >= pixels.w || py >= pixels.h)) return false;
                     px = Bounds.clamp(px, 0, pixels.w - 1);
                     py = Bounds.clamp(py, 0, pixels.h - 1);
                     if(kind==0)pointerWindow=window;
                     if(pixels.guiText.func_74767_n("K9") && AppWindows.pointer(this,pixels,kind,px,py,button))return true;
                     if (kind == 1 && px == lastX && py == lastY) return true;
                     if (kind == 0) {
                        pointerWindow = window;
                        if (button == 0 && pixels.guiText.func_74767_n("K9")) {
                           gesture=WindowGesture.preview(pixels,px,py);
                           if(gesture==null) PrivateDesktop.requestLaunch(this);
                        }
                     }
                     lastX = px;
                     lastY = py;
                     if(kind==1&&gesture!=null)return true;
                     RackInteractions.NET.sendToServer(new RackDisplayPointer(panel, kind + 4, px, py, button));
                     return true;
                  }
                  if(kind==3&&pixels.w>0&&pixels.h>0){
                     // Artwork and the letterbox may not have a text hit grid.
                     RackInteractions.NET.sendToServer(new RackDisplayPointer(panel,3,1,1,button));
                     return true;
                  }
                  String cells = pixels.guiText.func_74779_i("Cells");
                  int cols = pixels.guiText.func_74762_e("Cols") == 120 ? 120 : 80;
                  int rows = cols == 120 ? 36 : 25;
                  if (cells.length() == cols * rows && pixels.w > 0 && pixels.h > 0) {
                     PixelRenderer.View view = PixelRenderer.fit(w, h, pixels.w, pixels.h);
                     int scale = Bounds.clamp((long)pixels.guiText.func_74762_e("Scale"), -1, 4);
                     int sourceX = Math.floorDiv((localX - view.x()) * pixels.w, view.width()) - pixels.guiText.func_74762_e("Left");
                     int top = pixels.guiText.func_74764_b("Top") ? pixels.guiText.func_74762_e("Top") : 4;
                     int sourceY = Math.floorDiv((localY - view.y()) * pixels.h, view.height()) - top;
                     int cellWidth = pixels.guiText.func_74764_b("CellW") ? pixels.guiText.func_74762_e("CellW") : TerminalGlyphs.width(scale);
                     int cellHeight = pixels.guiText.func_74764_b("CellH") ? pixels.guiText.func_74762_e("CellH") : TerminalGlyphs.height(scale);
                     if (kind != 0 && kind != 3
                        || sourceX >= 0
                           && sourceY >= 0
                           && sourceX < Resolution.extent(cellWidth * cols, cols, pixels.w)
                           && sourceY < Resolution.extent(cellHeight * rows, cols, pixels.h)) {
                        int cellX = pointerCell(sourceX, Resolution.extent(cellWidth * cols, cols, pixels.w), cols);
                        int cellY = pointerCell(sourceY, Resolution.extent(cellHeight * rows, cols, pixels.h), rows);
                        if (kind == 1 && cellX == this.lastX && cellY == this.lastY) {
                           return true;
                        } else {
                           if (kind == 0) {
                              this.pointerWindow = window;
                           }

                           this.lastX = cellX;
                           this.lastY = cellY;
                           RackInteractions.NET.sendToServer(new RackDisplayPointer(this.panel, kind, cellX, cellY, button));
                           return true;
                        }
                     } else {
                        return false;
                     }
                  } else {
                     return false;
                  }
               }
            }
         }
      }
   }

   static int pointerCell(int pixel, int extent, int cells) {
      return Bounds.clamp((long)(Math.floorDiv(pixel * cells, extent) + 1), 1, cells);
   }

   protected void func_73864_a(int x, int y, int button) {
      if (button <= 1 && this.pointer(0, x, y, button)) {
         this.dragButton = button;
      } else {
         super.func_73864_a(x, y, button);
      }
   }

   protected void func_146273_a(int x, int y, int button, long elapsed) {
      if (button == this.dragButton && this.dragButton >= 0) {
         this.pointer(1, x, y, button);
      }
   }

   protected void func_146286_b(int x, int y, int button) {
      if (button == this.dragButton && this.dragButton >= 0) {
         this.pointer(2, x, y, button);
         this.dragButton = -1;gesture=null;
      }

      super.func_146286_b(x, y, button);
   }

   public void func_146274_d() {
      super.func_146274_d();
      int change = Mouse.getEventDWheel();
      if (change != 0) {
         int x = Mouse.getEventX() * this.field_146294_l / this.field_146297_k.field_71443_c;
         int y = this.field_146295_m - Mouse.getEventY() * this.field_146295_m / this.field_146297_k.field_71440_d - 1;
         this.pointer(3, x, y, change < 0 ? 0 : 1);
      }
   }

   static void draw(RackVideo video, int w, int h) {
      drawAt(video == null ? null : video.pixels, 0, 0, w, h, false);
   }

   static void drawAt(PixelDisplay p, int x, int y, int w, int h, boolean departing) {
      boolean saved=MonitorState.interlaced;
      MonitorState.interlaced=p!=null && p.guiText.func_74767_n("Interlaced");
      p = LiveScanout.view(p);
      MonitorState.pushMatrix();

      try {
         MonitorState.translate(x, y, 0.0F);
         boolean desktop=p!=null&&p.guiText.func_74767_n("K9");
         drawImage(desktop?p:PrivateDesktop.view(p),w,h,departing);
         if(desktop)AppWindows.draw(p,w,h,departing);
      } finally {
         MonitorState.interlaced=saved;
         MonitorState.popMatrix();
      }
   }

   private static void drawImage(PixelDisplay p, int w, int h, boolean departing) {
      MonitorState.panel(0, 0, w, h, -16777216);
      if (p != null) {
         if (departing ? !PixelRenderer.drawDeparting(p, 0, 0, w, h) : !PixelRenderer.draw(p, 0, 0, w, h)) {
            boolean bios = "BIOS".equals(p.guiText.func_74779_i("RackMode"));
            int background = p.guiText.func_74764_b("BiosBackground") ? p.guiText.func_74762_e("BiosBackground") : 5493;
            if (bios) {
               MonitorState.panel(0, 0, w, h, 0xFF000000 | background);
            }

            MonitorState.pushMatrix();
            try {
               MonitorState.scale(w / 480.0F, h / 225.0F, 1.0F);
               drawRows(p, bios, background);
            } finally {
               MonitorState.popMatrix();
            }
         }
      }
   }

   private static void drawRows(PixelDisplay p, boolean bios, int background) {
      String[] lines = p.guiText.func_74779_i("RackRows").split("\n", -1);
      int base = bios ? background : 0;
      // Draw the cell fills first. A font batch flush changes the depth state,
      // so it must not occur between the fills of adjacent cells.
      int[] foreground = new int[80 * 25];
      int rows = Math.min(lines.length, 25);
      for (int r = 0; r < rows; r++) {
         int start = 0, fill = base;
         int cols = Math.min(lines[r].length(), 80);
         for (int col = 0; col < cols; col++) {
            long ink = bios ? BiosSetup.color(lines[r], r, col, background) : RackInk.color(p.guiText, r, col);
            foreground[r * 80 + col] = (int)(ink >>> 24);
            int next = (int)ink & 0xFFFFFF;
            if (next != fill) {
               if (fill != base) MonitorState.panel(start * 6, r * 9, col * 6, r * 9 + 9, 0xFF000000 | fill);
               start = col;
               fill = next;
            }
         }
         if (fill != base) MonitorState.panel(start * 6, r * 9, cols * 6, r * 9 + 9, 0xFF000000 | fill);
      }
      for (int r = 0; r < rows; r++) {
         for (int col = 0; col < Math.min(lines[r].length(), 80); col++) {
            char glyph = lines[r].charAt(col);
            if (glyph != ' ') MonitorState.queueText(String.valueOf(glyph), col * 6, r * 9, foreground[r * 80 + col]);
         }
      }
      MonitorState.flushText();
   }

   private static void oasm$face(RackVideo video, EnumFacing front, int cols, int rows, double x, double y, double z) {
      MonitorState.pushMatrix();
      
      net.minecraft.client.renderer.GlStateManager.func_179129_p();
      net.minecraft.client.renderer.GlStateManager.func_179132_a(false);

      try {
         float var10001 = 240.0F;
         float var10002 = 240.0F;
         net.minecraft.client.renderer.GlStateManager.func_179131_c(1.0F, 1.0F, 1.0F, 1.0F);
         MonitorState.translate(x + 0.5, y + 0.5, z + 0.5);
         MonitorState.rotate(180.0F - front.func_185119_l(), 0.0F, 1.0F, 0.0F);
         MonitorState.tubeTransform();
         MonitorState.translate(-(cols - 1) * 0.5, (rows - 1) * 0.5, -0.504);
         boolean wall = cols > 1 || rows > 1;
         if (wall) {
            MonitorState.pushMatrix();
            MonitorState.translate(cols * 0.5, rows * 0.5, 0.0);
            MonitorState.scale(-0.0078125, -0.0078125, 1.0);
            int width = cols * 128;
            int height = rows * 128;
            MonitorState.panel(0, 0, width, height, -14342101);
            MonitorState.panel(5, 5, width - 5, height - 5, -15724012);
            MonitorState.panel(9, 9, width - 9, height - 9, -16645373);
            MonitorState.popMatrix();
         }

         double inset = wall ? 0.0703125 : 0.125;
         double scale = MonitorState.fit(
            Math.min((cols - 2.0 * inset) / 480.0, (rows - 2.0 * inset) / (MonitorState.crt?360:Resolution.viewport(480, video, false))), (MonitorState.crt?360:Resolution.viewport(480, video, false))
         );
         MonitorState.translate(240.0 * scale, (MonitorState.crt?360:Resolution.viewport(480, video, false)) * 0.5 * scale, 0.0);
         MonitorState.scale(-scale, -scale, 1.0);
         draw(video, 480, (MonitorState.crt?360:Resolution.viewport(480, video, false)));
      } finally {
         net.minecraft.client.renderer.GlStateManager.func_179131_c(1.0F, 1.0F, 1.0F, 1.0F);
         net.minecraft.client.renderer.GlStateManager.func_179132_a(true);
         net.minecraft.client.renderer.GlStateManager.func_179089_o();
         
         MonitorState.popMatrix();
      }
   }

   @Override
   public void gameKey(char var1, int var2) {
      this.func_73869_a(var1, var2);
   }

   public void func_146281_b() {
      GameInput.close(this);
      super.func_146281_b();
   }

   public void func_73863_a(int var1, int var2, float var3) {
      func_146276_q_();
      MonitorState var4 = new MonitorState();

      try {
         // The bezel, black backing and scanout share a GUI plane. Composite
         // them in paint order without a depth write from the backing.
         net.minecraft.client.renderer.GlStateManager.func_179097_i();
         net.minecraft.client.renderer.GlStateManager.func_179132_a(false);
         net.minecraft.client.renderer.GlStateManager.func_179129_p();
         net.minecraft.client.renderer.GlStateManager.func_179131_c(1,1,1,1);
         MonitorState.crt=tube();
         this.oasm$drawScreen(var1, var2, var3);
      } finally {
         var4.restore();
      }
   }

   static void face(RackVideo var0, EnumFacing var1, int var2, int var3, double var4, double var6, double var8) {
      MonitorState var10 = new MonitorState();

      try {
         oasm$face(var0, var1, var2, var3, var4, var6, var8);
      } finally {
         var10.restore();
      }
   }

   static final class NativeRenderer extends TileEntitySpecialRenderer<NativePanel> {
      private void oasm$render(NativePanel p, double x, double y, double z, float dt, int stage, float alpha) {
         y = MonitorState.screen(p.func_145838_q(), IndustrialOC.CRT) + y;
         if (p.signal.pixels.guiText.func_74764_b("RackMode")) {
            RackDisplayScreen.face(
               p.signal, (EnumFacing)p.func_145831_w().func_180495_p(p.func_174877_v()).func_177229_b(FacingHardwareBlock.FACING), 1, 1, x, y, z
            );
         }
      }

      public void render(NativePanel var1, double var2, double var4, double var6, float var8, int var9, float var10) {
         MonitorState var11 = new MonitorState();

         try {
            this.oasm$render(var1, var2, var4, var6, var8, var9, var10);
         } finally {
            var11.restore();
         }
      }
   }
}
