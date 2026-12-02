package dev.industrialoc;

import dev.industrialoc.api.NativePeripheral;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import java.nio.charset.StandardCharsets;

/** Common state synchronization and argument validation for physical controls. */
abstract class ControlPeripheral extends TileEntity implements NativePeripheral {
    void changed() {
        markDirty();
        if (world != null && !world.isRemote) {
            var state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 2);
        }
    }

    @Override public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }
    @Override public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }
    @Override public void onDataPacket(NetworkManager manager, SPacketUpdateTileEntity packet) {
        handleUpdateTag(packet.getNbtCompound());
    }

    static double number(Object[] args, int index, String name) {
        if (index < args.length && args[index] instanceof Number n && Double.isFinite(n.doubleValue())) {
            return n.doubleValue();
        }
        throw new IllegalArgumentException("Expected finite " + name);
    }

    static int integer(Object[] args, int index, int min, int max, String name) {
        double value = number(args, index, name);
        if (value != Math.rint(value) || value < min || value > max) {
            throw new IllegalArgumentException(name + " must be " + min + "–" + max);
        }
        return (int) value;
    }

    static String text(Object[] args, int index, int limit, String name) {
        if (index < args.length) {
            Object value = args[index];
            if (value instanceof byte[] raw) value = new String(raw, StandardCharsets.UTF_8);
            if (value instanceof String string && string.length() <= limit && string.chars().noneMatch(Character::isISOControl)
                    && string.indexOf('§') == -1) return string;
        }
        throw new IllegalArgumentException("Expected " + name + " of up to " + limit + " printable characters");
    }
}
