package dev.industrialoc;
import net.minecraft.item.ItemStack;

public class OcFloppyTray extends li.cil.oc.common.tileentity.DiskDrive implements DiscMenu.Tray {
    public ItemStack medium(){return ((net.minecraft.inventory.IInventory)(Object)this).getStackInSlot(0);}
    public void medium(ItemStack stack){((net.minecraft.inventory.IInventory)(Object)this).setInventorySlotContents(0,stack);markDirty();}
    public boolean acceptsMedium(ItemStack stack){return ((net.minecraft.inventory.IInventory)(Object)this).isItemValidForSlot(0,stack);}
}
