package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.input.Keyboard;

public final class NativeClient {
    @SubscribeEvent public static void models(ModelRegistryEvent event){
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(RackTile.class,new RackRenderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(PanelIO.Port.class,new ControlRenderer<>());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(GaugeDisplay.Port.class,new ControlRenderer<>());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(NativePanel.class,new RackDisplayScreen.NativeRenderer());
        for(Item item:net.minecraftforge.fml.common.registry.ForgeRegistries.ITEMS.getValuesCollection()){
            if(item.getRegistryName()!=null && IndustrialOC.ID.equals(item.getRegistryName().getResourceDomain()))
                ModelLoader.setCustomModelResourceLocation(item,0,new ModelResourceLocation(item.getRegistryName(),"inventory"));
        }
    }
    static final class Screen extends GuiContainer {
        final NativeMenu menu;
        Screen(NativeMenu menu){super(menu);this.menu=menu;xSize=176;ySize=177;}
        @Override public void initGui(){if(menu.terminal){sizePanel();}super.initGui();Keyboard.enableRepeatEvents(true);
            if(!menu.terminal)buttonList.add(new net.minecraft.client.gui.GuiButton(1,guiLeft+8,guiTop+76,76,17,"Clear CMOS"));
        }
        @Override protected void actionPerformed(net.minecraft.client.gui.GuiButton button){
            if(!menu.terminal && button.id==1)mc.playerController.sendEnchantPacket(menu.windowId,1);
        }
        private void sizePanel(){
            int innerHeight=menu.host.pixels.w>0?menu.host.pixels.panelHeight():720;
            double scale=Math.min((width-18)/1280.0,(height-18)/(double)innerHeight);
            xSize=6+(int)(1280*scale);ySize=6+(int)(innerHeight*scale);
            guiLeft=(width-xSize)/2;guiTop=(height-ySize)/2;
        }
        @Override public void drawScreen(int x,int y,float t){
            if(menu.terminal)sizePanel();
            super.drawScreen(x,y,t);
        }
        @Override public void onGuiClosed(){Keyboard.enableRepeatEvents(false);super.onGuiClosed();}
        @Override protected void keyTyped(char c,int key) throws java.io.IOException{
            if(!menu.terminal || key==Keyboard.KEY_ESCAPE){super.keyTyped(c,key);return;}
            int editorKey=isCtrlKeyDown() && key==Keyboard.KEY_F?152:
                key>=Keyboard.KEY_F1 && key<=Keyboard.KEY_F10?140+key-Keyboard.KEY_F1:
                key==Keyboard.KEY_F11?150:key==Keyboard.KEY_F12?151:0;
            if(editorKey!=0){
                if(!Keyboard.isRepeatEvent())mc.playerController.sendEnchantPacket(menu.windowId,editorKey);
                return;
            }
            int chord=isCtrlKeyDown()?CaseWasm.chord(key):0;
            if(chord!=0){
                if(!Keyboard.isRepeatEvent())mc.playerController.sendEnchantPacket(menu.windowId,chord);
                return;
            }
            int value=isCtrlKeyDown() && key==Keyboard.KEY_2?128:isCtrlKeyDown() && key==Keyboard.KEY_3?129:isCtrlKeyDown() && key==Keyboard.KEY_1?1:isCtrlKeyDown() && key==Keyboard.KEY_D?4:
                key==Keyboard.KEY_RETURN || key==Keyboard.KEY_NUMPADENTER?10:key==Keyboard.KEY_BACK?8:key==Keyboard.KEY_TAB?9:
                key==Keyboard.KEY_UP?16:key==Keyboard.KEY_DOWN?14:key==Keyboard.KEY_LEFT?2:key==Keyboard.KEY_RIGHT?6:c;
            if(value>0 && (value<127 || value==128 || value==129))Minecraft.getMinecraft().playerController.sendEnchantPacket(menu.windowId,value);
        }
        @Override protected void drawGuiContainerBackgroundLayer(float t,int mx,int my){
            drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff141719);
            if(menu.terminal) {
                if(WindowSlide.draw(menu.host.pixels,guiLeft+3,guiTop+3,xSize-6,ySize-6,(image,frame,departing)->{
                    drawRect(frame.x(),frame.y(),frame.x()+frame.width(),frame.y()+frame.height(),0xff000000);
                    if(departing)PixelRenderer.drawDeparting(image,frame.x(),frame.y(),frame.width(),frame.height());
                    else PixelRenderer.draw(image,frame.x(),frame.y(),frame.width(),frame.height());
                }))return;
                if(TerminalTexture.draw(menu.host.pixels,guiLeft+3,guiTop+3,xSize-6,ySize-6))return;
                if(PixelRenderer.draw(menu.host.pixels,guiLeft+3,guiTop+3,xSize-6,ySize-6))return;
                float zoom=menu.host.guiBiosScale>0?0.5f+0.25f*menu.host.guiBiosScale:1f;
                if(menu.host.guiBiosScale>0)zoom=Math.min((xSize-6f)/(BiosSetup.WIDTH*6+10),(ySize-6f)/(BiosSetup.HEIGHT*fontRenderer.FONT_HEIGHT+10))*Math.min(1f,0.8f+0.1f*menu.host.guiBiosScale);
                net.minecraft.client.renderer.GlStateManager.pushMatrix();
                net.minecraft.client.renderer.GlStateManager.translate(guiLeft,guiTop,0);
                net.minecraft.client.renderer.GlStateManager.scale(zoom,zoom,1);
                String[] lines=menu.host.display.split("\n",-1);int rows=(int)((ySize-16)/zoom/fontRenderer.FONT_HEIGHT);
                int y=5;
                for(int i=menu.host.guiBiosScale>0?0:Math.max(0,lines.length-rows);i<lines.length;i++){int x=5;
                    for(int j=0;j<lines[i].length() && x+6<xSize/zoom;j++){
                        int cell=i*80+j;boolean styled=j<80 && cell<menu.host.screenFg.length && cell<menu.host.screenBg.length;
                        if(styled)drawRect(x,y,x+6,y+fontRenderer.FONT_HEIGHT,0xff000000|menu.host.screenBg[cell]);
                        fontRenderer.drawString(String.valueOf(lines[i].charAt(j)),x,y,styled?menu.host.screenFg[cell]:0xffffff);x+=6;
                    }
                    y+=fontRenderer.FONT_HEIGHT;}
                net.minecraft.client.renderer.GlStateManager.popMatrix();
            } else {
                String[] labels={"Board","CPU A","CPU B","RAM","RAM","RAM","RAM","Card","Card","Card","Card","HDD","ROM"};
                for(int i=0;i<labels.length;i++)if(menu.getSlot(i).isEnabled())fontRenderer.drawString(labels[i],guiLeft+7+(i%7)*23,guiTop+13+(i/7)*32,0xeeeeee);
                for(net.minecraft.inventory.Slot slot:menu.inventorySlots)if(slot.isEnabled())drawRect(guiLeft+slot.xPos-1,guiTop+slot.yPos-1,guiLeft+slot.xPos+17,guiTop+slot.yPos+17,0xff515659);
            }
        }
    }
}
