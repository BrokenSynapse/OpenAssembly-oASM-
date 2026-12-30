package dev.industrialoc;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.List;

abstract class MachineScreen extends AbstractContainerScreen<ComputerMenus>{
    class Button extends net.minecraft.client.gui.components.Button{
        final int id;
        Button(int id,int x,int y,int w,int h,String caption){
            super(x,y,w,h,Component.literal(caption),b->actionPerformed((Button)b),DEFAULT_NARRATION);
            this.id=id;
        }
    }
    final List<Button> buttonList=new ArrayList<>();
    GuiGraphics graphics;
    ResourceLocation texture;
    MachineScreen(ComputerMenus menu){super(menu,menu.owner.getInventory(),Component.empty());}
    protected void actionPerformed(Button button){}
    protected void initGui(){super.init();}
    @Override protected final void init(){buttonList.clear();initGui();buttonList.forEach(this::addRenderableWidget);}
    protected void drawGuiContainerForegroundLayer(int x,int y){}
    abstract void drawGuiContainerBackgroundLayer(float dt,int x,int y);
    @Override protected void renderBg(GuiGraphics g,float dt,int x,int y){drawGuiContainerBackgroundLayer(dt,x,y);}
    @Override protected void renderLabels(GuiGraphics g,int x,int y){drawGuiContainerForegroundLayer(x,y);}
    void drawRect(int x1,int y1,int x2,int y2,int color){graphics.fill(x1,y1,x2,y2,color);}
    void drawTexturedModalRect(int x,int y,int u,int v,int w,int h){graphics.blit(texture,x,y,u,v,w,h);}
    void drawModalRectWithCustomSizedTexture(int x,int y,float u,float v,int w,int h,float tw,float th){graphics.blit(texture,x,y,u,v,w,h,(int)tw,(int)th);}
    void text(String value,int x,int y,int col){graphics.drawString(font,value,x,y,col,false);}
    void drawDefaultBackground(){renderBackground(graphics);}
    void renderHoveredToolTip(int x,int y){renderTooltip(graphics,x,y);}
    public void drawScreen(int x,int y,float partial){super.render(graphics,x,y,partial);}
    @Override public final void render(GuiGraphics g,int x,int y,float dt){graphics=g;drawScreen(x,y,dt);}
}
