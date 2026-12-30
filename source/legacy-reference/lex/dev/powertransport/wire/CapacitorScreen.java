package dev.powertransport.wire;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class CapacitorScreen extends GuiContainer {
   private static final int[] COLOR = new int[]{16747288, 16769613, 16185343, 5156863, 12616447};
   private static final String[] PREFIX = new String[]{"", "k", "M", "G", "T", "P", "E", "Z", "Y"};
   private final CapacitorMenu menu;

   CapacitorScreen(CapacitorMenu menu) {
      super(menu);
      this.menu = menu;
      this.field_146999_f = 204;
      this.field_147000_g = 121;
   }

   public void func_73863_a(int mouseX, int mouseY, float partialTicks) {
      this.func_146276_q_();
      super.func_73863_a(mouseX, mouseY, partialTicks);
      if (this.func_146978_c(13, 27, 20, 80, mouseX, mouseY)) {
         this.func_146283_a(
            Arrays.asList(
               String.format(Locale.ROOT, "Stored  %,d RF", this.menu.stored()), String.format(Locale.ROOT, "Capacity  %,d RF", this.menu.capacity())
            ),
            mouseX,
            mouseY
         );
      }
   }

   protected void func_146979_b(int mouseX, int mouseY) {
      int tier = this.menu.tier();
      BigInteger perBlock = CapacitorTile.perBlock(tier);
      BigInteger capacity = this.menu.capacity();
      this.field_146289_q.func_78276_b("Leviathan Capacitor Bank  /  Tier " + (tier + 1), 12, 9, 15461872);
      this.value("Stored", format(this.menu.stored()), 31);
      this.value("Capacity", format(capacity), 49);
      this.value("Per block", format(perBlock), 67);
      this.value("Blocks", capacity.divide(perBlock).toString(), 85);
      if (capacity.signum() > 0) {
         String percent = new BigDecimal(this.menu.stored())
               .multiply(BigDecimal.valueOf(100L))
               .divide(new BigDecimal(capacity), 1, RoundingMode.DOWN)
               .toPlainString()
            + "%";
         this.field_146289_q.func_78276_b(percent, 44, 103, COLOR[tier]);
      }
   }

   private void value(String label, String value, int y) {
      this.field_146289_q.func_78276_b(label, 44, y, 10463155);
      this.field_146289_q.func_78276_b(value, this.field_146999_f - 12 - this.field_146289_q.func_78256_a(value), y, 15790579);
   }

   private static String format(BigInteger amount) {
      int prefix = Math.min(PREFIX.length - 1, Math.max(0, (amount.toString().length() - 1) / 3));
      return new BigDecimal(amount).movePointLeft(3 * prefix).setScale(3, RoundingMode.DOWN).stripTrailingZeros().toPlainString() + " " + PREFIX[prefix] + "RF";
   }

   protected void func_146976_a(float partialTicks, int mouseX, int mouseY) {
      func_73734_a(this.field_147003_i, this.field_147009_r, this.field_147003_i + this.field_146999_f, this.field_147009_r + this.field_147000_g, -10064777);
      func_73734_a(
         this.field_147003_i + 1,
         this.field_147009_r + 1,
         this.field_147003_i + this.field_146999_f - 1,
         this.field_147009_r + this.field_147000_g - 1,
         -14539477
      );
      func_73734_a(this.field_147003_i + 13, this.field_147009_r + 27, this.field_147003_i + 33, this.field_147009_r + 107, -11512222);
      func_73734_a(this.field_147003_i + 15, this.field_147009_r + 29, this.field_147003_i + 31, this.field_147009_r + 105, -15658216);
      BigInteger capacity = this.menu.capacity();
      if (capacity.signum() > 0) {
         int height = this.menu.stored().multiply(BigInteger.valueOf(76L)).divide(capacity).intValue();
         if (height > 0) {
            func_73734_a(
               this.field_147003_i + 15,
               this.field_147009_r + 105 - height,
               this.field_147003_i + 31,
               this.field_147009_r + 105,
               0xFF000000 | COLOR[this.menu.tier()]
            );
         }
      }
   }
}
