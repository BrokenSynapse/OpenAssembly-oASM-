package dev.industrialoc;

import li.cil.oc.server.component.GraphicsCard;
import net.minecraft.nbt.NBTTagCompound;
import scala.Tuple2;

/** OC's GPU supplies direct draw calls, viewport handling, VRAM and bitblt. */
public final class IndustrialGraphics extends GraphicsCard {
    private static final Tuple2<Object, Object> RESOLUTION =
            new Tuple2<Object, Object>(IndustrialMonitor.WIDTH, IndustrialMonitor.HEIGHT);

    public IndustrialGraphics() {
        super(2);
    }

    @Override public Tuple2<Object, Object> li$cil$oc$server$component$GraphicsCard$$maxResolution() {
        return RESOLUTION;
    }

    @Override public void load(NBTTagCompound tag) {
        if (!tag.hasKey("node") && tag.hasKey("Node", 10))
            tag.setTag("node", tag.getCompoundTag("Node").copy());
        if (!tag.hasKey("screen") && tag.hasKey("Screen", 8))
            tag.setString("screen", tag.getString("Screen"));
        tag.removeTag("Screen");
        tag.removeTag("Node");
        super.load(tag);
    }
}
