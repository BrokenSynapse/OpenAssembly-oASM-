package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import li.cil.oc.common.component.TextBuffer;
import li.cil.oc.util.NbtDataStream$;

import scala.Tuple2;

final class IndustrialScreenBuffer extends TextBuffer {
   private final IndustrialScreenBuffer.WideData wide = new IndustrialScreenBuffer.WideData(super.data());

   IndustrialScreenBuffer(IndustrialMonitor host) {
      super(host);
   }

   public li.cil.oc.util.TextBuffer data() {
      return (li.cil.oc.util.TextBuffer)(this.wide == null ? super.data() : this.wide);
   }

   @OnlyIn(Dist.CLIENT)
   public int renderWidth() {
      PixelDisplay p = ((IndustrialMonitor)this.host()).pixels;
      return IndustrialClient.guiBuffer == this && p != null && p.w > 0 ? 1280 : super.renderWidth();
   }

   @OnlyIn(Dist.CLIENT)
   public int renderHeight() {
      PixelDisplay p = ((IndustrialMonitor)this.host()).pixels;
      return IndustrialClient.guiBuffer == this && p != null && p.w > 0 ? p.panelHeight() : super.renderHeight();
   }

   public int getViewportWidth() {
      return Math.min(super.getViewportWidth(), this.data().width());
   }

   public int getViewportHeight() {
      return Math.min(super.getViewportHeight(), this.data().height());
   }

   @OnlyIn(Dist.CLIENT)
   public boolean renderText(com.mojang.blaze3d.vertex.PoseStack pose) {
      MonitorState.push(pose);try{return renderConsole();}finally{MonitorState.popMatrix();}
   }
   private boolean renderConsole(){
      IndustrialMonitor panel = (IndustrialMonitor)this.host();
      if (IndustrialClient.guiBuffer == this && TerminalTexture.draw(panel.pixels, 0, 0, this.renderWidth(), this.renderHeight())) {
         return true;
      } else if (PixelRenderer.draw(panel.pixels, 0, 0, this.renderWidth(), this.renderHeight())) {
         return true;
      } else {
         int scale = panel.textScale;
         return scale == 1 ? super.renderText(new com.mojang.blaze3d.vertex.PoseStack()) : IndustrialClient.drawConsoleText(this, scale);
      }
   }

   private static final class WideData extends li.cil.oc.util.TextBuffer {
      WideData(li.cil.oc.util.TextBuffer initial) {
         super(initial.width(), initial.height(), initial.format());
      }

      public void loadData(CompoundTag tag) {
         super.loadData(tag);
         int w = Math.min(320, tag.getInt("width"));
         int h = Math.min(100, tag.getInt("height"));
         if (w > this.width() && h >= 1) {
            this.size_$eq(new Tuple2(w, h));
            ListTag lines = tag.getList("buffer", 8);

            for (int y = 0; y < Math.min(h, lines.size()); y++) {
               int[] row = lines.getString(y).codePoints().limit(w).toArray();
               System.arraycopy(row, 0, this.buffer()[y], 0, row.length);
            }

            if (!NbtDataStream$.MODULE$.getShortArray(tag, "colors", this.color(), w, h)) {
               NbtDataStream$.MODULE$.getIntArrayLegacy(tag, "color", this.color(), w, h);
            }
         }
      }
   }
}
