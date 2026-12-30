package dev.industrialoc;

import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

class MonitorBlock extends FacingHardwareBlock {
   static final PropertyBool INPUT = PropertyBool.func_177716_a("input");

   @Override
   protected BlockStateContainer func_180661_e() {
      return new BlockStateContainer(this, new IProperty[]{FACING, INPUT});
   }

   public IBlockState func_176221_a(IBlockState s, IBlockAccess w, BlockPos p) {
      TileEntity tile = w.func_175625_s(p);
      return s.func_177226_a(INPUT, !(tile instanceof IndustrialMonitor) || ((IndustrialMonitor)tile).isOrigin());
   }

   public void func_180663_b(World w, BlockPos p, IBlockState s) {
      Wiring.cleanup(w, p);
      VgaCable.broken(w, p);
      super.func_180663_b(w, p, s);
   }

   public TileEntity func_149915_a(World world, int meta) {
      return new IndustrialMonitor();
   }

   public EnumBlockRenderType func_149645_b(IBlockState state) {
      return EnumBlockRenderType.MODEL;
   }

   public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      if (hand == EnumHand.MAIN_HAND && VgaCable.click(world, pos, player, side, x, y, z)) {
         return true;
      } else if (side != state.func_177229_b(FACING)) {
         return false;
      } else {
         TileEntity tile = world.func_175625_s(pos);
         if (!(tile instanceof IndustrialMonitor)) {
            return false;
         } else if (!player.func_70093_af() && RackTile.openMonitor(world, pos, player)) {
            return true;
         } else {
            if (player.func_70093_af()) {
               if (!world.field_72995_K) {
                  player.openGui(IndustrialOC.instance, 5, world, pos.func_177958_n(), pos.func_177956_o(), pos.func_177952_p());
               }
            } else if (world.field_72995_K) {
               IndustrialMonitor origin = ((IndustrialMonitor)tile).originMonitor();
               if (origin != null) {
                  IndustrialClient.openMonitor(origin);
               }
            }

            return true;
         }
      }
   }
}
