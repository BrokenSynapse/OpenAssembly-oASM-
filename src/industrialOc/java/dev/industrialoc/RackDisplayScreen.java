package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

final class RackDisplayScreen extends GuiScreen {
    final BlockPos panel;
    RackDisplayScreen(BlockPos p){panel=p;}
    static void open(BlockPos p){Minecraft.getMinecraft().displayGuiScreen(new RackDisplayScreen(p));}
    public boolean doesGuiPauseGame(){return false;}
    public void drawScreen(int x,int y,float dt){
        drawDefaultBackground();
        int w=displayWidth();
        int h=Math.max(1,w*9/16),left=(width-w)/2,top=(height-h)/2;
        GlStateManager.pushMatrix();
        GlStateManager.translate(left,top,0);
        if(net.minecraftforge.fml.common.Loader.isModLoaded("opencomputers")){
            mc.getTextureManager().bindTexture(BORDER);
            GlStateManager.color(1,1,1,1);
            int[] xs={-8,-1,w+1,w+8},ys={-8,-1,h+1,h+8};
            int[] uv={0,7,9,16};
            for(int row=0;row<3;row++)for(int col=0;col<3;col++)
                drawScaledCustomSizeModalRect(xs[col],ys[row],uv[col],uv[row],
                    uv[col+1]-uv[col],uv[row+1]-uv[row],xs[col+1]-xs[col],ys[row+1]-ys[row],16,16);
        }else{
            drawRect(-8,-8,w+8,h+8,0xff686868);
            drawRect(-6,-6,w+6,h+6,0xffaaaaaa);
            drawRect(-3,-3,w+3,h+3,0xff383838);
        }
        GlStateManager.popMatrix();
        RackVideo video=RackVideo.at(mc.world,panel);
        if(video!=null && WindowSlide.draw(video.pixels,left,top,w,h,
                (image,frame,departing)->drawAt(image,frame.x(),frame.y(),frame.width(),frame.height(),departing)))return;
        drawAt(video==null?null:video.pixels,left,top,w,h,false);
    }
    private static final net.minecraft.util.ResourceLocation BORDER=
        new net.minecraft.util.ResourceLocation("opencomputers","textures/gui/borders.png");
    protected void keyTyped(char c,int key)throws java.io.IOException{
        if(key==1){super.keyTyped(c,key);return;}
        if(isCtrlKeyDown() && CaseWasm.chord(key)!=0 && org.lwjgl.input.Keyboard.isRepeatEvent())return;
        RackInteractions.NET.sendToServer(new RackDisplayKey(panel,c,key,isCtrlKeyDown()));
    }
    private int displayWidth(){
        return Math.max(1,Math.min(width*9/10-16,(height*9/10-16)*16/9));
    }
    private int dragButton=-1;
    private int lastX,lastY;
    private long pointerWindow;
    private boolean pointer(int kind,int x,int y,int button){
        int w=displayWidth(),h=Math.max(1,w*9/16);
        int localX=x-(width-w)/2,localY=y-(height-h)/2;
        RackVideo video=RackVideo.at(mc.world,panel);
        if(video==null)return false;
        PixelDisplay pixels=video.pixels;
        long window=pixels.guiText.getLong("SlideSerial");
        if((kind==1 || kind==2) && pointerWindow!=window)return false;
        WindowSlide.Frame incoming=WindowSlide.incoming(pixels,w,h);
        if((kind==0 || kind==3) && !incoming.contains(localX,localY))return false;
        localX-=incoming.x();localY-=incoming.y();
        w=incoming.width();h=incoming.height();
        String cells=pixels.guiText.getString("Cells");
        int cols=pixels.guiText.getInteger("Cols")==120?120:80;
        int rows=cols==120?36:25;
        if(cells.length()!=cols*rows || pixels.w<=0 || pixels.h<=0)return false;
        PixelRenderer.View view=PixelRenderer.fit(w,h,pixels.w,pixels.h);
        int scale=Math.clamp(pixels.guiText.getInteger("Scale"),-1,4);
        int sourceX=Math.floorDiv((localX-view.x())*pixels.w,view.width())-pixels.guiText.getInteger("Left");
        int top=pixels.guiText.hasKey("Top")?pixels.guiText.getInteger("Top"):4;
        int sourceY=Math.floorDiv((localY-view.y())*pixels.h,view.height())-top;
        int cellWidth=pixels.guiText.hasKey("CellW")?pixels.guiText.getInteger("CellW"):TerminalGlyphs.width(scale);
        int cellHeight=pixels.guiText.hasKey("CellH")?pixels.guiText.getInteger("CellH"):TerminalGlyphs.height(scale);
        if((kind==0 || kind==3) &&
           (sourceX<0 || sourceY<0 || sourceX>=cellWidth*cols || sourceY>=cellHeight*rows))return false;
        int cellX=pointerCell(sourceX,cellWidth*cols,cols),cellY=pointerCell(sourceY,cellHeight*rows,rows);
        if(kind==1 && cellX==lastX && cellY==lastY)return true;
        if(kind==0)pointerWindow=window;
        lastX=cellX;
        lastY=cellY;
        RackInteractions.NET.sendToServer(new RackDisplayPointer(panel,kind,cellX,cellY,button));
        return true;
    }
    static int pointerCell(int pixel,int extent,int cells){
        return Math.clamp(Math.floorDiv(pixel*cells,extent)+1,1,cells);
    }
    @Override protected void mouseClicked(int x,int y,int button)throws java.io.IOException{
        if(button<=1 && pointer(0,x,y,button))dragButton=button;
        else super.mouseClicked(x,y,button);
    }
    @Override protected void mouseClickMove(int x,int y,int button,long elapsed){
        if(button==dragButton && dragButton>=0)pointer(1,x,y,button);
    }
    @Override protected void mouseReleased(int x,int y,int button){
        if(button==dragButton && dragButton>=0){
            pointer(2,x,y,button);
            dragButton=-1;
        }
        super.mouseReleased(x,y,button);
    }
    @Override public void handleMouseInput()throws java.io.IOException{
        super.handleMouseInput();
        int change=org.lwjgl.input.Mouse.getEventDWheel();
        if(change!=0){
            int x=org.lwjgl.input.Mouse.getEventX()*width/mc.displayWidth;
            int y=height-org.lwjgl.input.Mouse.getEventY()*height/mc.displayHeight-1;
            pointer(3,x,y,change<0?0:1);
        }
    }
    static void draw(RackVideo video,int w,int h){
        drawAt(video==null?null:video.pixels,0,0,w,h,false);
    }
    private static void drawAt(PixelDisplay p,int x,int y,int w,int h,boolean departing){
        GlStateManager.pushMatrix();
        try{
            GlStateManager.translate(x,y,0);
            drawImage(p,w,h,departing);
        }finally{GlStateManager.popMatrix();}
    }
    private static void drawImage(PixelDisplay p,int w,int h,boolean departing){
        drawRect(0,0,w,h,0xff000000);if(p==null)return;
        if(departing?PixelRenderer.drawDeparting(p,0,0,w,h):PixelRenderer.draw(p,0,0,w,h))return;
        boolean bios="BIOS".equals(p.guiText.getString("RackMode"));
        if(bios)drawRect(0,0,w,h,0xff000000|BiosSetup.BLUE);
        GlStateManager.pushMatrix();GlStateManager.scale(w/480f,h/225f,1);
        String[] lines=p.guiText.getString("RackRows").split("\n",-1);
        for(int r=0;r<lines.length;r++)for(int col=0;col<lines[r].length();col++){
            long color=bios?BiosSetup.color(lines[r],r,col):0xffffff000000L;
            int x=col*6,y=r*9;
            if(bios)drawRect(x,y,x+6,y+9,0xff000000|(int)(color&0xffffff));
            Minecraft.getMinecraft().fontRenderer.drawString(String.valueOf(lines[r].charAt(col)),x,y,(int)(color>>>24));
        }
        GlStateManager.popMatrix();
    }
    static void face(RackVideo video,EnumFacing front,int cols,int rows,double x,double y,double z){
        float oldX=OpenGlHelper.lastBrightnessX,oldY=OpenGlHelper.lastBrightnessY;
        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        // Keep world occlusion while painting the screen layers in order on one plane.
        GlStateManager.depthMask(false);
        try{
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,240,240);
            GlStateManager.color(1,1,1,1);
            GlStateManager.translate(x+.5,y+.5,z+.5);
            GlStateManager.rotate(180-front.getHorizontalAngle(),0,1,0);
            GlStateManager.translate(-(cols-1)*.5,(rows-1)*.5,-.504);
            boolean wall=cols>1 || rows>1;
            if(wall){
                GlStateManager.pushMatrix();
                GlStateManager.translate(cols*.5,rows*.5,0);
                GlStateManager.scale(-1./128,-1./128,1);
                int width=cols*128,height=rows*128;
                drawRect(0,0,width,height,0xff25282b);
                drawRect(5,5,width-5,height-5,0xff101214);
                drawRect(9,9,width-9,height-9,0xff020303);
                GlStateManager.popMatrix();
            }
            double inset=wall?9./128:2./16;
            double scale=Math.min((cols-2*inset)/480,(rows-2*inset)/270);
            GlStateManager.translate(240*scale,135*scale,0);
            GlStateManager.scale(-scale,-scale,1);
            draw(video,480,270);
        }finally{
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,oldX,oldY);
            GlStateManager.color(1,1,1,1);
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }
    }
    static final class NativeRenderer extends TileEntitySpecialRenderer<NativePanel>{
        public void render(NativePanel p,double x,double y,double z,float dt,int stage,float alpha){
            if(p.signal.pixels.guiText.hasKey("RackMode"))face(p.signal,p.getWorld().getBlockState(p.getPos()).getValue(FacingHardwareBlock.FACING),1,1,x,y,z);
        }
    }
}
