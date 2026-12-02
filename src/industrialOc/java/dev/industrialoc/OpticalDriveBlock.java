package dev.industrialoc;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class OpticalDriveBlock extends FacingHardwareBlock {
    @Override public TileEntity createNewTileEntity(World world, int meta) { return new OpticalTray(); }
    @Override public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }
    @Override public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
            EnumHand hand, EnumFacing side, float x, float y, float z) {
        if (!world.isRemote) player.openGui(IndustrialOC.instance, DiscMenu.GUI, world, pos.getX(), pos.getY(), pos.getZ());
        return true;
    }
    @Override public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote && world.getTileEntity(pos) instanceof OpticalTray) {
            OpticalTray tray = (OpticalTray)world.getTileEntity(pos);
            if (!tray.disc.isEmpty()) InventoryHelper.spawnItemStack(world,pos.getX(),pos.getY(),pos.getZ(),tray.disc);
        }
        super.breakBlock(world,pos,state);
    }
}

