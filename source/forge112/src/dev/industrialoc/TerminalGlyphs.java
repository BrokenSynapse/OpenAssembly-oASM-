package dev.industrialoc;



import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;

final class TerminalGlyphs {
   static final int W = 16;
   static final int H = 28;
   static final int REVISION = 7;
   private static final Font FONT = font();
   private static final Map<Integer, byte[]> cache = new LinkedHashMap<Integer, byte[]>(256, 0.75F, true) {
      @Override
      protected boolean removeEldestEntry(Entry<Integer, byte[]> e) {
         return this.size() > 2048;
      }
   };

   static int width(int scale) {
      return 8 + 2 * scale;
   }

   static int height(int scale) {
      if (scale == -1) {
         return 10;
      } else {
         return scale == 0 ? 13 : 12 + 4 * scale - (scale == 4 ? 1 : 0);
      }
   }

   private static Font font() {
      Font f = new Font("Consolas", 0, 25);
      return f.getFamily().equalsIgnoreCase("Consolas") ? f : new Font("Monospaced", 0, 24);
   }

   static synchronized byte[] mask(char c, int scale) {
      return mask(c, scale, 1);
   }

   static synchronized byte[] mask(char c, int scale, int density) {
      return sizedMask(c, width(scale) * density, height(scale) * density);
   }

   static synchronized byte[] sizedMask(char c, int cw, int ch) {
      int key = cw << 24 | ch << 16 | c;
      byte[] result = cache.get(key);
      if (result != null) {
         return result;
      } else {
         BufferedImage image = new BufferedImage(cw, ch, 10);
         Graphics2D g = image.createGraphics();

         try {
            g.setColor(Color.WHITE);
            String chars = "─│┌┐└┘├┤┬┴┼═║╔╗╚╝╠╣╦╩╬";
            int i = chars.indexOf(c);
            if (c == 9554 || c == 9557) {
               g.scale(cw / 16.0, ch / 28.0);
               int x = c == 9554 ? 7 : 0;
               g.fillRect(x, 11, c == 9554 ? 9 : 9, 2);
               g.fillRect(x, 15, c == 9554 ? 9 : 9, 2);
               g.fillRect(7, 11, 2, 17);
            } else if (i >= 0) {
               g.scale(cw / 16.0, ch / 28.0);
               int[] arms = new int[]{3, 12, 10, 9, 6, 5, 14, 13, 11, 7, 15};
               int a = arms[i % 11];

               for (int d = i < 11 ? 0 : -2; d <= 2; d += 4) {
                  int x = 7 + d;
                  int y = 13 + d;
                  if ((a & 1) != 0) {
                     g.fillRect(0, y, 9 + (a != 5 && a != 10 ? -d : d), 2);
                  }

                  if ((a & 2) != 0) {
                     int left = 7 + (a != 5 && a != 10 ? -d : d);
                     g.fillRect(left, y, 16 - left, 2);
                  }

                  if ((a & 4) != 0) {
                     g.fillRect(x, 0, 2, 15 + (a != 5 && a != 10 ? -d : d));
                  }

                  if ((a & 8) != 0) {
                     int top = 13 + (a != 5 && a != 10 ? -d : d);
                     g.fillRect(x, top, 2, 28 - top);
                  }
               }
            } else {
               g.setFont(FONT.deriveFont(Math.min(ch * 0.94F, cw * 1.78F)));
               g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
               FontMetrics fm = g.getFontMetrics();
               g.drawString(String.valueOf(c), (cw - fm.charWidth(c)) / 2, (ch - fm.getAscent() - fm.getDescent()) / 2 + fm.getAscent());
            }
         } finally {
            g.dispose();
         }

         result = ((DataBufferByte)image.getRaster().getDataBuffer()).getData();
         cache.put(key, result);
         return result;
      }
   }

   // 95 printable cells followed by the ten HD fastfetch shades. Export masks,
   // not a flattened screen, so K9 can clip, recolor and scroll its own windows.
   static byte[] desktopMasks(int length) {
      for (int w = 6; w <= 42; w++) {
         int cell = w * w * 2, shade = w / 2 * (w - 1);
         if (length != 95 * cell + 10 * shade) continue;
         byte[] dst = new byte[length];
         for (int i = 0; i < 95; i++)
            System.arraycopy(sizedMask((char)(32 + i), w, 2 * w), 0, dst, i * cell, cell);
         for (int i = 0; i < 10; i++)
            System.arraycopy(sizedMask(" .:-=+*#%@".charAt(i), w / 2, w - 1), 0, dst, 95 * cell + i * shade, shade);
         return dst;
      }
      // K9 requests a second, fixed-size atlas for the regular and bold UI
      // cells. Only accept the exact sizes produced by its zoom settings.
      for (int scale : new int[]{110,125,150,175,200,225,250,275,300}) {
         int regular=(6*scale+50)/100, bold=(7*scale+50)/100, h=(8*scale+50)/100;
         if(length!=95*(regular+bold)*h)continue;
         byte[] dst=new byte[length];
         uiFont(dst,0,regular,h,Font.PLAIN);
         uiFont(dst,95*regular*h,bold,h,Font.BOLD);
         return dst;
      }
      return null;
   }

   private static void uiFont(byte[] dst,int start,int width,int height,int style) {
      BufferedImage image=new BufferedImage(width,height,BufferedImage.TYPE_BYTE_GRAY);
      Graphics2D g=image.createGraphics();
      try {
         g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
         g.setFont(FONT.deriveFont(style,height*1.19f));
         FontMetrics fm=g.getFontMetrics();
         int baseline=height-Math.max(2,Math.round(height*.2f));
         for(int i=0;i<95;i++) {
            char c=(char)(i+32);
            g.setColor(Color.BLACK);
            g.fillRect(0,0,width,height);
            g.setColor(Color.WHITE);
            g.drawString(String.valueOf(c), Math.max(0,(width-fm.charWidth(c))/2),baseline);
            System.arraycopy(((DataBufferByte)image.getRaster().getDataBuffer()).getData(),0,dst,
               start+i*width*height,width*height);
         }
      } finally {g.dispose();}
   }

   static int rgb565(int rgb) {
      return rgb >> 8 & 63488 | rgb >> 5 & 2016 | rgb >> 3 & 31;
   }

   static int blend(int fg, int bg, int a) {
      int r = ((fg >>> 16 & 0xFF) * a + (bg >>> 16 & 0xFF) * (255 - a) + 127) / 255;
      int g = ((fg >>> 8 & 0xFF) * a + (bg >>> 8 & 0xFF) * (255 - a) + 127) / 255;
      int b = ((fg & 0xFF) * a + (bg & 0xFF) * (255 - a) + 127) / 255;
      return rgb565(r << 16 | g << 8 | b);
   }
}
