package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Plane;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;

abstract class FacingHardwareBlock extends MachineBlock {
   static final DirectionProperty FACING = DirectionProperty.create("facing", Plane.HORIZONTAL);

   FacingHardwareBlock() {
      super();
      this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
   }

   protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(FACING);
   }

   public int getMetaFromState(BlockState state) {
      return ((Direction)state.getValue(FACING)).getOpposite().get2DDataValue();
   }

   public BlockState getStateFromMeta(int meta) {
      return this.defaultBlockState().setValue(FACING, Direction.from2DDataValue(meta).getOpposite());
   }

   public BlockState getStateForPlacement(Level world, BlockPos pos, Direction side, float x, float y, float z, int meta, LivingEntity placer) {
      return this.defaultBlockState().setValue(FACING, placer.getDirection().getOpposite());
   }
}
