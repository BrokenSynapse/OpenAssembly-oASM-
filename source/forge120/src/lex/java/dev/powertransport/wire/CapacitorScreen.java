package dev.powertransport.wire;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Locale;

@OnlyIn(Dist.CLIENT)
final class CapacitorScreen extends AbstractContainerScreen<CapacitorMenu> {
   private static final int[] COLOR = new int[]{16747288, 16769613, 16185343, 5156863, 12616447};
   private static final String[] PREFIX = new String[]{"", "k", "M", "G", "T", "P", "E", "Z", "Y"};
   private final CapacitorMenu menu;

   CapacitorScreen(CapacitorMenu menu,Inventory inv,Component title) {
      super(menu,inv,title);
      this.menu = menu;
      this.imageWidth = 204;
      this.imageHeight = 121;
   }

   public void render(GuiGraphics g,int x,int y,float pt){
      renderBackground(g);
      super.render(g,x,y,pt);
      if(isHovering(13,27,20,80,x,y))
          g.renderComponentTooltip(font,java.util.List.of(Component.literal(String.format(Locale.ROOT,"Stored  %,d RF",menu.stored())),Component.literal(String.format(Locale.ROOT,"Capacity  %,d RF",menu.capacity()))),x,y);
   }
   protected void renderLabels(GuiGraphics g,int mouseX, int mouseY) {
      int tier = this.menu.tier();
      BigInteger perBlock = CapacitorTile.perBlock(tier);
      BigInteger capacity = this.menu.capacity();
      g.drawString(font,"Leviathan Capacitor Bank  /  Tier " + (tier + 1), 12, 9, 15461872);
      this.value(g,"Stored", format(this.menu.stored()), 31);
      this.value(g,"Capacity", format(capacity), 49);
      this.value(g,"Per block", format(perBlock), 67);
      this.value(g,"Blocks", capacity.divide(perBlock).toString(), 85);
      if (capacity.signum() > 0) {
         String percent = new BigDecimal(this.menu.stored())
               .multiply(BigDecimal.valueOf(100L))
               .divide(new BigDecimal(capacity), 1, RoundingMode.DOWN)
               .toPlainString()
            + "%";
         g.drawString(font,percent, 44, 103, COLOR[tier]);
      }
   }

   private void value(GuiGraphics g,String label, String value, int y) {
      g.drawString(font,label, 44, y, 10463155);
      g.drawString(font,value, this.imageWidth - 12 - this.font.width(value), y, 15790579);
   }

   private static String format(BigInteger amount) {
      int prefix = Math.min(PREFIX.length - 1, Math.max(0, (amount.toString().length() - 1) / 3));
      return new BigDecimal(amount).movePointLeft(3 * prefix).setScale(3, RoundingMode.DOWN).stripTrailingZeros().toPlainString() + " " + PREFIX[prefix] + "RF";
   }

   protected void renderBg(GuiGraphics g,float partialTicks, int mouseX, int mouseY) {
      g.fill(this.leftPos, this.topPos, this.leftPos + this.imageWidth, this.topPos + this.imageHeight, -10064777);
      g.fill(
         this.leftPos + 1,
         this.topPos + 1,
         this.leftPos + this.imageWidth - 1,
         this.topPos + this.imageHeight - 1,
         -14539477
      );
      g.fill(this.leftPos + 13, this.topPos + 27, this.leftPos + 33, this.topPos + 107, -11512222);
      g.fill(this.leftPos + 15, this.topPos + 29, this.leftPos + 31, this.topPos + 105, -15658216);
      BigInteger capacity = this.menu.capacity();
      if (capacity.signum() > 0) {
         int height = this.menu.stored().multiply(BigInteger.valueOf(76L)).divide(capacity).intValue();
         if (height > 0) {
            g.fill(
               this.leftPos + 15,
               this.topPos + 105 - height,
               this.leftPos + 31,
               this.topPos + 105,
               0xFF000000 | COLOR[this.menu.tier()]
            );
         }
      }
   }
}
