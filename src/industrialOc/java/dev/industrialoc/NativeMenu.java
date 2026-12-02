package dev.industrialoc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.*;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;
import net.minecraftforge.items.SlotItemHandler;

final class NativeMenu extends Container {
    final NativeCase host;
    final BlockPos panel;
    final boolean terminal;
    static final int[] SLOTS={0,1,2,3,4,17,18,5,6,7,8,10,12};
    NativeMenu(NativeCase host,BlockPos panel,EntityPlayer player,boolean terminal){
        this.host=host;this.panel=panel;this.terminal=terminal;
        if(!terminal){
            for(int i=0;i<SLOTS.length;i++) {
                int slot=SLOTS[i];
                addSlotToContainer(new SlotItemHandler(host.parts,slot,8+23*(i%7),25+32*(i/7)){
                    public boolean isEnabled(){return host.parts.getStackInSlot(0).getItem()!=IndustrialOC.S370 || slot!=2 && slot!=18 && slot!=8;}
                    public boolean isItemValid(ItemStack s){return !host.vm.active() && host.parts.isItemValid(slot,s) && super.isItemValid(s);}
                    public boolean canTakeStack(EntityPlayer p){return !host.vm.active() && super.canTakeStack(p);}
                });
            }
            for(int row=0;row<3;row++)for(int x=0;x<9;x++)addSlotToContainer(new Slot(player.inventory,9+9*row+x,8+18*x,97+18*row));
            for(int x=0;x<9;x++)addSlotToContainer(new Slot(player.inventory,x,8+18*x,155));
        }
    }
    @Override public boolean canInteractWith(EntityPlayer p){return p.world==host.getWorld() && !host.isInvalid() && p.getDistanceSqToCenter(panel)<=64 && NativeHardwareBlock.computer(p.world,panel)==host;}
    @Override public boolean enchantItem(EntityPlayer p,int code){if(!canInteractWith(p))return false;
        if(!terminal){
            if(code!=1)return false;
            host.clearCMOS();
            p.sendStatusMessage(new net.minecraft.util.text.TextComponentString("CMOS cleared. BIOS defaults restored."),true);
            return true;
        }
        int action=code&255;
        if(action==128 || action==129){
            int delta=action==129?1:-1;
            if("bios".equals(host.mode)){
                host.biosScale=Math.max(1,Math.min(4,host.biosScale+delta));
                host.getWorld().notifyBlockUpdate(host.getPos(),host.getWorld().getBlockState(host.getPos()),host.getWorld().getBlockState(host.getPos()),2);
            }else host.pixelTextScale=Math.max(-1,Math.min(4,host.pixelTextScale+delta));
            host.markDirty();return true;
        }
        if(action>=130 && action<=133 && host.mode.equals("disk")){host.vm.taskControl(action);return true;}
        if(action>=140 && action<=152 && host.mode.equals("disk")){
            int scan=action<=149?action-81:action<=151?action-63:33;
            char c=action==152?(char)6:0;
            host.vm.key(c,scan,true);host.vm.key(c,scan,false);
            return true;
        }
        if(code<0 || code>=127)return false;
        host.input(code);return true;}
    @Override public ItemStack transferStackInSlot(EntityPlayer p,int i){return ItemStack.EMPTY;}
    static final class Handler implements IGuiHandler {
        public Object getServerGuiElement(int id,EntityPlayer p,World w,int x,int y,int z){
            if(id>=200 && id<200+ServerRack.CAPACITY){
                BlockPos panel=new BlockPos(x,y,z);
                if(w.getBlockState(panel).getBlock()!=IndustrialOC.MONITOR)return null;
                RackTile rack=RackTile.linked(w,panel);
                RackBlade blade=rack==null?null:rack.at(id-200);
                return blade==null||blade.isSwitch()?null:new RackMenu(p,blade,panel);
            }
            if(id>=100 && id<100+ServerRack.CAPACITY){
                net.minecraft.tileentity.TileEntity rack=w.getTileEntity(new BlockPos(x,y,z));
                if(!(rack instanceof RackTile))return null;
                RackBlade b=((RackTile)rack).at(id-100);
                return b==null||b.isSwitch()?null:new RackMenu(p,b);
            }

            BlockPos pos=new BlockPos(x,y,z);if(id==DiscMenu.GUI && w.getTileEntity(pos) instanceof DiscMenu.Tray)return new DiscMenu(p,w.getTileEntity(pos));
            NativeCase host=NativeHardwareBlock.computer(w,pos);
            return host==null?null:new NativeMenu(host,pos,p,id==3);
        }
        public Object getClientGuiElement(int id,EntityPlayer p,World w,int x,int y,int z){
            Object menu=getServerGuiElement(id,p,w,x,y,z);
            if(menu instanceof RackMenu)return new RackScreen((RackMenu)menu);
            if(menu instanceof DiscMenu)return new DiscScreen((DiscMenu)menu);
            return menu==null?null:new NativeClient.Screen((NativeMenu)menu);
        }
    }
}
