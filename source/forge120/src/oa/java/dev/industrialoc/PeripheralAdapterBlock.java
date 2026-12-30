package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;

final class PeripheralAdapterBlock extends MachineBlock {
   private static final double EDGE = 0.0625;
   private static final double FAR_EDGE = 0.9375;
   private static final double INSET = 0.375;
   private static final AABB SOUTH_REAR = new AABB(0.0625, 0.0625, 0.375, 0.9375, 0.9375, 1.0);
   private static final AABB NORTH_REAR = new AABB(0.0625, 0.0625, 0.0, 0.9375, 0.9375, 0.625);
   private static final AABB WEST_REAR = new AABB(0.0, 0.0625, 0.0625, 0.625, 0.9375, 0.9375);
   private static final AABB EAST_REAR = new AABB(0.375, 0.0625, 0.0625, 1.0, 0.9375, 0.9375);

   PeripheralAdapterBlock() {
      super();
      this.registerDefaultState(this.stateDefinition.any().setValue(FacingHardwareBlock.FACING, Direction.NORTH));
   }

   protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(FacingHardwareBlock.FACING);
   }

   public int getMetaFromState(BlockState state) {
      return ((Direction)state.getValue(FacingHardwareBlock.FACING)).getOpposite().get2DDataValue();
   }

   public BlockState getStateFromMeta(int meta) {
      return this.defaultBlockState().setValue(FacingHardwareBlock.FACING, Direction.from2DDataValue(meta).getOpposite());
   }

   public BlockState getStateForPlacement(Level world, BlockPos pos, Direction side, float x, float y, float z, int meta, LivingEntity placer) {
      Direction rear = side.getAxis().isHorizontal() ? side : placer.getDirection().getOpposite();
      return this.defaultBlockState().setValue(FacingHardwareBlock.FACING, rear);
   }

   public BlockState withRotation(BlockState state, Rotation rotation) {
      return state.setValue(FacingHardwareBlock.FACING, rotation.rotate((Direction)state.getValue(FacingHardwareBlock.FACING)));
   }

   public BlockState withMirror(BlockState state, Mirror mirror) {
      return this.withRotation(state, mirror.getRotation((Direction)state.getValue(FacingHardwareBlock.FACING)));
   }

   public boolean isFullCube(BlockState state) {
      return false;
   }

   public boolean isOpaqueCube(BlockState state) {
      return false;
   }

   public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
      return switch (((Direction)state.getValue(FacingHardwareBlock.FACING)).getOpposite()) {
         case NORTH -> NORTH_REAR;
         case WEST -> WEST_REAR;
         case EAST -> EAST_REAR;
         default -> SOUTH_REAR;
      };
   }
}
