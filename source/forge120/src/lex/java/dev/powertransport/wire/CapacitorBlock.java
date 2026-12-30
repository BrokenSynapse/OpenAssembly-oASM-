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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;




import java.math.BigInteger;

final class CapacitorBlock extends BaseEntityBlock {
   final int tier;

   CapacitorBlock() {
      this(0);
   }

   CapacitorBlock(int tier) {
      super(Properties.of().strength(3,12));
      this.tier=tier;
   }
   public RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
   public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new CapacitorTile(pos,state);}
   public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level w,BlockState s,BlockEntityType<T> type){
      return w.isClientSide?null:createTickerHelper(type,SuperconductingWire.BANK.get(),(l,p,b,t)->t.tick());
   }
   public void neighborChanged(BlockState state, Level world, BlockPos pos, Block changed, BlockPos source,boolean moving) {
      if (!world.isClientSide) {
         BlockEntity tile = world.getBlockEntity(pos);
         if (tile instanceof CapacitorTile) {
            ((CapacitorTile)tile).invalidateGroup();
         }
      }
   }

   @Override public InteractionResult use(BlockState s,Level w,BlockPos p,Player user,InteractionHand hand,BlockHitResult hit){
      var v=hit.getLocation().subtract(p.getX(),p.getY(),p.getZ());
      return onBlockActivated(w,p,s,user,hand,hit.getDirection(),(float)v.x,(float)v.y,(float)v.z)?InteractionResult.sidedSuccess(w.isClientSide):InteractionResult.PASS;
   }
   private boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      if (!player.getItemInHand(hand).isEmpty()) {
         return false;
      } else if (world.isClientSide) {
         return true;
      } else {
         BlockEntity tile = world.getBlockEntity(pos);
         if (tile instanceof CapacitorTile) {
            CapacitorTile bank = (CapacitorTile)tile;
            bank.refreshGauge();
            SuperconductingWire.open((ServerPlayer)player,pos,null);
         }

         return true;
      }
   }

   public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
      BlockEntity tile = world.getBlockEntity(pos);
      if (!world.isClientSide && tile instanceof CapacitorTile) {
         CapacitorTile bank = (CapacitorTile)tile;
         bank.recordPlacement(placer.getDirection().getOpposite());
         if (stack.hasTag()) {
            CompoundTag tag = stack.getTag();
            byte[] stored = tag.getByteArray("StoredRFWords");
            bank.restoreCharge(stored.length == 0 ? BigInteger.valueOf(tag.getLong("StoredRF")) : new BigInteger(stored));
         }
      }
   }

   @Override public java.util.List<ItemStack> getDrops(BlockState state,net.minecraft.world.level.storage.loot.LootParams.Builder params){
      ItemStack stack=new ItemStack(this);
      if(params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof CapacitorTile tile && tile.localCharge().signum()>0)
         stack.getOrCreateTag().putByteArray("StoredRFWords",tile.localCharge().toByteArray());
      return java.util.List.of(stack);
   }
}
