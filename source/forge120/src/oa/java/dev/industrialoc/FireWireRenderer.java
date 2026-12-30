package dev.industrialoc;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class FireWireRenderer {
   static Level world;
   static double[] coords = new double[0];

   @SubscribeEvent
   public static void render(net.minecraftforge.client.event.RenderLevelStageEvent event){
      if(event.getStage()!=net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)return;
      MonitorState state=new MonitorState();
      MonitorState.pushWorld(event.getPoseStack());
      try{
        TrayRenderer.render(event.getPartialTick());
        if(world!=Minecraft.getInstance().level){world=null;coords=new double[0];return;}
        if(coords.length==0)return;
        var camera=event.getCamera().getPosition();
        MonitorState.translate(-camera.x,-camera.y,-camera.z);
        var tess=Tesselator.getInstance();
        var buf=tess.getBuilder();
        com.mojang.blaze3d.systems.RenderSystem.disableCull();
        com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
      buf.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for(int i=0;i+6<coords.length;i+=7)CableMesh.external(buf,coords,i);
        tess.end();
      }finally{
        MonitorState.popMatrix();
        state.restore();
      }
   }
}
