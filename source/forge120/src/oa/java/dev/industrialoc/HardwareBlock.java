package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class HardwareBlock extends FacingHardwareBlock {
   private final boolean gpu;

   HardwareBlock(boolean gpu) {
      this.gpu = gpu;

   }

   public boolean isSignalSource(BlockState state) {
      return !this.gpu;
   }

   public int getSignal(BlockState state, BlockGetter access, BlockPos pos, Direction side) {
      BlockEntity tile = access.getBlockEntity(pos);
      return tile instanceof IndustrialCase ? ((IndustrialCase)tile).signal(side.getOpposite()) : 0;
   }


   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   public boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      if (!this.gpu && PatchLinks.clickExternal(world, pos, state, player, hand, side, x, y, z)) {
         return true;
      } else {
         Item tool = player.getItemInHand(hand).getItem();
         if (this.gpu || tool != Items.CLOCK && tool != Items.PAPER) {
            if (!world.isClientSide) {
               ComputerMenus.open(player, 0, world, pos.getX(), pos.getY(), pos.getZ());
            }

            return true;
         } else {
            if (!world.isClientSide && world.getBlockEntity(pos) instanceof IndustrialCase) {
               IndustrialCase computer = (IndustrialCase)world.getBlockEntity(pos);
               String message = computer.wasm.status();
               if (tool == Items.PAPER) {
                  if (computer.running()) {
                     message = "Power down before switching architecture.";
                  } else {
                     message = computer.wasm.select();
                     computer.setChanged();
                  }
               }

               player.sendSystemMessage(Component.literal(message));
            }

            return true;
         }
      }
   }

   public void breakBlock(Level world, BlockPos pos, BlockState state) {
      Wiring.cleanup(world, pos);
      if (!this.gpu) {
         PatchLinks.breakExternal(world, pos);
      }

      if (!world.isClientSide && world.getBlockEntity(pos) instanceof PoweredHardware hardware) {
         for (int i = 0; i < hardware.inventory().getSlots(); i++) {
            ItemStack removed = hardware.inventory().extractItem(i, 64, false);
            if (!removed.isEmpty()) {
               popResource(world, pos, removed);
            }
         }
      }

      super.breakBlock(world, pos, state);
   }
}
