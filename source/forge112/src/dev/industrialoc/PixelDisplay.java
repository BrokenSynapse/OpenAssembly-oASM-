package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.world.WorldServer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;

import java.util.Arrays;

final class PixelDisplay {
   boolean rackSignal;
   // Independent deltas keep a small application's repaint from resending
   // the whole higher-resolution desktop. The layer is never persisted.
   final java.util.Map<Integer,PixelDisplay> layers=new java.util.HashMap<>();
   private int layerId;
   PixelDisplay layer(int id) {
      return layers.computeIfAbsent(id,key->{
         PixelDisplay child=new PixelDisplay();
         child.layerId=key;
         child.rackSignal=rackSignal;
         return child;
      });
   }
   void retainLayers(int[] running){
      layers.keySet().removeIf(id->{
         for(int task:running)if(Math.abs(task)==id)return false;
         return true;
      });
   }
   int w;
   int h;
   int f;
   int revision;
   NBTTagCompound guiText = new NBTTagCompound();
   int dirtyStart = Integer.MAX_VALUE;
   int dirtyEnd;
   byte[] pixels = new byte[0];
   int[] palette = new int[0];
   private NBTTagCompound last;
   private long watchedAt;
   private long slideStarted;
   private int slideDirection;
   private PixelDisplay outgoing;

   int panelHeight() {
      return this.w * 9L >= this.h * 14L ? 720 : 960;
   }

   void watchWindow() {
      this.watchedAt = System.nanoTime();
   }

   PixelDisplay outgoingWindow() {
      if (this.outgoing != null && this.slideProgress() >= 1.0) {
         this.outgoing = null;
      }

      return this.outgoing;
   }

   double slideProgress() {
      return Bounds.clamp((System.nanoTime() - this.slideStarted) / 2.2E8, 0.0, 1.0);
   }

   int slideDirection() {
      return this.slideDirection;
   }

   private void beginSlide(NBTTagCompound text) {
      long serial = text.func_74763_f("SlideSerial");
      long now = System.nanoTime();
      if (serial != 0L
         && serial != this.guiText.func_74763_f("SlideSerial")
         && now - this.watchedAt <= 500000000L
         && (this.w > 0 || this.guiText.func_74764_b("RackRows"))) {
         PixelDisplay snapshot = new PixelDisplay();
         snapshot.w = this.w;
         snapshot.h = this.h;
         snapshot.f = this.f;
         snapshot.guiText = this.guiText;
         snapshot.palette = this.palette;
         snapshot.pixels = (byte[])this.pixels.clone();
         this.outgoing = snapshot;
         this.slideDirection = text.func_74762_e("SlideDirection") < 0 ? -1 : 1;
         this.slideStarted = now;
      }
   }

   // Full CRT frames can exceed the block entity NBT budget even at 8 bpp.
   // Keep small updates allocation-free and bound decompression to the scanout.
   private static void putPixels(NBTTagCompound tag, byte[] data) {
      if (data.length > 1 << 20) {
         java.util.zip.Deflater def = new java.util.zip.Deflater(java.util.zip.Deflater.BEST_SPEED);
         try {
            def.setInput(data);
            def.finish();
            byte[] compressed = new byte[Math.min(data.length, 1536 << 10)];
            int count = def.deflate(compressed);
            if (def.finished() && count < data.length) {
               tag.func_74773_a("ZPixels", Arrays.copyOf(compressed, count));
               tag.func_74768_a("RawBytes", data.length);
               return;
            }
         } finally { def.end(); }
      }
      tag.func_74773_a("Data", data);
   }

   private static byte[] readPixels(NBTTagCompound tag, int limit) {
      if (!tag.func_74764_b("ZPixels")) return tag.func_74770_j("Data");
      int length = tag.func_74762_e("RawBytes");
      if (length <= 0 || length > limit) return null;
      java.util.zip.Inflater inf = new java.util.zip.Inflater();
      try {
         byte[] data = new byte[length];
         inf.setInput(tag.func_74770_j("ZPixels"));
         return inf.inflate(data) == length && inf.finished() && inf.getRemaining()==0 ? data : null;
      } catch (java.util.zip.DataFormatException badFrame) {
         return null;
      } finally { inf.end(); }
   }

   NBTTagCompound packet() {
      NBTTagCompound n = new NBTTagCompound();
      n.func_74768_a("W", this.w);
      n.func_74768_a("H", this.h);
      n.func_74768_a("F", this.f);
      n.func_74782_a("GuiText", this.guiText);
      putPixels(n, this.pixels);
      n.func_74783_a("Pal", this.palette);
      layers.forEach((id,display)->n.func_74782_a("K9Layer"+id,display.packet()));
      return n;
   }

