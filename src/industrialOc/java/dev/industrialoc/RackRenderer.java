package dev.industrialoc;

import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;
public final class RackRenderer extends TileEntitySpecialRenderer<RackTile>{
    static void rect(BufferBuilder b,double x,double y,double X,double Y,double z,int rgb){
        for(double[] v:new double[][]{{x,y},{X,y},{X,Y},{x,Y}})b.pos(v[0],v[1],z).color(rgb>>16&255,rgb>>8&255,rgb&255,255).endVertex();}
    static void ethernet(BufferBuilder b,double x,double y){
        rect(b,x-.033,y-.077,x+.033,y+.077,1.004,0x9b9fa2);
        rect(b,x-.027,y-.059,x+.027,y+.042,1.006,0x121516);
        rect(b,x-.012,y+.04,x+.012,y+.058,1.007,0x121516);
        for(int i=0;i<8;i++){double k=x-.022+i*.006;rect(b,k,y-.052,k+.0025,y-.022,1.008,0xae9263);}
        rect(b,x-.028,y+.047,x-.016,y+.065,1.008,0xc6a34a);
        rect(b,x+.016,y+.047,x+.028,y+.065,1.008,0x62a368);
    }
    static void vga(BufferBuilder b,double x,double y){
        rect(b,x-.053,y-.028,x+.053,y+.028,1.004,0xb5b7b9);
        for(double side:new double[]{-.045,.045})rect(b,x+side-.003,y-.012,x+side+.003,y+.012,1.006,0x353739);
        for(int i=0;i<6;i++){
            double half=.027+.0014*i,low=y-.057+i*.019;
            rect(b,x-half-.003,low,x+half+.003,low+.019,1.006,0xbbbec1);
            rect(b,x-half,low+.002,x+half,low+.019,1.008,0x29689a);
        }
        for(int row=0;row<3;row++)for(int col=0;col<5;col++){
            double a=x-.022+.009*col+(row%2)*.004,h=y-.037+row*.026;
            rect(b,a,h,a+.004,h+.012,1.009,0x101822);
        }
    }
    public void render(RackTile t,double x,double y,double z,float partial,int destroy,float alpha){
        if(t.getWorld().getBlockState(t.getPos()).getBlock()!=IndustrialOC.RACK)return;
        GlStateManager.pushMatrix();GlStateManager.translate(x,y,z);
        GlStateManager.disableTexture2D();GlStateManager.disableLighting();GlStateManager.disableCull();
        GlStateManager.pushMatrix();GlStateManager.translate(.5,0,.5);
        EnumFacing f=t.getWorld().getBlockState(t.getPos()).getValue(FacingHardwareBlock.FACING);
        GlStateManager.rotate(f==EnumFacing.EAST?-90:f==EnumFacing.WEST?90:f==EnumFacing.SOUTH?180:0,0,1,0);GlStateManager.translate(-.5,0,-.5);
        Tessellator ts=Tessellator.getInstance();BufferBuilder b=ts.getBuffer();b.begin(GL11.GL_QUADS,DefaultVertexFormats.POSITION_COLOR);
        GlStateManager.scale(1,4*ServerRack.UNIT_HEIGHT,1);
        for(RackBlade blade:t.blades)if(blade!=null){
            double y0=blade.bay*.25+.008,y1=(blade.bay+blade.height())*.25-.008;
            rect(b,.055,y0,.945,y1,-.002,blade.isSwitch()?0x425c65:0x4b5056);rect(b,.055,y0,.945,y1,1.002,0x373d43);
            for(int n=0;n<(blade.isSwitch()?8:blade.height()==2?12:blade.height()==1?4:2);n++){
                int columns=blade.isSwitch()?8:6;
                double a=.08+(n%columns)*(blade.isSwitch()?.105:.135),h=y0+.04+(n/columns)*.17;
                rect(b,a,h,a+(blade.isSwitch()?.09:.115),h+.08,-.004,0x20272b);rect(b,a+.012,h+.018,a+.03,h+.03,-.006,0x9cb571);}
            double cy=(y0+y1)/2;
            if(!blade.isSwitch()){
                vga(b,.60,cy);
                for(double xPort:new double[]{.23,.37}){
                    rect(b,xPort-.034,cy-.052,xPort+.034,cy+.052,1.004,0xa3a5a8);
                    rect(b,xPort-.029,cy-.036,xPort+.027,cy+.036,1.006,0x171819);
                    rect(b,xPort-.021,cy-.012,xPort+.019,cy+.010,1.008,0x55514b);
                }
            }
            for(int n=0;n<(blade.isSwitch()?8:1);n++)ethernet(b,blade.isSwitch()?.15+n*.1:.78,cy);
        }ts.draw();GlStateManager.popMatrix();
        GlStateManager.glLineWidth(3);for(PatchLinks.Link l:t.visible){
            if(l.a.port>=FireWire.FIRST || l.externalEthernet())continue;
            if(!l.a.pos.equals(t.getPos()) && t.getWorld().isBlockLoaded(l.a.pos))continue;
            b.begin(GL11.GL_LINE_STRIP,DefaultVertexFormats.POSITION_COLOR);
            for(int i=0;i<=40;i++){Vec3d v=l.point(i/40.0);b.pos(v.x-t.getPos().getX(),v.y-t.getPos().getY(),v.z-t.getPos().getZ()).color(l.b.bay==-2?215:62,l.b.bay==-2?201:147,l.b.bay==-2?170:204,255).endVertex();}ts.draw();}
        GlStateManager.glLineWidth(1);GlStateManager.enableCull();GlStateManager.enableLighting();GlStateManager.enableTexture2D();GlStateManager.popMatrix();
    }
}
