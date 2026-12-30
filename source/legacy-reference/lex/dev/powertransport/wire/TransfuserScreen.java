package dev.powertransport.wire;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class TransfuserScreen extends GuiContainer {
   private final TransfuserMenu menu;
   private static final String[] STATUS = new String[]{
      "Output",
      "Intake: choose an output",
      "Intake: output unavailable",
      "Intake: no wire route",
      "Intake: awaiting wire power",
      "Intake: item has no EMC",
      "Intake: item rejected by filter",
      "Intake: destination full or closed",
      "Intake: awaiting items",
      "Intake: transferring"
   };

   TransfuserScreen(TransfuserMenu menu) {
      super(menu);
      this.menu = menu;
      this.field_146999_f = 176;
      this.field_147000_g = 237;
   }

   public void func_73866_w_() {
      super.func_73866_w_();
      String[] labels = new String[]{"Off", "Whitelist", "Blacklist"};

      for (int i = 0; i < labels.length; i++) {
         this.field_146292_n.add(new GuiButton(i, this.field_147003_i + 8 + 54 * i, this.field_147009_r + 44, 52, 17, labels[i]));
      }

      this.field_146292_n.add(new GuiButton(3, this.field_147003_i + 8, this.field_147009_r + 18, 78, 17, "Set Intake"));
      this.field_146292_n.add(new GuiButton(4, this.field_147003_i + 90, this.field_147009_r + 18, 78, 17, "Set Output"));
   }

   protected void func_146284_a(GuiButton button) {
      this.field_146297_k.field_71442_b.func_78756_a(this.menu.field_75152_c, button.field_146127_k);
   }

   public void func_73863_a(int mouseX, int mouseY, float partialTicks) {
      this.func_146276_q_();

      for (GuiButton button : this.field_146292_n) {
         button.field_146124_l = button.field_146127_k >= 3 || button.field_146127_k != this.menu.mode();
      }

      super.func_73863_a(mouseX, mouseY, partialTicks);
      this.func_191948_b(mouseX, mouseY);
   }

   protected void func_146979_b(int mouseX, int mouseY) {
      int status = this.menu.status();
      this.field_146289_q.func_78276_b(status >= 0 && status < STATUS.length ? STATUS[status] : "Item Transfuser", 8, 7, 14863103);
      this.field_146289_q.func_78276_b("Right-click a filter slot to clear.", 8, 140, 13089236);
   }

   protected void func_146976_a(float partialTicks, int mouseX, int mouseY) {
      func_73734_a(this.field_147003_i, this.field_147009_r, this.field_147003_i + this.field_146999_f, this.field_147009_r + this.field_147000_g, -9873797);
      func_73734_a(
         this.field_147003_i + 1,
         this.field_147009_r + 1,
         this.field_147003_i + this.field_146999_f - 1,
         this.field_147009_r + this.field_147000_g - 1,
         -14607065
      );

      for (TransfuserScreen.SlotView slot : TransfuserScreen.SlotView.values()) {
         for (int i = 0; i < slot.count; i++) {
            int x = this.field_147003_i + slot.x + i % slot.columns * 18;
            int y = this.field_147009_r + slot.y + i / slot.columns * 18;
            func_73734_a(x - 1, y - 1, x + 17, y + 17, -10993809);
            func_73734_a(x, y, x + 16, y + 16, -13424577);
         }
      }
   }

   private static enum SlotView {
      FILTER(17, 66, 8, 32),
      INVENTORY(8, 154, 9, 27),
      HOTBAR(8, 212, 9, 9);

      final int x;
      final int y;
      final int columns;
      final int count;

      private SlotView(int x, int y, int columns, int count) {
         this.x = x;
         this.y = y;
         this.columns = columns;
         this.count = count;
      }
   }
}
