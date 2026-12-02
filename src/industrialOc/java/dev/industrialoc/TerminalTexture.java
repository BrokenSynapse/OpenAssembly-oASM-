package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

/** High-density client presentation of the active text plane. Each changed row is uploaded independently. */
final class TerminalTexture extends Gui {
    private static final ResourceLocation ID=new ResourceLocation("industrialoc","dynamic/terminal_rows");
    private static DynamicTexture texture;
    private static int width,height,scale;
    private static NBTTagCompound previous;
    private static java.nio.IntBuffer upload;

    private static final java.nio.FloatBuffer matrix=org.lwjgl.BufferUtils.createFloatBuffer(16);
    static boolean draw(PixelDisplay panel,int x,int y,int w,int h){
        NBTTagCompound t=panel.guiText;
        int size=t.getInteger("Scale");
        if(size< -1 || size>4 || panel.w!=1280 || panel.h!=720 || t.getString("Cells").length()!=2000)return false;
        int[] fg=t.getIntArray("FG"),bg=t.getIntArray("BG");
        if(fg.length!=2000 || bg.length!=2000)return false;
        
        Minecraft mc=Minecraft.getMinecraft();
        // Measure GUI units in physical pixels, including the OC zoom and Minecraft GUI scale.
        org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX,matrix);
        float mx=Math.abs(matrix.get(0)),my=Math.abs(matrix.get(5));
        org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_PROJECTION_MATRIX,matrix);
        float px=mx*Math.abs(matrix.get(0))*mc.displayWidth/2,py=my*Math.abs(matrix.get(5))*mc.displayHeight/2;
        if(px<=0 || py<=0)return false;
        int cw=Math.max(1,Math.min(64,Math.min(Math.round(TerminalGlyphs.width(size)*w*px/1280), (int)(w*px/80))));
        int ch=Math.max(1,Math.min(100,Math.min(Math.round(TerminalGlyphs.height(size)*h*py/720),(int)(h*py*(716.0/720)/25))));
        if(texture==null || scale!=size || width!=80*cw || height!=25*ch){
            if(texture!=null)mc.getTextureManager().deleteTexture(ID);
            scale=size;width=80*cw;height=25*ch;
            if(width>Minecraft.getGLMaximumTextureSize() || height>Minecraft.getGLMaximumTextureSize()){texture=null;return false;}
            texture=new DynamicTexture(width,height);mc.getTextureManager().loadTexture(ID,texture);
            texture.setBlurMipmap(false,false);upload=org.lwjgl.BufferUtils.createIntBuffer(width*ch);previous=null;
        }
        mc.getTextureManager().bindTexture(ID);
        if(t!=previous){
            String cells=t.getString("Cells");
            String old=previous==null?"":previous.getString("Cells");
            int[] oldFg=previous==null?null:previous.getIntArray("FG"),oldBg=previous==null?null:previous.getIntArray("BG");
            for(int row=0;row<25;row++){
                int start=row*80;
                boolean dirty=previous==null;
                for(int col=0;col<80 && !dirty;col++){
                    int i=start+col;
                    dirty=cells.charAt(i)!=old.charAt(i) || fg[i]!=oldFg[i] || bg[i]!=oldBg[i];
                }
                if(!dirty)continue;
                upload.clear();
                for(int col=0;col<80;col++){
                    int i=start+col;
                    char c=cells.charAt(i);
                    int ink=fg[i],paper=bg[i];
                    byte[] mask=TerminalGlyphs.sizedMask(c,cw,ch);
                    for(int yy=0;yy<ch;yy++)for(int xx=0;xx<cw;xx++){
                        int a=mask[yy*cw+xx]&255;
                        int rgb=a==0?paper:a==255?ink:mix(ink,paper,a);
                        upload.put(yy*width+col*cw+xx,0xff000000|rgb);
                    }
                }
                org.lwjgl.opengl.GL11.glTexSubImage2D(3553,0,0,row*ch,width,ch,
                    org.lwjgl.opengl.GL12.GL_BGRA,org.lwjgl.opengl.GL12.GL_UNSIGNED_INT_8_8_8_8_REV,upload);
            }
            previous=t;
        }
        drawRect(x,y,x+w,y+h,0xff000000);
        GlStateManager.color(1,1,1,1);mc.getTextureManager().bindTexture(ID);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x,y+Math.round(4*h*py/720f)/py,0);
        GlStateManager.scale(1f/px,1f/py,1f);
        Gui.drawScaledCustomSizeModalRect(0,0,0,0,width,height,width,height,width,height);
        GlStateManager.popMatrix();
        return true;
    }
    private static int mix(int f,int b,int a){
        int r=((f>>16&255)*a+(b>>16&255)*(255-a)+127)/255;
        int g=((f>>8&255)*a+(b>>8&255)*(255-a)+127)/255;
        return r<<16|g<<8|((f&255)*a+(b&255)*(255-a)+127)/255;
    }
}
