package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;



import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;

final class CrtDesk {
   static final String KEY = "OasmDesktopSpeakers";
   static int pair(BlockGetter var0, BlockPos var1) {
      BlockEntity var2 = var0.getBlockEntity(var1);
      return var2 == null ? 0 : var2.getPersistentData().getInt("OasmDesktopSpeakers") & 127;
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

   static BlockState extended(BlockState var0, BlockGetter var1, BlockPos var2) {
      return var0;
   }

   static CompoundTag update(CompoundTag var0, BlockEntity var1) {
      CompoundTag var2 = var1.getPersistentData();
      if (var2.contains("OasmDesktopSpeakers")) {
         var0.putInt("OasmDesktopSpeakers", var2.getInt("OasmDesktopSpeakers"));
      }

      return var0;
   }

   static boolean receive(BlockEntity var0, CompoundTag var1) {
      if (!var1.contains("OasmDesktopSpeakers")) {
         return false;
      } else {
         var0.getPersistentData().putInt("OasmDesktopSpeakers", var1.getInt("OasmDesktopSpeakers"));
         Level var2 = var0.getLevel();
         BlockPos var3 = var0.getBlockPos();
         if (var2 != null && var2.isClientSide) {
            var0.requestModelDataUpdate();var2.sendBlockUpdated(var3,var0.getBlockState(),var0.getBlockState(),3);
         }

         return true;
      }
   }

   static double lateral(Vec3 var0, BlockPos var1, Direction var2) {
      return var2.getStepZ() * (var0.x - var1.getX() - 0.5) - var2.getStepX() * (var0.z - var1.getZ() - 0.5);
   }

   static Vec3 point(BlockPos var0, Direction var1, int var2, boolean var3) {
      double var4 = var3 ? 0.140625 : 0.0;
      double var6 = Desk.speakerX(var2, 0.0, var4);
      double var8 = Desk.speakerZ(var2, 0.0, var4);
      return new Vec3(
         var0.getX() + 0.5 + var1.getStepX() * var8 + var1.getStepZ() * var6,
         var0.getY() + (var3 ? 0.078125 : 0.2) * 0.72,
         var0.getZ() + 0.5 + var1.getStepZ() * var8 - var1.getStepX() * var6
      );
   }

   static AABB bounds(BlockState var0, BlockGetter var1, BlockPos var2) {
      int var3 = pair(var1, var2);
      Direction var4 = ((Direction)var0.getValue(FacingHardwareBlock.FACING)).getOpposite();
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

      double var9 = 0.5 + var4.getStepX() * 0.17;
      double var11 = 0.5 + var4.getStepZ() * 0.17;
      double var13 = var4.getStepX() * 0.625 * 0.5;
      double var15 = var4.getStepZ() * 0.625 * 0.5;
      double var17 = var9 - var13 + var4.getStepZ() * var5;
      double var19 = var9 + var13 + var4.getStepZ() * var7;
      double var21 = var11 - var15 - var4.getStepX() * var5;
      double var23 = var11 + var15 - var4.getStepX() * var7;
      if ((var3 & 112) != 0) {
         double var25 = 0.21937500000000001 + DeskInput.depth(0);
         var17 -= var25 * var4.getStepX();
         var21 -= var25 * var4.getStepZ();
      }

      return new AABB(Math.min(var17, var19), 0.0, Math.min(var21, var23), Math.max(var17, var19), 0.60546875, Math.max(var21, var23));
   }

   static boolean interact(RightClickBlock var0, BlockState var1) {
      Level var2 = var0.getLevel();
      BlockPos var3 = var0.getPos();
      Player var4 = var0.getEntity();
      ItemStack var5 = var0.getItemStack();
      BlockEntity var6 = var2.getBlockEntity(var3);
      if (var6 == null) {
         return false;
      } else {
         Direction var7 = ((Direction)var1.getValue(FacingHardwareBlock.FACING)).getOpposite();
         double var8 = lateral(var0.getHitVec().getLocation(), var3, var7);
         int var10 = var8 >= 0.0 ? 0 : 1;
         int var11 = pair(var2, var3);
         int var12 = type(var11, var10);
         int var13 = DeskInput.hit(var0.getHitVec().getLocation(), var3, var7, var11);
         if (DeskInput.interact(var0, var1, var11, var13, var8, var6)) {
            return true;
         } else if (var13 >= 0) {
            return false;
         } else {
            int var14 = 0;

            for (int var15 = 0; var15 < 2; var15++) {
               if (var5.getItem() == Item.byBlock((Block)DeskAudio.SPEAKERS.get(var15))) {
                  var14 = var15 + 1;
               }
            }

            boolean var18 = var4.isShiftKeyDown() && var5.isEmpty() && Math.abs(var8) > 0.305 && var12 != 0;
            if (!var18 && var14 == 0) {
               return false;
            } else {
               if (!var18 && var12 != 0) {
                  var10 = 1 - var10;
               }

               if (!var2.isClientSide && var2.mayInteract(var4, var3) && var4.mayUseItemAt(var3, var0.getFace(), var5)) {
                  if (var18) {
                     PatchLinks var16 = PatchLinks.get(var2);
                     PatchLinks.Link var17 = var16.occupied(Wiring.fixed(var3, -8, var10, var7));
                     if (var17 != null) {
                        if (!var2.mayInteract(var4, var17.a.pos) || !var2.mayInteract(var4, var17.b.pos)) {
                           return true;
                        }

                        var16.remove(var2, var17);
                        ServerRack.give(var4, new ItemStack(var17.cable()));
                     }

                     if (!var4.getAbilities().instabuild) {
                        ServerRack.give(var4, speaker(var12));
                     }
                  } else {
                     if (type(var11, var10) != 0) {
                        return true;
                     }

                     if (!var4.getAbilities().instabuild) {
                        var5.shrink(1);
                     }
                  }

                  var6.getPersistentData().putInt("OasmDesktopSpeakers", set(var11, var10, var14));
                  var6.setChanged();
                  var2.sendBlockUpdated(var3, var1, var1, 3);
               }

               return true;
            }
         }
      }
   }

   static ItemStack speaker(int var0) {
      return new ItemStack(Item.byBlock((Block)DeskAudio.SPEAKERS.get(var0 - 1)));
   }

   static void broken(Level var0, BlockPos var1) {
      if (!var0.isClientSide) {
         int var2 = pair(var0, var1);

         for (int var3 = 0; var3 < 2; var3++) {
            if (DeskInput.present(var2, var3)) {
               Block.popResource(var0, var1, DeskInput.item(var3));
            }
         }

         for (int var4 = 0; var4 < 2; var4++) {
            if (type(var2, var4) > 0) {
               Block.popResource(var0, var1, speaker(type(var2, var4)));
            }
         }

         Wiring.cleanup(var0, var1);
      }
   }
}
