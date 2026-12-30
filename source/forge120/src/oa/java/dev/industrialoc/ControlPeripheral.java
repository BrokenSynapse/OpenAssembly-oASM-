package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import dev.industrialoc.api.NativePeripheral;
import java.nio.charset.StandardCharsets;

abstract class ControlPeripheral extends BlockEntity implements NativePeripheral {
   ControlPeripheral(net.minecraft.world.level.block.entity.BlockEntityType<?> kind,net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(kind,bp,state);}
   void changed() {
      this.setChanged();
      if (this.level != null && !this.level.isClientSide) {
         BlockState state = this.level.getBlockState(this.worldPosition);
         this.level.sendBlockUpdated(this.worldPosition, state, state, 2);
      }
   }

   public CompoundTag getUpdateTag() {
      return this.saveWithFullMetadata();
   }

   public ClientboundBlockEntityDataPacket getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public void onDataPacket(Connection manager, ClientboundBlockEntityDataPacket packet) {
      this.handleUpdateTag(packet.getTag());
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
