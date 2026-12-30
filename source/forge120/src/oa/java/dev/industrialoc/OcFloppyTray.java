package dev.industrialoc;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import li.cil.oc.common.blockentity.DiskDrive;

public class OcFloppyTray extends DiskDrive implements DiscMenu.Tray {
   public OcFloppyTray(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(bp,state);}
   @Override public net.minecraft.world.level.block.entity.BlockEntityType<?> getType(){return ForgeContent.types.get(getClass());}
   @Override
   public ItemStack medium() {
      return ((Container)this).getItem(0);
   }

   @Override
   public void medium(ItemStack stack) {
      ((Container)this).setItem(0, stack);
      this.setChanged();
   }

   @Override
   public boolean acceptsMedium(ItemStack stack) {
      return ((Container)this).canPlaceItem(0, stack);
   }

   public boolean canPlaceItem(int var1, ItemStack var2) {
      return super.canPlaceItem(var1, var2) & FloppyMedia.fits(this, var2);
   }
}
