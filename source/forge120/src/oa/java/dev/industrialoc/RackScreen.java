package dev.industrialoc;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.Block;

final class RackScreen extends MachineScreen {
   final RackMenu menu;

   RackScreen(RackMenu m) {
      super(m);
      this.menu = m;
      this.imageWidth = 320;
      this.imageHeight = 236;
   }

   public void initGui() {
      super.initGui();
      int y = this.topPos + 116;
      this.buttonList.add(new Button(0, this.leftPos + 5, y, 45, 19, "Power"));
      this.buttonList.add(new Button(1, this.leftPos + 53, y, 81, 19, "Next boot bay"));
      if (!this.menu.blade.isSwitch()) {
         this.buttonList.add(new Button(9, this.leftPos + 137, y, 76, 19, "Clear CMOS"));
      }

      ComputeBoard.buttons(this.menu.blade, this.buttonList);
   }

   protected void actionPerformed(Button b) {
      this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, b.id);
   }

   public void drawScreen(int x, int y, float dt) {
      this.drawDefaultBackground();
      super.drawScreen(x, y, dt);
      this.renderHoveredToolTip(x, y);
   }

   protected void drawGuiContainerBackgroundLayer(float dt, int x, int y) {
      drawRect(this.leftPos, this.topPos, this.leftPos + this.imageWidth, this.topPos + this.imageHeight, -14274503);

      for (int i = 0; i < this.menu.slots.size(); i++) {
         Slot s = (Slot)this.menu.slots.get(i);
         int a = this.leftPos + s.x;
         int b = this.topPos + s.y;
         if (s.isActive()) {
            boolean usable = i >= 63 || this.menu.blade.slotEnabled(i);
            drawRect(a - 1, b - 1, a + 17, b + 17, usable ? -9075051 : -13024693);
            drawRect(a, b, a + 16, b + 16, usable ? -15130585 : -13617605);
         }
      }
   }

   protected void drawGuiContainerForegroundLayer(int x, int y) {
      if (StorageLayout.compute(this.menu.blade)) {
         text(ComputeBoard.line(this.menu, 0), 8, 6, 16777215);
         text(ComputeBoard.line(this.menu, 1), 8, 28, 10863581);
         text(ComputeBoard.line(this.menu, 2), 8, 44, 10863581);
         text(ComputeBoard.line(this.menu, 3), 6, 80, 10863581);
         text(ComputeBoard.line(this.menu, 4), 6, 98, 10863581);
         text(ComputeBoard.line(this.menu, 5), 60, 122, 9297858);
         text(ComputeBoard.line(this.menu, 6), 6, 142, 10863581);
         text(ComputeBoard.line(this.menu, 7), 184, 6, 10863581);
      } else {
         String enclosure = Block.byItem(this.menu.blade.module.getItem()) instanceof DesktopCaseBlock ? "PC" : this.menu.blade.height() + "U";
         text(enclosure + "  " + (this.menu.shownActive == 1 ? "ON" : "OFF") + "  HDD " + (this.menu.shownBoot + 1), 8, 6, 16777215);
         String power = this.menu.shownRF + " RF  " + this.menu.shownDemand + " RF/t";
         text(power, this.imageWidth - 6 - this.font.width(power), 6, 12115124);
         String[] labels = new String[]{"Board/CPU", "DIMM 1-8", "DIMM 9-16", "GPU/Card", ""};

         for (int i = 0; i < labels.length; i++) {
            text(labels[i], 6, 26 + 18 * i, 13489884);
         }

         if (this.menu.blade.layoutSlots(45) > 0) {
            text("PSU", 175, 26, 13489884);
         }

         text("Inventory", 6, 142, 10863581);
         text(StorageLayout.label(this.menu.blade), 172, 142, 10863581);
      }
   }
}
