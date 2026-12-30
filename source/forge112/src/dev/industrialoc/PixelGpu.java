package dev.industrialoc;

import java.util.Arrays;
import net.minecraft.nbt.NBTTagCompound;

final class PixelGpu {
   static final int MAX_VIDEO_BYTES = 50331648;
   static final int T4_BYTES = 4194304;
   static final int MAX_WIDTH = 2160;
   static final int MAX_HEIGHT = Resolution.MAX_HEIGHT;
   static final int MAX_TRANSFER = 4096;
   final int capacity;
   private final int linked;
   private final int linkLimit;
   int width;
   int height;
   int format;
   int offset;
   int sequence;
   int origin;
   int extent;
   int acceleratorBytes;
   int rasterRemaining;
   private int vertexA;
   private int vertexB;
   private final int rasterLimit;
   private final int clockPercent;
   private final int bandwidthLimit;
   int[] compute;
   boolean copyCompute = true;
   byte[] back;
   byte[] front;
   int[] palette;
   int[] publishedPalette;
   boolean mixedGraphics;
   boolean copyBack = true;
   boolean copyPalette = true;
   ShaderEngine shader;
   int preferred;

   static int bytes(int format) {
      return format >= 1 && format <= 4 ? format : 0;
   }

   PixelGpu(NBTTagCompound n, int capacity) {
      this(n, capacity, 100);
   }

   PixelGpu(NBTTagCompound n, int capacity, int percent) {
      this(n, capacity, percent, 1, 1, 0);
   }

   PixelGpu(NBTTagCompound n, int capacity, int percent, int linked, int linkLimit, int additionalPercent) {
      this(n, capacity, percent, linked, linkLimit, additionalPercent, capacity);
   }

   PixelGpu(NBTTagCompound n, int capacity, int percent, int linked, int linkLimit, int additionalPercent, int bandwidth) {
      this(n, capacity, percent, linked, linkLimit, additionalPercent, bandwidth, 0);
   }

   PixelGpu(NBTTagCompound n, int capacity, int percent, int linked, int linkLimit, int additionalPercent, int bandwidth, int rasterSamples) {
      this(n, capacity, percent, percent, linked, linkLimit, additionalPercent, bandwidth, rasterSamples);
   }

   PixelGpu(
      NBTTagCompound n,
      int capacity,
      double corePercent,
      double memoryPercent,
      int linked,
      int linkLimit,
      int additionalPercent,
      int bandwidth,
      int rasterSamples
   ) {
      this.linked = capacity == 0 ? 0 : Math.max(1, linked);
      this.linkLimit = capacity == 0 ? 0 : Math.max(1, linkLimit);
      this.capacity = Math.max(0, Math.min(50331648, capacity));
      this.acceleratorBytes = (int)Math.min(
         2.147483647E9, (bandwidth > 0 ? bandwidth : this.capacity) * memoryPercent * (100 + (this.linked - 1) * additionalPercent) / 10000.0
      );
      this.clockPercent = (int)Math.round(corePercent);
      this.bandwidthLimit = this.acceleratorBytes;
      long rasterRate = rasterSamples > 0 ? rasterSamples : (bandwidth > 0 ? bandwidth : capacity) / 4;
      this.rasterLimit = (int)Math.min(2.147483647E9, rasterRate * corePercent * (100 + (this.linked - 1) * additionalPercent) / 10000.0);
      this.rasterRemaining = this.rasterLimit;
      this.vertexA = n.func_74762_e("VertexA");
      this.vertexB = n.func_74762_e("VertexB");
      this.mixedGraphics = n.func_74767_n("MixedGraphics");
      this.width = n.func_74762_e("W");
      this.height = n.func_74762_e("H");
      this.format = n.func_74762_e("F");
      this.sequence = n.func_74762_e("Seq");
      this.compute = n.func_74759_k("Compute");
      if (this.compute.length * 4L > this.capacity) {
         this.compute = new int[0];
      }

      if (!this.fits(this.width, this.height, this.format)) {
         this.width = this.height = this.format = 0;
         this.shader = new ShaderEngine(capacity, corePercent, memoryPercent, linked, linkLimit, additionalPercent, bandwidth);
      } else {
         this.back = n.func_74770_j("Back");
         this.front = n.func_74764_b("Front") ? n.func_74770_j("Front") : this.back;
         this.palette = n.func_74759_k("Palette");
         this.publishedPalette = n.func_74764_b("VisiblePalette") ? n.func_74759_k("VisiblePalette") : this.palette;
         this.offset = n.func_74762_e("Offset");
         this.origin = n.func_74762_e("Origin");
         this.extent = n.func_74762_e("Extent");
         if (this.back.length != this.width * this.height * this.format
            || this.front.length != this.back.length
            || this.palette.length != 256
            || this.publishedPalette.length != 256) {
            this.width = this.height = this.format = 0;
            this.front = this.back = null;
         }

         this.shader = new ShaderEngine(capacity, corePercent, memoryPercent, linked, linkLimit, additionalPercent, bandwidth);
      }
   }

