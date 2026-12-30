package dev.powertransport.wire;
import net.minecraft.world.phys.shapes.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.context.*;
import net.minecraft.server.level.ServerPlayer;



import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

public final class WireBlock extends BaseEntityBlock {
   WireBlock() {
      super(Properties.of().strength(.15f).noOcclusion().noCollission());
   }
   static boolean hasSupport(Level world, BlockPos pos, Direction mount) {
      BlockPos support = pos.relative(mount);
      if (!world.hasChunkAt(support)) {
         return false;
      } else if (world.getBlockState(support).isFaceSturdy(world,support,mount.getOpposite())) {
         return true;
      } else {
         BlockState state = world.getBlockState(support);
         return state.getBlock() instanceof ItemTransfuserBlock
            ? true
            : state.isCollisionShapeFullBlock(world,support)
               || ItemTransfuserBlock.isInventorySupport(world.getBlockEntity(support), mount.getOpposite());
      }
   }

   public BlockEntity newBlockEntity(BlockPos pos,BlockState s){return new WireTile(pos,s);}
   public RenderShape getRenderShape(BlockState s){return RenderShape.INVISIBLE;}
   public VoxelShape getShape(BlockState s,BlockGetter w,BlockPos pos,CollisionContext ctx){
      VoxelShape shape=Shapes.empty();
      if(w.getBlockEntity(pos) instanceof WireTile t)
         for(WireShape part:WireShape.of(t)) shape=Shapes.or(shape,Shapes.create(part.bounds));
      return shape;
   }
   @Override public InteractionResult use(BlockState s,Level w,BlockPos p,Player user,InteractionHand hand,BlockHitResult hit){
      var v=hit.getLocation().subtract(p.getX(),p.getY(),p.getZ());
      return onBlockActivated(w,p,s,user,hand,hit.getDirection(),(float)v.x,(float)v.y,(float)v.z)?InteractionResult.sidedSuccess(w.isClientSide):InteractionResult.PASS;
   }
   private boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction hitSide, float x, float y, float z) {
      ItemStack held = player.getItemInHand(hand);
      BlockEntity tile = world.getBlockEntity(pos);
      if (held.getItem() instanceof net.minecraft.world.item.DyeItem dye && tile instanceof WireTile) {
         WireTile wire = (WireTile)tile;
         Direction mount = wire.closestFace(x, y, z);
         if (mount != null && wire.has(mount, 0)) {
            if (!world.isClientSide) {
               wire.toggleTerminalDye(mount, 1 + dye.getDyeColor().getId());
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, BlockPos fromPos,boolean moving) {
      if (!world.isClientSide) {
         BlockEntity tile = world.getBlockEntity(pos);
         if (tile instanceof WireTile) {
            WireTile wire = (WireTile)tile;

            for (Direction face : Direction.values()) {
               if (wire.mask(face) != 0 && world.hasChunkAt(pos.relative(face)) && !hasSupport(world, pos, face)) {
                  int removed = wire.removeFace(face);

                  for (int channel = 0; channel < 17; channel++) {
                     if ((removed & 1 << channel) != 0) {
                        popResource(world, pos, WireItem.stack(channel));
                     }
                  }
               }
            }

            if (wire.isEmpty()) {
               world.removeBlock(pos,false);
            }
         }
      }
   }

   public boolean onDestroyedByPlayer(BlockState state, Level world, BlockPos pos, Player player, boolean willHarvest,net.minecraft.world.level.material.FluidState fluid) {
      if (world.isClientSide) {
         return false;
      } else {
         BlockEntity tile = world.getBlockEntity(pos);
         if (!(tile instanceof WireTile)) {
            return false;
         } else {
            double reach = player.getBlockReach() + 1.0;
            Vec3 eye = player.getEyePosition(1.0F);
            double distance=Double.MAX_VALUE;
            WireShape shape=null;
            for(WireShape part:WireShape.of((WireTile)tile)){
                var hit=part.bounds.move(pos).inflate(1e-6).clip(eye,eye.add(player.getViewVector(1).scale(reach)));
                if(hit.isPresent() && hit.get().distanceToSqr(eye)<distance){shape=part;distance=hit.get().distanceToSqr(eye);}
            }
            if(shape!=null) {
               WireTile wire = (WireTile)tile;
               if (!wire.remove(shape.mount, shape.strand)) {
                  return false;
               } else {
                  if (willHarvest && !player.getAbilities().instabuild) {
                     popResource(world, pos, WireItem.stack(shape.strand));
                  }

                  if (wire.isEmpty()) {
                     world.removeBlock(pos,false);
                  }

                  return false;
               }
            } else {
               world.sendBlockUpdated(pos, state, state, 3);
               return false;
            }
         }
      }
   }

   public java.util.List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params){
      java.util.List<ItemStack> drops=new java.util.ArrayList<>();
      BlockEntity tile=params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY);
      if (tile instanceof WireTile) {
         for (Direction face : Direction.values()) {
            for (int channel = 0; channel < 17; channel++) {
               if (((WireTile)tile).has(face, channel)) {
                  drops.add(WireItem.stack(channel));
               }
            }
         }
      }
      return drops;
   }
}
