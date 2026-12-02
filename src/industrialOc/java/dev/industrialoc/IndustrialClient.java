package dev.industrialoc;

import li.cil.oc.api.internal.TextBuffer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

@net.minecraftforge.fml.relauncher.SideOnly(Side.CLIENT)
public final class IndustrialClient {
    static IndustrialScreenBuffer guiBuffer;
    private static int panelWidth,panelHeight;
    @SubscribeEvent(priority=net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
    public static void beforeScreen(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Pre event){
        if(!(event.getGui() instanceof li.cil.oc.client.gui.Screen))return;
        li.cil.oc.client.gui.Screen gui=(li.cil.oc.client.gui.Screen)event.getGui();
        if(!(gui.buffer() instanceof IndustrialScreenBuffer))return;
        guiBuffer=(IndustrialScreenBuffer)gui.buffer();
        int w=guiBuffer.renderWidth(),h=guiBuffer.renderHeight();
        if(w!=panelWidth || h!=panelHeight){
            gui.guiSizeChanged_$eq(true);
            panelWidth=w;panelHeight=h;
        }
    }
    @SubscribeEvent
    public static void afterScreen(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Post event){
        guiBuffer=null;
    }
    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(RackTile.class,new RackRenderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(PanelIO.Port.class,new ControlRenderer<>());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(GaugeDisplay.Port.class,new ControlRenderer<>());
        for (net.minecraft.block.Block block : new net.minecraft.block.Block[]{IndustrialOC.REDSTONE_IO,IndustrialOC.CONTROL_PANEL,
                IndustrialOC.WIDE_CONTROL_PANEL,IndustrialOC.CONTROL_CONSOLE,IndustrialOC.WIDE_CONTROL_CONSOLE,
                IndustrialOC.SLIDER_PANEL,IndustrialOC.SWITCH_PANEL,IndustrialOC.SLIDER_CONSOLE,IndustrialOC.SWITCH_CONSOLE,
                IndustrialOC.ANALOG_GAUGE,IndustrialOC.BAR_GAUGE}) {
            Item item=Item.getItemFromBlock(block);
            ModelLoader.setCustomModelResourceLocation(item,0,new ModelResourceLocation(item.getRegistryName(),"inventory"));
        }
        for (Item item : new Item[]{Item.getItemFromBlock(IndustrialOC.SIR),Item.getItemFromBlock(IndustrialOC.RACK),ServerRack.ONE,ServerRack.TWO,ServerRack.FOUR,ServerRack.SWITCH,ServerRack.PATCH,ServerRack.VGA,ServerRack.PERIPHERAL,Item.getItemFromBlock(IndustrialOC.FLOPPY),IndustrialOC.Z11,IndustrialOC.PSY,IndustrialOC.RACK_BOARD,IndustrialOC.BITMAX,IndustrialOC.TIMAX,IndustrialOC.BUFFERED,IndustrialOC.S370, IndustrialOC.BOARD, IndustrialOC.BLANK_DISC, IndustrialOC.CERBERUS_CD, IndustrialOC.BENCHMARK_CD, IndustrialOC.STITCH_CD, IndustrialOC.PYTHON_CD, IndustrialOC.BURMESE_CD, IndustrialOC.DEVKIT_CD, IndustrialOC.BD_DISC, IndustrialOC.INSTALL_CD, IndustrialOC.LUA_CD, IndustrialOC.SELENE_CD, IndustrialOC.LEGACY_OPENOS_CD, IndustrialOC.EEPROM, IndustrialOC.BUS, IndustrialOC.RAM,
                IndustrialOC.RAM_PLUS, IndustrialOC.DRIVE, IndustrialOC.BROWN32, IndustrialOC.VELOCIREX, IndustrialOC.SIMTONGUE, IndustrialOC.GPU, IndustrialOC.GPU_8800, IndustrialOC.TITAN, IndustrialOC.QUINTO, IndustrialOC.TITAN_S, IndustrialOC.TORR, IndustrialOC.VM_MEMORY,
                Item.getItemFromBlock(IndustrialOC.CABLE),Item.getItemFromBlock(IndustrialOC.SPEAKER),Item.getItemFromBlock(IndustrialOC.ADAPTER), Item.getItemFromBlock(IndustrialOC.CASE), Item.getItemFromBlock(IndustrialOC.GPU_SERVER),
                Item.getItemFromBlock(IndustrialOC.CDROM), Item.getItemFromBlock(IndustrialOC.MONITOR)}) {
            ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
        }
        ClientRegistry.bindTileEntitySpecialRenderer(IndustrialMonitor.class, new MonitorRenderer());
    }

    @SubscribeEvent
    public static void tooltip(net.minecraftforge.event.entity.player.ItemTooltipEvent event) {
        net.minecraft.util.ResourceLocation id = event.getItemStack().getItem().getRegistryName();
        if (id == null || !IndustrialOC.ID.equals(id.getResourceDomain())) return;
        if (event.getItemStack().getItem() instanceof BootDrive) {
            net.minecraft.nbt.NBTTagCompound data = event.getItemStack().getSubCompound("oc:data");
            if (data != null) {
                String label = data.getString(HardwareDrivers.DRIVE_LABEL);
                if (!label.isEmpty()) event.getToolTip().add(label);
                String address = data.getCompoundTag("node").getString("address");
                if (!address.isEmpty()) {
                    event.getToolTip().add(net.minecraft.client.resources.I18n.format("industrialoc.drive.address", address));
                } else if (data.hasUniqueId("IndustrialDrive")) {
                    event.getToolTip().add(net.minecraft.client.resources.I18n.format("industrialoc.drive.storage",
                            data.getUniqueId("IndustrialDrive")));
                }
                net.minecraft.nbt.NBTTagCompound fs = data.getCompoundTag("fs");
                if (fs.hasKey("capacity.used", 99))
                    event.getToolTip().add(net.minecraft.client.resources.I18n.format("industrialoc.drive.used",
                            fs.getLong("capacity.used"), HardwareDrivers.DRIVE_SIZE));
            }
        }
        String key = "industrialoc.details." + id.getResourcePath();
        if (!net.minecraft.client.resources.I18n.hasKey(key)) return;
        if (net.minecraft.client.gui.GuiScreen.isCtrlKeyDown()) {
            event.getToolTip().addAll(net.minecraft.client.Minecraft.getMinecraft().fontRenderer
                    .listFormattedStringToWidth(net.minecraft.client.resources.I18n.format(key), 220));
        } else {
            event.getToolTip().add(net.minecraft.client.resources.I18n.format("oc:tooltip.TooLong", "LCONTROL"));
        }
    }

    @SubscribeEvent
    public static void pasteOnT4(net.minecraftforge.client.event.GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (!(event.getGui() instanceof li.cil.oc.client.gui.Screen)) return;
        li.cil.oc.client.gui.Screen gui=(li.cil.oc.client.gui.Screen)event.getGui();
        if (!(gui.buffer() instanceof IndustrialScreenBuffer) || !gui.hasKeyboard()
                || org.lwjgl.input.Keyboard.getEventKey()!=org.lwjgl.input.Keyboard.KEY_V
                || !net.minecraft.client.gui.GuiScreen.isCtrlKeyDown()
                || !net.minecraft.client.gui.GuiScreen.isShiftKeyDown()) return;
        event.setCanceled(true);
        if (org.lwjgl.input.Keyboard.getEventKeyState() && !org.lwjgl.input.Keyboard.isRepeatEvent())
            gui.buffer().clipboard(net.minecraft.client.gui.GuiScreen.getClipboardString(),null);
    }

    static void openMonitor(IndustrialMonitor monitor) {
        TextBuffer buffer = monitor.screen();
        if (buffer == null) return;
        try {
            Class<?> screen = Class.forName("li.cil.oc.client.gui.Screen");
            scala.Function0<Object> keyboard = new scala.runtime.AbstractFunction0<Object>() {
                public Object apply() { return monitor.hasKeyboard(); }
            };
            scala.Function0<Object> power = new scala.runtime.AbstractFunction0<Object>() {
                public Object apply() { return buffer.isRenderingEnabled(); }
            };
            net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen((net.minecraft.client.gui.GuiScreen)
                    screen.getConstructor(TextBuffer.class, boolean.class, scala.Function0.class, scala.Function0.class)
                            .newInstance(buffer, true, keyboard, power));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to open the OpenComputers monitor GUI", e);
        }
    }

    static boolean drawConsoleText(IndustrialScreenBuffer buffer,int scale) {
        if (!buffer.isRenderingEnabled()) return false;
        int columns=buffer.getViewportWidth()/scale, rows=buffer.getViewportHeight()/scale;
        if (columns<1 || rows<1) return false;
        li.cil.oc.client.renderer.font.TextureFontRenderer font=
                li.cil.oc.client.renderer.TextBufferRenderCache$.MODULE$.renderer();
        GlStateManager.pushMatrix();
        try {
            GlStateManager.scale(scale,scale,1);
            font.drawBuffer(buffer.data(),columns,rows);
            return true;
        } finally { GlStateManager.popMatrix(); }
    }

    private static final class MonitorRenderer extends TileEntitySpecialRenderer<IndustrialMonitor> {
        @Override
        public void render(IndustrialMonitor tile, double x, double y, double z, float partial, int damage, float alpha) {
            if (!tile.isOrigin()) return;
            if(tile.rackVideo.pixels.guiText.hasKey("RackMode")){
                RackDisplayScreen.face(tile.rackVideo,tile.front(),tile.columns,tile.rows,x,y,z);return;
            }
            TextBuffer screen = tile.screen();
            if (screen == null || screen.renderWidth() <= 0 || screen.renderHeight() <= 0) return;
            // The single-block texture has a two-texel rim. The assembled bezel uses nine pixels per side.
            double inset = tile.columns==1 && tile.rows==1 ? 2.0/16 : 9.0/128;
            double scale = Math.min((tile.columns - 2*inset) / screen.renderWidth(),
                    (tile.rows - 2*inset) / screen.renderHeight());
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
                GlStateManager.rotate(180 - tile.front().getHorizontalAngle(), 0, 1, 0);
                GlStateManager.translate(-(tile.columns - 1) * 0.5, (tile.rows - 1) * 0.5, 0);
                GlStateManager.disableLighting();
                GlStateManager.disableCull();
                if (tile.columns > 1 || tile.rows > 1) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(tile.columns * 0.5, tile.rows * 0.5, -0.501);
                    GlStateManager.scale(-1.0 / 128, -1.0 / 128, 1);
                    int w = tile.columns * 128, h = tile.rows * 128;
                    net.minecraft.client.gui.Gui.drawRect(0, 0, w, h, 0xff25282b);
                    net.minecraft.client.gui.Gui.drawRect(5, 5, w-5, h-5, 0xff101214);
                    net.minecraft.client.gui.Gui.drawRect(9, 9, w-9, h-9, 0xff020303);
                    GlStateManager.popMatrix();
                }
                if (!screen.isRenderingEnabled()) return;
                GlStateManager.color(1, 1, 1, 1);
                GlStateManager.translate(scale * screen.renderWidth() / 2,
                        scale * screen.renderHeight() / 2, -0.502);
                GlStateManager.scale(-scale, -scale, 1);
                float previousLightX = OpenGlHelper.lastBrightnessX;
                float previousLightY = OpenGlHelper.lastBrightnessY;
                try {
                    OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                    GlStateManager.enableBlend();
                    GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
                    screen.renderText();
                } finally {
                    GlStateManager.disableBlend();
                    OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, previousLightX, previousLightY);
                }
            } finally {
                GlStateManager.enableCull();
                GlStateManager.enableLighting();
                GlStateManager.popMatrix();
            }
        }
    }
}

