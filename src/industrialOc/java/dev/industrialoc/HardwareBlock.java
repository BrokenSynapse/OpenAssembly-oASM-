package dev.industrialoc;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class HardwareBlock extends FacingHardwareBlock {
    private final boolean gpu;

    HardwareBlock(boolean gpu) {
        super();
        this.gpu = gpu;
        setHardness(3);
    }

    @Override public boolean canProvidePower(IBlockState state) { return !gpu; }
    @Override public int getWeakPower(IBlockState state, net.minecraft.world.IBlockAccess access, BlockPos pos, EnumFacing side) {
        TileEntity tile = access.getTileEntity(pos);
        return tile instanceof IndustrialCase ? ((IndustrialCase) tile).signal(side.getOpposite()) : 0;
    }
    @Override public TileEntity createNewTileEntity(World world, int meta) { return gpu ? new GpuServer() : new IndustrialCase(); }
    @Override public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                    EnumHand hand, EnumFacing side, float x, float y, float z) {
        if (!gpu && PatchLinks.clickExternal(world,pos,state,player,hand,side,x,y,z)) return true;
        net.minecraft.item.Item tool = player.getHeldItem(hand).getItem();
        if (!gpu && (tool == net.minecraft.init.Items.CLOCK || tool == net.minecraft.init.Items.PAPER)) {
            if (!world.isRemote && world.getTileEntity(pos) instanceof IndustrialCase) {
                IndustrialCase computer = (IndustrialCase) world.getTileEntity(pos);
                String message = computer.wasm.status();
                if (tool == net.minecraft.init.Items.PAPER) {
                    if (computer.running()) message = "Power down before switching architecture.";
                    else { message = computer.wasm.select(); computer.markDirty(); }
                }
                player.sendMessage(new net.minecraft.util.text.TextComponentString(message));
            }
            return true;
        }
        if (!world.isRemote) player.openGui(IndustrialOC.instance, 0, world, pos.getX(), pos.getY(), pos.getZ());
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if (!gpu) PatchLinks.breakExternal(world,pos);
        TileEntity tile = world.getTileEntity(pos);
        if (!world.isRemote && tile instanceof PoweredHardware) {
            PoweredHardware hardware = (PoweredHardware) tile;
            for (int i = 0; i < hardware.inventory().getSlots(); i++) {
                ItemStack removed = hardware.inventory().extractItem(i, 64, false);
                if (!removed.isEmpty()) spawnAsEntity(world, pos, removed);
            }
        }
        super.breakBlock(world, pos, state);
    }
}
