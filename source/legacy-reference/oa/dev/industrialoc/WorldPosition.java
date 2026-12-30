package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

final class WorldPosition {
   private WorldPosition() {
   }

   static void save(NBTTagCompound tag, String key, BlockPos pos) {
      long packed = pos.func_177986_g();
      tag.func_74772_a(key, packed);
      if (!BlockPos.func_177969_a(packed).equals(pos)) {
         tag.func_74783_a(key + "XYZ", new int[]{pos.func_177958_n(), pos.func_177956_o(), pos.func_177952_p()});
      } else {
         tag.func_82580_o(key + "XYZ");
      }
   }

   static BlockPos load(NBTTagCompound tag, String key) {
      int[] axis = tag.func_74759_k(key + "XYZ");
      return axis.length == 3 ? new BlockPos(axis[0], axis[1], axis[2]) : BlockPos.func_177969_a(tag.func_74763_f(key));
   }

   static void write(ByteBuf out, BlockPos pos) {
      out.writeInt(pos.func_177958_n()).writeInt(pos.func_177956_o()).writeInt(pos.func_177952_p());
   }

   static BlockPos read(ByteBuf in) {
      return new BlockPos(in.readInt(), in.readInt(), in.readInt());
   }

   static String key(BlockPos pos) {
      long packed = pos.func_177986_g();
      return BlockPos.func_177969_a(packed).equals(pos) ? Long.toString(packed) : pos.func_177958_n() + "," + pos.func_177956_o() + "," + pos.func_177952_p();
   }
}
