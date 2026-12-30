package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;

final class RackScreen extends GuiContainer {
   final RackMenu menu;

   RackScreen(RackMenu m) {
      super(m);
      this.menu = m;
      this.field_146999_f = 320;
      this.field_147000_g = 236;
   }

   public void func_73866_w_() {
      super.func_73866_w_();
      int y = this.field_147009_r + 116;
      this.field_146292_n.add(new GuiButton(0, this.field_147003_i + 5, y, 45, 19, "Power"));
      this.field_146292_n.add(new GuiButton(1, this.field_147003_i + 53, y, 81, 19, "Next boot bay"));
      if (!this.menu.blade.isSwitch()) {
         this.field_146292_n.add(new GuiButton(9, this.field_147003_i + 137, y, 76, 19, "Clear CMOS"));
      }

      ComputeBoard.buttons(this.menu.blade, this.field_146292_n);
   }

   protected void func_146284_a(GuiButton b) {
      this.field_146297_k.field_71442_b.func_78756_a(this.menu.field_75152_c, b.field_146127_k);
   }

   public void func_73863_a(int x, int y, float dt) {
      this.func_146276_q_();
      super.func_73863_a(x, y, dt);
      this.func_191948_b(x, y);
   }

   protected void func_146976_a(float dt, int x, int y) {
      func_73734_a(this.field_147003_i, this.field_147009_r, this.field_147003_i + this.field_146999_f, this.field_147009_r + this.field_147000_g, -14274503);

      for (int i = 0; i < this.menu.field_75151_b.size(); i++) {
         Slot s = (Slot)this.menu.field_75151_b.get(i);
         int a = this.field_147003_i + s.field_75223_e;
         int b = this.field_147009_r + s.field_75221_f;
         if (s.func_111238_b()) {
            boolean usable = i >= 63 || this.menu.blade.slotEnabled(i);
            func_73734_a(a - 1, b - 1, a + 17, b + 17, usable ? -9075051 : -13024693);
            func_73734_a(a, b, a + 16, b + 16, usable ? -15130585 : -13617605);
         }
      }
   }

   protected void func_146979_b(int x, int y) {
      if (StorageLayout.compute(this.menu.blade)) {
         this.field_146289_q.func_78276_b(ComputeBoard.line(this.menu, 0), 8, 6, 16777215);
         this.field_146289_q.func_78276_b(ComputeBoard.line(this.menu, 1), 8, 28, 10863581);
         this.field_146289_q.func_78276_b(ComputeBoard.line(this.menu, 2), 8, 44, 10863581);
         this.field_146289_q.func_78276_b(ComputeBoard.line(this.menu, 3), 6, 80, 10863581);
         this.field_146289_q.func_78276_b(ComputeBoard.line(this.menu, 4), 6, 98, 10863581);
         this.field_146289_q.func_78276_b(ComputeBoard.line(this.menu, 5), 60, 122, 9297858);
         this.field_146289_q.func_78276_b(ComputeBoard.line(this.menu, 6), 6, 142, 10863581);
         this.field_146289_q.func_78276_b(ComputeBoard.line(this.menu, 7), 184, 6, 10863581);
      } else {
         String enclosure = Block.func_149634_a(this.menu.blade.module.func_77973_b()) instanceof DesktopCaseBlock ? "PC" : this.menu.blade.height() + "U";
         this.field_146289_q
            .func_78276_b(enclosure + "  " + (this.menu.shownActive == 1 ? "ON" : "OFF") + "  HDD " + (this.menu.shownBoot + 1), 8, 6, 16777215);
         String power = this.menu.shownRF + " RF  " + this.menu.shownDemand + " RF/t";
         this.field_146289_q.func_78276_b(power, this.field_146999_f - 6 - this.field_146289_q.func_78256_a(power), 6, 12115124);
         String[] labels = new String[]{"Board/CPU", "DIMM 1-8", "DIMM 9-16", "GPU/Card", ""};

         for (int i = 0; i < labels.length; i++) {
            this.field_146289_q.func_78276_b(labels[i], 6, 26 + 18 * i, 13489884);
         }

         if (this.menu.blade.layoutSlots(45) > 0) {
            this.field_146289_q.func_78276_b("PSU", 175, 26, 13489884);
         }

         this.field_146289_q.func_78276_b("Inventory", 6, 142, 10863581);
         this.field_146289_q.func_78276_b(StorageLayout.label(this.menu.blade), 172, 142, 10863581);
      }
   }
}
