package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

final class WideDrive extends DriveBlock {
   final int format;
   final int mask;
   final double width;
   final double height;

   WideDrive(int var1) {
      this.mask = var1;
      this.format = (var1 & 8) != 0 ? 2 : 1;
      this.width = Desk.floppyWidth(this.format);
      this.height = Desk.floppyHeight(this.format);
      this.setRegistryName("industrialoc", Desk.driveId(var1));
      this.func_149663_c("industrialoc." + Desk.driveId(Integer.highestOneBit(var1)));
      if (Integer.bitCount(var1) == 1) {
         this.func_149647_a(CreativeTabs.field_78028_d);
      }

      this.func_149711_c(2.0F);
   }

   static int diskBit(int var0) {
      return var0 == 2 ? 8 : (var0 == 1 ? 4 : 1);
   }

   static int diskFormat(int var0) {
      return var0 == 8 ? 2 : (var0 == 4 ? 1 : 0);
   }

   static Block unit(int var0) {
      return (Block)(switch (var0) {
         case 1 -> IndustrialOC.FLOPPY;
         case 2 -> IndustrialOC.CDROM;
         case 16 -> DeskAudio.DAC;
         default -> FloppyMedia.LAYOUTS[var0];
      });
   }

   int[] parts(IBlockState var1) {
      return Desk.layers(this.mask, DriveStack.raised(var1));
   }

   double bottom(IBlockState var1, int var2) {
      double var3 = 0.0;

      for (int var8 : this.parts(var1)) {
         if (var8 == var2) {
            return var3;
         }

         var3 += Desk.layerHeight(var8);
      }

      return var3;
   }

   int at(IBlockState var1, double var2) {
      double var4 = 0.0;
      int var6 = 0;

      for (int var10 : this.parts(var1)) {
         var6 = var10;
         var4 += Desk.layerHeight(var10);
         if (var2 <= var4 + 1.0E-6) {
            break;
         }
      }

      return var6;
   }

   @Override
   public TileEntity func_149915_a(World var1, int var2) {
      return ((DriveBlock)((this.mask & 2) == 0 ? IndustrialOC.FLOPPY : IndustrialOC.STACK)).func_149915_a(var1, var2);
   }

   @Override
   public AxisAlignedBB func_185496_a(IBlockState var1, IBlockAccess var2, BlockPos var3) {
      double var4 = this.width / 2.0;
      double var6 = var4;
      if (DriveStack.raised(var1)) {
         if (((EnumFacing)var1.func_177229_b(FACING)).func_82601_c() == 0) {
            var4 = Math.max(var4, 0.2625);
         } else {
            var6 = Math.max(var4, 0.2625);
         }
      }

      return new AxisAlignedBB(0.5 - var4, 0.0, 0.5 - var6, 0.5 + var4, this.bottom(var1, 0), 0.5 + var6);
   }

   static Block held(Block var0, Block var1) {
      return var0 instanceof WideDrive ? var1 : var0;
   }

   IBlockState add(IBlockState var1, Block var2) {
      if (var2 == DeskAudio.DAC) {
         return this.mask == 8 && !DriveStack.raised(var1) ? var1.func_177226_a(DriveStack.BASE, true) : null;
      } else {
         int var3 = var2 == IndustrialOC.CDROM ? 2 : (var2 == IndustrialOC.FLOPPY ? 1 : (var2 instanceof WideDrive var4 && var4.mask == 4 ? 4 : 0));
         return var3 != 0 && var3 < Integer.lowestOneBit(this.mask)
            ? DriveStack.copy(FloppyMedia.LAYOUTS[this.mask | var3].func_176223_P(), var1)
               .func_177226_a(FACING, (EnumFacing)var1.func_177229_b(FACING))
               .func_177226_a(HIGH, false)
            : null;
      }
   }

