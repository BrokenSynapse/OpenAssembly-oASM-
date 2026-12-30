package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;

import scala.Tuple2;

public final class IndustrialGraphics extends li.cil.oc.server.component.GraphicsCard {
   private static final Tuple2<Object, Object> RESOLUTION = new Tuple2(320, 100);

   public IndustrialGraphics() {
      super(2);
   }

   public Tuple2<Object, Object> li$cil$oc$server$component$GraphicsCard$$maxResolution() {
      return RESOLUTION;
   }

   public void loadData(CompoundTag tag) {
      if (!tag.contains("node") && tag.contains("Node", 10)) {
         tag.put("node", tag.getCompound("Node").copy());
      }

      if (!tag.contains("screen") && tag.contains("Screen", 8)) {
         tag.putString("screen", tag.getString("Screen"));
      }

      tag.remove("Screen");
      tag.remove("Node");
      super.loadData(tag);
   }
}
