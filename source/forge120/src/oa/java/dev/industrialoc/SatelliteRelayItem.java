package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

final class SatelliteRelayItem extends BlockItem {
   SatelliteRelayItem(SatelliteRelay block) {
      super(block,new net.minecraft.world.item.Item.Properties());
      ForgeContent.name(this, ForgeContent.key(block));
   }

   

   @Override protected boolean placeBlock(net.minecraft.world.item.context.BlockPlaceContext ctx,BlockState state){
         Level world=ctx.getLevel(); BlockPos pos=ctx.getClickedPos(); Direction side=ctx.getClickedFace();
         Player player=ctx.getPlayer(); ItemStack stack=ctx.getItemInHand();
      return side == Direction.UP
         && SatelliteRelay.canFormMast(world, pos, player, stack)
         && super.placeBlock(ctx,state)
         ;
   }
}
