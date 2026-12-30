package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;
import scala.Tuple2;

public final class IndustrialGraphics extends li.cil.oc.server.component.GraphicsCard {
   private static final Tuple2<Object, Object> RESOLUTION = new Tuple2(320, 100);

   public IndustrialGraphics() {
      super(2);
   }

   public Tuple2<Object, Object> li$cil$oc$server$component$GraphicsCard$$maxResolution() {
      return RESOLUTION;
   }

   public void load(NBTTagCompound tag) {
      if (!tag.func_74764_b("node") && tag.func_150297_b("Node", 10)) {
         tag.func_74782_a("node", tag.func_74775_l("Node").func_74737_b());
      }

      if (!tag.func_74764_b("screen") && tag.func_150297_b("Screen", 8)) {
         tag.func_74778_a("screen", tag.func_74779_i("Screen"));
      }

      tag.func_82580_o("Screen");
      tag.func_82580_o("Node");
      super.load(tag);
   }
}
