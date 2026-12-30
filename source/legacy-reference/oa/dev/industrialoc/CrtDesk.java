package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;

final class CrtDesk {
   static final String KEY = "OasmDesktopSpeakers";
   static final IUnlistedProperty<Integer> PAIR = new IUnlistedProperty<Integer>() {
      public String getName() {
         return "speakers";
      }

      public Class<Integer> getType() {
         return Integer.class;
      }

      public boolean isValid(Integer var1) {
         return var1 != null && var1 >= 0 && var1 < 96 && (var1 & 15) <= 10;
      }

      public String valueToString(Integer var1) {
         return var1.toString();
      }
   };

   static BlockStateContainer states(Block var0, PropertyBool var1) {
      PropertyDirection var2 = FacingHardwareBlock.FACING;
      return new ExtendedBlockState(var0, var1 == null ? new IProperty[]{var2} : new IProperty[]{var2, var1}, new IUnlistedProperty[]{PAIR});
   }

   static int pair(IBlockAccess var0, BlockPos var1) {
      TileEntity var2 = var0.func_175625_s(var1);
      return var2 == null ? 0 : var2.getTileData().func_74762_e("OasmDesktopSpeakers") & 127;
   }

   static int type(int var0, int var1) {
      if (var1 >= 0 && var1 <= 1) {
         int var2 = var0 >> var1 * 2 & 3;
         return var2 == 3 ? 0 : var2;
      } else {
         return 0;
      }
   }

   static int set(int var0, int var1, int var2) {
      return var0 & ~(3 << var1 * 2) | var2 << var1 * 2;
   }

   static IBlockState extended(IBlockState var0, IBlockAccess var1, BlockPos var2) {
      return (IBlockState)(var0 instanceof IExtendedBlockState var3 ? var3.withProperty(PAIR, pair(var1, var2)) : var0);
   }

   static NBTTagCompound update(NBTTagCompound var0, TileEntity var1) {
      NBTTagCompound var2 = var1.getTileData();
      if (var2.func_74764_b("OasmDesktopSpeakers")) {
         var0.func_74768_a("OasmDesktopSpeakers", var2.func_74762_e("OasmDesktopSpeakers"));
      }

      return var0;
   }

   static boolean receive(TileEntity var0, NBTTagCompound var1) {
      if (!var1.func_74764_b("OasmDesktopSpeakers")) {
         return false;
      } else {
         var0.getTileData().func_74768_a("OasmDesktopSpeakers", var1.func_74762_e("OasmDesktopSpeakers"));
         World var2 = var0.func_145831_w();
         BlockPos var3 = var0.func_174877_v();
         if (var2 != null && var2.field_72995_K) {
            var2.func_175704_b(var3, var3);
         }

         return true;
      }
   }

   static double lateral(Vec3d var0, BlockPos var1, EnumFacing var2) {
      return var2.func_82599_e() * (var0.field_72450_a - var1.func_177958_n() - 0.5) - var2.func_82601_c() * (var0.field_72449_c - var1.func_177952_p() - 0.5);
   }

   static Vec3d point(BlockPos var0, EnumFacing var1, int var2, boolean var3) {
      double var4 = var3 ? 0.140625 : 0.0;
      double var6 = Desk.speakerX(var2, 0.0, var4);
      double var8 = Desk.speakerZ(var2, 0.0, var4);
      return new Vec3d(
         var0.func_177958_n() + 0.5 + var1.func_82601_c() * var8 + var1.func_82599_e() * var6,
         var0.func_177956_o() + (var3 ? 0.078125 : 0.2) * 0.72,
         var0.func_177952_p() + 0.5 + var1.func_82599_e() * var8 - var1.func_82601_c() * var6
      );
   }

