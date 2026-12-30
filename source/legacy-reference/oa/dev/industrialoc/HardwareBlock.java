package dev.industrialoc;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

final class HardwareBlock extends FacingHardwareBlock {
   private final boolean gpu;

   HardwareBlock(boolean gpu) {
      this.gpu = gpu;
      this.func_149711_c(3.0F);
   }

   public boolean func_149744_f(IBlockState state) {
      return !this.gpu;
   }

   public int func_180656_a(IBlockState state, IBlockAccess access, BlockPos pos, EnumFacing side) {
      TileEntity tile = access.func_175625_s(pos);
      return tile instanceof IndustrialCase ? ((IndustrialCase)tile).signal(side.func_176734_d()) : 0;
   }

   public TileEntity func_149915_a(World world, int meta) {
      return (TileEntity)(this.gpu ? new GpuServer() : new IndustrialCase());
   }

   public EnumBlockRenderType func_149645_b(IBlockState state) {
      return EnumBlockRenderType.MODEL;
   }

   public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      if (!this.gpu && PatchLinks.clickExternal(world, pos, state, player, hand, side, x, y, z)) {
         return true;
      } else {
         Item tool = player.func_184586_b(hand).func_77973_b();
         if (this.gpu || tool != Items.field_151113_aN && tool != Items.field_151121_aF) {
            if (!world.field_72995_K) {
               player.openGui(IndustrialOC.instance, 0, world, pos.func_177958_n(), pos.func_177956_o(), pos.func_177952_p());
            }

            return true;
         } else {
            if (!world.field_72995_K && world.func_175625_s(pos) instanceof IndustrialCase) {
               IndustrialCase computer = (IndustrialCase)world.func_175625_s(pos);
               String message = computer.wasm.status();
               if (tool == Items.field_151121_aF) {
                  if (computer.running()) {
                     message = "Power down before switching architecture.";
                  } else {
                     message = computer.wasm.select();
                     computer.func_70296_d();
                  }
               }

               player.func_145747_a(new TextComponentString(message));
            }

            return true;
         }
      }
   }

   public void func_180663_b(World world, BlockPos pos, IBlockState state) {
      Wiring.cleanup(world, pos);
      if (!this.gpu) {
         PatchLinks.breakExternal(world, pos);
      }

      if (!world.field_72995_K && world.func_175625_s(pos) instanceof PoweredHardware hardware) {
         for (int i = 0; i < hardware.inventory().getSlots(); i++) {
            ItemStack removed = hardware.inventory().extractItem(i, 64, false);
            if (!removed.func_190926_b()) {
               func_180635_a(world, pos, removed);
            }
         }
      }

      super.func_180663_b(world, pos, state);
   }
}
