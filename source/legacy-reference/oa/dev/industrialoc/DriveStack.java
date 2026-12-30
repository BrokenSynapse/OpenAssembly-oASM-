package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class DriveStack {
   static final PropertyBool BASE = PropertyBool.func_177716_a("dac");

   static BlockStateContainer states(Block var0) {
      return new BlockStateContainer(var0, new IProperty[]{FacingHardwareBlock.FACING, DriveBlock.HIGH, BASE});
   }

   static boolean raised(IBlockState var0) {
      return var0.func_177230_c() instanceof DriveBlock && (Boolean)var0.func_177229_b(BASE);
   }

   static boolean dac(IBlockState var0) {
      return var0.func_177230_c() == DeskAudio.DAC || raised(var0);
   }

   static double lift(IBlockState var0) {
      return raised(var0) ? 0.15 : 0.0;
   }

   static double dacY(IBlockState var0) {
      return var0.func_177230_c() instanceof WideDrive var1 ? var1.bottom(var0, 16) : 0.0;
   }

   static IBlockState copy(IBlockState var0, IBlockState var1) {
      return var0.func_177226_a(BASE, raised(var1));
   }

   static IBlockState decode(IBlockState var0, int var1) {
      return var0.func_177226_a(BASE, (var1 & 8) != 0);
   }

   static int encode(int var0, IBlockState var1) {
      return var0 | (raised(var1) ? 8 : 0);
   }

   static AxisAlignedBB bounds(AxisAlignedBB var0, IBlockState var1) {
      if (!raised(var1)) {
         return var0;
      } else {
         double var2 = 0.2625;
         double var4 = 0.175;
         if (((EnumFacing)var1.func_177229_b(FacingHardwareBlock.FACING)).func_82601_c() != 0) {
            double var6 = var2;
            var2 = var4;
            var4 = var6;
         }

         return new AxisAlignedBB(0.5 - var2, 0.0, 0.5 - var4, 0.5 + var2, 0.15 + var0.field_72337_e, 0.5 + var4);
      }
   }

   static void drops(NonNullList<ItemStack> var0, IBlockState var1) {
      if (raised(var1)) {
         var0.add(new ItemStack(Item.func_150898_a(DeskAudio.DAC)));
      }
   }

   static void broken(World var0, BlockPos var1, IBlockState var2) {
      if (raised(var2) && !raised(var0.func_180495_p(var1))) {
         Wiring.cleanup(var0, var1);
      }
   }
}
