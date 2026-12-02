package dev.industrialoc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.*;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

final class DiscMenu extends Container {
    static final int GUI=21;
    interface Tray {
        default boolean acceptsMedium(ItemStack s){return IndustrialOC.isDisc(s.getItem()) || s.getItem() instanceof net.minecraft.item.ItemRecord;}
        ItemStack medium();
        void medium(ItemStack stack);
    }
    final boolean floppy;
    final TileEntity tile;

    DiscMenu(EntityPlayer player,TileEntity tile){this(player,tile,(Tray)tile);}
    DiscMenu(EntityPlayer player, TileEntity tile,Tray tray) {
        this.tile=tile;
        floppy=tile.getBlockType()==IndustrialOC.FLOPPY || tile.getBlockType()==IndustrialOC.STACK && tray!=tile;
        // Read the actual medium on every access so guest ejects and other viewers stay in sync.
        InventoryBasic drive=new InventoryBasic("M-Disc Drive",true,1) {
            @Override public ItemStack getStackInSlot(int i) { return tray.medium(); }
            @Override public void setInventorySlotContents(int i,ItemStack s) { tray.medium(s); }
            @Override public ItemStack decrStackSize(int i,int n) {
                if(n<=0)return ItemStack.EMPTY;
                ItemStack s=tray.medium();
                tray.medium(ItemStack.EMPTY);
                return s;
            }
            @Override public int getInventoryStackLimit(){return 1;}
        };
        addSlotToContainer(new Slot(drive,0,80,35) {
            @Override public boolean isItemValid(ItemStack s){return tray.acceptsMedium(s);}
        });
        for(int row=0;row<3;row++)for(int x=0;x<9;x++)
            addSlotToContainer(new Slot(player.inventory,9+9*row+x,8+18*x,84+18*row));
        for(int x=0;x<9;x++)addSlotToContainer(new Slot(player.inventory,x,8+18*x,142));
    }
    @Override public boolean canInteractWith(EntityPlayer p) {
        return !tile.isInvalid() && p.world==tile.getWorld() && p.world.getTileEntity(tile.getPos())==tile && p.getDistanceSqToCenter(tile.getPos())<=64;
    }
    @Override public ItemStack transferStackInSlot(EntityPlayer p,int index) {
        if(index<0 || index>=inventorySlots.size())return ItemStack.EMPTY;
        Slot slot=getSlot(index);
        ItemStack stack=slot.getStack();
        if(stack.isEmpty())return ItemStack.EMPTY;
        ItemStack before=stack.copy();
        if(index==0){
            if(!mergeItemStack(stack,1,37,true))return ItemStack.EMPTY;
        } else {
            Slot tray=getSlot(0);
            if(tray.getHasStack() || !tray.isItemValid(stack))return ItemStack.EMPTY;
            tray.putStack(stack.splitStack(1));
        }
        if(stack.isEmpty())slot.putStack(ItemStack.EMPTY);else slot.onSlotChanged();
        slot.onTake(p,stack);
        return before;
    }
}
