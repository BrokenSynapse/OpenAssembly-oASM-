package dev.industrialoc;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.ResourceLocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class HardwareScreen extends GuiContainer {
    private static final ResourceLocation SLOT = new ResourceLocation("opencomputers", "textures/gui/slot.png");
    private final HardwareMenu menu;

    HardwareScreen(HardwareMenu menu) {
        super(menu);
        this.menu = menu;
        xSize = 176;
        ySize = 166;
    }

    @Override
    public void initGui() {
        super.initGui();
        if (menu.computer()) {
            buttonList.add(new GuiButton(1, guiLeft + 6, guiTop + 54, 63, 16, "Clear CMOS"));
            buttonList.add(new GuiButton(0, guiLeft + 46, guiTop + 34, 20, 18, "I"));
        }
    }

    @Override protected void actionPerformed(GuiButton button) { mc.playerController.sendEnchantPacket(menu.windowId, button.id); }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        for (GuiButton button : buttonList) {
            if(button.id!=0)continue;
            button.enabled = menu.tier() > 0;
            button.displayString = menu.status() > 0 ? "\u00a7aI" : "O";
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        renderHoveredToolTip(mouseX, mouseY);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int x, int y) {
        String title = menu.computer() ? (menu.tier() == 0 ? "Case" : (menu.getSlot(0).getStack().getItem()==IndustrialOC.S370?"Socket Z":menu.getSlot(0).getStack().getItem()==IndustrialOC.BOARD?"Socket S2":"Server T" + menu.tier())) : "GPU Server";
        fontRenderer.drawString(title, 8, 8, 0x404040);
        fontRenderer.drawString(net.minecraft.client.resources.I18n.format("container.inventory"), 8, 73, 0x404040);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GlStateManager.color(1, 1, 1, 1);
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, 0xff373737);
        drawRect(guiLeft + 1, guiTop + 1, guiLeft + xSize - 2, guiTop + ySize - 2, 0xffffffff);
        drawRect(guiLeft + 3, guiTop + 3, guiLeft + xSize - 3, guiTop + ySize - 3, 0xffc6c6c6);
        GlStateManager.color(1, 1, 1, 1);
        if (menu.computer() && menu.tier() > 0) {
            mc.getTextureManager().bindTexture(new ResourceLocation("opencomputers", "textures/gui/server.png"));
            drawTexturedModalRect(guiLeft + 71, guiTop + 4, 71, 4, 100, 78);
        }
        for (int i = 0; i < menu.slots(); i++) {
            if (!menu.enabled(i)) continue;
            int x = menu.x(i), y = menu.y(i);
            mc.getTextureManager().bindTexture(SLOT);
            slot(x, y);
            if (menu.getSlot(i).getHasStack()) continue;
            String icon = menu.computer() ? IndustrialCase.SLOTS[i] : "card";
            if (i == 0 && menu.computer()) icon = "rack_mountable";
            if (icon.equals(li.cil.oc.api.driver.item.Slot.ComponentBus)) icon = "component_bus";
            mc.getTextureManager().bindTexture(new ResourceLocation("opencomputers", "textures/icons/" + icon + ".png"));
            drawModalRectWithCustomSizedTexture(guiLeft+x, guiTop+y, 0, 0, 16, 16, 16, 16);
        }
        mc.getTextureManager().bindTexture(SLOT);
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) slot(8 + col * 18, 84 + row * 18);
        for (int col = 0; col < 9; col++) slot(8 + col * 18, 142);
    }

    private void slot(int x, int y) {
        x += guiLeft;
        y += guiTop;
        drawModalRectWithCustomSizedTexture(x - 1, y - 1, 0, 0, 18, 18, 18, 18);
    }
}
