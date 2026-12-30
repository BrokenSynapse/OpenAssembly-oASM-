package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;

final class DriveStack {
   static final BooleanProperty BASE = BooleanProperty.create("dac");


   static boolean raised(BlockState var0) {
      return var0.getBlock() instanceof DriveBlock && (Boolean)var0.getValue(BASE);
   }

   static boolean dac(BlockState var0) {
      return var0.getBlock() == DeskAudio.DAC || raised(var0);
   }

   static double lift(BlockState var0) {
      return raised(var0) ? 0.15 : 0.0;
   }

   static double dacY(BlockState var0) {
      return var0.getBlock() instanceof WideDrive var1 ? var1.bottom(var0, 16) : 0.0;
   }

   static BlockState copy(BlockState var0, BlockState var1) {
      return var0.setValue(BASE, raised(var1));
   }

   static BlockState decode(BlockState var0, int var1) {
      return var0.setValue(BASE, (var1 & 8) != 0);
   }

   static int encode(int var0, BlockState var1) {
      return var0 | (raised(var1) ? 8 : 0);
   }

   static AABB bounds(AABB var0, BlockState var1) {
      if (!raised(var1)) {
         return var0;
      } else {
         double var2 = 0.2625;
         double var4 = 0.175;
         if (((Direction)var1.getValue(FacingHardwareBlock.FACING)).getStepX() != 0) {
            double var6 = var2;
            var2 = var4;
            var4 = var6;
         }

         return new AABB(0.5 - var2, 0.0, 0.5 - var4, 0.5 + var2, 0.15 + var0.maxY, 0.5 + var4);
      }
   }

   static void drops(NonNullList<ItemStack> var0, BlockState var1) {
      if (raised(var1)) {
         var0.add(new ItemStack(Item.byBlock(DeskAudio.DAC)));
      }
   }

   static void broken(Level var0, BlockPos var1, BlockState var2) {
      if (raised(var2) && !raised(var0.getBlockState(var1))) {
         Wiring.cleanup(var0, var1);
      }
   }
}
