package dev.industrialoc;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.lwjgl.opengl.GL11;

final class MonitorState {
    static boolean crt,interlaced;
    private final boolean oldInterlaced=interlaced;
    private final boolean oldCrt=crt,cull=GL11.glIsEnabled(GL11.GL_CULL_FACE),blend=GL11.glIsEnabled(GL11.GL_BLEND);
    private final boolean depthTest=GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
    private final boolean depthWrite=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
    private final int depthFunction=GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
    private final int texture=RenderSystem.getShaderTexture(0);
    private final float[] color=RenderSystem.getShaderColor().clone();
    private final net.minecraft.client.renderer.ShaderInstance previous=RenderSystem.getShader();
    void restore(){
        crt=oldCrt;interlaced=oldInterlaced;
        RenderSystem.setShader(()->previous);
        RenderSystem.setShaderTexture(0,texture);
        RenderSystem.setShaderColor(color[0],color[1],color[2],color[3]);
        if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
        RenderSystem.depthFunc(depthFunction);
        RenderSystem.depthMask(depthWrite);
        if(depthTest)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
        if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
    }
    static double screen(Object block,Object tube){crt=block==tube;return crt?.06542969:0;}
    static void tubeTransform(){if(crt){translate(0,-.375*.5654297,.17);scale(.625,.625,.625);}}
    static double fit(double scale,int height){return crt?Math.min(.0014973958333333334,8.625/(16*Math.max(1,height))):scale;}
    static void scanout(int tex){RenderSystem.setShaderTexture(0,tex);}
    static void pushWorld(PoseStack stack){
        push(stack);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.setShaderColor(1,1,1,1);
    }
    static PoseStack pose(){return RenderSystem.getModelViewStack();}
    static void pushMatrix(){pose().pushPose();}
    static void push(PoseStack stack){pushMatrix();pose().mulPoseMatrix(stack.last().pose());RenderSystem.applyModelViewMatrix();}
    static void popMatrix(){pose().popPose();RenderSystem.applyModelViewMatrix();}
    static void translate(double x,double y,double z){pose().translate(x,y,z);RenderSystem.applyModelViewMatrix();}
    static void scale(double x,double y,double z){pose().scale((float)x,(float)y,(float)z);RenderSystem.applyModelViewMatrix();}
    static void rotate(float a,float x,float y,float z){pose().mulPose(new org.joml.Quaternionf().rotationAxis((float)Math.toRadians(a),x,y,z));RenderSystem.applyModelViewMatrix();}
    static void image(int x,int y,float u,float v,int sw,int sh,int w,int h,float tw,float th){
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        var t=Tesselator.getInstance();var b=t.getBuilder();
        b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        b.vertex(x,y+h,0).uv(u/tw,(v+sh)/th).endVertex();
        b.vertex(x+w,y+h,0).uv((u+sw)/tw,(v+sh)/th).endVertex();
        b.vertex(x+w,y,0).uv((u+sw)/tw,v/th).endVertex();
        b.vertex(x,y,0).uv(u/tw,v/th).endVertex();
        t.end();
    }
    static void panel(int x,int y,int right,int bottom,int color){
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var t=Tesselator.getInstance();var b=t.getBuilder();
        b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        b.vertex(x,bottom,0).color(color).endVertex();
        b.vertex(right,bottom,0).color(color).endVertex();
        b.vertex(right,y,0).color(color).endVertex();
        b.vertex(x,y,0).color(color).endVertex();
        t.end();
    }
    private static final net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers =
        net.minecraft.client.renderer.MultiBufferSource.immediate(new BufferBuilder(4096));
    static void queueText(String s,int x,int y,int color){
        Minecraft.getInstance().font.drawInBatch(s,x,y,color,false,new org.joml.Matrix4f(),buffers,net.minecraft.client.gui.Font.DisplayMode.NORMAL,0,15728880);
    }
    static void flushText(){
        // Font render types can disable depth testing when their batch ends.
        var state=new MonitorState();
        try { buffers.endBatch(); }
        finally { state.restore(); }
    }
    static void text(String s,int x,int y,int color){
        queueText(s,x,y,color);
        flushText();
    }
}
