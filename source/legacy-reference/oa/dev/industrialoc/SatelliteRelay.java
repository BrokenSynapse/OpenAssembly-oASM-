package dev.industrialoc;

import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumFacing.Axis;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public final class SatelliteRelay extends FacingHardwareBlock {
   private static final PropertyBool MAST = PropertyBool.func_177716_a("mast");
   static final SatelliteRelay.Part PART = new SatelliteRelay.Part();
   static final SatelliteRelay.MastPart MAST_PART = new SatelliteRelay.MastPart();
   static final int DISH_HEIGHT = 3;

   SatelliteRelay() {
      this.setRegistryName("industrialoc", "satellite_relay");
      this.func_149663_c("industrialoc.satellite_relay");
      this.func_149647_a(CreativeTabs.field_78028_d);
      this.func_149711_c(3.0F);
   }

   @Override
   protected BlockStateContainer func_180661_e() {
      return new BlockStateContainer(this, new IProperty[]{FACING, MAST});
   }

   @Override
   public int func_176201_c(IBlockState state) {
      return super.func_176201_c(state) | (state.func_177229_b(MAST) ? 4 : 0);
   }

   @Override
   public IBlockState func_176203_a(int meta) {
      return super.func_176203_a(meta & 3).func_177226_a(MAST, (meta & 4) != 0);
   }

   @Override
   public IBlockState func_180642_a(World world, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer) {
      return super.func_180642_a(world, pos, side, x, y, z, meta, placer).func_177226_a(MAST, true);
   }

   public TileEntity func_149915_a(World world, int meta) {
      return new SatelliteRelay.Port();
   }

   public EnumBlockRenderType func_149645_b(IBlockState state) {
      return EnumBlockRenderType.MODEL;
   }

   public boolean func_149662_c(IBlockState state) {
      return false;
   }

   public boolean func_149686_d(IBlockState state) {
      return false;
   }

   public boolean func_176198_a(World world, BlockPos pos, EnumFacing face) {
      return face == EnumFacing.UP && super.func_176198_a(world, pos, face) && canFormMast(world, pos, null, ItemStack.field_190927_a);
   }

   static boolean hasMast(IBlockState state) {
      return (Boolean)state.func_177229_b(MAST);
   }

   private static boolean clear(World world, BlockPos pos, EntityPlayer player, ItemStack stack) {
      return !world.func_189509_E(pos)
         && world.func_175667_e(pos)
         && world.func_175723_af().func_177746_a(pos)
         && world.func_175623_d(pos)
         && (player == null || world.func_175660_a(player, pos) && player.func_175151_a(pos, EnumFacing.UP, stack));
   }

   static boolean canFormMast(World world, BlockPos base, EntityPlayer player, ItemStack stack) {
      if (world.isSideSolid(base.func_177977_b(), EnumFacing.UP) && clear(world, base.func_177984_a(), player, stack)) {
         for (BlockPos pos : BlockPos.func_177975_b(base.func_177982_a(-1, 2, -1), base.func_177982_a(1, 4, 1))) {
            if (!clear(world, pos, player, stack)) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static IBlockState mastPart(IBlockState base, int height) {
      return MAST_PART.func_176203_a(height == 3 ? 2 + ((EnumFacing)base.func_177229_b(FACING)).func_176736_b() : height - 1);
   }

   public void func_189540_a(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
      if (!world.field_72995_K && hasMast(state) && from.equals(pos.func_177977_b()) && !world.isSideSolid(from, EnumFacing.UP)) {
         world.func_175655_b(pos, true);
      }
   }

   public EnumPushReaction func_149656_h(IBlockState state) {
      return EnumPushReaction.BLOCK;
   }

   private static BlockPos partPos(BlockPos center, int index) {
      int cell = index % 8;
      if (cell >= 4) {
         cell++;
      }

      return center.func_177982_a(index < 8 ? cell % 3 - 1 : 0, cell / 3 - 1, index >= 8 ? cell % 3 - 1 : 0);
   }

   private static int first(IBlockState state) {
      return ((EnumFacing)state.func_177229_b(FACING)).func_176740_k() == Axis.X ? 8 : 0;
   }

   public void func_180633_a(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
      if (!world.field_72995_K) {
         if (hasMast(state)) {
            for (int height = 1; height <= 3; height++) {
               BlockPos part = pos.func_177981_b(height);
               if (!world.func_175623_d(part) || !world.func_180501_a(part, mastPart(state, height), 3)) {
                  world.func_175698_g(pos);
                  return;
               }
            }
         } else {
            for (int index = first(state); index < first(state) + 8; index++) {
               BlockPos part = partPos(pos, index);
               if (!world.func_175667_e(part) || !world.func_175623_d(part) || !world.func_180501_a(part, PART.func_176203_a(index), 3)) {
                  world.func_175698_g(pos);
                  return;
               }
            }
         }
      }
   }

   static boolean formed(World world, BlockPos pos) {
      if (!world.func_175667_e(pos)) {
         return false;
      } else {
         IBlockState state = world.func_180495_p(pos);
         if (state.func_177230_c() != IndustrialOC.SIR) {
            return false;
         } else if (hasMast(state)) {
            for (int height = 1; height <= 3; height++) {
               BlockPos part = pos.func_177981_b(height);
               if (!world.func_175667_e(part) || world.func_180495_p(part) != mastPart(state, height)) {
                  return false;
               }
            }

            return true;
         } else {
            for (int index = first(state); index < first(state) + 8; index++) {
               BlockPos part = partPos(pos, index);
               if (!world.func_175667_e(part) || world.func_180495_p(part) != PART.func_176203_a(index)) {
                  return false;
               }
            }

            return true;
         }
      }
   }

   public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      return !hasMast(state) && PatchLinks.clickExternal(world, pos, state, player, hand, side, x, y, z);
   }

   public void func_180663_b(World world, BlockPos pos, IBlockState state) {
      if (!world.field_72995_K) {
         PatchLinks.breakExternal(world, pos);
         if (hasMast(state)) {
            for (int height = 1; height <= 3; height++) {
               BlockPos part = pos.func_177981_b(height);
               if (world.func_175667_e(part) && world.func_180495_p(part) == mastPart(state, height)) {
                  world.func_175698_g(part);
               }
            }
         } else {
            for (int index = first(state); index < first(state) + 8; index++) {
               BlockPos part = partPos(pos, index);
               if (world.func_175667_e(part) && world.func_180495_p(part) == PART.func_176203_a(index)) {
                  world.func_175698_g(part);
               }
            }
         }
      }

      super.func_180663_b(world, pos, state);
   }

   static final class MastPart extends Block {
      private static final PropertyInteger SECTION = PropertyInteger.func_177719_a("section", 0, 5);
      private static final AxisAlignedBB POST = new AxisAlignedBB(0.35, 0.0, 0.35, 0.65, 1.0, 0.65);

      MastPart() {
         super(Material.field_151573_f);
         this.setRegistryName("industrialoc", "satellite_relay_mast_part");
         this.func_149711_c(3.0F);
      }

      protected BlockStateContainer func_180661_e() {
         return new BlockStateContainer(this, new IProperty[]{SECTION});
      }

      public int func_176201_c(IBlockState state) {
         return (Integer)state.func_177229_b(SECTION);
      }

      public IBlockState func_176203_a(int meta) {
         return this.func_176223_P().func_177226_a(SECTION, meta % 6);
      }

      public boolean func_149662_c(IBlockState state) {
         return false;
      }

      public boolean func_149686_d(IBlockState state) {
         return false;
      }

      public EnumPushReaction func_149656_h(IBlockState state) {
         return EnumPushReaction.BLOCK;
      }

      public AxisAlignedBB func_185496_a(IBlockState state, IBlockAccess world, BlockPos pos) {
         return state.func_177229_b(SECTION) < 2 ? POST : field_185505_j;
      }

      public int func_149745_a(Random random) {
         return 0;
      }

      public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
         if ((Integer)state.func_177229_b(SECTION) < 2) {
            return false;
         } else {
            BlockPos base = pos.func_177979_c(3);
            IBlockState anchor = world.func_180495_p(base);
            return anchor.func_177230_c() == IndustrialOC.SIR
               && SatelliteRelay.hasMast(anchor)
               && SatelliteRelay.mastPart(anchor, 3) == state
               && world.func_175660_a(player, pos)
               && PatchLinks.clickExternal(world, base, anchor, player, hand, side, x, y, z);
         }
      }

      public void func_180663_b(World world, BlockPos pos, IBlockState state) {
         if (!world.field_72995_K) {
            int section = (Integer)state.func_177229_b(SECTION);
            int height = section < 2 ? section + 1 : 3;
            BlockPos base = pos.func_177979_c(height);
            IBlockState anchor = world.func_180495_p(base);
            if (anchor.func_177230_c() == IndustrialOC.SIR && SatelliteRelay.hasMast(anchor) && SatelliteRelay.mastPart(anchor, height) == state) {
               world.func_175655_b(base, true);
            }
         }
      }
   }

   static final class Part extends Block {
      private static final PropertyInteger INDEX = PropertyInteger.func_177719_a("part", 0, 15);

      Part() {
         super(Material.field_151573_f);
         this.setRegistryName("industrialoc", "satellite_relay_part");
         this.func_149711_c(3.0F);
      }

      protected BlockStateContainer func_180661_e() {
         return new BlockStateContainer(this, new IProperty[]{INDEX});
      }

      public int func_176201_c(IBlockState state) {
         return (Integer)state.func_177229_b(INDEX);
      }

      public IBlockState func_176203_a(int meta) {
         return this.func_176223_P().func_177226_a(INDEX, meta);
      }

      public EnumBlockRenderType func_149645_b(IBlockState state) {
         return EnumBlockRenderType.MODEL;
      }

      public boolean func_149662_c(IBlockState state) {
         return false;
      }

      public boolean func_149686_d(IBlockState state) {
         return false;
      }

      public EnumPushReaction func_149656_h(IBlockState state) {
         return EnumPushReaction.BLOCK;
      }

      public AxisAlignedBB func_185496_a(IBlockState state, IBlockAccess world, BlockPos pos) {
         return this.func_176201_c(state) < 8 ? new AxisAlignedBB(0.0, 0.0, 0.18, 1.0, 1.0, 0.82) : new AxisAlignedBB(0.18, 0.0, 0.0, 0.82, 1.0, 1.0);
      }

      public int func_149745_a(Random random) {
         return 0;
      }

      public void func_180663_b(World world, BlockPos pos, IBlockState state) {
         if (!world.field_72995_K) {
            int index = this.func_176201_c(state);
            BlockPos core = pos.func_177973_b(SatelliteRelay.partPos(BlockPos.field_177992_a, index));
            if (world.func_175667_e(core)) {
               IBlockState anchor = world.func_180495_p(core);
               if (anchor.func_177230_c() == IndustrialOC.SIR && !SatelliteRelay.hasMast(anchor) && SatelliteRelay.first(anchor) == index / 8 * 8) {
                  world.func_175655_b(core, true);
               }
            }
         }
      }
   }

   public static final class Port extends TileEntity {
   }
}
