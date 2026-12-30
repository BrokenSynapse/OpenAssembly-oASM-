package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import io.netty.buffer.ByteBuf;

final class WorldPosition {
   private WorldPosition() {
   }

   static void save(CompoundTag tag, String key, BlockPos pos) {
      long packed = pos.asLong();
      tag.putLong(key, packed);
      if (!BlockPos.of(packed).equals(pos)) {
         tag.putIntArray(key + "XYZ", new int[]{pos.getX(), pos.getY(), pos.getZ()});
      } else {
         tag.remove(key + "XYZ");
      }
   }

   static BlockPos load(CompoundTag tag, String key) {
      int[] axis = tag.getIntArray(key + "XYZ");
      return axis.length == 3 ? new BlockPos(axis[0], axis[1], axis[2]) : BlockPos.of(tag.getLong(key));
   }

   static void write(ByteBuf out, BlockPos pos) {
      out.writeInt(pos.getX()).writeInt(pos.getY()).writeInt(pos.getZ());
   }

   static BlockPos read(ByteBuf in) {
      return new BlockPos(in.readInt(), in.readInt(), in.readInt());
   }

   static String key(BlockPos pos) {
      long packed = pos.asLong();
      return BlockPos.of(packed).equals(pos) ? Long.toString(packed) : pos.getX() + "," + pos.getY() + "," + pos.getZ();
   }
}
