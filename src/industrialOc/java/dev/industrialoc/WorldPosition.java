package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

final class WorldPosition {
    private WorldPosition() {}

    static void save(NBTTagCompound tag, String key, BlockPos pos) {
        long packed = pos.toLong();
        tag.setLong(key, packed);
        if (!BlockPos.fromLong(packed).equals(pos)) {
            tag.setIntArray(key + "XYZ", new int[]{pos.getX(), pos.getY(), pos.getZ()});
        } else {
            tag.removeTag(key + "XYZ");
        }
    }

    static BlockPos load(NBTTagCompound tag, String key) {
        int[] axis = tag.getIntArray(key + "XYZ");
        return axis.length == 3 ? new BlockPos(axis[0], axis[1], axis[2]) : BlockPos.fromLong(tag.getLong(key));
    }

    static void write(ByteBuf out, BlockPos pos) {
        out.writeInt(pos.getX()).writeInt(pos.getY()).writeInt(pos.getZ());
    }

    static BlockPos read(ByteBuf in) {
        return new BlockPos(in.readInt(), in.readInt(), in.readInt());
    }

    static String key(BlockPos pos) {
        long packed = pos.toLong();
        return BlockPos.fromLong(packed).equals(pos) ? Long.toString(packed) :
            pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }
}
