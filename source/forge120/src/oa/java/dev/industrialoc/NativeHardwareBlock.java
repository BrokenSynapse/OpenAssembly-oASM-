package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

import net.minecraftforge.network.NetworkRegistry;

class NativeHardwareBlock extends FacingHardwareBlock {
   final int kind;

   NativeHardwareBlock(int kind) {
      this.kind = kind;

   }

   static void init(IndustrialOC mod) {

   }

   @Override
   protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(FACING);
   }


   public boolean hasTileEntity(BlockState state) {
      return this.kind == 0 || this.kind == 2 || this.kind == 3;
   }

   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   static NativeCase computer(Level world, BlockPos pos) {
      if (world.getBlockEntity(pos) instanceof NativeCase) {
         return (NativeCase)world.getBlockEntity(pos);
      } else {
         return IndustrialOC.panelBlock(world.getBlockState(pos).getBlock()) != IndustrialOC.MONITOR
            ? null
            : BusCable.connected(world, pos, NativeCase.class);
      }
   }

   public boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      if (this.kind == 0 && PatchLinks.clickExternal(world, pos, state, player, hand, side, x, y, z)) {
         return true;
      } else if (this.kind == 2) {
         if (!world.isClientSide) {
            ComputerMenus.open(player, 21, world, pos.getX(), pos.getY(), pos.getZ());
         }

         return true;
      } else if (this.kind == 3 && hand == InteractionHand.MAIN_HAND && VgaCable.click(world, pos, player, side, x, y, z)) {
         return true;
      } else if (this.kind == 3 && RackTile.openMonitor(world, pos, player)) {
         return true;
      } else if (computer(world, pos) == null) {
         return false;
      } else {
         if (!world.isClientSide) {
            ComputerMenus.open(player, this.kind, world, pos.getX(), pos.getY(), pos.getZ());
         }

         return true;
      }
   }

   public void breakBlock(Level world, BlockPos pos, BlockState state) {
      if (this.kind == 0) {
         PatchLinks.breakExternal(world, pos);
      }

      if (this.kind == 3) {
         VgaCable.broken(world, pos);
      }

      BlockEntity tile = world.getBlockEntity(pos);
      if (!world.isClientSide && tile instanceof NativeCase) {
         ((NativeCase)tile).drop();
      }

      if (!world.isClientSide && tile instanceof NativeTray) {
         Containers.dropItemStack(world, pos.getX(), pos.getY(), pos.getZ(), ((NativeTray)tile).disc);
      }

      super.breakBlock(world, pos, state);
   }
}
