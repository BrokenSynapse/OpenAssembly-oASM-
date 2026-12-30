package dev.industrialoc;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.client.event.*;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.*;
@Mod.EventBusSubscriber(modid="industrialoc",bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent public static void setup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event){
        event.enqueueWork(()->{
            if(com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread())
                GameCompute.renderer=String.valueOf(org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER));
        });
        event.enqueueWork(()->MenuScreens.<ComputerMenus,MachineScreen>register(ComputerMenus.TYPE,(menu,inventory,title)->screen(menu)));
    }
    static MachineScreen screen(ComputerMenus m){
        if(m instanceof RackMenu menu)return new RackScreen(menu);
        if(m instanceof DiscMenu menu)return new DiscScreen(menu);
        if(m instanceof MonitorMenu menu)return new MonitorDiagnostics(menu);
        if(m instanceof HardwareMenu menu)return new HardwareScreen(menu);
        return new NativeClient.Screen((NativeMenu)m);
    }
    @SuppressWarnings("unchecked")
    static <T extends BlockEntity> void render(EntityRenderersEvent.RegisterRenderers e,Class<T> type,BlockEntityRenderer<T> renderer){
        e.registerBlockEntityRenderer((BlockEntityType<T>)ForgeContent.types.get(type),ctx->renderer);
    }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){
        render(e,RackTile.class,new RackRenderer());
        render(e,PanelIO.Port.class,new ControlRenderer<>());
        render(e,GaugeDisplay.Port.class,new ControlRenderer<>());
        if(IndustrialOC.HAS_OC)render(e,IndustrialMonitor.class,new IndustrialClient.MonitorRenderer());
        else render(e,NativePanel.class,new RackDisplayScreen.NativeRenderer());
        e.registerEntityRenderer(ForgeContent.seat,NoopRenderer::new);
    }
    @SubscribeEvent public static void register(ModelEvent.RegisterAdditional e){DiscPresentation.register(e);}
    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult e){OutletView.bake(e);DiscPresentation.bake(e);}
}
