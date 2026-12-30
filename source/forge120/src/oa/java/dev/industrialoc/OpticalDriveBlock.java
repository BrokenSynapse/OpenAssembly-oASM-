package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class OpticalDriveBlock extends FacingHardwareBlock {


   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   public boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      if (!world.isClientSide) {
         ComputerMenus.open(player, 21, world, pos.getX(), pos.getY(), pos.getZ());
      }

      return true;
   }

   public void breakBlock(Level world, BlockPos pos, BlockState state) {
      if (!world.isClientSide && world.getBlockEntity(pos) instanceof OpticalTray) {
         OpticalTray tray = (OpticalTray)world.getBlockEntity(pos);
         if (!tray.disc.isEmpty()) {
            Containers.dropItemStack(world, pos.getX(), pos.getY(), pos.getZ(), tray.disc);
         }
      }

      super.breakBlock(world, pos, state);
   }
}
