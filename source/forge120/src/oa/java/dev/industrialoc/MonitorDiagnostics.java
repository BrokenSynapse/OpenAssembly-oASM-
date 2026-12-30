package dev.industrialoc;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
final class MonitorDiagnostics extends MachineScreen {
   private final MonitorMenu menu;
   private Button next;
   private Button firmware;
   private Button power;

   MonitorDiagnostics(MonitorMenu menu) {
      super(menu);
      this.menu = menu;
      this.imageWidth = 244;
      this.imageHeight = 163;
   }

   public void initGui() {
      super.initGui();
      this.buttonList.add(this.next = new Button(0, this.leftPos + 178, this.topPos + 23, 58, 18, "Next case"));
      this.buttonList.add(this.firmware = new Button(1, this.leftPos + 8, this.topPos + 136, 138, 20, ""));
      this.buttonList.add(this.power = new Button(2, this.leftPos + 150, this.topPos + 136, 86, 20, ""));
   }

   protected void actionPerformed(Button button) {
      this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, button.id);
   }

   private String number(int field) {
      return Integer.toUnsignedString(this.menu.value(field));
   }

   public void drawScreen(int x, int y, float partial) {
      this.drawDefaultBackground();
      int count = this.menu.value(0);
      boolean running = this.menu.value(5) != 0;
      this.next.visible = count > 1;
      this.firmware.active = count > 0 && !running;
      int mode = this.menu.value(4);
      this.firmware.setMessage(net.minecraft.network.chat.Component.literal(mode == 2 ? "Firmware: WASM SMP" : (mode == 1 ? "Firmware: WASM Lua" : "Firmware: OpenComputers")));
      this.power.active = count > 0;
      this.power.setMessage(net.minecraft.network.chat.Component.literal(running ? "Power off" : "Power on"));
      super.drawScreen(x, y, partial);
   }

   protected void drawGuiContainerBackgroundLayer(float partial, int x, int y) {
      drawRect(this.leftPos, this.topPos, this.leftPos + this.imageWidth, this.topPos + this.imageHeight, -14339526);
      drawRect(
         this.leftPos + 2,
         this.topPos + 2,
         this.leftPos + this.imageWidth - 2,
         this.topPos + this.imageHeight - 2,
         -15722727
      );
   }

   protected void drawGuiContainerForegroundLayer(int x, int y) {
      text("T4 monitor / diagnostics", 9, 9, 8642000);
      if (this.menu.value(0) == 0) {
         text("No accessible case on this network.", 9, 29, 16777215);
      } else {
         text("Case  " + this.menu.value(1) + ", " + this.menu.value(2) + ", " + this.menu.value(3), 9, 29, 16777215);
         int mode = this.menu.value(4);
         text(this.menu.value(5) == 0 ? "Powered down" : "Running", 9, 50, 16777215);
         if (mode == 2) {
            String[] labels = new String[]{"CPU A jobs issued", "CPU B jobs completed", "Shared RAM result", "Mnemosyne restores"};

            for (int i = 0; i < labels.length; i++) {
               text(labels[i], 9, 69 + 14 * i, 11583941);
               text(this.number(6 + i), 159, 69 + 14 * i, 16777215);
            }
         } else if (mode == 1) {
            text("Committed counter  " + this.number(7), 9, 69, 11583941);
            text("Slice  " + this.number(6), 9, 83, 11583941);
         }
      }
   }
}
