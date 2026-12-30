package dev.powertransport.wire;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.EnumFacing.Axis;
import net.minecraft.util.EnumFacing.AxisDirection;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;

@EventBusSubscriber(modid = "superconductingwire", value = Side.CLIENT)
public final class WireClient {
   @SubscribeEvent
   public static void registerModels(ModelRegistryEvent event) {
      for (CapacitorBlock bank : SuperconductingWire.CAPACITORS) {
         ModelLoader.setCustomModelResourceLocation(Item.func_150898_a(bank), 0, new ModelResourceLocation(bank.getRegistryName(), "inventory"));
      }

      ClientRegistry.bindTileEntitySpecialRenderer(CapacitorTile.class, new CapacitorGauge());
      ModelLoader.setCustomModelResourceLocation(
         Item.func_150898_a(SuperconductingWire.TRANSFUSER), 0, new ModelResourceLocation("superconductingwire:item_transfuser", "inventory")
      );

      for (int channel = 0; channel < 17; channel++) {
         ModelLoader.setCustomModelResourceLocation(SuperconductingWire.ITEM, channel, new ModelResourceLocation("superconductingwire:wire", "inventory"));
      }

      ClientRegistry.bindTileEntitySpecialRenderer(WireTile.class, new WireClient.Renderer());
   }

   @SubscribeEvent
   public static void registerColors(net.minecraftforge.client.event.ColorHandlerEvent.Item event) {
      event.getItemColors().func_186730_a((stack, layer) -> color(stack.func_77960_j()), new Item[]{SuperconductingWire.ITEM});
   }

   @SubscribeEvent
   public static void drawWireOutline(DrawBlockHighlightEvent event) {
      if (event.getTarget().hitInfo instanceof WireShape
         && event.getPlayer().field_70170_p.func_175625_s(event.getTarget().func_178782_a()) instanceof WireTile) {
         AxisAlignedBB bounds = ((WireShape)event.getTarget().hitInfo).bounds.func_186670_a(event.getTarget().func_178782_a());
         double t = event.getPartialTicks();
         double x = event.getPlayer().field_70142_S + (event.getPlayer().field_70165_t - event.getPlayer().field_70142_S) * t;
         double y = event.getPlayer().field_70137_T + (event.getPlayer().field_70163_u - event.getPlayer().field_70137_T) * t;
         double z = event.getPlayer().field_70136_U + (event.getPlayer().field_70161_v - event.getPlayer().field_70136_U) * t;
         boolean texture = GL11.glIsEnabled(3553);
         GlStateManager.func_179090_x();

         try {
            RenderGlobal.func_189697_a(bounds.func_72317_d(-x, -y, -z).func_186662_g(0.002), 0.0F, 0.0F, 0.0F, 1.0F);
         } finally {
            if (texture) {
               GlStateManager.func_179098_w();
            }
         }

         event.setCanceled(true);
      }
   }

   private static int color(int channel) {
      return channel == 0 ? 10987949 : EnumDyeColor.func_176764_b(channel - 1).func_193350_e();
   }

   private static final class Renderer extends TileEntitySpecialRenderer<WireTile> {
      private static final ResourceLocation SURFACE = new ResourceLocation("superconductingwire", "textures/blocks/wire_surface.png");

      private Renderer() {
      }

      public void render(WireTile tile, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
         boolean texture = GL11.glIsEnabled(3553);
         int previousTexture = GL11.glGetInteger(32873);
         boolean lighting = GL11.glIsEnabled(2896);
         boolean culling = GL11.glIsEnabled(2884);
         GlStateManager.func_179098_w();
         Minecraft.func_71410_x().func_110434_K().func_110577_a(SURFACE);
         GlStateManager.func_179140_f();
         GlStateManager.func_179129_p();
         GlStateManager.func_179094_E();

         try {
            GlStateManager.func_179137_b(x, y, z);
            BufferBuilder buffer = Tessellator.func_178181_a().func_178180_c();
            buffer.func_181668_a(7, DefaultVertexFormats.field_181709_i);
            List<WireShape> shapes = WireShape.of(tile);

            for (WireShape shape : shapes) {
               this.drawShape(shape, shapes, buffer);
            }

            Tessellator.func_178181_a().func_78381_a();
         } finally {
            GlStateManager.func_179121_F();
            if (culling) {
               GlStateManager.func_179089_o();
            }

            if (lighting) {
               GlStateManager.func_179145_e();
            }

            GlStateManager.func_179144_i(previousTexture);
            if (!texture) {
               GlStateManager.func_179090_x();
            }
         }
      }

      private void drawShape(WireShape shape, List<WireShape> shapes, BufferBuilder buffer) {
         AxisAlignedBB b = shape.bounds;
         int tint = WireClient.color(shape.strand);

         for (EnumFacing face : EnumFacing.field_82609_l) {
            double shade = face == shape.mount.func_176734_d() ? 1.0 : 0.66;
            if ((shape.hidden & 1 << face.func_176745_a()) == 0) {
               this.drawSide(b, face, tint, shade, buffer);
            } else if (face.func_176740_k() != shape.mount.func_176740_k()) {
               this.drawStepCaps(shape, shapes, face, tint, shade, buffer);
            }
         }
      }