   private boolean fits(int w, int h, int f) {
      return w > 0 && h > 0 && w <= MAX_WIDTH && h <= MAX_HEIGHT && bytes(f) > 0 && 2L * w * h * f + 2048L + 4L * this.compute.length <= this.capacity;
   }

   int request(int op, int a, int b) {
      if (op == 33 || op == 43 || op == 44) {
         return ShaderEngine.dispatch(this, op, a, b);
      } else if (op == 42) {
         return GpuTrace.dispatch(this, a, b);
      } else {
         a = Resolution.request(op, a, this.preferred);
         if (op == 21) {
            return (int)(System.nanoTime() / 1000000L);
         } else if (op == 24) {
            return this.rasterLimit;
         } else if (op == 25) {
            return this.capacity > 0 ? this.clockPercent : 0;
         } else if (op == 26) {
            return this.bandwidthLimit;
         } else if (op == 18) {
            return this.linked;
         } else if (op == 19) {
            return this.linkLimit;
         } else if (op == 0) {
            return this.capacity;
         } else if (this.capacity == 0) {
            return 0;
         } else if (op >= 30 && op <= 34) {
            return this.compute(op, a, b);
         } else if (op == 10) {
            return Resolution.report(83886800, op, this.preferred);
         } else if (op == 11) {
            return 15;
         } else if (op == 15) {
            return Resolution.report(83886800, op, this.preferred);
         } else if (op == 16) {
            return this.width << 16 | this.height;
         } else if (op == 17) {
            return this.format;
         } else if (op == 1) {
            int w = a >>> 16;
            int h = a & 65535;
            if (a == 0) {
               w = 1280;
               h = 720;
            }

            if (b == 0) {
               b = 2;
            }

            if (!this.fits(w, h, b)) {
               return 0;
            } else {
               this.mixedGraphics = false;
               this.width = w;
               this.height = h;
               this.format = b;
               this.back = new byte[w * h * b];
               this.front = this.back;
               this.palette = new int[256];

               for (int i = 0; i < 256; i++) {
                  this.palette[i] = 65793 * i;
               }

               this.publishedPalette = this.palette;
               this.copyBack = this.copyPalette = true;
               this.offset = this.origin = this.extent = 0;
               this.sequence++;
               return 1;
            }
         } else if (this.back == null) {
            return 0;
         } else {
            switch (op) {
               case 2:
                  return this.width * this.format;
               case 3:
                  if (a >= 0 && a <= this.back.length) {
                     this.offset = a;
                     return 1;
                  }

                  return 0;
               case 4:
                  if (this.format == 1 && a >= 0 && a < 256) {
                     if (this.copyPalette) {
                        this.palette = (int[])this.palette.clone();
                        this.copyPalette = false;
                     }

                     this.palette[a] = b & 16777215;
                     return 1;
                  }

                  return 0;
               case 5:
                  if (this.front != this.back || this.publishedPalette != this.palette) {
                     this.front = this.back;
                     this.publishedPalette = this.palette;
                     this.sequence++;
                  }

                  this.copyBack = this.copyPalette = true;
                  return 1;
               case 6:
                  this.width = this.height = this.format = 0;
                  this.front = this.back = null;
                  this.sequence++;
                  return 1;
               case 7:
               case 10:
               case 11:
               case 15:
               case 16:
               case 17:
               case 18:
               case 19:
               case 21:
               default:
                  return 0;
               case 8:
                  if (a >= 0 && a < this.width * this.height) {
                     this.mixedGraphics = true;
                     this.writable();

                     for (int j = 0; j < this.format; j++) {
                        this.back[a * this.format + j] = (byte)(b >>> 8 * j);
                     }

                     return 1;
                  }

                  return 0;
               case 9:
                  return this.capacity - 2 * this.back.length - 2048 - 4 * this.compute.length;
               case 12:
                  if (!this.rect(a, b)) {
                     return 0;
                  }

                  this.origin = a;
                  this.extent = b;
                  return 1;
               case 13:
               case 14:
                  if (this.rect(this.origin, this.extent) && (op != 14 || this.rect(a, this.extent))) {
                     int wx = this.extent >>> 16;
                     int hx = this.extent & 65535;
                     int bytes = wx * hx * this.format;
                     if (bytes > this.acceleratorBytes) {
                        return 0;
                     }

                     this.acceleratorBytes -= bytes;
                     this.mixedGraphics = true;
                     this.writable();
                     int source = (this.origin & 65535) * this.width + (this.origin >>> 16);
                     int dest = op == 14 ? (a & 65535) * this.width + (a >>> 16) : source;
                     if (wx == this.width) {
                        if (op == 14) {
                           System.arraycopy(this.back, source * this.format, this.back, dest * this.format, bytes);
                        } else {
                           this.fillSpan(source * this.format, wx * hx, a);
                        }

                        return 1;
                     }

                     for (int row = 0; row < hx; row++) {
                        int y = op == 14 && dest > source ? hx - 1 - row : row;
                        int start = (dest + y * this.width) * this.format;
                        if (op == 14) {
                           System.arraycopy(this.back, (source + y * this.width) * this.format, this.back, start, wx * this.format);
                        } else if (row == 0) {
                           this.fillSpan(start, wx, a);
                        } else {
                           System.arraycopy(this.back, source * this.format, this.back, start, wx * this.format);
                        }
                     }

                     return 1;
                  }

                  return 0;
               case 20:
                  if (b >= 1 && b <= 64) {
                     int completed = 0;

                     while (completed < b && this.request(14, a, 0) != 0) {
                        completed++;
                     }

                     return completed;
                  }

                  return 0;
               case 22:
                  this.vertexA = a;
                  this.vertexB = b;
                  return 1;
               case 23:
                  return this.triangle(a, b);
            }
         }
      }
   }

