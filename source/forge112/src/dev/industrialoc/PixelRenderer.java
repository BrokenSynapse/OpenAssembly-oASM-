package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.nio.IntBuffer;
import java.util.Arrays;

import org.lwjgl.BufferUtils;

@SideOnly(Side.CLIENT)
final class PixelRenderer {
   // Reuse a bounded set of textures so switching focus never allocates GL objects.
   private static final PixelRenderer[] LAYERS=new PixelRenderer[15];
   static void layer(int slot,PixelDisplay image,int x,int y,int w,int h){
      slot=Math.floorMod(slot,LAYERS.length);
      if(LAYERS[slot]==null)LAYERS[slot]=new PixelRenderer("k9_layer_"+slot);
      LAYERS[slot].render(image,x,y,w,h);
   }

   // Repaint the guest foreground from the original desktop texture above
   // sibling applications. No framebuffer copy or server round trip.
   static void foreground(PixelDisplay p,WindowGesture.Box box,boolean departing){
      PixelRenderer base=departing?DEPARTING:ACTIVE;
      if(base.last!=p||base.texture==null||box==null)return;
      int w=K9Icons.logicalWidth(p),h=K9Icons.logicalHeight(p);
      int x=box.x(),y=box.y(),bw=box.w(),bh=box.h();
      if(x<34||y<0||bw<=0||bh<=0||x+bw>w||y+bh>h)return;
      MonitorState state=new MonitorState();
      try{
         float luma=MonitorState.interlaced?0.75F:1.0F;
         net.minecraft.client.renderer.GlStateManager.func_179131_c(luma,luma,luma,1F);
         base.texture.bind();
         MonitorState.image(x,y,x,y,bw,bh,bw,bh,w,h);
      }finally{state.restore();}
   }
   private static final PixelRenderer ACTIVE = new PixelRenderer("native_scanout");
   private static final PixelRenderer DEPARTING = new PixelRenderer("departing_scanout");
   private PixelDisplay last;
   private int revision;
   private int w;
   private int h;
   private Scanout texture;
   private int buttons,rail;
   private IntBuffer upload;
   private long lastLevels;
   private boolean smooth=true;
   private String lastCells = "";
   private int[] lastFg = new int[0];
   private int[] lastBg = new int[0];
   private final ResourceLocation id;

   private PixelRenderer(String name) {
      this.id = new ResourceLocation("industrialoc", "dynamic/" + name);
   }

   static PixelRenderer.View fit(int width, int height, int sourceWidth, int sourceHeight) {
      double scale = Math.min((double)width / sourceWidth, (double)height / sourceHeight);
      int w = Math.max(1, (int)(sourceWidth * scale));
      int h = Math.max(1, (int)(sourceHeight * scale));
      return new PixelRenderer.View((width - w) / 2, (height - h) / 2, w, h);
   }

   static boolean draw(PixelDisplay image, int x, int y, int width, int height) {
      return ACTIVE.render(image, x, y, width, height);
   }

   static boolean drawDeparting(PixelDisplay image, int x, int y, int width, int height) {
      return DEPARTING.render(image, x, y, width, height);
   }

   private boolean oasm$render(PixelDisplay image, int x, int y, int width, int height) {
      if (image.w > 0 && image.h > 0) {
         Minecraft mc = Minecraft.func_71410_x();
         if (this.texture == null || this.w != image.w || this.h != image.h) {
            if (this.texture != null) {
            }

            this.w = image.w;
            this.h = image.h;
            this.texture = Scanout.resize(this.texture, this.w, this.h);
            this.lastCells = "";
            this.texture.filter(smooth, false);
            this.last = null;
         }

         boolean k9=image.guiText.func_74767_n("K9") || image.guiText.func_74767_n("K9Window");
         int mask=k9?PrivateDesktop.buttons(image):0;
         boolean meter=image.f==1 && RecordTracks.player(image.palette);
         long levels=meter?ClientRecordDeck.levels(image.palette[254]&0xffffff):0;
         int layout=k9?K9Icons.guestRail(image)+256*image.guiText.func_74759_k("K9Apps").length:0;
         boolean changed=lastLevels!=levels||rail!=layout;
         rail=layout;
         lastLevels=levels;
         if (this.last != image || this.revision != image.revision || buttons!=mask || changed) {
            if (image.f == 0 && image.guiText.func_74767_n("NativeDashboard")) {
               if (!this.dashboard(image)) {
                  return false;
               }
            } else if (image.f > 0) {
               this.lastCells = "";
               int[] rgba = this.texture.pixels();
               int first = 0;
               int limit = this.h;
               if (!changed && this.last == image && buttons==mask && image.dirtyStart < image.dirtyEnd) {
                  first = image.dirtyStart / (this.w * image.f);
                  limit = Math.min(this.h, (image.dirtyEnd + this.w * image.f - 1) / (this.w * image.f));
               }

               for (int i = first * this.w; i < limit * this.w; i++) {
                  int index=meter?image.pixels[i]&255:0;
                  rgba[i] = 0xFF000000 | (index>=48&&index<240?
                        DiscMeter.color(index,levels,image.palette):image.rgb(i));
               }

               if(k9 && PrivateDesktop.icons!=null)PrivateDesktop.icons.composite(image,rgba,first,limit,mask);
               buttons=mask;
               this.uploadRows(rgba, first, limit);
            }

            image.dirtyStart = Integer.MAX_VALUE;
            image.dirtyEnd = 0;
            this.last = image;
            this.revision = image.revision;
         }

         PixelRenderer.View view = MonitorState.crt ? new View(0,0,width,height) : fit(width, height, this.w, this.h);
         // Preserve individual strokes when a desktop fits the physical
         // viewport. Downsampling still needs filtering to avoid lost stems.
         double scale=net.minecraft.client.Minecraft.func_71410_x().field_71443_c/(double)Math.max(1,Minecraft.func_71410_x().field_71462_r==null?Minecraft.func_71410_x().field_71443_c:Minecraft.func_71410_x().field_71462_r.field_146294_l);
         boolean filter=!(k9||meter)||view.width()*scale<this.w||view.height()*scale<this.h;
         if(filter!=smooth){this.texture.filter(filter,false);smooth=filter;}
         float luma=MonitorState.interlaced?0.75F:1.0F;
         net.minecraft.client.renderer.GlStateManager.func_179131_c(luma,luma,luma,1.0F);
         this.texture.bind();
         MonitorState.image(x + view.x, y + view.y, 0.0F, 0.0F, this.w, this.h, view.width, view.height, this.w, this.h);
         return true;
      } else {
         return false;
      }
   }

