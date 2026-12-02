package dev.industrialoc;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
final class RackScreen extends GuiContainer {
    final RackMenu menu;
    RackScreen(RackMenu m){super(m);menu=m;xSize=218;ySize=236;}
    public void initGui(){
        super.initGui();
        int y=guiTop+132;
        buttonList.add(new GuiButton(0,guiLeft+5,y,45,19,"Power"));
        buttonList.add(new GuiButton(1,guiLeft+53,y,81,19,"Next boot bay"));
        if(!menu.blade.isSwitch())buttonList.add(new GuiButton(RackMenu.CLEAR_CMOS,guiLeft+137,y,76,19,"Clear CMOS"));
    }
    protected void actionPerformed(GuiButton b){mc.playerController.sendEnchantPacket(menu.windowId,b.id);}
    public void drawScreen(int x,int y,float dt){drawDefaultBackground();super.drawScreen(x,y,dt);renderHoveredToolTip(x,y);}
    protected void drawGuiContainerBackgroundLayer(float dt,int x,int y){
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff263039);
        for(int i=0;i<menu.inventorySlots.size();i++){Slot s=menu.inventorySlots.get(i);int a=guiLeft+s.xPos,b=guiTop+s.yPos;
            int g=i<RackBlade.COUNT&&i>0?menu.blade.group(i):0;boolean usable=g==0||i-g<menu.blade.slots(g);
            drawRect(a-1,b-1,a+17,b+17,usable?0xff758695:0xff39424b);drawRect(a,b,a+16,b+16,usable?0xff192027:0xff30363b);}
    }
    protected void drawGuiContainerForegroundLayer(int x,int y){
        fontRenderer.drawString(menu.blade.height()+"U  "+(menu.shownActive==1?"ON":"OFF")+"  HDD "+(menu.shownBoot+1),8,6,0xffffff);
        String power=menu.shownRF+" RF  "+menu.shownDemand+" RF/t";
        fontRenderer.drawString(power,xSize-6-fontRenderer.getStringWidth(power),6,0xb8dcb4);
        String[] labels={"Board/CPU","DIMM 1-8","DIMM 9-16","GPU/Card","Storage"};for(int i=0;i<labels.length;i++)fontRenderer.drawString(labels[i],6,26+18*i,0xcdd6dc);
    }
}