   private static long edge(int x, int y, int dx, int dy, int px, int py) {
      return (long)dx * (2 * (py - y) + 1) - (long)dy * (2 * (px - x) + 1);
   }

   private int triangle(int c, int color) {
      int ax = this.vertexA >> 16;
      int ay = (short)this.vertexA;
      int bx = this.vertexB >> 16;
      int by = (short)this.vertexB;
      int cx = c >> 16;
      int cy = (short)c;
      long area = (long)(bx - ax) * (cy - ay) - (long)(by - ay) * (cx - ax);
      if (area == 0L) {
         return 1;
      } else {
         if (area < 0L) {
            int t = bx;
            bx = cx;
            cx = t;
            t = by;
            by = cy;
            cy = t;
         }

         int left = Math.max(0, Math.min(ax, Math.min(bx, cx)));
         int right = Math.min(this.width, Math.max(ax, Math.max(bx, cx)));
         int top = Math.max(0, Math.min(ay, Math.min(by, cy)));
         int bottom = Math.min(this.height, Math.max(ay, Math.max(by, cy)));
         if (right > left && bottom > top) {
            int samples = (right - left) * (bottom - top);
            if (samples <= this.rasterRemaining && samples * this.format <= this.acceleratorBytes) {
               this.rasterRemaining -= samples;
               this.acceleratorBytes = this.acceleratorBytes - samples * this.format;
               this.writable();
               this.mixedGraphics = true;
               int dx0 = bx - ax;
               int dy0 = by - ay;
               int dx1 = cx - bx;
               int dy1 = cy - by;
               int dx2 = ax - cx;
               int dy2 = ay - cy;
               long row0 = edge(ax, ay, dx0, dy0, left, top);
               long row1 = edge(bx, by, dx1, dy1, left, top);
               long row2 = edge(cx, cy, dx2, dy2, left, top);
               if (dy0 > 0 || dy0 == 0 && dx0 < 0) {
                  row0--;
               }

               if (dy1 > 0 || dy1 == 0 && dx1 < 0) {
                  row1--;
               }

               if (dy2 > 0 || dy2 == 0 && dx2 < 0) {
                  row2--;
               }

               for (int y = top; y < bottom; row2 += 2 * dx2) {
                  int from = 0;
                  int to = right - left;
                  if (dy0 < 0 && row0 < 0L) {
                     from = (int)Math.min((long)to, 1L + (-row0 - 1L) / (-2 * dy0));
                  }

                  if (dy1 < 0 && row1 < 0L) {
                     from = Math.max(from, (int)Math.min((long)to, 1L + (-row1 - 1L) / (-2 * dy1)));
                  }

                  if (dy2 < 0 && row2 < 0L) {
                     from = Math.max(from, (int)Math.min((long)to, 1L + (-row2 - 1L) / (-2 * dy2)));
                  }

                  if ((dy0 < 0 || row0 >= 0L) && (dy1 < 0 || row1 >= 0L) && (dy2 < 0 || row2 >= 0L)) {
                     if (dy0 > 0) {
                        to = (int)Math.min((long)to, 1L + row0 / (2 * dy0));
                     }

                     if (dy1 > 0) {
                        to = (int)Math.min((long)to, 1L + row1 / (2 * dy1));
                     }

                     if (dy2 > 0) {
                        to = (int)Math.min((long)to, 1L + row2 / (2 * dy2));
                     }

                     if (from < to) {
                        this.fillSpan((y * this.width + left + from) * this.format, to - from, color);
                     }
                  }

                  y++;
                  row0 += 2 * dx0;
                  row1 += 2 * dx1;
               }

               return 1;
            } else {
               return 0;
            }
         } else {
            return 1;
         }
      }
   }

