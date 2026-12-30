package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

final class WideSlot implements DiscMenu.Tray {
   private static final String KEY = "OasmParkedFloppy";
   final int format;
   private final DiscMenu.Tray mounted;
   private final BlockEntity tile;

   WideSlot(BlockEntity var1, int var2, DiscMenu.Tray var3) {
      this.tile = var1;
      this.format = var2;
      this.mounted = var3;
   }

   static DiscMenu menu(int window,int var0, Player var1, Level var2, int var3, int var4, int var5) {
      BlockPos var6 = new BlockPos(var3, var4, var5);
      BlockEntity var7 = var2.getBlockEntity(var6);
      int var8 = var0 - 70;
      return var7 instanceof DiscMenu.Tray var9
            && var2.getBlockState(var6).getBlock() instanceof WideDrive var10
            && (var10.mask & WideDrive.diskBit(var8)) != 0
         ? new DiscMenu(window,var1, var7, new WideSlot(var7, var8, var7 instanceof PairedDrive var12 ? var12.floppy : var9))
         : null;
   }

   static int active(BlockEntity var0) {
      DiscMenu.Tray var1 = var0 instanceof PairedDrive var2 ? var2.floppy : (DiscMenu.Tray)var0;
      ItemStack var3 = var1.medium();
      return var3.isEmpty() ? ((WideDrive)var0.getBlockState().getBlock()).format : FloppyMedia.format(var3);
   }

   static int format(Object var0) {
      return var0 instanceof WideSlot var1 ? var1.format : 0;
   }

   static Block label(Block var0, int var1) {
      return (Block)(var1 == 0 ? var0 : FloppyMedia.DRIVES[var1 - 1]);
   }

   @Override
   public boolean acceptsMedium(ItemStack var1) {
      return this.format == FloppyMedia.format(var1) && this.mounted.acceptsMedium(var1);
   }

   @Override
   public ItemStack medium() {
      ItemStack var1 = this.mounted.medium();
      return !var1.isEmpty() && FloppyMedia.format(var1) == this.format ? var1 : parked(this.tile, this.format);
   }

   static void park(BlockEntity tile, int format, ItemStack disk) {
      tile.getPersistentData().put(KEY + format, disk.serializeNBT());
   }

   static ItemStack parked(BlockEntity var0, int var1) {
      CompoundTag var2 = var0.getPersistentData();
      return var2.contains("OasmParkedFloppy" + var1) ? ItemStack.of(var2.getCompound("OasmParkedFloppy" + var1)) : ItemStack.EMPTY;
   }

   @Override
   public void medium(ItemStack var1) {
      ItemStack var2 = this.mounted.medium();
      CompoundTag var3 = this.tile.getPersistentData();
      var3.remove("OasmParkedFloppy" + this.format);
      boolean var4 = !var2.isEmpty() && FloppyMedia.format(var2) != this.format;
      if (!var1.isEmpty()) {
         if (var4) {
            this.mounted.medium(ItemStack.EMPTY);
            park(this.tile, FloppyMedia.format(var2), var2);
         }

         this.mounted.medium(var1);
      } else if (!var4) {
         ItemStack var5 = ItemStack.EMPTY;

         for (int var6 = 0; var6 < 3; var6++) {
            var5 = parked(this.tile, var6);
            if (!var5.isEmpty()) {
               var3.remove("OasmParkedFloppy" + var6);
               break;
            }
         }

         this.mounted.medium(var5);
      }

      this.tile.setChanged();
   }

   static void dropExtras(Level var0, BlockPos var1, BlockEntity var2) {
      if (var2 != null) {
         for (int var3 = 0; var3 < 3; var3++) {
            ItemStack var4 = parked(var2, var3);
            if (!var4.isEmpty()) {
               var2.getPersistentData().remove("OasmParkedFloppy" + var3);
               Block.popResource(var0, var1, var4);
            }
         }

         if (var2 instanceof PairedDrive var5) {
            ItemStack var6 = var5.floppy.medium();
            if (!var6.isEmpty()) {
               var5.floppy.medium(ItemStack.EMPTY);
               Block.popResource(var0, var1, var6);
            }
         }
      }
   }
}
