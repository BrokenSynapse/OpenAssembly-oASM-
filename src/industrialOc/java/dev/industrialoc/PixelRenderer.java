package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.*;

@SideOnly(Side.CLIENT)
final class PixelRenderer {
    private static final PixelRenderer ACTIVE=new PixelRenderer("native_scanout");
    private static final PixelRenderer DEPARTING=new PixelRenderer("departing_scanout");
    private PixelDisplay last;
    private int revision,w,h;
    private DynamicTexture texture;
    private java.nio.IntBuffer upload;
    private String lastCells="";
    private int[] lastFg=new int[0],lastBg=new int[0];
    private final ResourceLocation id;
    private PixelRenderer(String name){id=new ResourceLocation("industrialoc","dynamic/"+name);}
    record View(int x,int y,int width,int height) {}
    static View fit(int width,int height,int sourceWidth,int sourceHeight){
        double scale=Math.min((double)width/sourceWidth,(double)height/sourceHeight);
        int w=Math.max(1,(int)(sourceWidth*scale)),h=Math.max(1,(int)(sourceHeight*scale));
        return new View((width-w)/2,(height-h)/2,w,h);
    }
    static boolean draw(PixelDisplay image,int x,int y,int width,int height){
        return ACTIVE.render(image,x,y,width,height);
    }
    static boolean drawDeparting(PixelDisplay image,int x,int y,int width,int height){
        return DEPARTING.render(image,x,y,width,height);
    }
    private boolean render(PixelDisplay image,int x,int y,int width,int height){
        if(image.w<=0 || image.h<=0)return false;
        Minecraft mc=Minecraft.getMinecraft();
        if(texture==null || w!=image.w || h!=image.h){
            if(texture!=null)mc.getTextureManager().deleteTexture(id);
            w=image.w;h=image.h;texture=new DynamicTexture(w,h);mc.getTextureManager().loadTexture(id,texture);texture.setBlurMipmap(true,false);last=null;
        }
        if(last!=image || revision!=image.revision){
            if(image.f==0 && image.guiText.getBoolean("NativeDashboard")){
                if(!dashboard(image))return false;
            }else if(image.f>0){
                lastCells="";
                int[] rgba=texture.getTextureData();
                int first=0,limit=h;
                if(last==image && image.dirtyStart<image.dirtyEnd){
                    first=image.dirtyStart/(w*image.f);
                    limit=Math.min(h,(image.dirtyEnd+w*image.f-1)/(w*image.f));
                }
                for(int i=first*w;i<limit*w;i++)rgba[i]=0xff000000|image.rgb(i);
                uploadRows(rgba,first,limit);
            }
            image.dirtyStart=Integer.MAX_VALUE;image.dirtyEnd=0;last=image;revision=image.revision;
        }
        View view=fit(width,height,w,h);
        GlStateManager.color(1,1,1,1);mc.getTextureManager().bindTexture(id);
        Gui.drawScaledCustomSizeModalRect(x+view.x,y+view.y,0,0,w,h,view.width,view.height,w,h);
        return true;
    }
    private boolean dashboard(PixelDisplay image){
        String cells=image.guiText.getString("Cells");
        int[] fg=image.guiText.getIntArray("FG"),bg=image.guiText.getIntArray("BG");
        int cols=image.guiText.getInteger("Cols"),rows=image.guiText.getInteger("Rows");
        int cw=image.guiText.getInteger("CellW"),ch=image.guiText.getInteger("CellH"),top=image.guiText.getInteger("Top");
        int left=image.guiText.getInteger("Left");
        if(cols<=0 || rows<=0 || cols>120 || rows>36 || cw<1 || cw>16 || ch<1 || ch>28 || top<0 || left<0 ||
           left+cols*cw>w || top+rows*ch>h || cells.length()!=cols*rows || fg.length!=cells.length() || bg.length!=cells.length())return false;
        boolean full=last!=image || lastCells.length()!=cells.length();
        int[] rgba=texture.getTextureData();
        if(full)java.util.Arrays.fill(rgba,0xff000000);
        int first=full?0:h,limit=full?h:0;
        for(int cell=0;cell<cells.length();cell++){
            char glyph=cells.charAt(cell);
            if(!full && glyph==lastCells.charAt(cell) && fg[cell]==lastFg[cell] && bg[cell]==lastBg[cell])continue;
            byte[] mask=TerminalGlyphs.sizedMask(glyph,cw,ch);
            int y0=top+cell/cols*ch;
            first=Math.min(first,y0);limit=Math.max(limit,y0+ch);
            int start=y0*w+left+(cell%cols)*cw;
            int fore=fg[cell],back=bg[cell];
            for(int y=0;y<ch;y++)for(int x=0;x<cw;x++){
                int a=mask[y*cw+x]&255;
                if(a==0)rgba[start+y*w+x]=0xff000000|back;
                else if(a==255)rgba[start+y*w+x]=0xff000000|fore;
                else{
                    int r=((fore>>>16&255)*a+(back>>>16&255)*(255-a))/255;
                    int g=((fore>>>8&255)*a+(back>>>8&255)*(255-a))/255;
                    int b=((fore&255)*a+(back&255)*(255-a))/255;
                    rgba[start+y*w+x]=0xff000000|r<<16|g<<8|b;
                }
            }
        }
        lastCells=cells;lastFg=fg;lastBg=bg;
        uploadRows(rgba,first,limit);
        return true;
    }

    private void uploadRows(int[] rgba,int first,int limit){
        if(first>=limit)return;
        if(first==0 && limit==h){
            texture.updateDynamicTexture();
            texture.setBlurMipmap(true,false);
            return;
        }
        int count=(limit-first)*w;
        if(upload==null || upload.capacity()<count)upload=org.lwjgl.BufferUtils.createIntBuffer(count);
        upload.clear();upload.put(rgba,first*w,count);upload.flip();
        Minecraft.getMinecraft().getTextureManager().bindTexture(id);
        org.lwjgl.opengl.GL11.glTexSubImage2D(org.lwjgl.opengl.GL11.GL_TEXTURE_2D,0,0,first,w,limit-first,
                org.lwjgl.opengl.GL12.GL_BGRA,org.lwjgl.opengl.GL12.GL_UNSIGNED_INT_8_8_8_8_REV,upload);
    }
}
