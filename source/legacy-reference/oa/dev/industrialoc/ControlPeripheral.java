package dev.industrialoc;

import dev.industrialoc.api.NativePeripheral;
import java.nio.charset.StandardCharsets;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

abstract class ControlPeripheral extends TileEntity implements NativePeripheral {
   void changed() {
      this.func_70296_d();
      if (this.field_145850_b != null && !this.field_145850_b.field_72995_K) {
         IBlockState state = this.field_145850_b.func_180495_p(this.field_174879_c);
         this.field_145850_b.func_184138_a(this.field_174879_c, state, state, 2);
      }
   }

   public NBTTagCompound func_189517_E_() {
      return this.func_189515_b(new NBTTagCompound());
   }

   public SPacketUpdateTileEntity func_189518_D_() {
      return new SPacketUpdateTileEntity(this.field_174879_c, 0, this.func_189517_E_());
   }

   public void onDataPacket(NetworkManager manager, SPacketUpdateTileEntity packet) {
      this.handleUpdateTag(packet.func_148857_g());
   }

   static double number(Object[] args, int index, String name) {
      if (index < args.length && args[index] instanceof Number n && Double.isFinite(n.doubleValue())) {
         return n.doubleValue();
      } else {
         throw new IllegalArgumentException("Expected finite " + name);
      }
   }

   static int integer(Object[] args, int index, int min, int max, String name) {
      double value = number(args, index, name);
      if (value == Math.rint(value) && !(value < min) && !(value > max)) {
         return (int)value;
      } else {
         throw new IllegalArgumentException(name + " must be " + min + "–" + max);
      }
   }

   static String text(Object[] args, int index, int limit, String name) {
      if (index < args.length) {
         Object value = args[index];
         if (value instanceof byte[] raw) {
            value = new String(raw, StandardCharsets.UTF_8);
         }

         if (value instanceof String string && string.length() <= limit && string.chars().noneMatch(Character::isISOControl) && string.indexOf(167) == -1) {
            return string;
         }
      }

      throw new IllegalArgumentException("Expected " + name + " of up to " + limit + " printable characters");
   }
}
