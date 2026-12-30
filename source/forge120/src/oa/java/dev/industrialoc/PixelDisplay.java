package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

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
   CompoundTag guiText = new CompoundTag();
   int dirtyStart = Integer.MAX_VALUE;
   int dirtyEnd;
   byte[] pixels = new byte[0];
   int[] palette = new int[0];
   private CompoundTag last;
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

   private void beginSlide(CompoundTag text) {
      long serial = text.getLong("SlideSerial");
      long now = System.nanoTime();
      if (serial != 0L
         && serial != this.guiText.getLong("SlideSerial")
         && now - this.watchedAt <= 500000000L
         && (this.w > 0 || this.guiText.contains("RackRows"))) {
         PixelDisplay snapshot = new PixelDisplay();
         snapshot.w = this.w;
         snapshot.h = this.h;
         snapshot.f = this.f;
         snapshot.guiText = this.guiText;
         snapshot.palette = this.palette;
         snapshot.pixels = (byte[])this.pixels.clone();
         this.outgoing = snapshot;
         this.slideDirection = text.getInt("SlideDirection") < 0 ? -1 : 1;
         this.slideStarted = now;
      }
   }

   // Full CRT frames can exceed the block entity NBT budget even at 8 bpp.
   // Keep small updates allocation-free and bound decompression to the scanout.
   private static void putPixels(CompoundTag tag, byte[] data) {
      if (data.length > 1 << 20) {
         java.util.zip.Deflater def = new java.util.zip.Deflater(java.util.zip.Deflater.BEST_SPEED);
         try {
            def.setInput(data);
            def.finish();
            byte[] compressed = new byte[Math.min(data.length, 1536 << 10)];
            int count = def.deflate(compressed);
            if (def.finished() && count < data.length) {
               tag.putByteArray("ZPixels", Arrays.copyOf(compressed, count));
               tag.putInt("RawBytes", data.length);
               return;
            }
         } finally { def.end(); }
      }
      tag.putByteArray("Data", data);
   }

   private static byte[] readPixels(CompoundTag tag, int limit) {
      if (!tag.contains("ZPixels")) return tag.getByteArray("Data");
      int length = tag.getInt("RawBytes");
      if (length <= 0 || length > limit) return null;
      java.util.zip.Inflater inf = new java.util.zip.Inflater();
      try {
         byte[] data = new byte[length];
         inf.setInput(tag.getByteArray("ZPixels"));
         return inf.inflate(data) == length && inf.finished() && inf.getRemaining()==0 ? data : null;
      } catch (java.util.zip.DataFormatException badFrame) {
         return null;
      } finally { inf.end(); }
   }

   CompoundTag packet() {
      CompoundTag n = new CompoundTag();
      n.putInt("W", this.w);
      n.putInt("H", this.h);
      n.putInt("F", this.f);
      n.put("GuiText", this.guiText);
      putPixels(n, this.pixels);
      n.putIntArray("Pal", this.palette);
      layers.forEach((id,display)->n.put("K9Layer"+id,display.packet()));
      return n;
   }

   void publish(BlockEntity tile, CompoundTag state) {
      if (state != this.last) {
         this.last = state;
         int nw = state == null ? 0 : state.getInt("W");
         int nh = state == null ? 0 : state.getInt("H");
         int nf = state == null ? 0 : state.getInt("F");
         CompoundTag text = state == null ? new CompoundTag() : state.getCompound("GuiText");
         boolean dashboard = text.getBoolean("NativeDashboard");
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
            byte[] next = nf == 0 ? new byte[0] : state.getByteArray(state.contains("Front") ? "Front" : "Back");
            int[] colors = nf == 0 ? new int[0] : state.getIntArray(state.contains("VisiblePalette") ? "VisiblePalette" : "Palette");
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
            if (tile.getLevel() instanceof ServerLevel) {
               ServerLevel world = (ServerLevel)tile.getLevel();
               CompoundTag n = new CompoundTag();
               n.putBoolean("PixelPatch", true);
               if(layerId!=0)n.putInt("AppPatch",layerId);
               if (this.rackSignal) {
                  n.putBoolean("RackSignal", true);
               }

               n.putInt("W", this.w);
               n.putInt("H", this.h);
               n.putInt("F", this.f);
               n.putInt("Offset", start);
               if (end > start) {
                  putPixels(n, start == 0 && end == next.length ? next : Arrays.copyOfRange(next, start, end));
               }

               if (textChanged || layout) {
                  n.put("GuiText", this.guiText);
               }

               if (colorChange) {
                  n.putIntArray("Pal", colors);
               }

               ClientboundBlockEntityDataPacket update = ClientboundBlockEntityDataPacket.create(tile, ignored -> n);

               for (ServerPlayer player : world.getServer().getPlayerList().getPlayers()) {
                  if (player.level() == world
                     && world.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(tile.getBlockPos()),false).contains(player)) {
                     player.connection.send(update);
                  }
               }
            }
         }
      }
   }

   void receive(CompoundTag n) {
      int id=n.getInt("AppPatch");
      if(id!=0){
         if(layerId==0&&layers.containsKey(id))layers.get(id).receiveApp(n);
         return;
      }
      receiveApp(n);
      if(layerId==0&&(n.contains("GuiText")||!n.getBoolean("PixelPatch"))){
         int[] running=guiText.getIntArray("K9Apps");
         if(!n.getBoolean("PixelPatch"))layers.clear();
         retainLayers(running);
         for(int task:running){
            PixelDisplay display=layer(Math.abs(task));
            String key="K9Layer"+Math.abs(task);
            if(n.contains(key))display.receiveApp(n.getCompound(key));
         }
      }
   }
   private void receiveApp(CompoundTag n) {
      int nw = n.getInt("W");
      int nh = n.getInt("H");
      int nf = n.getInt("F");
      if (nw >= 0 && nh >= 0 && nw <= PixelGpu.MAX_WIDTH && nh <= PixelGpu.MAX_HEIGHT && nf >= 0 && nf <= 4) {
         int size = nw * nh * nf;
         int at = n.getInt("Offset");
         if (size > 25165824 || at < 0 || at > size) return;
         byte[] patch = readPixels(n, size - at);
         if (patch != null && patch.length <= size - at) {
            boolean full = nw != this.w || nh != this.h || nf != this.f || !n.getBoolean("PixelPatch");
            if (full || n.contains("GuiText")) {
               CompoundTag text = n.getCompound("GuiText");
               this.beginSlide(text);
               this.guiText = text;
            }

            if (full) {
               this.pixels = new byte[size];
            }

            if (!full && !n.contains("Pal")) {
               this.dirtyStart = Math.min(this.dirtyStart, at);
               this.dirtyEnd = Math.max(this.dirtyEnd, at + patch.length);
            } else {
               this.dirtyStart = 0;
               this.dirtyEnd = size;
            }

            System.arraycopy(patch, 0, this.pixels, at, patch.length);
            if (n.contains("Pal")) {
               this.palette = n.getIntArray("Pal");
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
