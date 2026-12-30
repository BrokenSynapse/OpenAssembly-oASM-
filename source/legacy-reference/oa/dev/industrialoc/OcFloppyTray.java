package dev.industrialoc;

import li.cil.oc.common.tileentity.DiskDrive;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

public class OcFloppyTray extends DiskDrive implements DiscMenu.Tray {
   @Override
   public ItemStack medium() {
      return ((IInventory)this).func_70301_a(0);
   }

   @Override
   public void medium(ItemStack stack) {
      ((IInventory)this).func_70299_a(0, stack);
      this.func_70296_d();
   }

   @Override
   public boolean acceptsMedium(ItemStack stack) {
      return ((IInventory)this).func_94041_b(0, stack);
   }

   public boolean func_94041_b(int var1, ItemStack var2) {
      return super.func_94041_b(var1, var2) & FloppyMedia.fits(this, var2);
   }
}
