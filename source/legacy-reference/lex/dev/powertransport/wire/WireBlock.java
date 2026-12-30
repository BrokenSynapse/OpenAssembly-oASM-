package dev.powertransport.wire;

import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockPane;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public final class WireBlock extends BlockContainer {
   WireBlock() {
      super(Material.field_151594_q);
      this.func_149711_c(0.15F);
   }

   static boolean hasSupport(World world, BlockPos pos, EnumFacing mount) {
      BlockPos support = pos.func_177972_a(mount);
      if (!world.func_175667_e(support)) {
         return false;
      } else if (world.isSideSolid(support, mount.func_176734_d())) {
         return true;
      } else {
         IBlockState state = world.func_180495_p(support);
         return state.func_177230_c() instanceof ItemTransfuserBlock
            ? true
            : state.func_185904_a() == Material.field_151592_s
                  && !(state.func_177230_c() instanceof BlockPane)
                  && field_185505_j.equals(state.func_185900_c(world, support))
               || ItemTransfuserBlock.isInventorySupport(world.func_175625_s(support), mount.func_176734_d());
      }
   }

   public TileEntity func_149915_a(World world, int meta) {
      return new WireTile();
   }

   public EnumBlockRenderType func_149645_b(IBlockState state) {
      return EnumBlockRenderType.INVISIBLE;
   }

   public boolean func_149662_c(IBlockState state) {
      return false;
   }

   public boolean func_149686_d(IBlockState state) {
      return false;
   }

   public AxisAlignedBB func_180646_a(IBlockState state, IBlockAccess world, BlockPos pos) {
      return field_185506_k;
   }

   public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing hitSide, float x, float y, float z) {
      ItemStack held = player.func_184586_b(hand);
      TileEntity tile = world.func_175625_s(pos);
      if (held.func_77973_b() == Items.field_151100_aR && tile instanceof WireTile) {
         WireTile wire = (WireTile)tile;
         EnumFacing mount = wire.closestFace(x, y, z);
         if (mount != null && wire.has(mount, 0)) {
            if (!world.field_72995_K) {
               wire.toggleTerminalDye(mount, 1 + EnumDyeColor.func_176766_a(held.func_77960_j()).func_176765_a());
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @Nullable
   public RayTraceResult func_180636_a(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
      TileEntity tile = world.func_175625_s(pos);
      if (!(tile instanceof WireTile)) {
         return null;
      } else {
         RayTraceResult closest = null;

         for (WireShape shape : WireShape.of((WireTile)tile)) {
            RayTraceResult hit = this.func_185503_a(pos, start, end, shape.bounds);
            if (hit != null && (closest == null || hit.field_72307_f.func_72436_e(start) < closest.field_72307_f.func_72436_e(start))) {
               hit.hitInfo = shape;
               closest = hit;
            }
         }

         return closest;
      }
   }

   public AxisAlignedBB func_180640_a(IBlockState state, World world, BlockPos pos) {
      TileEntity tile = world.func_175625_s(pos);
      if (!(tile instanceof WireTile)) {
         return super.func_180640_a(state, world, pos);
      } else {
         AxisAlignedBB bounds = null;

         for (WireShape part : WireShape.of((WireTile)tile)) {
            bounds = bounds == null ? part.bounds : bounds.func_111270_a(part.bounds);
         }

         return bounds == null ? super.func_180640_a(state, world, pos) : bounds.func_186670_a(pos);
      }
   }

   public void func_189540_a(IBlockState state, World world, BlockPos pos, Block block, BlockPos fromPos) {
      if (!world.field_72995_K) {
         TileEntity tile = world.func_175625_s(pos);
         if (tile instanceof WireTile) {
            WireTile wire = (WireTile)tile;

            for (EnumFacing face : EnumFacing.field_82609_l) {
               if (wire.mask(face) != 0 && world.func_175667_e(pos.func_177972_a(face)) && !hasSupport(world, pos, face)) {
                  int removed = wire.removeFace(face);

                  for (int channel = 0; channel < 17; channel++) {
                     if ((removed & 1 << channel) != 0) {
                        func_180635_a(world, pos, new ItemStack(SuperconductingWire.ITEM, 1, channel));
                     }
                  }
               }
            }

            if (wire.isEmpty()) {
               world.func_175698_g(pos);
            }
         }
      }
   }

   public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
      if (world.field_72995_K) {
         return false;
      } else {
         TileEntity tile = world.func_175625_s(pos);
         if (!(tile instanceof WireTile)) {
            return false;
         } else {
            double reach = player.func_110148_a(EntityPlayer.REACH_DISTANCE).func_111126_e() + 1.0;
            Vec3d eye = player.func_174824_e(1.0F);
            RayTraceResult hit = this.func_180636_a(state, world, pos, eye, eye.func_178787_e(player.func_70676_i(1.0F).func_186678_a(reach)));
            if (hit != null && hit.hitInfo instanceof WireShape) {
               WireShape shape = (WireShape)hit.hitInfo;
               WireTile wire = (WireTile)tile;
               if (!wire.remove(shape.mount, shape.strand)) {
                  return false;
               } else {
                  if (willHarvest && !player.field_71075_bZ.field_75098_d) {
                     func_180635_a(world, pos, new ItemStack(SuperconductingWire.ITEM, 1, shape.strand));
                  }

                  if (wire.isEmpty()) {
                     world.func_175698_g(pos);
                  }

                  return false;
               }
            } else {
               world.func_184138_a(pos, state, state, 3);
               return false;
            }
         }
      }
   }

   public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
      TileEntity tile = world.func_175625_s(pos);
      if (tile instanceof WireTile) {
         for (EnumFacing face : EnumFacing.field_82609_l) {
            for (int channel = 0; channel < 17; channel++) {
               if (((WireTile)tile).has(face, channel)) {
                  drops.add(new ItemStack(SuperconductingWire.ITEM, 1, channel));
               }
            }
         }
      }
   }
}