   private int compute(int op, int a, int b) {
      if (op == 30) {
         int free = this.capacity - (this.back == null ? 0 : this.back.length * 2 + 2048);
         if (a >= 0 && a <= free / 4) {
            this.compute = new int[a];
            this.copyCompute = false;
            if (this.sequence == 0) {
               this.sequence = 1;
            }

            return 1;
         } else {
            return 0;
         }
      } else if (op == 34) {
         return this.compute.length;
      } else if (a < 0 || a >= this.compute.length) {
         return 0;
      } else if (op == 32) {
         return this.compute[a];
      } else if (op != 33 || b > 0 && b <= this.compute.length - a && b <= this.rasterRemaining && 8L * b <= this.acceleratorBytes) {
         if (this.copyCompute) {
            this.compute = (int[])this.compute.clone();
            this.copyCompute = false;
         }

         if (op == 31) {
            this.compute[a] = b;
         } else {
            this.rasterRemaining -= b;
            this.acceleratorBytes -= 8 * b;

            for (int i = a; i < a + b; i++) {
               int x = this.compute[i];
               x ^= x << 13;
               x ^= x >>> 17;
               this.compute[i] = x ^ x << 5;
            }
         }

         return 1;
      } else {
         return 0;
      }
   }

   private void fillSpan(int start, int pixels, int color) {
      int bytes = pixels * this.format;
      if (this.format == 1) {
         Arrays.fill(this.back, start, start + bytes, (byte)color);
      } else {
         for (int k = 0; k < this.format; k++) {
            this.back[start + k] = (byte)(color >>> 8 * k);
         }

         for (int filled = this.format; filled < bytes; filled *= 2) {
            System.arraycopy(this.back, start, this.back, start + filled, Math.min(filled, bytes - filled));
         }
      }
   }

   private boolean rect(int xy, int wh) {
      int x = xy >>> 16;
      int y = xy & 65535;
      int w = wh >>> 16;
      int h = wh & 65535;
      return w > 0 && h > 0 && x <= this.width - w && y <= this.height - h;
   }

   boolean accepts(int n) {
      return this.back != null && n > 0 && n <= 4096 && this.offset >= 0 && this.offset <= this.back.length - n;
   }

   void writable() {
      if (this.copyBack) {
         this.back = (byte[])this.back.clone();
         this.copyBack = false;
      }
   }

   void drawCell(int index, char c, int fg, int bg, int columns, int cw, int ch, int top) {
      this.writable();
      byte[] mask = TerminalGlyphs.sizedMask(c, cw, ch);
      int start = ((top + index / columns * ch) * this.width + index % columns * cw) * 2;
      int foreground = TerminalGlyphs.rgb565(fg);
      int background = TerminalGlyphs.rgb565(bg);

      for (int y = 0; y < ch; y++) {
         for (int x = 0; x < cw; x++) {
            int a = mask[y * cw + x] & 255;
            int color = a == 0 ? background : (a == 255 ? foreground : TerminalGlyphs.blend(fg, bg, a));
            int at = start + 2 * (y * this.width + x);
            this.back[at] = (byte)color;
            this.back[at + 1] = (byte)(color >>> 8);
         }
      }
   }

   boolean acceptsText(int length) {
      return this.back != null && this.format == 2 && length >= 10 && length <= 4096 && (length - 6) % 4 == 0;
   }

