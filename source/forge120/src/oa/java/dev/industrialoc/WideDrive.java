package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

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
      ForgeContent.name(this, Desk.driveId(var1));

      if (Integer.bitCount(var1) == 1) {

      }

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

   int[] parts(BlockState var1) {
      return Desk.layers(this.mask, DriveStack.raised(var1));
   }

   double bottom(BlockState var1, int var2) {
      double var3 = 0.0;

      for (int var8 : this.parts(var1)) {
         if (var8 == var2) {
            return var3;
         }

         var3 += Desk.layerHeight(var8);
      }

      return var3;
   }

   int at(BlockState var1, double var2) {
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
   public AABB getBoundingBox(BlockState var1, BlockGetter var2, BlockPos var3) {
      double var4 = this.width / 2.0;
      double var6 = var4;
      if (DriveStack.raised(var1)) {
         if (((Direction)var1.getValue(FACING)).getStepX() == 0) {
            var4 = Math.max(var4, 0.2625);
         } else {
            var6 = Math.max(var4, 0.2625);
         }
      }

      return new AABB(0.5 - var4, 0.0, 0.5 - var6, 0.5 + var4, this.bottom(var1, 0), 0.5 + var6);
   }

   static Block held(Block var0, Block var1) {
      return var0 instanceof WideDrive ? var1 : var0;
   }

   BlockState add(BlockState var1, Block var2) {
      if (var2 == DeskAudio.DAC) {
         return this.mask == 8 && !DriveStack.raised(var1) ? var1.setValue(DriveStack.BASE, true) : null;
      } else {
         int var3 = var2 == IndustrialOC.CDROM ? 2 : (var2 == IndustrialOC.FLOPPY ? 1 : (var2 instanceof WideDrive var4 && var4.mask == 4 ? 4 : 0));
         return var3 != 0 && var3 < Integer.lowestOneBit(this.mask)
            ? DriveStack.copy(FloppyMedia.LAYOUTS[this.mask | var3].defaultBlockState(), var1)
               .setValue(FACING, (Direction)var1.getValue(FACING))
               .setValue(HIGH, false)
            : null;
      }
   }

   @Override
   public boolean onBlockActivated(
      Level var1, BlockPos var2, BlockState var3, Player var4, InteractionHand var5, Direction var6, float var7, float var8, float var9
   ) {
      ItemStack var10 = var4.getItemInHand(var5);
      Block var11 = Block.byItem(var10.getItem());
      if (!(var11 instanceof DriveBlock) && var11 != DeskAudio.DAC) {
         int var16 = this.at(var3, var8);
         if (var16 == 16) {
            return false;
         } else {
            if (!var1.isClientSide) {
               ComputerMenus.open(var4, var16 == 2 ? 21 : 70 + diskFormat(var16), var1, var2.getX(), var2.getY(), var2.getZ()
               );
            }

            return true;
         }
      } else if (var6 != Direction.UP) {
         return false;
      } else {
         BlockState var12 = this.add(var3, var11);
         if (var12 == null) {
            return true;
         } else if (!var4.mayUseItemAt(var2, var6, var10)) {
            return false;
         } else if (var1.isClientSide) {
            return true;
         } else {
            BlockEntity var13 = var1.getBlockEntity(var2);
            if (var13 == null) {
               return false;
            } else {
               CompoundTag var14 = var13.saveWithFullMetadata();
               if (!var1.setBlock(var2, var12, 3)) {
                  return false;
               } else {
                  BlockEntity var15 = var1.getBlockEntity(var2);
                  if (var15 != var13) {
                     var15.load(var14);
                     var15.setChanged();
                  }

                  if (!var4.getAbilities().instabuild) {
                     var10.shrink(1);
                  }

                  return true;
               }
            }
         }
      }
   }

   @Override
   public void getDrops(NonNullList<ItemStack> var1, BlockGetter var2, BlockPos var3, BlockState var4, int var5) {
      for (int var9 : this.parts(var4)) {
         var1.add(new ItemStack(Item.byBlock(unit(var9))));
      }
   }

   @Override
   public void breakBlock(Level var1, BlockPos var2, BlockState var3) {
      Block var4 = var1.getBlockState(var2).getBlock();
      if (var4 instanceof WideDrive var5 && (var5.mask & this.mask) == this.mask) {
         if (var4 != this) {
            var1.removeBlockEntity(var2);
         }
      } else {
         if (!var1.isClientSide) {
            WideSlot.dropExtras(var1, var2, var1.getBlockEntity(var2));
         }

         super.breakBlock(var1, var2, var3);
      }
   }

   static int lastPort(int var0, BlockPos var1, Level var2) {
      return var2.getBlockState(var1).getBlock() instanceof WideDrive var3 ? 15 + 2 * Integer.bitCount(var3.mask) : var0;
   }

   static Block paired(Block var0) {
      return var0 instanceof WideDrive ? IndustrialOC.STACK : var0;
   }

   static PatchLinks.End controlPort(BlockState var0, BlockPos var1, Direction var2, Vec3 var3) {
      if (var0.getBlock() instanceof WideDrive var4) {
         Direction var11 = ((Direction)var0.getValue(FACING)).getOpposite();
         if (var2 != var11) {
            return null;
         } else {
            int var6 = var4.at(var0, var3.y - var1.getY());
            if (var6 == 16) {
               return null;
            } else {
               double var7 = (var3.x - var1.getX() - 0.5) * var11.getStepZ()
                  - (var3.z - var1.getZ() - 0.5) * var11.getStepX();
               int var9 = Integer.bitCount(var4.mask & ~(2 * var6 - 1));
               PatchLinks.End var10 = Wiring.fixed(var1, -3, 16 + var9 * 2 + (var7 < -0.2 * Desk.layerWidth(var6) ? 0 : 1), var11);
               var4.align(var0, var10, var11);
               return var10.point.distanceTo(var3) <= 0.046 ? var10 : null;
            }
         }
      } else {
         return FireWire.controlPort(var0, var1, var2, var3);
      }
   }

   void align(BlockState var1, PatchLinks.End var2, Direction var3) {
      int var4 = (var2.port - 16) / 2;

      for (int var8 : this.parts(var1)) {
         if (var8 != 16 && var4-- == 0) {
            double var9 = Desk.layerWidth(var8) * (var2.port % 2 == 0 ? -0.27 : -0.13);
            double var11 = Desk.layerWidth(var8) / 2.0 + 0.001875;
            var2.point = new Vec3(
               var2.pos.getX() + 0.5 + var3.getStepX() * var11 + var3.getStepZ() * var9,
               var2.pos.getY() + this.bottom(var1, var8) + Desk.layerHeight(var8) / 2.0,
               var2.pos.getZ() + 0.5 + var3.getStepZ() * var11 - var3.getStepX() * var9
            );
            return;
         }
      }
   }
}