      private void drawStepCaps(WireShape shape, List<WireShape> shapes, EnumFacing face, int tint, double shade, BufferBuilder buffer) {
         Axis axis = face.func_176740_k();
         Axis cross = Axis.X;

         for (Axis candidate : Axis.values()) {
            if (candidate != axis && candidate != shape.mount.func_176740_k()) {
               cross = candidate;
            }
         }

         AxisAlignedBB bounds = shape.bounds;
         boolean positive = face.func_176743_c() == AxisDirection.POSITIVE;
         double boundary = positive ? this.max(bounds, axis) : this.min(bounds, axis);
         double low = this.min(bounds, cross);
         double high = this.max(bounds, cross);
         List<double[]> exposed = new ArrayList<>();
         exposed.add(new double[]{low, high});

         for (WireShape other : shapes) {
            if (other != shape && other.mount == shape.mount && other.strand == shape.strand) {
               double otherBoundary = positive ? this.min(other.bounds, axis) : this.max(other.bounds, axis);
               if (!(Math.abs(otherBoundary - boundary) > 1.0E-7)) {
                  double coverLow = this.min(other.bounds, cross);
                  double coverHigh = this.max(other.bounds, cross);
                  if (!(coverLow >= high) && !(coverHigh <= low)) {
                     List<double[]> next = new ArrayList<>();

                     for (double[] strip : exposed) {
                        if (strip[0] < coverLow) {
                           next.add(new double[]{strip[0], Math.min(strip[1], coverLow)});
                        }

                        if (strip[1] > coverHigh) {
                           next.add(new double[]{Math.max(strip[0], coverHigh), strip[1]});
                        }
                     }

                     exposed = next;
                     if (next.isEmpty()) {
                        return;
                     }
                  }
               }
            }
         }

         double inset = positive ? -2.5E-4 : 2.5E-4;

         for (double[] strip : exposed) {
            AxisAlignedBB cap = new AxisAlignedBB(
               cross == Axis.X ? strip[0] : bounds.field_72340_a,
               cross == Axis.Y ? strip[0] : bounds.field_72338_b,
               cross == Axis.Z ? strip[0] : bounds.field_72339_c,
               cross == Axis.X ? strip[1] : bounds.field_72336_d,
               cross == Axis.Y ? strip[1] : bounds.field_72337_e,
               cross == Axis.Z ? strip[1] : bounds.field_72334_f
            );
            this.drawSide(cap.func_72317_d(axis == Axis.X ? inset : 0.0, axis == Axis.Y ? inset : 0.0, axis == Axis.Z ? inset : 0.0), face, tint, shade, buffer);
         }
      }

      private double min(AxisAlignedBB b, Axis axis) {
         return axis == Axis.X ? b.field_72340_a : (axis == Axis.Y ? b.field_72338_b : b.field_72339_c);
      }

      private double max(AxisAlignedBB b, Axis axis) {
         return axis == Axis.X ? b.field_72336_d : (axis == Axis.Y ? b.field_72337_e : b.field_72334_f);
      }

      private void drawSide(AxisAlignedBB b, EnumFacing face, int tint, double shade, BufferBuilder buffer) {
         double x = face == EnumFacing.WEST ? b.field_72340_a : b.field_72336_d;
         double y = face == EnumFacing.DOWN ? b.field_72338_b : b.field_72337_e;
         double z = face == EnumFacing.NORTH ? b.field_72339_c : b.field_72334_f;
         switch (face.func_176740_k()) {
            case X:
               this.vertex(buffer, face, x, b.field_72338_b, b.field_72339_c, tint, shade);
               this.vertex(buffer, face, x, b.field_72337_e, b.field_72339_c, tint, shade);
               this.vertex(buffer, face, x, b.field_72337_e, b.field_72334_f, tint, shade);
               this.vertex(buffer, face, x, b.field_72338_b, b.field_72334_f, tint, shade);
               break;
            case Y:
               this.vertex(buffer, face, b.field_72340_a, y, b.field_72339_c, tint, shade);
               this.vertex(buffer, face, b.field_72340_a, y, b.field_72334_f, tint, shade);
               this.vertex(buffer, face, b.field_72336_d, y, b.field_72334_f, tint, shade);
               this.vertex(buffer, face, b.field_72336_d, y, b.field_72339_c, tint, shade);
               break;
            default:
               this.vertex(buffer, face, b.field_72340_a, b.field_72338_b, z, tint, shade);
               this.vertex(buffer, face, b.field_72340_a, b.field_72337_e, z, tint, shade);
               this.vertex(buffer, face, b.field_72336_d, b.field_72337_e, z, tint, shade);
               this.vertex(buffer, face, b.field_72336_d, b.field_72338_b, z, tint, shade);
         }
      }

      private void vertex(BufferBuilder buffer, EnumFacing face, double x, double y, double z, int tint, double shade) {
         double u = face.func_176740_k() == Axis.X ? z : x;
         double v = face.func_176740_k() == Axis.Y ? z : y;
         buffer.func_181662_b(x, y, z)
            .func_187315_a(u, v)
            .func_181669_b((int)((tint >> 16 & 0xFF) * shade), (int)((tint >> 8 & 0xFF) * shade), (int)((tint & 0xFF) * shade), 255)
            .func_181675_d();
      }
   }
}
