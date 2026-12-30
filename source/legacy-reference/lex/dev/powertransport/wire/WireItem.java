package dev.powertransport.wire;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public final class WireItem extends Item {
   WireItem() {
      this.func_77627_a(true);
   }

   public String func_77667_c(ItemStack stack) {
      int channel = stack.func_77960_j();
      return channel == 0 ? "item.superconductingwire.bare" : "item.superconductingwire." + EnumDyeColor.func_176764_b(channel - 1).func_176610_l();
   }

   public void func_150895_a(CreativeTabs tab, NonNullList<ItemStack> items) {
      if (this.func_194125_a(tab)) {
         for (int channel = 0; channel < 17; channel++) {
            items.add(new ItemStack(this, 1, channel));
         }
      }
   }

   public EnumActionResult func_180614_a(
      EntityPlayer player, World world, BlockPos support, EnumHand hand, EnumFacing outward, float hitX, float hitY, float hitZ
   ) {
      ItemStack stack = player.func_184586_b(hand);
      int channel = stack.func_77960_j();
      BlockPos pos = support.func_177972_a(outward);
      EnumFacing mount = outward.func_176734_d();
      TileEntity clicked = world.func_175625_s(support);
      if (clicked instanceof WireTile) {
         mount = ((WireTile)clicked).closestFace(hitX, hitY, hitZ);
         pos = support;
         if (mount == null) {
            return EnumActionResult.PASS;
         }
      }

      if (channel >= 0 && channel < 17 && player.func_175151_a(pos, outward, stack) && WireBlock.hasSupport(world, pos, mount)) {
         TileEntity tile = world.func_175625_s(pos);
         if (tile instanceof WireTile) {
            if (((WireTile)tile).has(mount, channel)) {
               return EnumActionResult.PASS;
            }
         } else if (!world.func_180495_p(pos).func_177230_c().func_176200_f(world, pos)) {
            return EnumActionResult.FAIL;
         }

         if (world.field_72995_K) {
            return EnumActionResult.SUCCESS;
         } else {
            if (!(tile instanceof WireTile)) {
               if (!world.func_180501_a(pos, SuperconductingWire.BLOCK.func_176223_P(), 3)) {
                  return EnumActionResult.FAIL;
               }

               tile = world.func_175625_s(pos);
            }

            if (!(tile instanceof WireTile)) {
               return EnumActionResult.FAIL;
            } else {
               ((WireTile)tile).add(mount, channel);
               if (!player.field_71075_bZ.field_75098_d) {
                  stack.func_190918_g(1);
               }

               return EnumActionResult.SUCCESS;
            }
         }
      } else {
         return EnumActionResult.FAIL;
      }
   }
}
