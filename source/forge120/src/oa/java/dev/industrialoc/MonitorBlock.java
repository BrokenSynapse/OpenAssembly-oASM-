package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;

class MonitorBlock extends FacingHardwareBlock {
   static final BooleanProperty INPUT = BooleanProperty.create("input");

   @Override
   protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(FACING, INPUT);
   }

   public BlockState getActualState(BlockState s, BlockGetter w, BlockPos p) {
      BlockEntity tile = w.getBlockEntity(p);
      return s.setValue(INPUT, !(tile instanceof IndustrialMonitor) || ((IndustrialMonitor)tile).isOrigin());
   }

   public void breakBlock(Level w, BlockPos p, BlockState s) {
      Wiring.cleanup(w, p);
      VgaCable.broken(w, p);
      super.breakBlock(w, p, s);
   }


   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   public boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      if (hand == InteractionHand.MAIN_HAND && VgaCable.click(world, pos, player, side, x, y, z)) {
         return true;
      } else if (side != state.getValue(FACING)) {
         return false;
      } else {
         BlockEntity tile = world.getBlockEntity(pos);
         if (!(tile instanceof IndustrialMonitor)) {
            return false;
         } else if (!player.isShiftKeyDown() && RackTile.openMonitor(world, pos, player)) {
            return true;
         } else {
            if (player.isShiftKeyDown()) {
               if (!world.isClientSide) {
                  ComputerMenus.open(player, 5, world, pos.getX(), pos.getY(), pos.getZ());
               }
            } else if (world.isClientSide) {
               IndustrialMonitor origin = ((IndustrialMonitor)tile).originMonitor();
               if (origin != null) {
                  IndustrialClient.openMonitor(origin);
               }
            }

            return true;
         }
      }
   }
}
