package dev.industrialoc;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class SatelliteRelayItem extends ItemBlock {
   SatelliteRelayItem(SatelliteRelay block) {
      super(block);
      this.setRegistryName(block.getRegistryName());
   }

   public EnumActionResult func_180614_a(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing side, float x, float y, float z) {
      return side == EnumFacing.UP && world.isSideSolid(pos, EnumFacing.UP)
         ? super.func_180614_a(player, world, pos, hand, side, x, y, z)
         : EnumActionResult.FAIL;
   }

   public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, BlockPos pos, EnumFacing side, float x, float y, float z, IBlockState state) {
      return side == EnumFacing.UP
         && SatelliteRelay.canFormMast(world, pos, player, stack)
         && super.placeBlockAt(stack, player, world, pos, side, x, y, z, state)
         && (world.field_72995_K || SatelliteRelay.formed(world, pos));
   }
}
