package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class BusCable extends MachineBlock {
   static final BooleanProperty[] LINKS = Arrays.stream(Direction.values()).map(s -> BooleanProperty.create(s.getSerializedName())).toArray(BooleanProperty[]::new);

   BusCable() {
      super();

   }

   protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(LINKS);
   }

   public int getMetaFromState(BlockState s) {
      return 0;
   }

   public boolean isOpaqueCube(BlockState s) {
      return false;
   }

   public boolean isFullCube(BlockState s) {
      return false;
   }

   public AABB getBoundingBox(BlockState s, BlockGetter world, BlockPos pos) {
      return new AABB(0.3125, 0.3125, 0.3125, 0.6875, 0.6875, 0.6875);
   }

   @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext ctx) {
      return getActualState(defaultBlockState(), ctx.getLevel(), ctx.getClickedPos());
   }

   @Override public BlockState updateShape(BlockState state, Direction side, BlockState adjacent,
          net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos from) {
      return getActualState(state, level, pos);
   }

   public BlockState getActualState(BlockState s, BlockGetter w, BlockPos p) {
      for (Direction f : Direction.values()) {
         BlockPos q = p.relative(f);
         Block b = w.getBlockState(q).getBlock();
         s = s.setValue(
            LINKS[f.get3DDataValue()],
            b instanceof BusCable
               || b == IndustrialOC.ADAPTER
               || b == IndustrialOC.SPEAKER
               || IndustrialOC.panelBlock(b) == IndustrialOC.MONITOR
               || w.getBlockEntity(q) != null
         );
      }

      return s;
   }

   public boolean hasTileEntity(BlockState s) {
      return IndustrialOC.HAS_OC;
   }


   static List<BlockPos> ports(Level world, BlockPos start, Block adapter) {
      List<BlockPos> ports = new ArrayList<>();
      Set<BlockPos> visited = new HashSet<>();
      ports.add(start);
      visited.add(start);

      for (int i = 0; i < ports.size(); i++) {
         for (Direction side : Direction.values()) {
            BlockPos at = ports.get(i).relative(side);
            if (visited.add(at) && world.hasChunkAt(at)) {
               Block b = world.getBlockState(at).getBlock();
               if (b == adapter || b instanceof BusCable) {
                  if (ports.size() >= 129) {
                     return ports;
                  }

                  ports.add(at);
               }
            }
         }
      }

      return ports;
   }

   static <T extends BlockEntity> T connected(Level w, BlockPos start, Class<T> type) {
      for (BlockPos p : ports(w, start, IndustrialOC.ADAPTER)) {
         for (Direction f : Direction.values()) {
            BlockPos q = p.relative(f);
            if (w.hasChunkAt(q) && type.isInstance(w.getBlockEntity(q))) {
               return type.cast(w.getBlockEntity(q));
            }
         }
      }

      return null;
   }
}