   void publish(TileEntity tile, NBTTagCompound state) {
      if (state != this.last) {
         this.last = state;
         int nw = state == null ? 0 : state.func_74762_e("W");
         int nh = state == null ? 0 : state.func_74762_e("H");
         int nf = state == null ? 0 : state.func_74762_e("F");
         NBTTagCompound text = state == null ? new NBTTagCompound() : state.func_74775_l("GuiText");
         boolean dashboard = text.func_74767_n("NativeDashboard");
         if (dashboard) {
            nw = nw;
            nh = nh;
            nf = 0;
         }

         boolean layout = this.w != nw || this.h != nh || this.f != nf;
         boolean textChanged = !text.equals(this.guiText);
         if (textChanged) {
            this.guiText = text;
         }

         if (nw != 0 || layout || textChanged) {
            byte[] next = nf == 0 ? new byte[0] : state.func_74770_j(state.func_74764_b("Front") ? "Front" : "Back");
            int[] colors = nf == 0 ? new int[0] : state.func_74759_k(state.func_74764_b("VisiblePalette") ? "VisiblePalette" : "Palette");
            int start = 0;
            int end = next.length;
            boolean colorChange = layout || !Arrays.equals(colors, this.palette);
            if (!layout) {
               if (next == this.pixels) {
                  end = 0;
               } else {
                  while (start < end && this.pixels[start] == next[start]) {
                     start++;
                  }

                  while (end > start && this.pixels[end - 1] == next[end - 1]) {
                     end--;
                  }
               }

               if (!textChanged && !colorChange && start == end) {
                  return;
               }
            }

            this.w = nw;
            this.h = nh;
            this.f = nf;
            this.pixels = next;
            this.palette = colors;
            this.revision++;
            if (tile.func_145831_w() instanceof WorldServer) {
               WorldServer world = (WorldServer)tile.func_145831_w();
               NBTTagCompound n = new NBTTagCompound();
               n.func_74757_a("PixelPatch", true);
               if(layerId!=0)n.func_74768_a("AppPatch",layerId);
               if (this.rackSignal) {
                  n.func_74757_a("RackSignal", true);
               }

               n.func_74768_a("W", this.w);
               n.func_74768_a("H", this.h);
               n.func_74768_a("F", this.f);
               n.func_74768_a("Offset", start);
               if (end > start) {
                  putPixels(n, start == 0 && end == next.length ? next : Arrays.copyOfRange(next, start, end));
               }

               if (textChanged || layout) {
                  n.func_74782_a("GuiText", this.guiText);
               }

               if (colorChange) {
                  n.func_74783_a("Pal", colors);
               }

               SPacketUpdateTileEntity update = new SPacketUpdateTileEntity(tile.func_174877_v(), 0, n);

               for (EntityPlayerMP player : world.func_73046_m().func_184103_al().func_181057_v()) {
                  if (player.field_70170_p == world
                     && world.func_184164_w().func_72694_a(player, tile.func_174877_v().func_177958_n() >> 4, tile.func_174877_v().func_177952_p() >> 4)) {
                     player.field_71135_a.func_147359_a(update);
                  }
               }
            }
         }
      }
   }

   void receive(NBTTagCompound n) {
      int id=n.func_74762_e("AppPatch");
      if(id!=0){
         if(layerId==0&&layers.containsKey(id))layers.get(id).receiveApp(n);
         return;
      }
      receiveApp(n);
      if(layerId==0&&(n.func_74764_b("GuiText")||!n.func_74767_n("PixelPatch"))){
         int[] running=guiText.func_74759_k("K9Apps");
         if(!n.func_74767_n("PixelPatch"))layers.clear();
         retainLayers(running);
         for(int task:running){
            PixelDisplay display=layer(Math.abs(task));
            String key="K9Layer"+Math.abs(task);
            if(n.func_74764_b(key))display.receiveApp(n.func_74775_l(key));
         }
      }
   }
   private void receiveApp(NBTTagCompound n) {
      int nw = n.func_74762_e("W");
      int nh = n.func_74762_e("H");
      int nf = n.func_74762_e("F");
      if (nw >= 0 && nh >= 0 && nw <= PixelGpu.MAX_WIDTH && nh <= PixelGpu.MAX_HEIGHT && nf >= 0 && nf <= 4) {
         int size = nw * nh * nf;
         int at = n.func_74762_e("Offset");
         if (size > 25165824 || at < 0 || at > size) return;
         byte[] patch = readPixels(n, size - at);
         if (patch != null && patch.length <= size - at) {
            boolean full = nw != this.w || nh != this.h || nf != this.f || !n.func_74767_n("PixelPatch");
            if (full || n.func_74764_b("GuiText")) {
               NBTTagCompound text = n.func_74775_l("GuiText");
               this.beginSlide(text);
               this.guiText = text;
            }

            if (full) {
               this.pixels = new byte[size];
            }

            if (!full && !n.func_74764_b("Pal")) {
               this.dirtyStart = Math.min(this.dirtyStart, at);
               this.dirtyEnd = Math.max(this.dirtyEnd, at + patch.length);
            } else {
               this.dirtyStart = 0;
               this.dirtyEnd = size;
            }

            System.arraycopy(patch, 0, this.pixels, at, patch.length);
            if (n.func_74764_b("Pal")) {
               this.palette = n.func_74759_k("Pal");
            }

            this.w = nw;
            this.h = nh;
            this.f = nf;
            this.revision++;
         }
      }
   }

   int rgb(int pixel) {
      int i = pixel * this.f;
      int b = this.pixels[i] & 255;
      if (this.f == 1) {
         return b < this.palette.length ? this.palette[b] : 0;
      } else {
         int g = this.pixels[i + 1] & 255;
         if (this.f == 2) {
            int v = b | g << 8;
            return (v >>> 11) * 255 / 31 << 16 | (v >> 5 & 63) * 255 / 63 << 8 | (v & 31) * 255 / 31;
         } else {
            return (this.pixels[i + 2] & 0xFF) << 16 | g << 8 | b;
         }
      }
   }
}
