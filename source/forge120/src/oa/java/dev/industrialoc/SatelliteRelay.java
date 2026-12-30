package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;

import java.util.Random;

public final class SatelliteRelay extends FacingHardwareBlock {
   private static final BooleanProperty MAST = BooleanProperty.create("mast");
   static final SatelliteRelay.Part PART = new SatelliteRelay.Part();
   static final SatelliteRelay.MastPart MAST_PART = new SatelliteRelay.MastPart();
   static final int DISH_HEIGHT = 3;

   SatelliteRelay() {
      ForgeContent.name(this, "satellite_relay");



   }

   @Override
   protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(FACING, MAST);
   }

   @Override
   public int getMetaFromState(BlockState state) {
      return super.getMetaFromState(state) | (state.getValue(MAST) ? 4 : 0);
   }

   @Override
   public BlockState getStateFromMeta(int meta) {
      return super.getStateFromMeta(meta & 3).setValue(MAST, (meta & 4) != 0);
   }

   @Override
   public BlockState getStateForPlacement(Level world, BlockPos pos, Direction side, float x, float y, float z, int meta, LivingEntity placer) {
      return super.getStateForPlacement(world, pos, side, x, y, z, meta, placer).setValue(MAST, true);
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

   public boolean canPlaceBlockOnSide(Level world, BlockPos pos, Direction face) {
      return face == Direction.UP && world.getBlockState(pos).canBeReplaced() && canFormMast(world, pos, null, ItemStack.EMPTY);
   }

   static boolean hasMast(BlockState state) {
      return (Boolean)state.getValue(MAST);
   }

   private static boolean clear(Level world, BlockPos pos, Player player, ItemStack stack) {
      return !world.isOutsideBuildHeight(pos)
         && world.hasChunkAt(pos)
         && world.getWorldBorder().isWithinBounds(pos)
         && world.isEmptyBlock(pos)
         && (player == null || world.mayInteract(player, pos) && player.mayUseItemAt(pos, Direction.UP, stack));
   }

   static boolean canFormMast(Level world, BlockPos base, Player player, ItemStack stack) {
      if (world.getBlockState(base.below()).isFaceSturdy(world,base.below(),Direction.UP) && clear(world, base.above(), player, stack)) {
         for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, 2, -1), base.offset(1, 4, 1))) {
            if (!clear(world, pos, player, stack)) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static BlockState mastPart(BlockState base, int height) {
      return MAST_PART.getStateFromMeta(height == 3 ? 2 + ((Direction)base.getValue(FACING)).get2DDataValue() : height - 1);
   }

   public void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, BlockPos from,boolean moving) {
      if (!world.isClientSide && hasMast(state) && from.equals(pos.below()) && !world.getBlockState(from).isFaceSturdy(world,from,Direction.UP)) {
         world.destroyBlock(pos, true);
      }
   }

   public PushReaction getPushReaction(BlockState state) {
      return PushReaction.BLOCK;
   }

   private static BlockPos partPos(BlockPos center, int index) {
      int cell = index % 8;
      if (cell >= 4) {
         cell++;
      }

      return center.offset(index < 8 ? cell % 3 - 1 : 0, cell / 3 - 1, index >= 8 ? cell % 3 - 1 : 0);
   }

   private static int first(BlockState state) {
      return ((Direction)state.getValue(FACING)).getAxis() == Axis.X ? 8 : 0;
   }

   public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
      if (!world.isClientSide) {
         if (hasMast(state)) {
            for (int height = 1; height <= 3; height++) {
               BlockPos part = pos.above(height);
               if (!world.isEmptyBlock(part) || !world.setBlock(part, mastPart(state, height), 3)) {
                  world.removeBlock(pos,false);
                  return;
               }
            }
         } else {
            for (int index = first(state); index < first(state) + 8; index++) {
               BlockPos part = partPos(pos, index);
               if (!world.hasChunkAt(part) || !world.isEmptyBlock(part) || !world.setBlock(part, PART.getStateFromMeta(index), 3)) {
                  world.removeBlock(pos,false);
                  return;
               }
            }
         }
      }
   }

   static boolean formed(Level world, BlockPos pos) {
      if (!world.hasChunkAt(pos)) {
         return false;
      } else {
         BlockState state = world.getBlockState(pos);
         if (state.getBlock() != IndustrialOC.SIR) {
            return false;
         } else if (hasMast(state)) {
            for (int height = 1; height <= 3; height++) {
               BlockPos part = pos.above(height);
               if (!world.hasChunkAt(part) || world.getBlockState(part) != mastPart(state, height)) {
                  return false;
               }
            }

            return true;
         } else {
            for (int index = first(state); index < first(state) + 8; index++) {
               BlockPos part = partPos(pos, index);
               if (!world.hasChunkAt(part) || world.getBlockState(part) != PART.getStateFromMeta(index)) {
                  return false;
               }
            }

            return true;
         }
      }
   }

   public boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      return !hasMast(state) && PatchLinks.clickExternal(world, pos, state, player, hand, side, x, y, z);
   }

   public void breakBlock(Level world, BlockPos pos, BlockState state) {
      if (!world.isClientSide) {
         PatchLinks.breakExternal(world, pos);
         if (hasMast(state)) {
            for (int height = 1; height <= 3; height++) {
               BlockPos part = pos.above(height);
               if (world.hasChunkAt(part) && world.getBlockState(part) == mastPart(state, height)) {
                  world.removeBlock(part,false);
               }
            }
         } else {
            for (int index = first(state); index < first(state) + 8; index++) {
               BlockPos part = partPos(pos, index);
               if (world.hasChunkAt(part) && world.getBlockState(part) == PART.getStateFromMeta(index)) {
                  world.removeBlock(part,false);
               }
            }
         }
      }

      super.breakBlock(world, pos, state);
   }

   static final class MastPart extends MachineBlock {
      private static final IntegerProperty SECTION = IntegerProperty.create("section", 0, 5);
      private static final AABB POST = new AABB(0.35, 0.0, 0.35, 0.65, 1.0, 0.65);

      MastPart() {
         super();
         ForgeContent.name(this, "satellite_relay_mast_part");

      }

      protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(SECTION);
      }

      public int getMetaFromState(BlockState state) {
         return (Integer)state.getValue(SECTION);
      }

      public BlockState getStateFromMeta(int meta) {
         return this.defaultBlockState().setValue(SECTION, meta % 6);
      }

      public boolean isOpaqueCube(BlockState state) {
         return false;
      }

      public boolean isFullCube(BlockState state) {
         return false;
      }

      public PushReaction getPushReaction(BlockState state) {
         return PushReaction.BLOCK;
      }

      public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
         return state.getValue(SECTION) < 2 ? POST : new net.minecraft.world.phys.AABB(0,0,0,1,1,1);
      }

      public int quantityDropped(Random random) {
         return 0;
      }

      public boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
         if ((Integer)state.getValue(SECTION) < 2) {
            return false;
         } else {
            BlockPos base = pos.below(3);
            BlockState anchor = world.getBlockState(base);
            return anchor.getBlock() == IndustrialOC.SIR
               && SatelliteRelay.hasMast(anchor)
               && SatelliteRelay.mastPart(anchor, 3) == state
               && world.mayInteract(player, pos)
               && PatchLinks.clickExternal(world, base, anchor, player, hand, side, x, y, z);
         }
      }

      public void breakBlock(Level world, BlockPos pos, BlockState state) {
         if (!world.isClientSide) {
            int section = (Integer)state.getValue(SECTION);
            int height = section < 2 ? section + 1 : 3;
            BlockPos base = pos.below(height);
            BlockState anchor = world.getBlockState(base);
            if (anchor.getBlock() == IndustrialOC.SIR && SatelliteRelay.hasMast(anchor) && SatelliteRelay.mastPart(anchor, height) == state) {
               world.destroyBlock(base, true);
            }
         }
      }
   }

   static final class Part extends MachineBlock {
      private static final IntegerProperty INDEX = IntegerProperty.create("part", 0, 15);

      Part() {
         super();
         ForgeContent.name(this, "satellite_relay_part");

      }

      protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(INDEX);
      }

      public int getMetaFromState(BlockState state) {
         return (Integer)state.getValue(INDEX);
      }

      public BlockState getStateFromMeta(int meta) {
         return this.defaultBlockState().setValue(INDEX, meta);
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

      public PushReaction getPushReaction(BlockState state) {
         return PushReaction.BLOCK;
      }

      public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
         return this.getMetaFromState(state) < 8 ? new AABB(0.0, 0.0, 0.18, 1.0, 1.0, 0.82) : new AABB(0.18, 0.0, 0.0, 0.82, 1.0, 1.0);
      }

      public int quantityDropped(Random random) {
         return 0;
      }

      public void breakBlock(Level world, BlockPos pos, BlockState state) {
         if (!world.isClientSide) {
            int index = this.getMetaFromState(state);
            BlockPos core = pos.subtract(SatelliteRelay.partPos(BlockPos.ZERO, index));
            if (world.hasChunkAt(core)) {
               BlockState anchor = world.getBlockState(core);
               if (anchor.getBlock() == IndustrialOC.SIR && !SatelliteRelay.hasMast(anchor) && SatelliteRelay.first(anchor) == index / 8 * 8) {
                  world.destroyBlock(core, true);
               }
            }
         }
      }
   }

   public static final class Port extends BlockEntity {
   public Port(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(Port.class),bp,state);}
   }
}
