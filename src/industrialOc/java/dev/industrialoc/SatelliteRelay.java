package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public final class SatelliteRelay extends FacingHardwareBlock {
    private static final PropertyBool MAST = PropertyBool.create("mast");
    static final Part PART = new Part();
    static final MastPart MAST_PART = new MastPart();
    static final int DISH_HEIGHT = 3;

    SatelliteRelay() {
        setRegistryName(IndustrialOC.ID, "satellite_relay");
        setUnlocalizedName(IndustrialOC.ID + ".satellite_relay");
        setCreativeTab(CreativeTabs.REDSTONE);
        setHardness(3);
    }

    public static final class Port extends TileEntity {}

    @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, MAST); }
    @Override public int getMetaFromState(IBlockState state) {
        return super.getMetaFromState(state) | (state.getValue(MAST) ? 4 : 0);
    }
    @Override public IBlockState getStateFromMeta(int meta) {
        return super.getStateFromMeta(meta & 3).withProperty(MAST, (meta & 4) != 0);
    }
    @Override public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side,
                                                     float x, float y, float z, int meta, EntityLivingBase placer) {
        return super.getStateForPlacement(world, pos, side, x, y, z, meta, placer).withProperty(MAST, true);
    }
    @Override public TileEntity createNewTileEntity(World world, int meta) { return new Port(); }
    @Override public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }
    @Override public boolean isOpaqueCube(IBlockState state) { return false; }
    @Override public boolean isFullCube(IBlockState state) { return false; }
    @Override public boolean canPlaceBlockOnSide(World world, BlockPos pos, EnumFacing face) {
        return face == EnumFacing.UP && super.canPlaceBlockOnSide(world, pos, face)
            && canFormMast(world, pos, null, ItemStack.EMPTY);
    }

    static boolean hasMast(IBlockState state) { return state.getValue(MAST); }

    private static boolean clear(World world, BlockPos pos, EntityPlayer player, ItemStack stack) {
        return !world.isOutsideBuildHeight(pos) && world.isBlockLoaded(pos) && world.getWorldBorder().contains(pos)
            && world.isAirBlock(pos) && (player == null || (world.isBlockModifiable(player, pos)
            && player.canPlayerEdit(pos, EnumFacing.UP, stack)));
    }

    static boolean canFormMast(World world, BlockPos base, EntityPlayer player, ItemStack stack) {
        if (!world.isSideSolid(base.down(), EnumFacing.UP) || !clear(world, base.up(), player, stack)) return false;
        // The rotated bowl overhangs the central mast in all four horizontal orientations.
        for (BlockPos pos : BlockPos.getAllInBoxMutable(base.add(-1, 2, -1), base.add(1, 4, 1))) {
            if (!clear(world, pos, player, stack)) return false;
        }
        return true;
    }

    private static IBlockState mastPart(IBlockState base, int height) {
        return MAST_PART.getStateFromMeta(height == DISH_HEIGHT ? 2 + base.getValue(FACING).getHorizontalIndex() : height - 1);
    }

    @Override public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        if (!world.isRemote && hasMast(state) && from.equals(pos.down()) && !world.isSideSolid(from, EnumFacing.UP))
            world.destroyBlock(pos, true);
    }

    @Override public EnumPushReaction getMobilityFlag(IBlockState state) { return EnumPushReaction.BLOCK; }

    private static BlockPos partPos(BlockPos center, int index) {
        int cell = index % 8;
        if (cell >= 4) cell++;
        return center.add(index < 8 ? cell % 3 - 1 : 0, cell / 3 - 1, index >= 8 ? cell % 3 - 1 : 0);
    }

    private static int first(IBlockState state) { return state.getValue(FACING).getAxis() == EnumFacing.Axis.X ? 8 : 0; }

    @Override public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        if (world.isRemote) return;
        if (hasMast(state)) {
            for (int height = 1; height <= DISH_HEIGHT; height++) {
                BlockPos part = pos.up(height);
                if (!world.isAirBlock(part) || !world.setBlockState(part, mastPart(state, height), 3)) {
                    world.setBlockToAir(pos);
                    return;
                }
            }
            return;
        }
        for (int index = first(state); index < first(state) + 8; index++) {
            BlockPos part = partPos(pos, index);
            if (!world.isBlockLoaded(part) || !world.isAirBlock(part) ||
                !world.setBlockState(part, PART.getStateFromMeta(index), 3)) {
                world.setBlockToAir(pos);
                return;
            }
        }
    }

    static boolean formed(World world, BlockPos pos) {
        if (!world.isBlockLoaded(pos)) return false;
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() != IndustrialOC.SIR) return false;
        if (hasMast(state)) {
            for (int height = 1; height <= DISH_HEIGHT; height++) {
                BlockPos part = pos.up(height);
                if (!world.isBlockLoaded(part) || world.getBlockState(part) != mastPart(state, height)) return false;
            }
            return true;
        }
        for (int index = first(state); index < first(state) + 8; index++) {
            BlockPos part = partPos(pos, index);
            if (!world.isBlockLoaded(part) || world.getBlockState(part) != PART.getStateFromMeta(index)) return false;
        }
        return true;
    }

    @Override public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                               EnumHand hand, EnumFacing side, float x, float y, float z) {
        return !hasMast(state) && PatchLinks.clickExternal(world, pos, state, player, hand, side, x, y, z);
    }

    @Override public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) {
            PatchLinks.breakExternal(world, pos);
            if (hasMast(state)) {
                for (int height = 1; height <= DISH_HEIGHT; height++) {
                    BlockPos part = pos.up(height);
                    if (world.isBlockLoaded(part) && world.getBlockState(part) == mastPart(state, height)) world.setBlockToAir(part);
                }
            } else for (int index = first(state); index < first(state) + 8; index++) {
                BlockPos part = partPos(pos, index);
                if (world.isBlockLoaded(part) && world.getBlockState(part) == PART.getStateFromMeta(index)) world.setBlockToAir(part);
            }
        }
        super.breakBlock(world, pos, state);
    }

    static final class MastPart extends Block {
        private static final PropertyInteger SECTION = PropertyInteger.create("section", 0, 5);
        private static final AxisAlignedBB POST = new AxisAlignedBB(.35, 0, .35, .65, 1, .65);

        MastPart() {
            super(Material.IRON);
            setRegistryName(IndustrialOC.ID, "satellite_relay_mast_part");
            setHardness(3);
        }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, SECTION); }
        @Override public int getMetaFromState(IBlockState state) { return state.getValue(SECTION); }
        @Override public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(SECTION, meta % 6); }
        @Override public boolean isOpaqueCube(IBlockState state) { return false; }
        @Override public boolean isFullCube(IBlockState state) { return false; }
        @Override public EnumPushReaction getMobilityFlag(IBlockState state) { return EnumPushReaction.BLOCK; }
        @Override public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return state.getValue(SECTION) < 2 ? POST : FULL_BLOCK_AABB;
        }
        @Override public int quantityDropped(java.util.Random random) { return 0; }

        @Override public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                                   EnumHand hand, EnumFacing side, float x, float y, float z) {
            if (state.getValue(SECTION) < 2) return false;
            BlockPos base = pos.down(DISH_HEIGHT);
            IBlockState anchor = world.getBlockState(base);
            return anchor.getBlock() == IndustrialOC.SIR && hasMast(anchor) && mastPart(anchor, DISH_HEIGHT) == state
                && world.isBlockModifiable(player, pos)
                && PatchLinks.clickExternal(world, base, anchor, player, hand, side, x, y, z);
        }

        @Override public void breakBlock(World world, BlockPos pos, IBlockState state) {
            if (world.isRemote) return;
            int section = state.getValue(SECTION);
            int height = section < 2 ? section + 1 : DISH_HEIGHT;
            BlockPos base = pos.down(height);
            IBlockState anchor = world.getBlockState(base);
            if (anchor.getBlock() == IndustrialOC.SIR && hasMast(anchor) && mastPart(anchor, height) == state)
                world.destroyBlock(base, true);
        }
    }

    static final class Part extends Block {
        private static final PropertyInteger INDEX = PropertyInteger.create("part", 0, 15);
        Part() {
            super(Material.IRON);
            setRegistryName(IndustrialOC.ID, "satellite_relay_part");
            setHardness(3);
        }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, INDEX); }
        @Override public int getMetaFromState(IBlockState state) { return state.getValue(INDEX); }
        @Override public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(INDEX, meta); }
        @Override public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }
        @Override public boolean isOpaqueCube(IBlockState state) { return false; }
        @Override public boolean isFullCube(IBlockState state) { return false; }
        @Override public EnumPushReaction getMobilityFlag(IBlockState state) { return EnumPushReaction.BLOCK; }
        @Override public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return getMetaFromState(state) < 8
                ? new AxisAlignedBB(0, 0, .18, 1, 1, .82)
                : new AxisAlignedBB(.18, 0, 0, .82, 1, 1);
        }
        @Override public int quantityDropped(java.util.Random random) { return 0; }
        @Override public void breakBlock(World world, BlockPos pos, IBlockState state) {
            if (world.isRemote) return;
            int index = getMetaFromState(state);
            BlockPos core = pos.subtract(partPos(BlockPos.ORIGIN, index));
            if (!world.isBlockLoaded(core)) return;
            IBlockState anchor = world.getBlockState(core);
            if (anchor.getBlock() == IndustrialOC.SIR && !hasMast(anchor)
                && first(anchor) == (index / 8) * 8) world.destroyBlock(core, true);
        }
    }
}
