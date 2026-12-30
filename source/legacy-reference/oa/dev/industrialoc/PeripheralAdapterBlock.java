package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

final class PeripheralAdapterBlock extends Block {
   private static final double EDGE = 0.0625;
   private static final double FAR_EDGE = 0.9375;
   private static final double INSET = 0.375;
   private static final AxisAlignedBB SOUTH_REAR = new AxisAlignedBB(0.0625, 0.0625, 0.375, 0.9375, 0.9375, 1.0);
   private static final AxisAlignedBB NORTH_REAR = new AxisAlignedBB(0.0625, 0.0625, 0.0, 0.9375, 0.9375, 0.625);
   private static final AxisAlignedBB WEST_REAR = new AxisAlignedBB(0.0, 0.0625, 0.0625, 0.625, 0.9375, 0.9375);
   private static final AxisAlignedBB EAST_REAR = new AxisAlignedBB(0.375, 0.0625, 0.0625, 1.0, 0.9375, 0.9375);

   PeripheralAdapterBlock() {
      super(Material.field_151573_f);
      this.func_180632_j(this.field_176227_L.func_177621_b().func_177226_a(FacingHardwareBlock.FACING, EnumFacing.NORTH));
   }

   protected BlockStateContainer func_180661_e() {
      return new BlockStateContainer(this, new IProperty[]{FacingHardwareBlock.FACING});
   }

   public int func_176201_c(IBlockState state) {
      return ((EnumFacing)state.func_177229_b(FacingHardwareBlock.FACING)).func_176734_d().func_176736_b();
   }

   public IBlockState func_176203_a(int meta) {
      return this.func_176223_P().func_177226_a(FacingHardwareBlock.FACING, EnumFacing.func_176731_b(meta).func_176734_d());
   }

   public IBlockState func_180642_a(World world, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer) {
      EnumFacing rear = side.func_176740_k().func_176722_c() ? side : placer.func_174811_aO().func_176734_d();
      return this.func_176223_P().func_177226_a(FacingHardwareBlock.FACING, rear);
   }

   public IBlockState func_185499_a(IBlockState state, Rotation rotation) {
      return state.func_177226_a(FacingHardwareBlock.FACING, rotation.func_185831_a((EnumFacing)state.func_177229_b(FacingHardwareBlock.FACING)));
   }

   public IBlockState func_185471_a(IBlockState state, Mirror mirror) {
      return this.func_185499_a(state, mirror.func_185800_a((EnumFacing)state.func_177229_b(FacingHardwareBlock.FACING)));
   }

   public boolean func_149686_d(IBlockState state) {
      return false;
   }

   public boolean func_149662_c(IBlockState state) {
      return false;
   }

   public AxisAlignedBB func_185496_a(IBlockState state, IBlockAccess world, BlockPos pos) {
      return switch (((EnumFacing)state.func_177229_b(FacingHardwareBlock.FACING)).func_176734_d()) {
         case NORTH -> NORTH_REAR;
         case WEST -> WEST_REAR;
         case EAST -> EAST_REAR;
         default -> SOUTH_REAR;
      };
   }
}
