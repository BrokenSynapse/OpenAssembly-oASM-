package dev.industrialoc;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class OpticalDriveBlock extends FacingHardwareBlock {
   public TileEntity func_149915_a(World world, int meta) {
      return new OpticalTray();
   }

   public EnumBlockRenderType func_149645_b(IBlockState state) {
      return EnumBlockRenderType.MODEL;
   }

   public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      if (!world.field_72995_K) {
         player.openGui(IndustrialOC.instance, 21, world, pos.func_177958_n(), pos.func_177956_o(), pos.func_177952_p());
      }

      return true;
   }

   public void func_180663_b(World world, BlockPos pos, IBlockState state) {
      if (!world.field_72995_K && world.func_175625_s(pos) instanceof OpticalTray) {
         OpticalTray tray = (OpticalTray)world.func_175625_s(pos);
         if (!tray.disc.func_190926_b()) {
            InventoryHelper.func_180173_a(world, pos.func_177958_n(), pos.func_177956_o(), pos.func_177952_p(), tray.disc);
         }
      }

      super.func_180663_b(world, pos, state);
   }
}
