package dev.powertransport.wire;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid=SuperconductingWire.ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class WireClient {
   static final RenderType surface=texture("wire_surface");
   static RenderType texture(String name){return RenderType.entityCutoutNoCull(new ResourceLocation(SuperconductingWire.ID,"textures/block/"+name+".png"));}
   static int color(int strand){return strand>0?DyeColor.byId(strand-1).getTextColor():10987949;}
   @SubscribeEvent public static void tint(RegisterColorHandlersEvent.Item e){e.register((stack,layer)->color(WireItem.channel(stack)),SuperconductingWire.ITEM.get());}
   @SubscribeEvent public static void screens(FMLClientSetupEvent event){event.enqueueWork(()->{
      MenuScreens.register(SuperconductingWire.CAP_MENU.get(),CapacitorScreen::new);
      MenuScreens.register(SuperconductingWire.PORT_MENU.get(),TransfuserScreen::new);
   });}
   static Vec3 unit(Direction d){return Vec3.atLowerCornerOf(d.getNormal());}
   static void plane(PoseStack ps,VertexConsumer out,Direction face,Vec3 center,Vec3 right,Vec3 up,int color,int light,int overlay,float offset){
       for(int k=0;k<4;k++){
           float u=(k==1||k==2)?1:0,v=k>=2?0:1;
           Vec3 vertex=center.add(right.scale(2*u-1)).add(up.scale(1-2*v));
           out.vertex(ps.last().pose(),(float)vertex.x,(float)vertex.y,(float)vertex.z).color(color>>16&255,color>>8&255,color&255,255)
              .uv(u,v+offset).overlayCoords(overlay).uv2(light).normal(ps.last().normal(),face.getStepX(),face.getStepY(),face.getStepZ()).endVertex();
       }
   }
   @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers ev){
       ev.registerBlockEntityRenderer(SuperconductingWire.BANK.get(),ctx->new CapacitorGauge());
       ev.registerBlockEntityRenderer(SuperconductingWire.WIRE.get(),ctx->(tile,pt,ps,buffers,light,overlay)->{
          var out=buffers.getBuffer(surface);
          for(WireShape shape:WireShape.of(tile)){
             var box=shape.bounds;
             Vec3 size=new Vec3(box.getXsize()/2,box.getYsize()/2,box.getZsize()/2);
             for(Direction face:Direction.values())if((shape.hidden & (1<<face.ordinal()))==0){
                Vec3 n=unit(face);
                Vec3 u=unit(face.getAxis().isVertical()?Direction.EAST:face.getCounterClockWise());
                plane(ps,out,face,box.getCenter().add(n.multiply(size)),u.multiply(size),n.cross(u).multiply(size),color(shape.strand),light,overlay,0);
             }
          }
       });
   }
}
