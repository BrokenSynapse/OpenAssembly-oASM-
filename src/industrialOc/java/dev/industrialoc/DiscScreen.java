package dev.industrialoc;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;

final class DiscScreen extends GuiContainer {
    private static final ResourceLocation TEXTURE=new ResourceLocation("textures/gui/container/dispenser.png");
    DiscScreen(DiscMenu menu){super(menu);}
    @Override protected void drawGuiContainerBackgroundLayer(float ticks,int mx,int my){
        GlStateManager.color(1,1,1,1);
        mc.getTextureManager().bindTexture(TEXTURE);
        drawTexturedModalRect(guiLeft,guiTop,0,0,xSize,ySize);
        // Cover the dispenser grid with its surrounding panel and draw the single media slot.
        for(int i=0;i<3;i++)drawTexturedModalRect(guiLeft+61+i*18,guiTop+16,34,16,18,54);
        drawTexturedModalRect(guiLeft+79,guiTop+34,79,34,18,18);
    }
    @Override protected void drawGuiContainerForegroundLayer(int mx,int my) {
        String title=I18n.format((((DiscMenu)inventorySlots).floppy?IndustrialOC.FLOPPY:IndustrialOC.CDROM).getUnlocalizedName()+".name");
        fontRenderer.drawString(title,(xSize-fontRenderer.getStringWidth(title))/2,6,0x404040);
        fontRenderer.drawString(I18n.format("container.inventory"),8,72,0x404040);
    }
    @Override public void drawScreen(int x,int y,float t){drawDefaultBackground();super.drawScreen(x,y,t);renderHoveredToolTip(x,y);}
}
