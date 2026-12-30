package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import li.cil.oc.api.internal.TextBuffer;
import li.cil.oc.client.gui.Screen;
import li.cil.oc.client.renderer.TextBufferRenderCache$;
import li.cil.oc.client.renderer.font.TextureFontRenderer;

import scala.Function0;
import scala.runtime.AbstractFunction0;

@OnlyIn(Dist.CLIENT)
public final class IndustrialClient {
   static IndustrialScreenBuffer guiBuffer;
   private static int panelWidth;
   private static int panelHeight;

   @SubscribeEvent
   public static void hardwareTooltip(ItemTooltipEvent event) {
      var lines=new java.util.ArrayList<String>();HardwareItems.appendSpecs(event.getItemStack(),lines);lines.forEach(t->event.getToolTip().add(net.minecraft.network.chat.Component.literal(t)));
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public static void beforeScreen(net.minecraftforge.client.event.ScreenEvent.Render.Pre event) {
      if (event.getScreen() instanceof Screen) {
         Screen gui = (Screen)event.getScreen();
         if (gui.buffer() instanceof IndustrialScreenBuffer) {
            guiBuffer = (IndustrialScreenBuffer)gui.buffer();
            int w = guiBuffer.renderWidth();
            int h = guiBuffer.renderHeight();
            if (w != panelWidth || h != panelHeight) {
               gui.resize(Minecraft.getInstance(),gui.width,gui.height);
               panelWidth = w;
               panelHeight = h;
            }
         }
      }
   }

   @SubscribeEvent
   public static void afterScreen(net.minecraftforge.client.event.ScreenEvent.Render.Post event) {
      guiBuffer = null;
   }

   @SubscribeEvent
   public static void tooltip(ItemTooltipEvent event) {
      ResourceLocation id = ForgeContent.key(event.getItemStack().getItem());
      if (id != null && "industrialoc".equals(id.getNamespace())) {
         if (event.getItemStack().getItem() instanceof BootDrive) {
            CompoundTag data = event.getItemStack().getTagElement("oc:data");
            if (data != null) {
               String label = data.getString("oc:fs.label");
               if (!label.isEmpty()) {
                  event.getToolTip().add(net.minecraft.network.chat.Component.literal(label));
               }

               String address = data.getCompound("node").getString("address");
               if (!address.isEmpty()) {
                  event.getToolTip().add(net.minecraft.network.chat.Component.literal(I18n.get("industrialoc.drive.address", new Object[]{address})));
               } else if (data.hasUUID("IndustrialDrive")) {
                  event.getToolTip().add(net.minecraft.network.chat.Component.literal(I18n.get("industrialoc.drive.storage", new Object[]{data.getUUID("IndustrialDrive")})));
               }

               CompoundTag fs = data.getCompound("fs");
               if (fs.contains("capacity.used", 99)) {
                  event.getToolTip().add(net.minecraft.network.chat.Component.literal(I18n.get("industrialoc.drive.used", new Object[]{fs.getLong("capacity.used"), 16777216L})));
               }
            }
         }

         String key = "industrialoc.details." + id.getPath();
         if (I18n.exists(key)) {
            if (net.minecraft.client.gui.screens.Screen.hasControlDown()) {
               event.getToolTip().add(net.minecraft.network.chat.Component.translatable(key));
            } else {
               event.getToolTip().add(net.minecraft.network.chat.Component.literal(I18n.get("oc:tooltip.TooLong", new Object[]{"LCONTROL"})));
            }
         }
      }
   }

   @SubscribeEvent
   public static void pasteOnT4(net.minecraftforge.client.event.ScreenEvent.KeyPressed.Pre event) {
      if (event.getScreen() instanceof Screen) {
         Screen gui = (Screen)event.getScreen();
         if (gui.buffer() instanceof IndustrialScreenBuffer
            && gui.hasKeyboard()
            && event.getKeyCode()==86
            && net.minecraft.client.gui.screens.Screen.hasControlDown()
            && net.minecraft.client.gui.screens.Screen.hasShiftDown()) {
            event.setCanceled(true);
             {
               gui.buffer().clipboard(Minecraft.getInstance().keyboardHandler.getClipboard(), null);
            }
         }
      }
   }

   static void openMonitor(final IndustrialMonitor monitor) {
      final TextBuffer buffer = monitor.screen();
      if (buffer != null) {
         try {
            Class<?> screen = Class.forName("li.cil.oc.client.gui.Screen");
            Function0<Object> keyboard = new AbstractFunction0<Object>() {
               public Object apply() {
                  return monitor.hasKeyboard();
               }
            };
            Function0<Object> power = new AbstractFunction0<Object>() {
               public Object apply() {
                  return buffer.isRenderingEnabled();
               }
            };
            Minecraft.getInstance()
               .setScreen(
                  (Screen)screen.getConstructor(TextBuffer.class, boolean.class, Function0.class, Function0.class)
                     .newInstance(buffer, true, keyboard, power)
               );
         } catch (ReflectiveOperationException var5) {
            throw new IllegalStateException("Unable to open the OpenComputers monitor GUI", var5);
         }
      }
   }

   static boolean drawConsoleText(IndustrialScreenBuffer buffer, int scale) {
      if (!buffer.isRenderingEnabled()) {
         return false;
      } else {
         int columns = buffer.getViewportWidth() / scale;
         int rows = buffer.getViewportHeight() / scale;
         if (columns >= 1 && rows >= 1) {
            TextureFontRenderer font = TextBufferRenderCache$.MODULE$.renderer();
            MonitorState.pushMatrix();

            boolean var5;
            try {
               MonitorState.scale(scale, scale, 1.0F);
               var out=Minecraft.getInstance().renderBuffers().bufferSource();font.drawBuffer(new com.mojang.blaze3d.vertex.PoseStack(),out,buffer.data(), columns, rows);out.endBatch();
               var5 = true;
            } finally {
               MonitorState.popMatrix();
            }

            return var5;
         } else {
            return false;
         }
      }
   }

   static final class MonitorRenderer implements BlockEntityRenderer<IndustrialMonitor> {
      @Override public void render(IndustrialMonitor block,float partial,com.mojang.blaze3d.vertex.PoseStack matrices, net.minecraft.client.renderer.MultiBufferSource source,int light,int overlay){
         if (block.isRemoved() || !block.getBlockState().hasProperty(FacingHardwareBlock.FACING)) return;
         var state=new MonitorState();MonitorState.pushWorld(matrices);
         try{render(block,0,0,0,partial,-1,1);}
         finally{MonitorState.popMatrix();state.restore();}
      }

      private void oasm$render(IndustrialMonitor tile, double x, double y, double z, float partial, int damage, float alpha) {
         y = MonitorState.screen(tile.getBlockState().getBlock(), IndustrialOC.CRT) + y;
         if (tile.isOrigin()) {
            if (tile.rackVideo.pixels.guiText.contains("RackMode")) {
               RackDisplayScreen.face(tile.rackVideo, tile.front(), tile.columns, tile.rows, x, y, z);
            } else {
               TextBuffer screen = tile.screen();
               if (screen != null && screen.renderWidth() > 0 && screen.renderHeight() > 0) {
                  double inset = tile.columns == 1 && tile.rows == 1 ? 0.125 : 0.0703125;
                  double scale = Math.min((tile.columns - 2.0 * inset) / screen.renderWidth(), (tile.rows - 2.0 * inset) / screen.renderHeight());
                  MonitorState.pushMatrix();

                  try {
                     MonitorState.translate(x + 0.5, y + 0.5, z + 0.5);
                     MonitorState.rotate(180.0F - tile.front().toYRot(), 0.0F, 1.0F, 0.0F);
                     MonitorState.tubeTransform();
                     MonitorState.translate(-(tile.columns - 1) * 0.5, (tile.rows - 1) * 0.5, 0.0);
                     
                     com.mojang.blaze3d.systems.RenderSystem.disableCull();
                     if (tile.columns > 1 || tile.rows > 1) {
                        MonitorState.pushMatrix();
                        MonitorState.translate(tile.columns * 0.5, tile.rows * 0.5, -0.501);
                        MonitorState.scale(-0.0078125, -0.0078125, 1.0);
                        int w = tile.columns * 128;
                        int h = tile.rows * 128;
                        MonitorState.panel(0, 0, w, h, -14342101);
                        MonitorState.panel(5, 5, w - 5, h - 5, -15724012);
                        MonitorState.panel(9, 9, w - 9, h - 9, -16645373);
                        MonitorState.popMatrix();
                     }

                     if (screen.isRenderingEnabled()) {
                        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                        MonitorState.translate(scale * screen.renderWidth() / 2.0, scale * screen.renderHeight() / 2.0, -0.502);
                        MonitorState.scale(-scale, -scale, 1.0);

                        try {
                           float var10001 = 240.0F;
                           float var10002 = 240.0F;
                           com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                           com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
                           screen.renderText(new com.mojang.blaze3d.vertex.PoseStack());
                           return;
                        } finally {
                           com.mojang.blaze3d.systems.RenderSystem.disableBlend();
                        }
                     }
                  } finally {
                     com.mojang.blaze3d.systems.RenderSystem.enableCull();
                     
                     MonitorState.popMatrix();
                  }
               }
            }
         }
      }

      public void render(IndustrialMonitor var1, double var2, double var4, double var6, float var8, int var9, float var10) {
         MonitorState var11 = new MonitorState();

         try {
            this.oasm$render(var1, var2, var4, var6, var8, var9, var10);
         } finally {
            var11.restore();
         }
      }
   }
}
