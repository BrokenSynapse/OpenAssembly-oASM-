package dev.industrialoc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

final class BusCable extends Block {
   static final PropertyBool[] LINKS = Arrays.stream(EnumFacing.values()).map(s -> PropertyBool.func_177716_a(s.func_176610_l())).toArray(PropertyBool[]::new);

   BusCable() {
      super(Material.field_151594_q);
      this.func_149711_c(0.5F);
   }

   protected BlockStateContainer func_180661_e() {
      return new BlockStateContainer(this, LINKS);
   }

   public int func_176201_c(IBlockState s) {
      return 0;
   }

   public boolean func_149662_c(IBlockState s) {
      return false;
   }

   public boolean func_149686_d(IBlockState s) {
      return false;
   }

   public AxisAlignedBB func_185496_a(IBlockState s, IBlockAccess world, BlockPos pos) {
      return new AxisAlignedBB(0.3125, 0.3125, 0.3125, 0.6875, 0.6875, 0.6875);
   }

   public IBlockState func_176221_a(IBlockState s, IBlockAccess w, BlockPos p) {
      for (EnumFacing f : EnumFacing.values()) {
         BlockPos q = p.func_177972_a(f);
         Block b = w.func_180495_p(q).func_177230_c();
         s = s.func_177226_a(
            LINKS[f.func_176745_a()],
            b instanceof BusCable
               || b == IndustrialOC.ADAPTER
               || b == IndustrialOC.SPEAKER
               || IndustrialOC.panelBlock(b) == IndustrialOC.MONITOR
               || w.func_175625_s(q) != null
         );
      }

      return s;
   }

   public boolean hasTileEntity(IBlockState s) {
      return IndustrialOC.HAS_OC;
   }

   public TileEntity createTileEntity(World w, IBlockState s) {
      return IndustrialOC.HAS_OC ? OcPlatform.cable() : null;
   }

   static List<BlockPos> ports(World world, BlockPos start, Block adapter) {
      List<BlockPos> ports = new ArrayList<>();
      Set<BlockPos> visited = new HashSet<>();
      ports.add(start);
      visited.add(start);

      for (int i = 0; i < ports.size(); i++) {
         for (EnumFacing side : EnumFacing.values()) {
            BlockPos at = ports.get(i).func_177972_a(side);
            if (visited.add(at) && world.func_175667_e(at)) {
               Block b = world.func_180495_p(at).func_177230_c();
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

   static <T extends TileEntity> T connected(World w, BlockPos start, Class<T> type) {
      for (BlockPos p : ports(w, start, IndustrialOC.ADAPTER)) {
         for (EnumFacing f : EnumFacing.values()) {
            BlockPos q = p.func_177972_a(f);
            if (w.func_175667_e(q) && type.isInstance(w.func_175625_s(q))) {
               return type.cast(w.func_175625_s(q));
            }
         }
      }

      return null;
   }
}
