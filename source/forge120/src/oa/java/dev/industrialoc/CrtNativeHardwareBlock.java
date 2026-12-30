package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class CrtNativeHardwareBlock extends NativeHardwareBlock {
   public BlockHitResult collisionRayTrace(BlockState var1, Level var2, BlockPos var3, Vec3 var4, Vec3 var5) {
      return DesktopHit.trace(var1, var2, var3, var4, var5);
   }

   public void addCollisionBoxToList(BlockState var1, Level var2, BlockPos var3, AABB var4, List var5, Entity var6, boolean var7) {
      DesktopHit.collisions(var1, var2, var3, var4, var5);
   }

   CrtNativeHardwareBlock() {
      super(3);
   }

   public boolean isOpaqueCube(BlockState var1) {
      return false;
   }

   public boolean isFullCube(BlockState var1) {
      return false;
   }


   public AABB getBoundingBox(BlockState var1, BlockGetter var2, BlockPos var3) {
      return CrtDesk.bounds(var1, var2, var3);
   }

   public BlockState getExtendedState(BlockState var1, BlockGetter var2, BlockPos var3) {
      return CrtDesk.extended(var1, var2, var3);
   }

   @Override
   public void breakBlock(Level var1, BlockPos var2, BlockState var3) {
      CrtDesk.broken(var1, var2);
      super.breakBlock(var1, var2, var3);
   }

   @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
      return DesktopHit.shape(state, world, pos);
   }

   @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
      return getShape(state, world, pos, ctx);
   }
}
