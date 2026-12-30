package dev.industrialoc;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class MonitorDiagnostics extends GuiContainer {
   private final MonitorMenu menu;
   private GuiButton next;
   private GuiButton firmware;
   private GuiButton power;

   MonitorDiagnostics(MonitorMenu menu) {
      super(menu);
      this.menu = menu;
      this.field_146999_f = 244;
      this.field_147000_g = 163;
   }

   public void func_73866_w_() {
      super.func_73866_w_();
      this.field_146292_n.add(this.next = new GuiButton(0, this.field_147003_i + 178, this.field_147009_r + 23, 58, 18, "Next case"));
      this.field_146292_n.add(this.firmware = new GuiButton(1, this.field_147003_i + 8, this.field_147009_r + 136, 138, 20, ""));
      this.field_146292_n.add(this.power = new GuiButton(2, this.field_147003_i + 150, this.field_147009_r + 136, 86, 20, ""));
   }

   protected void func_146284_a(GuiButton button) {
      this.field_146297_k.field_71442_b.func_78756_a(this.menu.field_75152_c, button.field_146127_k);
   }

   private String number(int field) {
      return Integer.toUnsignedString(this.menu.value(field));
   }

   public void func_73863_a(int x, int y, float partial) {
      this.func_146276_q_();
      int count = this.menu.value(0);
      boolean running = this.menu.value(5) != 0;
      this.next.field_146125_m = count > 1;
      this.firmware.field_146124_l = count > 0 && !running;
      int mode = this.menu.value(4);
      this.firmware.field_146126_j = mode == 2 ? "Firmware: WASM SMP" : (mode == 1 ? "Firmware: WASM Lua" : "Firmware: OpenComputers");
      this.power.field_146124_l = count > 0;
      this.power.field_146126_j = running ? "Power off" : "Power on";
      super.func_73863_a(x, y, partial);
   }

   protected void func_146976_a(float partial, int x, int y) {
      func_73734_a(this.field_147003_i, this.field_147009_r, this.field_147003_i + this.field_146999_f, this.field_147009_r + this.field_147000_g, -14339526);
      func_73734_a(
         this.field_147003_i + 2,
         this.field_147009_r + 2,
         this.field_147003_i + this.field_146999_f - 2,
         this.field_147009_r + this.field_147000_g - 2,
         -15722727
      );
   }

   protected void func_146979_b(int x, int y) {
      this.field_146289_q.func_78276_b("T4 monitor / diagnostics", 9, 9, 8642000);
      if (this.menu.value(0) == 0) {
         this.field_146289_q.func_78276_b("No accessible case on this network.", 9, 29, 16777215);
      } else {
         this.field_146289_q.func_78276_b("Case  " + this.menu.value(1) + ", " + this.menu.value(2) + ", " + this.menu.value(3), 9, 29, 16777215);
         int mode = this.menu.value(4);
         this.field_146289_q.func_78276_b(this.menu.value(5) == 0 ? "Powered down" : "Running", 9, 50, 16777215);
         if (mode == 2) {
            String[] labels = new String[]{"CPU A jobs issued", "CPU B jobs completed", "Shared RAM result", "Mnemosyne restores"};

            for (int i = 0; i < labels.length; i++) {
               this.field_146289_q.func_78276_b(labels[i], 9, 69 + 14 * i, 11583941);
               this.field_146289_q.func_78276_b(this.number(6 + i), 159, 69 + 14 * i, 16777215);
            }
         } else if (mode == 1) {
            this.field_146289_q.func_78276_b("Committed counter  " + this.number(7), 9, 69, 11583941);
            this.field_146289_q.func_78276_b("Slice  " + this.number(6), 9, 83, 11583941);
         }
      }
   }
}