   int drawText(byte[] packet) {
      if (!this.acceptsText(packet.length)) {
         return 0;
      } else {
         int x = packet[0] & 255 | (packet[1] & 255) << 8;
         int y = packet[2] & 255 | (packet[3] & 255) << 8;
         int cw = packet[4] & 255;
         int ch = packet[5] & 255;
         int count = (packet.length - 6) / 4;
         if (cw >= 4 && cw <= 16 && ch >= 6 && ch <= 28 && this.rect(x << 16 | y, count * cw << 16 | ch)) {
            int samples = count * cw * ch;
            if (2 * samples > this.acceleratorBytes) {
               return 0;
            } else {
               for (int at = 6; at < packet.length; at += 4) {
                  if (packet[at] < 32 || packet[at] > 126) {
                     return 0;
                  }
               }

               this.acceleratorBytes -= 2 * samples;
               this.mixedGraphics = true;
               this.writable();

               for (int i = 0; i < count; i++) {
                  int atx = 6 + 4 * i;
                  if (packet[atx] != 32) {
                     byte[] mask = TerminalGlyphs.sizedMask((char)packet[atx], cw, ch);
                     int rgb = (packet[atx + 1] & 255) << 16 | (packet[atx + 2] & 255) << 8 | packet[atx + 3] & 255;

                     for (int row = 0; row < ch; row++) {
                        for (int col = 0; col < cw; col++) {
                           int alpha = mask[row * cw + col] & 255;
                           if (alpha != 0) {
                              int pixel = TerminalGlyphs.blend(rgb, 0, alpha);
                              int dest = 2 * ((y + row) * this.width + x + i * cw + col);
                              this.back[dest] = (byte)pixel;
                              this.back[dest + 1] = (byte)(pixel >>> 8);
                           }
                        }
                     }
                  }
               }

               return count;
            }
         } else {
            return 0;
         }
      }
   }

   void drawTerminalArt(byte[] packet, int row, int blockRows, int blockColumns, int scale) {
      String shades = " .:-=+*#%@";
      int lines = 1;

      for (int i = 32; i < packet.length - 1; i++) {
         if (packet[i] == 10) {
            lines++;
         }
      }

      int panelW = blockColumns * TerminalGlyphs.width(scale);
      int rowH = TerminalGlyphs.height(scale);
      int h = Math.max(4, Math.min(rowH * blockRows / lines, panelW * 9 / 400));
      int w = Math.max(2, (h * 5 + 4) / 9);
      int originX = Math.max(0, (panelW - 80 * w) / 2);
      int originY = 4 + row * rowH;
      this.writable();
      int x = 0;
      int y = originY;

      for (int ix = 32; ix < packet.length; ix++) {
         char c = (char)(packet[ix] & 255);
         if (c == '\n') {
            x = 0;
            y += h;
         } else {
            int shade = " .:-=+*#%@".indexOf(c);
            int left = originX + x * w;
            x++;
            if (c != ' ' && shade >= 0 && y + h > 4 && y < 4 + 25 * rowH && left + w <= panelW) {
               int rgb = (packet[2 + shade * 3] & 255) << 16 | (packet[3 + shade * 3] & 255) << 8 | packet[4 + shade * 3] & 255;
               byte[] mask = TerminalGlyphs.sizedMask(c, w, h);

               for (int dy = Math.max(0, 4 - y); dy < h && y + dy < 4 + 25 * rowH; dy++) {
                  int start = 2 * ((y + dy) * this.width + left);

                  for (int dx = 0; dx < w; dx++) {
                     int alpha = mask[dy * w + dx] & 255;
                     if (alpha != 0) {
                        int color = TerminalGlyphs.blend(rgb, 0, alpha);
                        int at = start + 2 * dx;
                        this.back[at] = (byte)color;
                        this.back[at + 1] = (byte)(color >>> 8);
                     }
                  }
               }
            }
         }
      }
   }

   int upload(byte[] data) {
      if (!this.accepts(data.length)) {
         return 0;
      } else {
         this.mixedGraphics = true;
         this.writable();
         System.arraycopy(data, 0, this.back, this.offset, data.length);
         this.offset += data.length;
         return data.length;
      }
   }

   NBTTagCompound save() {
      NBTTagCompound n = new NBTTagCompound();
      n.func_74757_a("MixedGraphics", this.mixedGraphics);
      n.func_74768_a("Seq", this.sequence);
      n.func_74768_a("VertexA", this.vertexA);
      n.func_74768_a("VertexB", this.vertexB);
      if (this.compute.length > 0) {
         n.func_74783_a("Compute", this.compute);
      }

      if (this.back != null) {
         n.func_74768_a("W", this.width);
         n.func_74768_a("H", this.height);
         n.func_74768_a("F", this.format);
         n.func_74768_a("Offset", this.offset);
         n.func_74768_a("Origin", this.origin);
         n.func_74768_a("Extent", this.extent);
         n.func_74773_a("Back", this.back);
         if (this.front != this.back) {
            n.func_74773_a("Front", this.front);
         }

         n.func_74783_a("Palette", this.palette);
         if (this.palette != this.publishedPalette) {
            n.func_74783_a("VisiblePalette", this.publishedPalette);
         }
      }

      return n;
   }
}
