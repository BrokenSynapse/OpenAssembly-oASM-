package dev.powertransport.wire;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class WireItem extends Item {
   WireItem(){super(new Properties());}
   static int channel(ItemStack s){return s.hasTag()?s.getTag().getInt("Channel"):0;}
   static ItemStack stack(int i){
      ItemStack stack=new ItemStack(SuperconductingWire.ITEM.get());
      if(i>0)stack.getOrCreateTag().putInt("Channel",i); return stack;
   }
   public String getDescriptionId(ItemStack s){
      int i=channel(s);return "item.superconductingwire."+(i==0?"bare":DyeColor.byId(i-1).getName());
   }
   public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx){
      if(ctx.getPlayer()==null)return InteractionResult.PASS;
      var p=ctx.getClickedPos();var v=ctx.getClickLocation().subtract(p.getX(),p.getY(),p.getZ());
      return onItemUse(ctx.getPlayer(),ctx.getLevel(),p,ctx.getHand(),ctx.getClickedFace(),(float)v.x,(float)v.y,(float)v.z);
   }
   public InteractionResult onItemUse(
      Player player, Level world, BlockPos support, InteractionHand hand, Direction outward, float hitX, float hitY, float hitZ
   ) {
      ItemStack stack = player.getItemInHand(hand);
      int channel = channel(stack);
      BlockPos pos = support.relative(outward);
      Direction mount = outward.getOpposite();
      BlockEntity clicked = world.getBlockEntity(support);
      if (clicked instanceof WireTile) {
         mount = ((WireTile)clicked).closestFace(hitX, hitY, hitZ);
         pos = support;
         if (mount == null) {
            return InteractionResult.PASS;
         }
      }

      if (channel >= 0 && channel < 17 && player.mayUseItemAt(pos, outward, stack) && WireBlock.hasSupport(world, pos, mount)) {
         BlockEntity tile = world.getBlockEntity(pos);
         if (tile instanceof WireTile) {
            if (((WireTile)tile).has(mount, channel)) {
               return InteractionResult.PASS;
            }
         } else if (!world.getBlockState(pos).canBeReplaced()) {
            return InteractionResult.FAIL;
         }

         if (world.isClientSide) {
            return InteractionResult.SUCCESS;
         } else {
            if (!(tile instanceof WireTile)) {
               if (!world.setBlock(pos, SuperconductingWire.BLOCK.get().defaultBlockState(), 3)) {
                  return InteractionResult.FAIL;
               }

               tile = world.getBlockEntity(pos);
            }

            if (!(tile instanceof WireTile)) {
               return InteractionResult.FAIL;
            } else {
               ((WireTile)tile).add(mount, channel);
               if (!player.getAbilities().instabuild) {
                  stack.shrink(1);
               }

               return InteractionResult.SUCCESS;
            }
         }
      } else {
         return InteractionResult.FAIL;
      }
   }
}
