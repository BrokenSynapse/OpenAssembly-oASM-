package dev.powertransport.wire;

import java.math.BigInteger;
import java.util.Arrays;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.util.math.BlockPos;

final class CapacitorMenu extends Container {
   static final int GUI_ID = 6;
   private static final int WORDS = 12;
   private static final int COMMIT = 24;
   private final CapacitorTile tile;
   private final int[] received = new int[24];
   private final int[] sent = new int[24];
   private BigInteger stored = BigInteger.ZERO;
   private BigInteger capacity = BigInteger.ZERO;

   CapacitorMenu(CapacitorTile tile) {
      this.tile = tile;
      Arrays.fill(this.sent, -1);
   }

   int tier() {
      return this.tile.tier();
   }

   BigInteger stored() {
      return this.stored;
   }

   BigInteger capacity() {
      return this.capacity;
   }

   public void func_75132_a(IContainerListener listener) {
      super.func_75132_a(listener);
      this.send(listener, this.tile.stored(), this.tile.capacity(), true);
   }

   public void func_75142_b() {
      super.func_75142_b();
      BigInteger stored = this.tile.stored();
      BigInteger capacity = this.tile.capacity();

      for (IContainerListener listener : this.field_75149_d) {
         this.send(listener, stored, capacity, false);
      }

      for (int i = 0; i < 24; i++) {
         this.sent[i] = this.word(stored, capacity, i);
      }
   }

   private void send(IContainerListener listener, BigInteger stored, BigInteger capacity, boolean force) {
      boolean changed = false;

      for (int i = 0; i < 24; i++) {
         int word = this.word(stored, capacity, i);
         if (force || word != this.sent[i]) {
            listener.func_71112_a(this, i, word);
            changed = true;
         }
      }

      if (changed) {
         listener.func_71112_a(this, 24, 0);
      }
   }

   private int word(BigInteger stored, BigInteger capacity, int index) {
      return (index < 12 ? stored : capacity).shiftRight(16 * (index % 12)).intValue() & 65535;
   }

   public void func_75137_b(int id, int value) {
      if (id >= 0 && id < 24) {
         this.received[id] = value & 65535;
      } else if (id == 24) {
         this.stored = this.decode(0);
         this.capacity = this.decode(12);
      }
   }

   private BigInteger decode(int offset) {
      BigInteger value = BigInteger.ZERO;

      for (int i = 11; i >= 0; i--) {
         value = value.shiftLeft(16).add(BigInteger.valueOf(this.received[offset + i]));
      }

      return value;
   }

   public boolean func_75145_c(EntityPlayer player) {
      BlockPos pos = this.tile.func_174877_v();
      return !this.tile.func_145837_r()
         && player.field_70170_p.func_175667_e(pos)
         && player.field_70170_p.func_175625_s(pos) == this.tile
         && player.func_70092_e(pos.func_177958_n() + 0.5, pos.func_177956_o() + 0.5, pos.func_177952_p() + 0.5) <= 64.0;
   }
}
