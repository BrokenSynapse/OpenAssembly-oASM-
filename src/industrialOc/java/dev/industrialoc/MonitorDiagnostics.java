package dev.industrialoc;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraftforge.fml.relauncher.*;

@SideOnly(Side.CLIENT)
final class MonitorDiagnostics extends GuiContainer {
    private final MonitorMenu menu;
    private GuiButton next, firmware, power;
    MonitorDiagnostics(MonitorMenu menu) {
        super(menu);
        this.menu = menu;
        xSize = 244;
        ySize = 163;
    }
    @Override public void initGui() {
        super.initGui();
        buttonList.add(next = new GuiButton(MonitorMenu.NEXT, guiLeft+178, guiTop+23, 58, 18, "Next case"));
        buttonList.add(firmware = new GuiButton(MonitorMenu.FIRMWARE, guiLeft+8, guiTop+136, 138, 20, ""));
        buttonList.add(power = new GuiButton(MonitorMenu.POWER, guiLeft+150, guiTop+136, 86, 20, ""));
    }
    @Override protected void actionPerformed(GuiButton button) {
        mc.playerController.sendEnchantPacket(menu.windowId, button.id);
    }
    private String number(int field) { return Integer.toUnsignedString(menu.value(field)); }
    @Override public void drawScreen(int x, int y, float partial) {
        drawDefaultBackground();
        int count = menu.value(MonitorMenu.COUNT);
        boolean running = menu.value(MonitorMenu.RUNNING) != 0;
        next.visible = count > 1;
        firmware.enabled = count > 0 && !running;
        int mode = menu.value(MonitorMenu.MODE);
        firmware.displayString = mode == 2 ? "Firmware: WASM SMP" : mode == 1 ? "Firmware: WASM Lua" : "Firmware: OpenComputers";
        power.enabled = count > 0;
        power.displayString = running ? "Power off" : "Power on";
        super.drawScreen(x, y, partial);
    }
    @Override protected void drawGuiContainerBackgroundLayer(float partial, int x, int y) {
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff25323a);
        drawRect(guiLeft+2,guiTop+2,guiLeft+xSize-2,guiTop+ySize-2,0xff101719);
    }
    @Override protected void drawGuiContainerForegroundLayer(int x, int y) {
        fontRenderer.drawString("T4 monitor / diagnostics", 9, 9, 0x83ddd0);
        if (menu.value(MonitorMenu.COUNT) == 0) {
            fontRenderer.drawString("No accessible case on this network.", 9, 29, 0xffffff);
            return;
        }
        fontRenderer.drawString("Case  " + menu.value(MonitorMenu.X) + ", " + menu.value(MonitorMenu.Y)
                + ", " + menu.value(MonitorMenu.Z), 9, 29, 0xffffff);
        int mode = menu.value(MonitorMenu.MODE);
        fontRenderer.drawString(menu.value(MonitorMenu.RUNNING) == 0 ? "Powered down" : "Running", 9, 50, 0xffffff);
        if (mode == 2) {
            String[] labels = {"CPU A jobs issued", "CPU B jobs completed", "Shared RAM result", "Mnemosyne restores"};
            for (int i=0; i<labels.length; i++) {
                fontRenderer.drawString(labels[i], 9, 69+14*i, 0xb0c1c5);
                fontRenderer.drawString(number(MonitorMenu.ISSUED+i), 159, 69+14*i, 0xffffff);
            }
        } else if (mode == 1) {
            fontRenderer.drawString("Committed counter  " + number(MonitorMenu.COMPLETED), 9, 69, 0xb0c1c5);
            fontRenderer.drawString("Slice  " + number(MonitorMenu.ISSUED), 9, 83, 0xb0c1c5);
        }
    }
}
