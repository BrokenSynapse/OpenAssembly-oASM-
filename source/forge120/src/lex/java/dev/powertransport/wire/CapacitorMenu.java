package dev.powertransport.wire;

import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.math.BigInteger;
import java.util.Arrays;

final class CapacitorMenu extends AbstractContainerMenu {
   static final int GUI_ID = 6;
   private static final int WORDS = 12;
   private static final int COMMIT = 24;
   private final CapacitorTile tile;
   private final int[] received = new int[24];
   private final int[] sent = new int[24];
   private BigInteger stored = BigInteger.ZERO;
   private BigInteger capacity = BigInteger.ZERO;

   CapacitorMenu(int id,CapacitorTile tile) {
      super(SuperconductingWire.CAP_MENU.get(),id);
      this.tile = tile;
      for(int index=0;index<24;index++){
         int i=index;
         addDataSlot(new DataSlot(){
            public int get(){return tile.getLevel().isClientSide?received[i]:word(tile.stored(),tile.capacity(),i);}
            public void set(int val){received[i]=val & 65535;stored=decode(0);capacity=decode(12);}
         });
      }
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

   public ItemStack quickMoveStack(Player player,int slot){return ItemStack.EMPTY;}

   private int word(BigInteger stored, BigInteger capacity, int index) {
      return (index < 12 ? stored : capacity).shiftRight(16 * (index % 12)).intValue() & 65535;
   }

   private BigInteger decode(int offset) {
      BigInteger value = BigInteger.ZERO;

      for (int i = 11; i >= 0; i--) {
         value = value.shiftLeft(16).add(BigInteger.valueOf(this.received[offset + i]));
      }

      return value;
   }

   public boolean stillValid(Player player) {
      BlockPos pos = this.tile.getBlockPos();
      return !this.tile.isRemoved()
         && player.level().hasChunkAt(pos)
         && player.level().getBlockEntity(pos) == this.tile
         && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
   }
}
