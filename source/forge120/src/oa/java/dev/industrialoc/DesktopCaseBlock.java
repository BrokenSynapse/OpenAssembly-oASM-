package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.Objects;
import java.util.Random;

final class DesktopCaseBlock extends FacingHardwareBlock {
   private final boolean large;

   DesktopCaseBlock(String id, boolean large) {
      this.large = large;
      ForgeContent.name(this, id);



   }

   Item inventoryItem() {
      return ForgeContent.name(new BlockItem(this,new net.minecraft.world.item.Item.Properties().stacksTo(1)) {
         {
            Objects.requireNonNull(DesktopCaseBlock.this);
         }

         @Override public CompoundTag getShareTag(ItemStack stack) {
            CompoundTag tag = stack.getTag();
            if (tag == null) {
               return null;
            } else {
               CompoundTag shared = new CompoundTag();
               if (tag.contains("display")) {
                  shared.put("display", tag.getCompound("display").copy());
               }

               if (tag.contains("Chassis")) {
                  shared.putBoolean("Populated", true);
               }

               return shared;
            }
         }
      },ForgeContent.key(this));
   }


   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   public boolean isFullCube(BlockState state) {
      return false;
   }

   public boolean isOpaqueCube(BlockState state) {
      return false;
   }

   public AABB getBoundingBox(BlockState var1, BlockGetter var2, BlockPos var3) {
      return Wiring.bounds(var1, this.large, false);
   }

   public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
      if (!world.isClientSide && world.getBlockEntity(pos) instanceof RackTile tile) {
         ItemStack enclosure = stack.copy();
         enclosure.setCount(1);
         tile.blades[0] = new RackBlade(tile, 0, enclosure);
         tile.changed();
      }
   }

   public Item getItemDropped(BlockState state, Random random, int fortune) {
      return Items.AIR;
   }

   public void breakBlock(Level world, BlockPos pos, BlockState state) {
      if (!world.isClientSide && world.getBlockEntity(pos) instanceof RackTile tile) {
         tile.dropAll();
      }

      super.breakBlock(world, pos, state);
   }

   public boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      if (hand != InteractionHand.MAIN_HAND) {
         return false;
      } else if (world.isClientSide) {
         return true;
      } else if (world.getBlockEntity(pos) instanceof RackTile tile) {
         Direction var14 = (Direction)state.getValue(FACING);
         if (side == var14 && !player.isShiftKeyDown()) {
            tile.frontClick(player, 0);
         }

         if (side == var14.getOpposite() && player.isShiftKeyDown()) {
            if (VgaCable.click(world, pos, player, side, x, y, z)) {
               return true;
            }

            double u = side == Direction.NORTH ? 1.0F - x : (side == Direction.SOUTH ? x : (side == Direction.EAST ? 1.0F - z : z));
            if (!tile.portClick(player, 0, u, y)) {
               PatchLinks.get(world).unplugAimed(player);
            }
         }

         return true;
      } else {
         return false;
      }
   }
}
