package dev.industrialoc;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
public final class FireWireRenderer {
    static net.minecraft.world.World world;
    static double[] coords={};
    @SubscribeEvent public static void render(RenderWorldLastEvent e){
        net.minecraft.client.Minecraft mc=net.minecraft.client.Minecraft.getMinecraft();
        if(world!=mc.world){world=null;coords=new double[0];return;}if(coords.length==0)return;
        net.minecraft.entity.Entity eye=mc.getRenderViewEntity();if(eye==null)return;double f=e.getPartialTicks();
        GlStateManager.pushMatrix();GlStateManager.translate(-eye.lastTickPosX-(eye.posX-eye.lastTickPosX)*f,-eye.lastTickPosY-(eye.posY-eye.lastTickPosY)*f,-eye.lastTickPosZ-(eye.posZ-eye.lastTickPosZ)*f);
        GlStateManager.disableTexture2D();GlStateManager.disableLighting();GlStateManager.glLineWidth(3);
        Tessellator ts=Tessellator.getInstance();BufferBuilder b=ts.getBuffer();
        for(int i=0;i<coords.length;i+=7){
            double x=coords[i],y=coords[i+1],z=coords[i+2],dx=coords[i+3]-x,dy=coords[i+4]-y,dz=coords[i+5]-z;
            double sag=Math.min(1.8,.12+Math.sqrt(dx*dx+dy*dy+dz*dz)*.12);
            boolean ethernet=coords[i+6]!=0;
            b.begin(3,DefaultVertexFormats.POSITION_COLOR);for(int n=0;n<=40;n++){double t=n/40.;b.pos(x+dx*t,y+dy*t-4*t*(1-t)*sag,z+dz*t).color(ethernet?62:128,ethernet?147:130,ethernet?204:132,255).endVertex();}ts.draw();
        }
        GlStateManager.glLineWidth(1);GlStateManager.enableTexture2D();GlStateManager.enableLighting();GlStateManager.popMatrix();
    }
}
