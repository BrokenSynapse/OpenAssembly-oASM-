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
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;

import java.util.List;

final class ItemTransfuserBlock extends BaseEntityBlock {
   private static final String PAIR = "SuperconductingWireTransfuser";
   static final DirectionProperty MOUNT = DirectionProperty.create("mount");
   static final BooleanProperty DUAL = BooleanProperty.create("dual");

   ItemTransfuserBlock() {
      super(Properties.of().strength(1.5f).noOcclusion());
      this.registerDefaultState(this.stateDefinition.any().setValue(MOUNT, Direction.DOWN).setValue(DUAL, false));
   }

   public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new ItemTransfuserTile(pos,state);}
   public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level w,BlockState s,BlockEntityType<T> type){
       return w.isClientSide?null:createTickerHelper(type,SuperconductingWire.PORT.get(),(l,p,b,t)->t.tick());
   }
   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   public boolean isOpaqueCube(BlockState state) {
      return false;
   }

   public boolean isFullCube(BlockState state) {
      return false;
   }

   protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(MOUNT,DUAL);}
   BlockItem itemBlock() {
      return new BlockItem(this,new net.minecraft.world.item.Item.Properties()){
         @Override public InteractionResult useOn(UseOnContext ctx){
            Player player=ctx.getPlayer(); if(player==null)return InteractionResult.PASS;
            Level world=ctx.getLevel(); BlockPos support=ctx.getClickedPos(); Direction side=ctx.getClickedFace(); InteractionHand hand=ctx.getHand();
            BlockPos pos = support.relative(side);
            BlockState state = world.getBlockState(pos);
            Direction mount = side.getOpposite();
            ItemStack stack = player.getItemInHand(hand);
            if (state.getBlock() == ItemTransfuserBlock.this
               && !(Boolean)state.getValue(ItemTransfuserBlock.DUAL)
               && state.getValue(ItemTransfuserBlock.MOUNT) == side
               && ItemTransfuserBlock.this.hasSupport(world, pos, mount)
               && player.mayUseItemAt(pos, side, stack)
               && world.getBlockEntity(pos) instanceof ItemTransfuserTile) {
               if (!world.isClientSide) {
                  ((ItemTransfuserTile)world.getBlockEntity(pos)).addOpposite();
                  world.setBlock(pos, state.setValue(ItemTransfuserBlock.DUAL, true), 3);
                  if (!player.getAbilities().instabuild) {
                     stack.shrink(1);
                  }
               }

               return InteractionResult.SUCCESS;
            } else {
               return super.useOn(ctx);
            }
         }
      };
   }

   public BlockState getStateForPlacement(BlockPlaceContext ctx){
      Direction mount=ctx.getClickedFace().getOpposite();
      return hasSupport(ctx.getLevel(),ctx.getClickedPos(),mount)?defaultBlockState().setValue(MOUNT,mount):null;
   }
   private boolean hasSupport(Level world, BlockPos pos, Direction mount) {
      BlockPos support = pos.relative(mount);
      if (!world.hasChunkAt(support)) {
         return false;
      } else {
         Direction face = mount.getOpposite();
         return world.getBlockState(support).isFaceSturdy(world,support,face) ? true : isInventorySupport(world.getBlockEntity(support), face);
      }
   }

   static boolean isInventorySupport(BlockEntity tile, Direction face) {
      return tile instanceof Container
         || tile != null && !(tile instanceof ItemTransfuserTile) && tile.getCapability(ForgeCapabilities.ITEM_HANDLER, face).isPresent();
   }

   public void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, BlockPos fromPos,boolean moving) {
      Direction mount = (Direction)state.getValue(MOUNT);
      if (!world.isClientSide) {
         if (world.hasChunkAt(pos.relative(mount)) && !this.hasSupport(world, pos, mount)) {
            this.removePort(world, pos, state, mount, true);
         } else if ((Boolean)state.getValue(DUAL)
            && world.hasChunkAt(pos.relative(mount.getOpposite()))
            && !this.hasSupport(world, pos, mount.getOpposite())) {
            this.removePort(world, pos, state, mount.getOpposite(), true);
         }
      }
   }

   public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
      return this.bounds((Direction)state.getValue(MOUNT));
   }

   private AABB bounds(Direction mount) {
      double low = mount.getAxisDirection() == AxisDirection.POSITIVE ? 0.625 : 0.0;
      double high = low + 0.375;
      switch (mount.getAxis()) {
         case X:
            return new AABB(low, 0.25, 0.25, high, 0.75, 0.75);
         case Y:
            return new AABB(0.25, low, 0.25, 0.75, high, 0.75);
         default:
            return new AABB(0.25, 0.25, low, 0.75, 0.75, high);
      }
   }

   public VoxelShape getShape(BlockState s, BlockGetter w,BlockPos pos,CollisionContext ctx){
      Direction d=s.getValue(MOUNT);
      VoxelShape a=Shapes.create(bounds(d));return s.getValue(DUAL)?Shapes.or(a,Shapes.create(bounds(d.getOpposite()))):a;
   }
   @Override public InteractionResult use(BlockState s,Level w,BlockPos p,Player user,InteractionHand hand,BlockHitResult hit){
      var v=hit.getLocation().subtract(p.getX(),p.getY(),p.getZ());
      return onBlockActivated(w,p,s,user,hand,hit.getDirection(),(float)v.x,(float)v.y,(float)v.z)?InteractionResult.sidedSuccess(w.isClientSide):InteractionResult.PASS;
   }
   private boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      ItemStack held = player.getItemInHand(hand);
      if (!held.isEmpty()) {
         return false;
      } else if (world.isClientSide) {
         return true;
      } else {
         BlockEntity tile = world.getBlockEntity(pos);
         if (!(tile instanceof ItemTransfuserTile)) {
            return true;
         } else {
            Direction mount = (Direction)state.getValue(MOUNT);
            float coordinate = mount.getAxis() == Axis.X ? x : (mount.getAxis() == Axis.Y ? y : z);
            if ((Boolean)state.getValue(DUAL) && coordinate > 0.5 != (mount.getAxisDirection() == AxisDirection.POSITIVE)) {
               mount = mount.getOpposite();
            }

            ItemTransfuserTile transfuser = ((ItemTransfuserTile)tile).port(mount);
            if (transfuser == null) {
               return true;
            } else {
               CompoundTag data = player.getPersistentData();
               if (!player.isShiftKeyDown()) {
                  SuperconductingWire.open((ServerPlayer)player,pos,mount);
               } else if (side != mount.getOpposite()) {
                  player.displayClientMessage(Component.literal(transfuser.status()), true);
               } else if (!data.contains("SuperconductingWireTransfuser")) {
                  selectIntake(player, transfuser);
               } else {
                  selectOutput(player, transfuser);
               }

               return true;
            }
         }
      }
   }

   static void selectIntake(Player player, ItemTransfuserTile port) {
      port.setDestination(null);
      port.selectIntake();
      CompoundTag pending = new CompoundTag();
      pending.putLong("Pos", port.getBlockPos().asLong());
      pending.putString("Dim",player.level().dimension().location().toString());
      pending.putByte("Mount", (byte)port.mountedFace().get3DDataValue());
      player.getPersistentData().put("SuperconductingWireTransfuser", pending);
      player.displayClientMessage(Component.literal("Intake selected. Open the other port and choose Output."), true);
   }

   static void selectOutput(Player player, ItemTransfuserTile port) {
      CompoundTag data = player.getPersistentData();
      CompoundTag pending = data.getCompound("SuperconductingWireTransfuser");
      boolean selected = data.contains("SuperconductingWireTransfuser");
      data.remove("SuperconductingWireTransfuser");
      port.setDestination(null);
      BlockPos senderPos = BlockPos.of(pending.getLong("Pos"));
      BlockEntity host = selected && pending.getString("Dim").equals(player.level().dimension().location().toString()) && player.level().hasChunkAt(senderPos)
         ? player.level().getBlockEntity(senderPos)
         : null;
      ItemTransfuserTile intake = host instanceof ItemTransfuserTile
         ? ((ItemTransfuserTile)host).port(Direction.from3DDataValue(pending.getByte("Mount")))
         : null;
      if (intake != null && intake != port && intake.sending()) {
         intake.setDestination(port);
         player.displayClientMessage(Component.literal("Intake linked to this output."), true);
      } else {
         player.displayClientMessage(Component.literal("Output selected. Select an intake first to link the two."), true);
      }
   }

   public boolean onDestroyedByPlayer(BlockState state, Level world, BlockPos pos, Player player, boolean willHarvest,net.minecraft.world.level.material.FluidState fluid) {
      if (!(Boolean)state.getValue(DUAL)) {
         return super.onDestroyedByPlayer(state, world, pos, player, willHarvest,fluid);
      } else if (world.isClientSide) {
         return false;
      } else {
         Vec3 eye = player.getEyePosition(1.0F);
         double reach = player.getBlockReach() + 1.0;
         var hit=getShape(state,world,pos,CollisionContext.empty()).clip(eye,eye.add(player.getViewVector(1).scale(reach)),pos);
         if(hit!=null){
            Direction a=state.getValue(MOUNT);
            var v=hit.getLocation().subtract(Vec3.atLowerCornerOf(pos));
            if((a.getAxis().choose(v.x,v.y,v.z)>.5)!=(a.getAxisDirection()==AxisDirection.POSITIVE)) a=a.getOpposite();
            removePort(world,pos,state,a,willHarvest&&!player.getAbilities().instabuild);
         }
         return false;
      }
   }

   private void removePort(Level world, BlockPos pos, BlockState state, Direction mount, boolean drop) {
      if (drop) {
         popResource(world,pos,new ItemStack(this));
      }

      BlockEntity tile = world.getBlockEntity(pos);
      if ((Boolean)state.getValue(DUAL) && tile instanceof ItemTransfuserTile) {
         ItemTransfuserTile host = (ItemTransfuserTile)tile;
         ItemTransfuserTile port = host.port(mount);
         if (port != null) {
            this.dropContents(world, pos, port);
         }

         if (port == host && host.opposite() != null) {
            host.promoteOpposite();
         } else {
            host.removeOpposite();
         }

         world.setBlock(pos, state.setValue(MOUNT, mount.getOpposite()).setValue(DUAL, false), 3);
      } else {
         world.removeBlock(pos,false);
      }
   }

   public void onRemove(BlockState state,Level world,BlockPos pos,BlockState next,boolean moving){
      if(next.is(this))return;
      BlockEntity tile = world.getBlockEntity(pos);
      if (!world.isClientSide && tile instanceof ItemTransfuserTile) {
         ItemTransfuserTile host = (ItemTransfuserTile)tile;
         this.dropContents(world, pos, host);
         if (host.opposite() != null) {
            this.dropContents(world, pos, host.opposite());
         }
      }

      super.onRemove(state,world,pos,next,moving);
   }

   private void dropContents(Level world, BlockPos pos, ItemTransfuserTile tile) {
      IItemHandler items = tile.buffer();

      for (int slot = 0; slot < items.getSlots(); slot++) {
         ItemStack stack = items.extractItem(slot, Integer.MAX_VALUE, false);
         if (!stack.isEmpty()) {
            popResource(world, pos, stack);
         }
      }
   }
}
