package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.client.event.EntityViewRenderEvent.RenderFogEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

public final class FireWireRenderer {
   static World world;
   static double[] coords = new double[0];

   private static void oasm$render(RenderWorldLastEvent var0) {
      TrayRenderer.render(var0.getPartialTicks());
      Minecraft var1 = Minecraft.func_71410_x();
      if (world != var1.field_71441_e) {
         world = null;
         coords = new double[0];
      } else if (coords.length != 0) {
         Entity var2 = var1.func_175606_aa();
         if (var2 != null) {
            double var3 = var0.getPartialTicks();
            GlStateManager.func_179094_E();
            GlStateManager.func_179137_b(
               -var2.field_70142_S - (var2.field_70165_t - var2.field_70142_S) * var3,
               -var2.field_70137_T - (var2.field_70163_u - var2.field_70137_T) * var3,
               -var2.field_70136_U - (var2.field_70161_v - var2.field_70136_U) * var3
            );
            GlStateManager.func_179090_x();
            GlStateManager.func_179140_f();
            GlStateManager.func_187441_d(3.0F);
            Tessellator var5 = Tessellator.func_178181_a();
            BufferBuilder var6 = var5.func_178180_c();

            for (byte var7 = 0; var7 < coords.length; var7 += 7) {
               double var8 = coords[var7];
               double var10 = coords[var7 + 1];
               double var12 = coords[var7 + 2];
               double var14 = coords[var7 + 3] - var8;
               double var16 = coords[var7 + 4] - var10;
               double var18 = coords[var7 + 5] - var12;
               double var20 = Math.min(1.8, 0.12 + Math.sqrt(var14 * var14 + var16 * var16 + var18 * var18) * 0.12);
               boolean var22 = coords[var7 + 6] != 0.0;
               var6.func_181668_a(7, DefaultVertexFormats.field_181706_f);
               CableMesh.external(var6, coords, var7);
               var5.func_78381_a();
            }

            GlStateManager.func_187441_d(1.0F);
            GlStateManager.func_179098_w();
            GlStateManager.func_179145_e();
            GlStateManager.func_179121_F();
         }
      }
   }

   @SubscribeEvent
   public static void oasm$terrain(RenderFogEvent var0) {
      MonitorState.terrain(var0.getFogMode());
   }

   @SubscribeEvent
   public static void oasm$bakeOutlets(ModelBakeEvent var0) {
      OutletView.bake(var0);
   }

   @SubscribeEvent
   public static void render(RenderWorldLastEvent var0) {
      MonitorState var1 = new MonitorState();

      try {
         oasm$render(var0);
      } finally {
         var1.restore();
      }
   }
}
