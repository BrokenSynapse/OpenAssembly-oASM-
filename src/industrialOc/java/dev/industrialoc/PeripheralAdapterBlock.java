package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

final class PeripheralAdapterBlock extends Block {
    private static final double EDGE = 1 / 16.0;
    private static final double FAR_EDGE = 1 - EDGE;
    private static final double INSET = 6 / 16.0;
    private static final AxisAlignedBB SOUTH_REAR = new AxisAlignedBB(EDGE, EDGE, INSET, FAR_EDGE, FAR_EDGE, 1);
    private static final AxisAlignedBB NORTH_REAR = new AxisAlignedBB(EDGE, EDGE, 0, FAR_EDGE, FAR_EDGE, 1 - INSET);
    private static final AxisAlignedBB WEST_REAR = new AxisAlignedBB(0, EDGE, EDGE, 1 - INSET, FAR_EDGE, FAR_EDGE);
    private static final AxisAlignedBB EAST_REAR = new AxisAlignedBB(INSET, EDGE, EDGE, 1, FAR_EDGE, FAR_EDGE);

    PeripheralAdapterBlock() {
        super(Material.IRON);
        setDefaultState(blockState.getBaseState().withProperty(FacingHardwareBlock.FACING, EnumFacing.NORTH));
    }

    @Override protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FacingHardwareBlock.FACING);
    }

    @Override public int getMetaFromState(IBlockState state) {
        return state.getValue(FacingHardwareBlock.FACING).getOpposite().getHorizontalIndex();
    }

    @Override public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FacingHardwareBlock.FACING, EnumFacing.getHorizontal(meta).getOpposite());
    }

    @Override public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float x, float y,
                                                       float z, int meta, EntityLivingBase placer) {
        // The broad face is opposite the model's stored direction.
        EnumFacing rear = side.getAxis().isHorizontal() ? side : placer.getHorizontalFacing().getOpposite();
        return getDefaultState().withProperty(FacingHardwareBlock.FACING, rear);
    }

    @Override public IBlockState withRotation(IBlockState state, Rotation rotation) {
        return state.withProperty(FacingHardwareBlock.FACING, rotation.rotate(state.getValue(FacingHardwareBlock.FACING)));
    }

    @Override public IBlockState withMirror(IBlockState state, Mirror mirror) {
        return withRotation(state, mirror.toRotation(state.getValue(FacingHardwareBlock.FACING)));
    }

    @Override public boolean isFullCube(IBlockState state) { return false; }
    @Override public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return switch (state.getValue(FacingHardwareBlock.FACING).getOpposite()) {
            case NORTH -> NORTH_REAR;
            case WEST -> WEST_REAR;
            case EAST -> EAST_REAR;
            default -> SOUTH_REAR;
        };
    }
}
