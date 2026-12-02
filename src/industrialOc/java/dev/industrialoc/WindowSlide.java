package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

/** Client-only compositor. Keyboard focus stays with the incoming guest. */
@SideOnly(Side.CLIENT)
final class WindowSlide {
    record Frame(int x,int y,int width,int height) {
        boolean contains(int px,int py){return px>=x && px<x+width && py>=y && py<y+height;}
    }
    interface Paint {
        void draw(PixelDisplay image,Frame frame,boolean departing);
    }
    private WindowSlide(){}

    static Frame frame(int w,int h,int direction,double progress,boolean departing){
        double eased=progress*progress*(3-2*progress);
        double edge=departing?eased:1-eased;
        double scale=1-0.24*edge;
        int width=Math.max(1,(int)Math.round(w*scale));
        int height=Math.max(1,(int)Math.round(h*scale));
        int x=(w-width)/2+(int)Math.round((departing?-1:1)*direction*w*0.90*edge);
        return new Frame(x,(h-height)/2,width,height);
    }

    static Frame incoming(PixelDisplay display,int w,int h){
        return display.outgoingWindow()==null?new Frame(0,0,w,h):
            frame(w,h,display.slideDirection(),display.slideProgress(),false);
    }

    static boolean draw(PixelDisplay display,int x,int y,int w,int h,Paint paint){
        display.watchWindow();
        PixelDisplay outgoing=display.outgoingWindow();
        if(outgoing==null || w<=0 || h<=0)return false;
        double progress=display.slideProgress();
        int direction=display.slideDirection();
        Minecraft mc=Minecraft.getMinecraft();
        int factor=new ScaledResolution(mc).getScaleFactor();
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
        try{
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(x*factor,mc.displayHeight-(y+h)*factor,w*factor,h*factor);
            Gui.drawRect(x,y,x+w,y+h,0xff000000);
            paint.draw(outgoing,translate(frame(w,h,direction,progress,true),x,y),true);
            paint.draw(display,translate(frame(w,h,direction,progress,false),x,y),false);
        }finally{
            GL11.glPopAttrib();
        }
        return true;
    }

    private static Frame translate(Frame frame,int x,int y){
        return new Frame(frame.x+x,frame.y+y,frame.width,frame.height);
    }
}