   private boolean dashboard(PixelDisplay image) {
      String cells = image.guiText.func_74779_i("Cells");
      int[] fg = image.guiText.func_74759_k("FG");
      int[] bg = image.guiText.func_74759_k("BG");
      int cols = image.guiText.func_74762_e("Cols");
      int rows = image.guiText.func_74762_e("Rows");
      int cw = image.guiText.func_74762_e("CellW");
      int ch = image.guiText.func_74762_e("CellH");
      int top = image.guiText.func_74762_e("Top");
      int left = image.guiText.func_74762_e("Left");
      if (cols > 0
         && rows > 0
         && cols <= 120
         && rows <= 36
         && cw >= 1
         && cw <= 16
         && ch >= 1
         && ch <= 28
         && top >= 0
         && left >= 0
         && left + cols * cw <= this.w
         && top + rows * ch <= this.h
         && cells.length() == cols * rows
         && fg.length == cells.length()
         && bg.length == cells.length()) {
         boolean full = this.last != image || this.lastCells.length() != cells.length();
         int[] rgba = this.texture.pixels();
         if (full) {
            Arrays.fill(rgba, -16777216);
         }

         int first = full ? 0 : this.h;
         int limit = full ? this.h : 0;

         for (int cell = 0; cell < cells.length(); cell++) {
            char glyph = cells.charAt(cell);
            if (full || glyph != this.lastCells.charAt(cell) || fg[cell] != this.lastFg[cell] || bg[cell] != this.lastBg[cell]) {
               int var10000 = Resolution.grid(cell, cols, rows, this.w, 0);
               left = var10000 >> 16;
               cw = var10000 & 65535;
               var10000 = Resolution.grid(cell, cols, rows, this.h, 1);
               top = var10000 >> 16;
               ch = var10000 & 65535;
               byte[] mask = TerminalGlyphs.sizedMask(glyph, cw, ch);
               int y0 = top + cell / cols * ch;
               first = Math.min(first, y0);
               limit = Math.max(limit, y0 + ch);
               int start = y0 * this.w + left + cell % cols * cw;
               int fore = fg[cell];
               int back = bg[cell];

               for (int y = 0; y < ch; y++) {
                  for (int x = 0; x < cw; x++) {
                     int a = mask[y * cw + x] & 255;
                     if (a == 0) {
                        rgba[start + y * this.w + x] = 0xFF000000 | back;
                     } else if (a == 255) {
                        rgba[start + y * this.w + x] = 0xFF000000 | fore;
                     } else {
                        int r = ((fore >>> 16 & 0xFF) * a + (back >>> 16 & 0xFF) * (255 - a)) / 255;
                        int g = ((fore >>> 8 & 0xFF) * a + (back >>> 8 & 0xFF) * (255 - a)) / 255;
                        int b = ((fore & 0xFF) * a + (back & 0xFF) * (255 - a)) / 255;
                        rgba[start + y * this.w + x] = 0xFF000000 | r << 16 | g << 8 | b;
                     }
                  }
               }
            }
         }

         this.lastCells = cells;
         this.lastFg = fg;
         this.lastBg = bg;
         this.uploadRows(rgba, first, limit);
         return true;
      } else {
         return false;
      }
   }

   private void uploadRows(int[] rgba, int first, int limit) {
      if (first < limit) {
         if (first == 0 && limit == this.h) {
            this.texture.upload();
            this.texture.filter(smooth, false);
         } else {
            int count = (limit - first) * this.w;
            if (this.upload == null || this.upload.capacity() < count) {
               this.upload = BufferUtils.createIntBuffer(count);
            }

            this.upload.clear();
            this.upload.put(rgba, first * this.w, count);
            this.upload.flip();
            this.texture.bind();
            this.texture.rows(3553, 0, 0, first, this.w, limit - first, 32993, 33639, this.upload);
         }
      }
   }

   private boolean render(PixelDisplay var1, int var2, int var3, int var4, int var5) {
      MonitorState var6 = new MonitorState();

      boolean var10000;
      try {
         var10000 = this.oasm$render(var1, var2, var3, var4, var5);
      } finally {
         var6.restore();
      }

      return var10000;
   }

   record View(int x, int y, int width, int height) {
   }
}
