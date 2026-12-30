package dev.powertransport.wire;

import java.math.BigInteger;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;

final class CapacitorBlock extends BlockContainer {
   static final IUnlistedProperty<Integer> PANEL_EDGES = new IUnlistedProperty<Integer>() {
      public String getName() {
         return "panel_edges";
      }

      public boolean isValid(Integer value) {
         return value != null;
      }

      public Class<Integer> getType() {
         return Integer.class;
      }

      public String valueToString(Integer value) {
         return value.toString();
      }
   };
   final int tier;

   CapacitorBlock() {
      this(0);
   }

   CapacitorBlock(int tier) {
      super(Material.field_151573_f);
      this.tier = tier;
      this.func_149711_c(3.0F);
      this.func_149752_b(12.0F);
   }

   public TileEntity func_149915_a(World world, int meta) {
      return new CapacitorTile(this.tier);
   }

   public EnumBlockRenderType func_149645_b(IBlockState state) {
      return EnumBlockRenderType.MODEL;
   }

   protected BlockStateContainer func_180661_e() {
      return new ExtendedBlockState(this, new IProperty[0], new IUnlistedProperty[]{PANEL_EDGES});
   }

   public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
      int edges = 0;

      for (EnumFacing face : EnumFacing.field_82609_l) {
         EnumFacing right = face.func_176740_k().func_176720_b() ? EnumFacing.EAST : face.func_176735_f();
         EnumFacing down = face.func_176740_k().func_176720_b() ? (face == EnumFacing.UP ? EnumFacing.SOUTH : EnumFacing.NORTH) : EnumFacing.DOWN;
         EnumFacing[] borders = new EnumFacing[]{right.func_176734_d(), right, down.func_176734_d(), down};

         for (int i = 0; i < borders.length; i++) {
            BlockPos neighbor = pos.func_177972_a(borders[i]);
            if (world.func_180495_p(neighbor).func_177230_c() != this || world.func_180495_p(neighbor.func_177972_a(face)).func_177230_c() == this) {
               edges |= 1 << face.func_176745_a() * 4 + i;
            }
         }
      }

      return ((IExtendedBlockState)state).withProperty(PANEL_EDGES, edges);
   }

   public void func_189540_a(IBlockState state, World world, BlockPos pos, Block changed, BlockPos source) {
      if (!world.field_72995_K) {
         TileEntity tile = world.func_175625_s(pos);
         if (tile instanceof CapacitorTile) {
            ((CapacitorTile)tile).invalidateGroup();
         }
      }
   }

   public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      if (!player.func_184586_b(hand).func_190926_b()) {
         return false;
      } else if (world.field_72995_K) {
         return true;
      } else {
         TileEntity tile = world.func_175625_s(pos);
         if (tile instanceof CapacitorTile) {
            CapacitorTile bank = (CapacitorTile)tile;
            bank.refreshGauge();
            player.openGui(SuperconductingWire.instance, 6, world, pos.func_177958_n(), pos.func_177956_o(), pos.func_177952_p());
         }

         return true;
      }
   }

   public void func_180633_a(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
      TileEntity tile = world.func_175625_s(pos);
      if (!world.field_72995_K && tile instanceof CapacitorTile) {
         CapacitorTile bank = (CapacitorTile)tile;
         bank.recordPlacement(placer.func_174811_aO().func_176734_d());
         if (stack.func_77942_o()) {
            NBTTagCompound tag = stack.func_77978_p();
            byte[] stored = tag.func_74770_j("StoredRFWords");
            bank.restoreCharge(stored.length == 0 ? BigInteger.valueOf(tag.func_74763_f("StoredRF")) : new BigInteger(stored));
         }
      }
   }

   public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
      if (willHarvest && !world.field_72995_K) {
         NonNullList<ItemStack> drops = NonNullList.func_191196_a();
         this.getDrops(drops, world, pos, state, 0);

         for (ItemStack drop : drops) {
            func_180635_a(world, pos, drop);
         }
      }

      return super.removedByPlayer(state, world, pos, player, false);
   }

   public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
      ItemStack drop = new ItemStack(this);
      TileEntity tile = world.func_175625_s(pos);
      if (tile instanceof CapacitorTile && ((CapacitorTile)tile).localCharge().signum() > 0) {
         NBTTagCompound tag = new NBTTagCompound();
         tag.func_74773_a("StoredRFWords", ((CapacitorTile)tile).localCharge().toByteArray());
         drop.func_77982_d(tag);
      }

      drops.add(drop);
   }
}
