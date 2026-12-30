package dev.industrialoc;

import java.util.List;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

final class CrtNativeHardwareBlock extends NativeHardwareBlock {
   public RayTraceResult func_180636_a(IBlockState var1, World var2, BlockPos var3, Vec3d var4, Vec3d var5) {
      return DesktopHit.trace(var1, var2, var3, var4, var5);
   }

   public void func_185477_a(IBlockState var1, World var2, BlockPos var3, AxisAlignedBB var4, List var5, Entity var6, boolean var7) {
      DesktopHit.collisions(var1, var2, var3, var4, var5);
   }

   CrtNativeHardwareBlock() {
      super(3);
   }

   public boolean func_149662_c(IBlockState var1) {
      return false;
   }

   public boolean func_149686_d(IBlockState var1) {
      return false;
   }

   @Override
   protected BlockStateContainer func_180661_e() {
      return CrtDesk.states(this, null);
   }

   public AxisAlignedBB func_185496_a(IBlockState var1, IBlockAccess var2, BlockPos var3) {
      return CrtDesk.bounds(var1, var2, var3);
   }

   public IBlockState getExtendedState(IBlockState var1, IBlockAccess var2, BlockPos var3) {
      return CrtDesk.extended(var1, var2, var3);
   }

   @Override
   public void func_180663_b(World var1, BlockPos var2, IBlockState var3) {
      CrtDesk.broken(var1, var2);
      super.func_180663_b(var1, var2, var3);
   }
}
