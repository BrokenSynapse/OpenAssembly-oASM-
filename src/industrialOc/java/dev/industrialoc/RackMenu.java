package dev.industrialoc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.*;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

final class RackMenu extends Container {
    final RackBlade blade;
    final net.minecraft.util.math.BlockPos panel;
    String[] screen=new String[0];
    private String[] lastScreen;
    int shownRF,shownDemand,shownBoot,shownActive;
    private int lastRF=-1,lastDemand=-1,lastBoot=-1,lastActive=-1;
    public void detectAndSendChanges(){
        super.detectAndSendChanges();
        int rf=blade.rack.stored,demand=blade.rack.demand(),active=(blade.vm.active()||blade.bios.open)?1:0;
        for(IContainerListener listener:listeners){
            if(rf!=lastRF){listener.sendWindowProperty(this,1,rf&65535);listener.sendWindowProperty(this,2,rf>>>16);}
            if(demand!=lastDemand)listener.sendWindowProperty(this,3,demand);
            if(blade.boot!=lastBoot)listener.sendWindowProperty(this,4,blade.boot);
            if(active!=lastActive)listener.sendWindowProperty(this,5,active);
        }
        String[] rows=panel==null?new String[0]:blade.bios.open?blade.bios.lines():panel==null?new String[0]:blade.vm.active()?blade.vm.displayTerminal().split("\n",-1):new String[]{"Chassis powered down. Press Ctrl+1 for BIOS."};
        if(!java.util.Arrays.equals(lastScreen,rows)){
            for(IContainerListener l:listeners)if(l instanceof net.minecraft.entity.player.EntityPlayerMP)
                RackInteractions.NET.sendTo(new RackBiosFrame(windowId,rows),(net.minecraft.entity.player.EntityPlayerMP)l);
            lastScreen=rows;
        }
        lastRF=rf;lastDemand=demand;lastBoot=blade.boot;lastActive=active;
    }
    public void updateProgressBar(int id,int value){
        if(id==1)shownRF=(shownRF&0xffff0000)|(value&65535);
        if(id==2)shownRF=(shownRF&65535)|(value<<16);
        if(id==3)shownDemand=value;
        if(id==4)shownBoot=value;
        if(id==5)shownActive=value;
    }
    RackMenu(EntityPlayer p,RackBlade b){this(p,b,null);}
    RackMenu(EntityPlayer p,RackBlade b,net.minecraft.util.math.BlockPos monitor){blade=b;panel=monitor;
        if(panel!=null)return;
        for(int i=0;i<RackBlade.COUNT;i++){
            int k=i;
            int row=i>=31?(i<39?2:3):i<3?0:i<11?1:i<17?3:4+(i-17)/7;
            int col=i>=39?6+i-39:i>=31?i-31:i<3?i:i<11?i-3:i<17?i-11:(i-17)%7;
            addSlotToContainer(new SlotItemHandler(b.parts,i,63+18*col,22+18*row){
                public boolean isItemValid(ItemStack s){return !b.bios.open && !b.vm.active() && b.accepts(k,s) && super.isItemValid(s);}
                public boolean canTakeStack(EntityPlayer p){return !b.bios.open && b.canRemove(k)&&super.canTakeStack(p);}
            });}
        for(int r=0;r<3;r++)for(int x=0;x<9;x++)addSlotToContainer(new Slot(p.inventory,9+9*r+x,30+18*x,159+18*r));
        for(int x=0;x<9;x++)addSlotToContainer(new Slot(p.inventory,x,30+18*x,217));
    }
    public boolean canInteractWith(EntityPlayer p){return !blade.rack.isInvalid() && p.world==blade.rack.getWorld() && (panel==null?p.getDistanceSqToCenter(blade.rack.getPos())<=64:p.getDistanceSqToCenter(panel)<=64 && p.world.getBlockState(panel).getBlock()==IndustrialOC.MONITOR && RackTile.linked(p.world,panel)==blade.rack) && (p.world.isRemote || blade.rack.at(blade.bay)==blade);}
    static final int CLEAR_CMOS=9;
    public boolean enchantItem(EntityPlayer p,int action){if(!canInteractWith(p))return false;
        if(action==CLEAR_CMOS && panel==null && !blade.isSwitch()){
            blade.clearCmos();
            ServerRack.say(p,"CMOS cleared. Stock settings restored.");
            return true;
        }
        if(action==0){ServerRack.say(p,blade.power());return true;}
        if(panel!=null&&!blade.bios.open){
            if(action==2){if(blade.vm.active())blade.power();ServerRack.say(p,blade.power(true));}
            else if(blade.vm.active()){if(action==3)blade.vm.key((char)13,28,true);else if(action==4)blade.vm.key((char)8,14,true);else if(action>=32&&action<=126)blade.vm.key((char)action,0,true);}
            return true;
        }
        if(blade.bios.open && action>=2){
            if(action==2)blade.bios.show();
            else if(blade.bios.optical){
                if(action==3){blade.bios.submit(blade.bios.line);blade.bios.line="";}
                else if(action==4 && !blade.bios.line.isEmpty())blade.bios.line=blade.bios.line.substring(0,blade.bios.line.length()-1);
                else if(action>=32 && action<=126 && blade.bios.line.length()<80)blade.bios.line+=(char)action;
            }else if(action<=8)blade.bios.menu.key(new int[]{0,0,0,28,14,203,205,200,208}[action],blade.bios);
            blade.markChanged();return true;
        }
        if(action==1&&!blade.bios.open&&!blade.vm.active() && blade.slots(RackBlade.DISK)>0){
            blade.boot=(blade.boot+1)%blade.slots(RackBlade.DISK);ServerRack.say(p,"Boot bay "+(1+blade.boot));
        }else return false;blade.rack.markDirty();return true;}
    public ItemStack transferStackInSlot(EntityPlayer p,int index){
        if(panel!=null)return ItemStack.EMPTY;
        Slot slot=inventorySlots.get(index);if(!slot.getHasStack()||!slot.canTakeStack(p))return ItemStack.EMPTY;
        ItemStack stack=slot.getStack(),before=stack.copy();
        if(index<RackBlade.COUNT){if(!mergeItemStack(stack,RackBlade.COUNT,inventorySlots.size(),true))return ItemStack.EMPTY;}
        else{boolean moved=false;for(int i=0;i<RackBlade.COUNT;i++)if(inventorySlots.get(i).isItemValid(stack)&&!inventorySlots.get(i).getHasStack()){inventorySlots.get(i).putStack(stack.splitStack(1));moved=true;break;}if(!moved)return ItemStack.EMPTY;}
        if(stack.isEmpty())slot.putStack(ItemStack.EMPTY);else slot.onSlotChanged();slot.onTake(p,stack);return before;
    }
}