   static AxisAlignedBB bounds(IBlockState var0, IBlockAccess var1, BlockPos var2) {
      int var3 = pair(var1, var2);
      EnumFacing var4 = ((EnumFacing)var0.func_177229_b(FacingHardwareBlock.FACING)).func_176734_d();
      double var5 = type(var3, 1) > 0 ? -0.497 : -0.30273438F;
      double var7 = type(var3, 0) > 0 ? 0.497 : 0.30273438F;
      if ((var3 & 64) != 0) {
         var5 = -0.497;
      }

      if ((var3 & 32) != 0) {
         var7 = 0.497;
      }

      if ((var3 & 16) != 0) {
         var5 = Math.min(var5, -DeskInput.half(0));
         var7 = Math.max(var7, DeskInput.half(0));
      }

      double var9 = 0.5 + var4.func_82601_c() * 0.17;
      double var11 = 0.5 + var4.func_82599_e() * 0.17;
      double var13 = var4.func_82601_c() * 0.625 * 0.5;
      double var15 = var4.func_82599_e() * 0.625 * 0.5;
      double var17 = var9 - var13 + var4.func_82599_e() * var5;
      double var19 = var9 + var13 + var4.func_82599_e() * var7;
      double var21 = var11 - var15 - var4.func_82601_c() * var5;
      double var23 = var11 + var15 - var4.func_82601_c() * var7;
      if ((var3 & 112) != 0) {
         double var25 = 0.21937500000000001 + DeskInput.depth(0);
         var17 -= var25 * var4.func_82601_c();
         var21 -= var25 * var4.func_82599_e();
      }

      return new AxisAlignedBB(Math.min(var17, var19), 0.0, Math.min(var21, var23), Math.max(var17, var19), 0.60546875, Math.max(var21, var23));
   }

   static boolean interact(RightClickBlock var0, IBlockState var1) {
      World var2 = var0.getWorld();
      BlockPos var3 = var0.getPos();
      EntityPlayer var4 = var0.getEntityPlayer();
      ItemStack var5 = var0.getItemStack();
      TileEntity var6 = var2.func_175625_s(var3);
      if (var6 == null) {
         return false;
      } else {
         EnumFacing var7 = ((EnumFacing)var1.func_177229_b(FacingHardwareBlock.FACING)).func_176734_d();
         double var8 = lateral(var0.getHitVec(), var3, var7);
         int var10 = var8 >= 0.0 ? 0 : 1;
         int var11 = pair(var2, var3);
         int var12 = type(var11, var10);
         int var13 = DeskInput.hit(var0.getHitVec(), var3, var7, var11);
         if (DeskInput.interact(var0, var1, var11, var13, var8, var6)) {
            return true;
         } else if (var13 >= 0) {
            return false;
         } else {
            int var14 = 0;

            for (int var15 = 0; var15 < 2; var15++) {
               if (var5.func_77973_b() == Item.func_150898_a((Block)DeskAudio.SPEAKERS.get(var15))) {
                  var14 = var15 + 1;
               }
            }

            boolean var18 = var4.func_70093_af() && var5.func_190926_b() && Math.abs(var8) > 0.305 && var12 != 0;
            if (!var18 && var14 == 0) {
               return false;
            } else {
               if (!var18 && var12 != 0) {
                  var10 = 1 - var10;
               }

               if (!var2.field_72995_K && var2.func_175660_a(var4, var3) && var4.func_175151_a(var3, var0.getFace(), var5)) {
                  if (var18) {
                     PatchLinks var16 = PatchLinks.get(var2);
                     PatchLinks.Link var17 = var16.occupied(Wiring.fixed(var3, -8, var10, var7));
                     if (var17 != null) {
                        if (!var2.func_175660_a(var4, var17.a.pos) || !var2.func_175660_a(var4, var17.b.pos)) {
                           return true;
                        }

                        var16.remove(var2, var17);
                        ServerRack.give(var4, new ItemStack(var17.cable()));
                     }

                     if (!var4.field_71075_bZ.field_75098_d) {
                        ServerRack.give(var4, speaker(var12));
                     }
                  } else {
                     if (type(var11, var10) != 0) {
                        return true;
                     }

                     if (!var4.field_71075_bZ.field_75098_d) {
                        var5.func_190918_g(1);
                     }
                  }

                  var6.getTileData().func_74768_a("OasmDesktopSpeakers", set(var11, var10, var14));
                  var6.func_70296_d();
                  var2.func_184138_a(var3, var1, var1, 3);
               }

               return true;
            }
         }
      }
   }

   static ItemStack speaker(int var0) {
      return new ItemStack(Item.func_150898_a((Block)DeskAudio.SPEAKERS.get(var0 - 1)));
   }

   static void broken(World var0, BlockPos var1) {
      if (!var0.field_72995_K) {
         int var2 = pair(var0, var1);

         for (int var3 = 0; var3 < 2; var3++) {
            if (DeskInput.present(var2, var3)) {
               Block.func_180635_a(var0, var1, DeskInput.item(var3));
            }
         }

         for (int var4 = 0; var4 < 2; var4++) {
            if (type(var2, var4) > 0) {
               Block.func_180635_a(var0, var1, speaker(type(var2, var4)));
            }
         }

         Wiring.cleanup(var0, var1);
      }
   }
}
