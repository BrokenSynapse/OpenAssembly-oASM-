package dev.industrialoc;

import li.cil.oc.common.component.TextBuffer;
import li.cil.oc.util.NbtDataStream.;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import scala.Tuple2;

final class IndustrialScreenBuffer extends TextBuffer {
   private final IndustrialScreenBuffer.WideData wide = new IndustrialScreenBuffer.WideData(super.data());

   IndustrialScreenBuffer(IndustrialMonitor host) {
      super(host);
   }

   public li.cil.oc.util.TextBuffer data() {
      return (li.cil.oc.util.TextBuffer)(this.wide == null ? super.data() : this.wide);
   }

   @SideOnly(Side.CLIENT)
   public int renderWidth() {
      PixelDisplay p = ((IndustrialMonitor)this.host()).pixels;
      return IndustrialClient.guiBuffer == this && p != null && p.w > 0 ? 1280 : super.renderWidth();
   }

   @SideOnly(Side.CLIENT)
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

   @SideOnly(Side.CLIENT)
   public boolean renderText() {
      IndustrialMonitor panel = (IndustrialMonitor)this.host();
      if (IndustrialClient.guiBuffer == this && TerminalTexture.draw(panel.pixels, 0, 0, this.renderWidth(), this.renderHeight())) {
         return true;
      } else if (PixelRenderer.draw(panel.pixels, 0, 0, this.renderWidth(), this.renderHeight())) {
         return true;
      } else {
         int scale = panel.textScale;
         return scale == 1 ? super.renderText() : IndustrialClient.drawConsoleText(this, scale);
      }
   }

   private static final class WideData extends li.cil.oc.util.TextBuffer {
      WideData(li.cil.oc.util.TextBuffer initial) {
         super(initial.width(), initial.height(), initial.format());
      }

      public void load(NBTTagCompound tag) {
         super.load(tag);
         int w = Math.min(320, tag.func_74762_e("width"));
         int h = Math.min(100, tag.func_74762_e("height"));
         if (w > this.width() && h >= 1) {
            this.size_$eq(new Tuple2(w, h));
            NBTTagList lines = tag.func_150295_c("buffer", 8);

            for (int y = 0; y < Math.min(h, lines.func_74745_c()); y++) {
               int[] row = lines.func_150307_f(y).codePoints().limit(w).toArray();
               System.arraycopy(row, 0, this.buffer()[y], 0, row.length);
            }

            if (!.MODULE$.getShortArray(tag, "colors", this.color(), w, h)) {
               .MODULE$.getIntArrayLegacy(tag, "color", this.color(), w, h);
            }
         }
      }
   }
}
