package dev.industrialoc;

import li.cil.oc.api.internal.TextBuffer;
import li.cil.oc.client.gui.Screen;
import li.cil.oc.client.renderer.TextBufferRenderCache.;
import li.cil.oc.client.renderer.font.TextureFontRenderer;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Pre;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import scala.Function0;
import scala.runtime.AbstractFunction0;

@SideOnly(Side.CLIENT)
public final class IndustrialClient {
   static IndustrialScreenBuffer guiBuffer;
   private static int panelWidth;
   private static int panelHeight;

   @SubscribeEvent
   public static void hardwareTooltip(ItemTooltipEvent event) {
      HardwareItems.appendSpecs(event.getItemStack(), event.getToolTip());
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public static void beforeScreen(Pre event) {
      if (event.getGui() instanceof Screen) {
         Screen gui = (Screen)event.getGui();
         if (gui.buffer() instanceof IndustrialScreenBuffer) {
            guiBuffer = (IndustrialScreenBuffer)gui.buffer();
            int w = guiBuffer.renderWidth();
            int h = guiBuffer.renderHeight();
            if (w != panelWidth || h != panelHeight) {
               gui.guiSizeChanged_$eq(true);
               panelWidth = w;
               panelHeight = h;
            }
         }
      }
   }

   @SubscribeEvent
   public static void afterScreen(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Post event) {
      guiBuffer = null;
   }

   @SubscribeEvent
   public static void models(ModelRegistryEvent event) {
      OutletView.models();
      ClientRegistry.bindTileEntitySpecialRenderer(RackTile.class, new RackRenderer());
      ClientRegistry.bindTileEntitySpecialRenderer(PanelIO.Port.class, new ControlRenderer());
      ClientRegistry.bindTileEntitySpecialRenderer(GaugeDisplay.Port.class, new ControlRenderer());

      for (Block block : new Block[]{
         IndustrialOC.REDSTONE_IO,
         IndustrialOC.CONTROL_PANEL,
         IndustrialOC.WIDE_CONTROL_PANEL,
         IndustrialOC.CONTROL_CONSOLE,
         IndustrialOC.WIDE_CONTROL_CONSOLE,
         IndustrialOC.SLIDER_PANEL,
         IndustrialOC.SWITCH_PANEL,
         IndustrialOC.SLIDER_CONSOLE,
         IndustrialOC.SWITCH_CONSOLE,
         IndustrialOC.ANALOG_GAUGE,
         IndustrialOC.BAR_GAUGE
      }) {
         Item item = Item.func_150898_a(block);
         ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
      }

      Item[] var10000 = new Item[]{
         Item.func_150898_a(IndustrialOC.SIR),
         Item.func_150898_a(IndustrialOC.RACK),
         ServerRack.ONE,
         ServerRack.TWO,
         ServerRack.FOUR,
         ServerRack.SWITCH,
         ServerRack.PATCH,
         ServerRack.VGA,
         ServerRack.PERIPHERAL,
         Item.func_150898_a(IndustrialOC.FLOPPY),
         IndustrialOC.BLANK_DISC,
         IndustrialOC.CERBERUS_CD,
         IndustrialOC.BENCHMARK_CD,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         IndustrialOC.RW_DISC
      };
      var10000[31] = IndustrialOC.TEN_CD;
      var10000[13] = IndustrialOC.STITCH_CD;
      var10000[14] = IndustrialOC.PYTHON_CD;
      var10000[15] = IndustrialOC.BURMESE_CD;
      var10000[16] = IndustrialOC.DEVKIT_CD;
      var10000[17] = IndustrialOC.BD_DISC;
      var10000[18] = IndustrialOC.INSTALL_CD;
      var10000[19] = IndustrialOC.LUA_CD;
      var10000[20] = IndustrialOC.SELENE_CD;
      var10000[21] = IndustrialOC.LEGACY_OPENOS_CD;
      var10000[22] = IndustrialOC.VM_MEMORY;
      var10000[23] = Item.func_150898_a(IndustrialOC.CABLE);
      var10000[24] = Item.func_150898_a(IndustrialOC.SPEAKER);
      var10000[25] = Item.func_150898_a(IndustrialOC.ADAPTER);
      var10000[26] = Item.func_150898_a(IndustrialOC.CASE);
      var10000[27] = Item.func_150898_a(IndustrialOC.GPU_SERVER);
      var10000[28] = Item.func_150898_a(IndustrialOC.CDROM);
      var10000[29] = Item.func_150898_a(IndustrialOC.MONITOR);
      var10000[30] = Item.func_150898_a(IndustrialOC.CRT);
      Item[] var6 = var10000;
      int var8 = var6.length;

      for (int var10 = 0; var10 < var8; var10++) {
         Item item = var6[var10];
         ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
      }

      for (Item item : HardwareItems.items()) {
         ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
      }

      ClientRegistry.bindTileEntitySpecialRenderer(IndustrialMonitor.class, new IndustrialClient.MonitorRenderer());
   }

   @SubscribeEvent
   public static void tooltip(ItemTooltipEvent event) {
      ResourceLocation id = event.getItemStack().func_77973_b().getRegistryName();
      if (id != null && "industrialoc".equals(id.func_110624_b())) {
         if (event.getItemStack().func_77973_b() instanceof BootDrive) {
            NBTTagCompound data = event.getItemStack().func_179543_a("oc:data");
            if (data != null) {
               String label = data.func_74779_i("oc:fs.label");
               if (!label.isEmpty()) {
                  event.getToolTip().add(label);
               }

               String address = data.func_74775_l("node").func_74779_i("address");
               if (!address.isEmpty()) {
                  event.getToolTip().add(I18n.func_135052_a("industrialoc.drive.address", new Object[]{address}));
               } else if (data.func_186855_b("IndustrialDrive")) {
                  event.getToolTip().add(I18n.func_135052_a("industrialoc.drive.storage", new Object[]{data.func_186857_a("IndustrialDrive")}));
               }

               NBTTagCompound fs = data.func_74775_l("fs");
               if (fs.func_150297_b("capacity.used", 99)) {
                  event.getToolTip().add(I18n.func_135052_a("industrialoc.drive.used", new Object[]{fs.func_74763_f("capacity.used"), 16777216L}));
               }
            }
         }

         String key = "industrialoc.details." + id.func_110623_a();
         if (I18n.func_188566_a(key)) {
            if (GuiScreen.func_146271_m()) {
               event.getToolTip().addAll(Minecraft.func_71410_x().field_71466_p.func_78271_c(I18n.func_135052_a(key, new Object[0]), 220));
            } else {
               event.getToolTip().add(I18n.func_135052_a("oc:tooltip.TooLong", new Object[]{"LCONTROL"}));
            }
         }
      }
   }

   @SubscribeEvent
   public static void pasteOnT4(net.minecraftforge.client.event.GuiScreenEvent.KeyboardInputEvent.Pre event) {
      if (event.getGui() instanceof Screen) {
         Screen gui = (Screen)event.getGui();
         if (gui.buffer() instanceof IndustrialScreenBuffer
            && gui.hasKeyboard()
            && Keyboard.getEventKey() == 47
            && GuiScreen.func_146271_m()
            && GuiScreen.func_146272_n()) {
            event.setCanceled(true);
            if (Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent()) {
               gui.buffer().clipboard(GuiScreen.func_146277_j(), null);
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
            Minecraft.func_71410_x()
               .func_147108_a(
                  (GuiScreen)screen.getConstructor(TextBuffer.class, boolean.class, Function0.class, Function0.class)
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
            TextureFontRenderer font = .MODULE$.renderer();
            GlStateManager.func_179094_E();

            boolean var5;
            try {
               GlStateManager.func_179152_a(scale, scale, 1.0F);
               font.drawBuffer(buffer.data(), columns, rows);
               var5 = true;
            } finally {
               GlStateManager.func_179121_F();
            }

            return var5;
         } else {
            return false;
         }
      }
   }

   private static final class MonitorRenderer extends TileEntitySpecialRenderer<IndustrialMonitor> {
      private void oasm$render(IndustrialMonitor tile, double x, double y, double z, float partial, int damage, float alpha) {
         y = MonitorState.screen(tile.func_145838_q(), IndustrialOC.CRT) + y;
         if (tile.isOrigin()) {
            if (tile.rackVideo.pixels.guiText.func_74764_b("RackMode")) {
               RackDisplayScreen.face(tile.rackVideo, tile.front(), tile.columns, tile.rows, x, y, z);
            } else {
               TextBuffer screen = tile.screen();
               if (screen != null && screen.renderWidth() > 0 && screen.renderHeight() > 0) {
                  double inset = tile.columns == 1 && tile.rows == 1 ? 0.125 : 0.0703125;
                  double scale = Math.min((tile.columns - 2.0 * inset) / screen.renderWidth(), (tile.rows - 2.0 * inset) / screen.renderHeight());
                  GlStateManager.func_179094_E();

                  try {
                     GlStateManager.func_179137_b(x + 0.5, y + 0.5, z + 0.5);
                     GlStateManager.func_179114_b(180.0F - tile.front().func_185119_l(), 0.0F, 1.0F, 0.0F);
                     MonitorState.tubeTransform();
                     GlStateManager.func_179137_b(-(tile.columns - 1) * 0.5, (tile.rows - 1) * 0.5, 0.0);
                     GlStateManager.func_179140_f();
                     GlStateManager.func_179129_p();
                     if (tile.columns > 1 || tile.rows > 1) {
                        GlStateManager.func_179094_E();
                        GlStateManager.func_179137_b(tile.columns * 0.5, tile.rows * 0.5, -0.501);
                        GlStateManager.func_179139_a(-0.0078125, -0.0078125, 1.0);
                        int w = tile.columns * 128;
                        int h = tile.rows * 128;
                        MonitorState.panel(0, 0, w, h, -14342101);
                        MonitorState.panel(5, 5, w - 5, h - 5, -15724012);
                        MonitorState.panel(9, 9, w - 9, h - 9, -16645373);
                        GlStateManager.func_179121_F();
                     }

                     if (screen.isRenderingEnabled()) {
                        GlStateManager.func_179131_c(1.0F, 1.0F, 1.0F, 1.0F);
                        GlStateManager.func_179137_b(scale * screen.renderWidth() / 2.0, scale * screen.renderHeight() / 2.0, -0.502);
                        GlStateManager.func_179139_a(-scale, -scale, 1.0);
                        float previousLightX = OpenGlHelper.lastBrightnessX;
                        float previousLightY = OpenGlHelper.lastBrightnessY;

                        try {
                           float var10001 = 240.0F;
                           float var10002 = 240.0F;
                           GlStateManager.func_179147_l();
                           GlStateManager.func_179120_a(770, 771, 1, 0);
                           screen.renderText();
                           return;
                        } finally {
                           GlStateManager.func_179084_k();
                        }
                     }
                  } finally {
                     GlStateManager.func_179089_o();
                     GlStateManager.func_179145_e();
                     GlStateManager.func_179121_F();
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
