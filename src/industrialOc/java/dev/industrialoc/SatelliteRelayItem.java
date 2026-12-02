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
        setRegistryName(block.getRegistryName());
    }

    @Override public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand,
                                               EnumFacing side, float x, float y, float z) {
        if (side != EnumFacing.UP || !world.isSideSolid(pos, EnumFacing.UP)) return EnumActionResult.FAIL;
        return super.onItemUse(player, world, pos, hand, side, x, y, z);
    }

    @Override public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, BlockPos pos,
                                         EnumFacing side, float x, float y, float z, IBlockState state) {
        return side == EnumFacing.UP && SatelliteRelay.canFormMast(world, pos, player, stack) &&
            super.placeBlockAt(stack, player, world, pos, side, x, y, z, state) &&
            (world.isRemote || SatelliteRelay.formed(world, pos));
    }
}