   @Override
   public boolean func_180639_a(
      World var1, BlockPos var2, IBlockState var3, EntityPlayer var4, EnumHand var5, EnumFacing var6, float var7, float var8, float var9
   ) {
      ItemStack var10 = var4.func_184586_b(var5);
      Block var11 = Block.func_149634_a(var10.func_77973_b());
      if (!(var11 instanceof DriveBlock) && var11 != DeskAudio.DAC) {
         int var16 = this.at(var3, var8);
         if (var16 == 16) {
            return false;
         } else {
            if (!var1.field_72995_K) {
               var4.openGui(
                  IndustrialOC.instance, var16 == 2 ? 21 : 70 + diskFormat(var16), var1, var2.func_177958_n(), var2.func_177956_o(), var2.func_177952_p()
               );
            }

            return true;
         }
      } else if (var6 != EnumFacing.UP) {
         return false;
      } else {
         IBlockState var12 = this.add(var3, var11);
         if (var12 == null) {
            return true;
         } else if (!var4.func_175151_a(var2, var6, var10)) {
            return false;
         } else if (var1.field_72995_K) {
            return true;
         } else {
            TileEntity var13 = var1.func_175625_s(var2);
            if (var13 == null) {
               return false;
            } else {
               NBTTagCompound var14 = var13.func_189515_b(new NBTTagCompound());
               if (!var1.func_180501_a(var2, var12, 3)) {
                  return false;
               } else {
                  TileEntity var15 = var1.func_175625_s(var2);
                  if (var15 != var13) {
                     var15.func_145839_a(var14);
                     var15.func_70296_d();
                  }

                  if (!var4.field_71075_bZ.field_75098_d) {
                     var10.func_190918_g(1);
                  }

                  return true;
               }
            }
         }
      }
   }

   @Override
   public void getDrops(NonNullList<ItemStack> var1, IBlockAccess var2, BlockPos var3, IBlockState var4, int var5) {
      for (int var9 : this.parts(var4)) {
         var1.add(new ItemStack(Item.func_150898_a(unit(var9))));
      }
   }

   @Override
   public void func_180663_b(World var1, BlockPos var2, IBlockState var3) {
      Block var4 = var1.func_180495_p(var2).func_177230_c();
      if (var4 instanceof WideDrive var5 && (var5.mask & this.mask) == this.mask) {
         if (var4 != this) {
            var1.func_175713_t(var2);
         }
      } else {
         if (!var1.field_72995_K) {
            WideSlot.dropExtras(var1, var2, var1.func_175625_s(var2));
         }

         super.func_180663_b(var1, var2, var3);
      }
   }

   static int lastPort(int var0, BlockPos var1, World var2) {
      return var2.func_180495_p(var1).func_177230_c() instanceof WideDrive var3 ? 15 + 2 * Integer.bitCount(var3.mask) : var0;
   }

   static Block paired(Block var0) {
      return var0 instanceof WideDrive ? IndustrialOC.STACK : var0;
   }

   static PatchLinks.End controlPort(IBlockState var0, BlockPos var1, EnumFacing var2, Vec3d var3) {
      if (var0.func_177230_c() instanceof WideDrive var4) {
         EnumFacing var11 = ((EnumFacing)var0.func_177229_b(FACING)).func_176734_d();
         if (var2 != var11) {
            return null;
         } else {
            int var6 = var4.at(var0, var3.field_72448_b - var1.func_177956_o());
            if (var6 == 16) {
               return null;
            } else {
               double var7 = (var3.field_72450_a - var1.func_177958_n() - 0.5) * var11.func_82599_e()
                  - (var3.field_72449_c - var1.func_177952_p() - 0.5) * var11.func_82601_c();
               int var9 = Integer.bitCount(var4.mask & ~(2 * var6 - 1));
               PatchLinks.End var10 = Wiring.fixed(var1, -3, 16 + var9 * 2 + (var7 < -0.2 * Desk.layerWidth(var6) ? 0 : 1), var11);
               var4.align(var0, var10, var11);
               return var10.point.func_72438_d(var3) <= 0.046 ? var10 : null;
            }
         }
      } else {
         return FireWire.controlPort(var0, var1, var2, var3);
      }
   }

   void align(IBlockState var1, PatchLinks.End var2, EnumFacing var3) {
      int var4 = (var2.port - 16) / 2;

      for (int var8 : this.parts(var1)) {
         if (var8 != 16 && var4-- == 0) {
            double var9 = Desk.layerWidth(var8) * (var2.port % 2 == 0 ? -0.27 : -0.13);
            double var11 = Desk.layerWidth(var8) / 2.0 + 0.001875;
            var2.point = new Vec3d(
               var2.pos.func_177958_n() + 0.5 + var3.func_82601_c() * var11 + var3.func_82599_e() * var9,
               var2.pos.func_177956_o() + this.bottom(var1, var8) + Desk.layerHeight(var8) / 2.0,
               var2.pos.func_177952_p() + 0.5 + var3.func_82599_e() * var11 - var3.func_82601_c() * var9
            );
            return;
         }
      }
   }
}
