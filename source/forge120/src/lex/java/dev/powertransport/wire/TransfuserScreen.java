package dev.powertransport.wire;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
final class TransfuserScreen extends AbstractContainerScreen<TransfuserMenu> {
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

   TransfuserScreen(TransfuserMenu menu,Inventory inv,Component title) {
      super(menu,inv,title);
      this.menu = menu;
      this.imageWidth = 176;
      this.imageHeight = 237;
   }

   private final Button[] actions=new Button[5];
   public void init(){
      super.init();
      String[] labels={"Off","Whitelist","Blacklist","Set Intake","Set Output"};
      for(int i=0;i<5;i++){
         final int index=i;
         actions[i]=addRenderableWidget(Button.builder(Component.literal(labels[i]),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,index))
               .bounds(leftPos+8+(i<3?i*54:(i-3)*82),topPos+(i<3?44:18),i<3?52:78,17).build());
      }
   }
   public void render(GuiGraphics g,int x,int y,float pt){
      renderBackground(g);
      for(int i=0;i<3;i++)actions[i].active=i!=menu.mode();
      super.render(g,x,y,pt);
      renderTooltip(g,x,y);
   }
   protected void renderLabels(GuiGraphics g,int mouseX, int mouseY) {
      int status = this.menu.status();
      g.drawString(font,status >= 0 && status < STATUS.length ? STATUS[status] : "Item Transfuser", 8, 7, 14863103);
      g.drawString(font,"Right-click a filter slot to clear.", 8, 140, 13089236);
   }

   protected void renderBg(GuiGraphics g,float partialTicks, int mouseX, int mouseY) {
      g.fill(this.leftPos, this.topPos, this.leftPos + this.imageWidth, this.topPos + this.imageHeight, -9873797);
      g.fill(
         this.leftPos + 1,
         this.topPos + 1,
         this.leftPos + this.imageWidth - 1,
         this.topPos + this.imageHeight - 1,
         -14607065
      );

      for (TransfuserScreen.SlotView slot : TransfuserScreen.SlotView.values()) {
         for (int i = 0; i < slot.count; i++) {
            int x = this.leftPos + slot.x + i % slot.columns * 18;
            int y = this.topPos + slot.y + i / slot.columns * 18;
            g.fill(x - 1, y - 1, x + 17, y + 17, -10993809);
            g.fill(x, y, x + 16, y + 16, -13424577);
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
