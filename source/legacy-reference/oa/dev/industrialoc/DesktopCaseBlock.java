package dev.industrialoc;

import java.util.Objects;
import java.util.Random;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

final class DesktopCaseBlock extends FacingHardwareBlock {
   private final boolean large;

   DesktopCaseBlock(String id, boolean large) {
      this.large = large;
      this.setRegistryName("industrialoc", id);
      this.func_149663_c("industrialoc." + id);
      this.func_149711_c(3.0F);
      this.func_149647_a(CreativeTabs.field_78028_d);
   }

   Item inventoryItem() {
      return ((Item)(new ItemBlock(this) {
         {
            Objects.requireNonNull(DesktopCaseBlock.this);
         }

         public NBTTagCompound getNBTShareTag(ItemStack stack) {
            NBTTagCompound tag = stack.func_77978_p();
            if (tag == null) {
               return null;
            } else {
               NBTTagCompound shared = new NBTTagCompound();
               if (tag.func_74764_b("display")) {
                  shared.func_74782_a("display", tag.func_74775_l("display").func_74737_b());
               }

               if (tag.func_74764_b("Chassis")) {
                  shared.func_74757_a("Populated", true);
               }

               return shared;
            }
         }
      }).setRegistryName(this.getRegistryName())).func_77625_d(1);
   }

   public TileEntity func_149915_a(World world, int meta) {
      return new RackTile();
   }

   public EnumBlockRenderType func_149645_b(IBlockState state) {
      return EnumBlockRenderType.MODEL;
   }

   public boolean func_149686_d(IBlockState state) {
      return false;
   }

   public boolean func_149662_c(IBlockState state) {
      return false;
   }

   public AxisAlignedBB func_185496_a(IBlockState var1, IBlockAccess var2, BlockPos var3) {
      return Wiring.bounds(var1, this.large, false);
   }

   public void func_180633_a(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
      if (!world.field_72995_K && world.func_175625_s(pos) instanceof RackTile tile) {
         ItemStack enclosure = stack.func_77946_l();
         enclosure.func_190920_e(1);
         tile.blades[0] = new RackBlade(tile, 0, enclosure);
         tile.changed();
      }
   }

   public Item func_180660_a(IBlockState state, Random random, int fortune) {
      return Items.field_190931_a;
   }

   public void func_180663_b(World world, BlockPos pos, IBlockState state) {
      if (!world.field_72995_K && world.func_175625_s(pos) instanceof RackTile tile) {
         tile.dropAll();
      }

      super.func_180663_b(world, pos, state);
   }

   public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      if (hand != EnumHand.MAIN_HAND) {
         return false;
      } else if (world.field_72995_K) {
         return true;
      } else if (world.func_175625_s(pos) instanceof RackTile tile) {
         EnumFacing var14 = (EnumFacing)state.func_177229_b(FACING);
         if (side == var14 && !player.func_70093_af()) {
            tile.frontClick(player, 0);
         }

         if (side == var14.func_176734_d() && player.func_70093_af()) {
            if (VgaCable.click(world, pos, player, side, x, y, z)) {
               return true;
            }

            double u = side == EnumFacing.NORTH ? 1.0F - x : (side == EnumFacing.SOUTH ? x : (side == EnumFacing.EAST ? 1.0F - z : z));
            if (!tile.portClick(player, 0, u, y)) {
               PatchLinks.get(world).unplugAimed(player);
            }
         }

         return true;
      } else {
         return false;
      }
   }
}
