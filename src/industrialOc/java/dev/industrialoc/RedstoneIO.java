package dev.industrialoc;

import dev.industrialoc.api.NativePeripheral;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;

final class RedstoneIO extends BlockContainer {
    RedstoneIO() {
        super(Material.IRON);
        setRegistryName(IndustrialOC.ID, "redstone_io");
        setUnlocalizedName(IndustrialOC.ID + ".redstone_io");
        setHardness(2);
        setCreativeTab(CreativeTabs.REDSTONE);
    }

    @Override public TileEntity createNewTileEntity(World world, int meta) { return new Port(); }
    @Override public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }
    @Override public boolean canProvidePower(IBlockState state) { return true; }
    @Override public boolean shouldCheckWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return false;
    }

    @Override public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        TileEntity tile = world.getTileEntity(pos);
        // Vanilla queries use the direction from the receiver toward the source.
        return tile instanceof Port && side != null ? ((Port) tile).outputs[side.getOpposite().getIndex()] : 0;
    }

    @Override public int getStrongPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return getWeakPower(state, world, pos, side);
    }

    @Override public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos changed) {
        if (world.isRemote) return;
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof Port) ((Port) tile).sample();
    }

    @Override public void breakBlock(World world, BlockPos pos, IBlockState state) {
        FireWire.broken(world, pos);
        TileEntity tile = world.getTileEntity(pos);
        super.breakBlock(world, pos, state);
        if (!world.isRemote && tile instanceof Port) {
            for (EnumFacing face : EnumFacing.VALUES) {
                if (((Port) tile).outputs[face.getIndex()] != 0)
                    world.notifyNeighborsOfStateExcept(pos.offset(face), this, face.getOpposite());
            }
        }
    }

    public static final class Port extends TileEntity implements NativePeripheral {
        private static final int HISTORY = 64;
        private static final Collection<String> METHODS = Collections.unmodifiableList(Arrays.asList(
                "getInput", "getOutput", "setOutput", "getInputEventCursor", "pollInputEvent"));
        private final byte[] inputs = new byte[6];
        private final byte[] outputs = new byte[6];
        private final byte[] history = new byte[HISTORY * 3];
        private boolean initialized;
        private long sequence;

        @Override public void onLoad() {
            if (!world.isRemote) sample();
        }

        private void sample() {
            boolean dirty = !initialized;
            for (EnumFacing face : EnumFacing.VALUES) {
                int index = face.getIndex();
                BlockPos neighbor = pos.offset(face);
                if (!world.isBlockLoaded(neighbor)) continue;
                int next = world.getRedstonePower(neighbor, face);
                int previous = inputs[index];
                if (initialized && previous != next) {
                    int slot = (int) (sequence++ % HISTORY) * 3;
                    history[slot] = (byte) index;
                    history[slot + 1] = (byte) previous;
                    history[slot + 2] = (byte) next;
                    dirty = true;
                }
                inputs[index] = (byte) next;
            }
            initialized = true;
            if (dirty) markDirty();
        }

        @Override public String type() { return "redstone_io"; }
        @Override public Collection<String> methods() { return METHODS; }

        @Override public Object[] call(String method, Object[] args) {
            switch (method) {
                case "getInput":
                    EnumFacing input = face(args);
                    sample();
                    return new Object[]{inputs[input.getIndex()]};
                case "getOutput":
                    return new Object[]{outputs[face(args).getIndex()]};
                case "setOutput":
                    EnumFacing output = face(args);
                    int strength = (int) integer(args, 1, 15, "strength (0–15)");
                    int index = output.getIndex();
                    if (outputs[index] != strength) {
                        outputs[index] = (byte) strength;
                        markDirty();
                        world.notifyNeighborsOfStateChange(pos, getBlockType(), false);
                        world.notifyNeighborsOfStateExcept(pos.offset(output), getBlockType(), output.getOpposite());
                    }
                    return new Object[]{strength};
                case "getInputEventCursor":
                    sample();
                    return new Object[]{sequence};
                case "pollInputEvent":
                    long cursor = integer(args, 0, Long.MAX_VALUE, "event cursor");
                    sample();
                    if (cursor > sequence) throw new IllegalArgumentException("Event cursor is ahead of this block");
                    if (cursor == sequence) return new Object[]{cursor};
                    long next = Math.max(cursor, sequence - HISTORY) + 1;
                    int slot = (int) ((next - 1) % HISTORY) * 3;
                    return new Object[]{next, "redstone_changed", EnumFacing.VALUES[history[slot]].getName(),
                            history[slot + 1], history[slot + 2], next - cursor - 1};
                default:
                    throw new IllegalArgumentException("Unknown redstone I/O method: " + method);
            }
        }

        private static EnumFacing face(Object[] args) {
            Object value = args.length == 0 ? null : args[0];
            if (value instanceof byte[]) value = new String((byte[]) value, StandardCharsets.UTF_8);
            if (value instanceof String) {
                for (EnumFacing face : EnumFacing.VALUES) if (face.getName().equals(value)) return face;
            } else if (value instanceof Number) {
                return EnumFacing.VALUES[(int) integer(args, 0, 5, "side (0–5)")];
            }
            throw new IllegalArgumentException("Expected down, up, north, south, west, east, or side index 0–5");
        }

        private static long integer(Object[] args, int index, long max, String name) {
            if (index < args.length && args[index] instanceof Number) {
                Number value = (Number) args[index];
                long whole = value.longValue();
                double fraction = value.doubleValue();
                if (whole >= 0 && whole <= max && Double.isFinite(fraction) && fraction == whole) return whole;
            }
            throw new IllegalArgumentException("Expected " + name);
        }

        @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setByteArray("Inputs", inputs.clone());
            tag.setByteArray("Outputs", outputs.clone());
            tag.setByteArray("InputEvents", history.clone());
            tag.setLong("InputSequence", sequence);
            tag.setBoolean("InputInitialized", initialized);
            return tag;
        }

        @Override public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            restore(tag, "Inputs", inputs);
            restore(tag, "Outputs", outputs);
            restore(tag, "InputEvents", history);
            sequence = Math.max(0, tag.getLong("InputSequence"));
            initialized = tag.getBoolean("InputInitialized");
        }

        private static void restore(NBTTagCompound tag, String key, byte[] target) {
            byte[] saved = tag.getByteArray(key);
            if (saved.length == target.length) System.arraycopy(saved, 0, target, 0, target.length);
        }
    }
}
