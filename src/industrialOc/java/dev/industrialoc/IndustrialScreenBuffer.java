package dev.industrialoc;

import li.cil.oc.util.NbtDataStream$;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import scala.Tuple2;

/** Preserve the industrial screen dimensions across OC's disk and network snapshots. */
final class IndustrialScreenBuffer extends li.cil.oc.common.component.TextBuffer {
    private final WideData wide;

    IndustrialScreenBuffer(IndustrialMonitor host) {
        super(host);
        wide = new WideData(super.data());
    }

    @Override public li.cil.oc.util.TextBuffer data() {
        // OC accesses data during superclass construction.
        return wide == null ? super.data() : wide;
    }

    @Override @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    public int renderWidth(){
        PixelDisplay p=((IndustrialMonitor)host()).pixels;
        return IndustrialClient.guiBuffer==this && p!=null && p.w>0 ? 1280 : super.renderWidth();
    }
    @Override @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    public int renderHeight(){
        PixelDisplay p=((IndustrialMonitor)host()).pixels;
        return IndustrialClient.guiBuffer==this && p!=null && p.w>0 ? p.panelHeight() : super.renderHeight();
    }

    // Tile metadata may arrive before the matching framebuffer snapshot.
    @Override public int getViewportWidth() { return Math.min(super.getViewportWidth(), data().width()); }
    @Override public int getViewportHeight() { return Math.min(super.getViewportHeight(), data().height()); }

    @Override
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    public boolean renderText() {
        IndustrialMonitor panel=(IndustrialMonitor)host();
        if(IndustrialClient.guiBuffer==this && TerminalTexture.draw(panel.pixels,0,0,renderWidth(),renderHeight()))return true;
        if(PixelRenderer.draw(panel.pixels,0,0,renderWidth(),renderHeight()))return true;
        int scale=panel.textScale;
        if (scale==1) return super.renderText();
        return IndustrialClient.drawConsoleText(this,scale);
    }

    private static final class WideData extends li.cil.oc.util.TextBuffer {
        WideData(li.cil.oc.util.TextBuffer initial) {
            super(initial.width(), initial.height(), initial.format());
        }

        @Override public void load(NBTTagCompound tag) {
            super.load(tag);
            int w = Math.min(IndustrialMonitor.WIDTH, tag.getInteger("width"));
            int h = Math.min(IndustrialMonitor.HEIGHT, tag.getInteger("height"));
            if (w <= width() || h < 1) return;
            // Stock OC loads the palette and attributes, but caps wide rows at its Tier 3 limit.
            size_$eq(new Tuple2<Object, Object>(w, h));
            NBTTagList lines = tag.getTagList("buffer", 8);
            for (int y = 0; y < Math.min(h, lines.tagCount()); y++) {
                int[] row = lines.getStringTagAt(y).codePoints().limit(w).toArray();
                System.arraycopy(row, 0, buffer()[y], 0, row.length);
            }
            if (!NbtDataStream$.MODULE$.getShortArray(tag, "colors", color(), w, h))
                NbtDataStream$.MODULE$.getIntArrayLegacy(tag, "color", color(), w, h);
        }
    }
}
