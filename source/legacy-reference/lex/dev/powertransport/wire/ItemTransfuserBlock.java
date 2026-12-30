package dev.powertransport.wire;

import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumFacing.Axis;
import net.minecraft.util.EnumFacing.AxisDirection;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

final class ItemTransfuserBlock extends BlockContainer {
   private static final String PAIR = "SuperconductingWireTransfuser";
   static final PropertyDirection MOUNT = PropertyDirection.func_177714_a("mount");
   static final PropertyBool DUAL = PropertyBool.func_177716_a("dual");

   ItemTransfuserBlock() {
      super(Material.field_151573_f);
      this.func_149711_c(1.5F);
      this.func_180632_j(this.field_176227_L.func_177621_b().func_177226_a(MOUNT, EnumFacing.DOWN).func_177226_a(DUAL, false));
   }

   public TileEntity func_149915_a(World world, int meta) {
      return new ItemTransfuserTile();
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

   protected BlockStateContainer func_180661_e() {
      return new BlockStateContainer(this, new IProperty[]{MOUNT, DUAL});
   }

   public IBlockState func_176203_a(int meta) {
      return this.func_176223_P().func_177226_a(MOUNT, EnumFacing.func_82600_a(meta & 7)).func_177226_a(DUAL, (meta & 8) != 0);
   }

   public int func_176201_c(IBlockState state) {
      return ((EnumFacing)state.func_177229_b(MOUNT)).func_176745_a() | (state.func_177229_b(DUAL) ? 8 : 0);
   }

   ItemBlock itemBlock() {
      return new ItemBlock(this) {
         public EnumActionResult func_180614_a(EntityPlayer player, World world, BlockPos support, EnumHand hand, EnumFacing side, float x, float y, float z) {
            BlockPos pos = support.func_177972_a(side);
            IBlockState state = world.func_180495_p(pos);
            EnumFacing mount = side.func_176734_d();
            ItemStack stack = player.func_184586_b(hand);
            if (state.func_177230_c() == ItemTransfuserBlock.this
               && !(Boolean)state.func_177229_b(ItemTransfuserBlock.DUAL)
               && state.func_177229_b(ItemTransfuserBlock.MOUNT) == side
               && ItemTransfuserBlock.this.hasSupport(world, pos, mount)
               && player.func_175151_a(pos, side, stack)
               && world.func_175625_s(pos) instanceof ItemTransfuserTile) {
               if (!world.field_72995_K) {
                  ((ItemTransfuserTile)world.func_175625_s(pos)).addOpposite();
                  world.func_180501_a(pos, state.func_177226_a(ItemTransfuserBlock.DUAL, true), 3);
                  if (!player.field_71075_bZ.field_75098_d) {
                     stack.func_190918_g(1);
                  }
               }

               return EnumActionResult.SUCCESS;
            } else {
               return super.func_180614_a(player, world, support, hand, side, x, y, z);
            }
         }
      };
   }

   public IBlockState func_180642_a(World world, BlockPos pos, EnumFacing facing, float x, float y, float z, int meta, EntityLivingBase placer) {
      return this.func_176223_P().func_177226_a(MOUNT, facing.func_176734_d());
   }

   public boolean func_176198_a(World world, BlockPos pos, EnumFacing side) {
      return this.hasSupport(world, pos, side.func_176734_d()) && super.func_176198_a(world, pos, side);
   }

   private boolean hasSupport(World world, BlockPos pos, EnumFacing mount) {
      BlockPos support = pos.func_177972_a(mount);
      if (!world.func_175667_e(support)) {
         return false;
      } else {
         EnumFacing face = mount.func_176734_d();
         return world.isSideSolid(support, face) ? true : isInventorySupport(world.func_175625_s(support), face);
      }
   }

   static boolean isInventorySupport(TileEntity tile, EnumFacing face) {
      return tile instanceof IInventory
         || tile != null && !(tile instanceof ItemTransfuserTile) && tile.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, face);
   }

   public void func_189540_a(IBlockState state, World world, BlockPos pos, Block block, BlockPos fromPos) {
      EnumFacing mount = (EnumFacing)state.func_177229_b(MOUNT);
      if (!world.field_72995_K) {
         if (world.func_175667_e(pos.func_177972_a(mount)) && !this.hasSupport(world, pos, mount)) {
            this.removePort(world, pos, state, mount, true);
         } else if ((Boolean)state.func_177229_b(DUAL)
            && world.func_175667_e(pos.func_177972_a(mount.func_176734_d()))
            && !this.hasSupport(world, pos, mount.func_176734_d())) {
            this.removePort(world, pos, state, mount.func_176734_d(), true);
         }
      }
   }

   public AxisAlignedBB func_185496_a(IBlockState state, IBlockAccess world, BlockPos pos) {
      return this.bounds((EnumFacing)state.func_177229_b(MOUNT));
   }

   private AxisAlignedBB bounds(EnumFacing mount) {
      double low = mount.func_176743_c() == AxisDirection.POSITIVE ? 0.625 : 0.0;
      double high = low + 0.375;
      switch (mount.func_176740_k()) {
         case X:
            return new AxisAlignedBB(low, 0.25, 0.25, high, 0.75, 0.75);
         case Y:
            return new AxisAlignedBB(0.25, low, 0.25, 0.75, high, 0.75);
         default:
            return new AxisAlignedBB(0.25, 0.25, low, 0.75, 0.75, high);
      }
   }

   public void func_185477_a(
      IBlockState state, World world, BlockPos pos, AxisAlignedBB entityBox, List<AxisAlignedBB> boxes, Entity entity, boolean actualState
   ) {
      EnumFacing mount = (EnumFacing)state.func_177229_b(MOUNT);
      func_185492_a(pos, entityBox, boxes, this.bounds(mount));
      if ((Boolean)state.func_177229_b(DUAL)) {
         func_185492_a(pos, entityBox, boxes, this.bounds(mount.func_176734_d()));
      }
   }

   public RayTraceResult func_180636_a(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
      EnumFacing mount = (EnumFacing)state.func_177229_b(MOUNT);
      RayTraceResult hit = this.func_185503_a(pos, start, end, this.bounds(mount));
      if (hit != null) {
         hit.hitInfo = mount;
      }

      if (!(Boolean)state.func_177229_b(DUAL)) {
         return hit;
      } else {
         RayTraceResult other = this.func_185503_a(pos, start, end, this.bounds(mount.func_176734_d()));
         if (other == null || hit != null && !(other.field_72307_f.func_72436_e(start) < hit.field_72307_f.func_72436_e(start))) {
            return hit;
         } else {
            other.hitInfo = mount.func_176734_d();
            return other;
         }
      }
   }

   public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      ItemStack held = player.func_184586_b(hand);
      if (!held.func_190926_b()) {
         return false;
      } else if (world.field_72995_K) {
         return true;
      } else {
         TileEntity tile = world.func_175625_s(pos);
         if (!(tile instanceof ItemTransfuserTile)) {
            return true;
         } else {
            EnumFacing mount = (EnumFacing)state.func_177229_b(MOUNT);
            float coordinate = mount.func_176740_k() == Axis.X ? x : (mount.func_176740_k() == Axis.Y ? y : z);
            if ((Boolean)state.func_177229_b(DUAL) && coordinate > 0.5 != (mount.func_176743_c() == AxisDirection.POSITIVE)) {
               mount = mount.func_176734_d();
            }

            ItemTransfuserTile transfuser = ((ItemTransfuserTile)tile).port(mount);
            if (transfuser == null) {
               return true;
            } else {
               NBTTagCompound data = player.getEntityData();
               if (!player.func_70093_af()) {
                  player.openGui(SuperconductingWire.instance, mount.func_176745_a(), world, pos.func_177958_n(), pos.func_177956_o(), pos.func_177952_p());
               } else if (side != mount.func_176734_d()) {
                  player.func_146105_b(new TextComponentString(transfuser.status()), true);
               } else if (!data.func_74764_b("SuperconductingWireTransfuser")) {
                  selectIntake(player, transfuser);
               } else {
                  selectOutput(player, transfuser);
               }

               return true;
            }
         }
      }
   }

   static void selectIntake(EntityPlayer player, ItemTransfuserTile port) {
      port.setDestination(null);
      port.selectIntake();
      NBTTagCompound pending = new NBTTagCompound();
      pending.func_74772_a("Pos", port.func_174877_v().func_177986_g());
      pending.func_74768_a("Dim", player.field_71093_bK);
      pending.func_74774_a("Mount", (byte)port.mountedFace().func_176745_a());
      player.getEntityData().func_74782_a("SuperconductingWireTransfuser", pending);
      player.func_146105_b(new TextComponentString("Intake selected. Open the other port and choose Output."), true);
   }

   static void selectOutput(EntityPlayer player, ItemTransfuserTile port) {
      NBTTagCompound data = player.getEntityData();
      NBTTagCompound pending = data.func_74775_l("SuperconductingWireTransfuser");
      boolean selected = data.func_74764_b("SuperconductingWireTransfuser");
      data.func_82580_o("SuperconductingWireTransfuser");
      port.setDestination(null);
      BlockPos senderPos = BlockPos.func_177969_a(pending.func_74763_f("Pos"));
      TileEntity host = selected && pending.func_74762_e("Dim") == player.field_71093_bK && player.field_70170_p.func_175667_e(senderPos)
         ? player.field_70170_p.func_175625_s(senderPos)
         : null;
      ItemTransfuserTile intake = host instanceof ItemTransfuserTile
         ? ((ItemTransfuserTile)host).port(EnumFacing.func_82600_a(pending.func_74771_c("Mount")))
         : null;
      if (intake != null && intake != port && intake.sending()) {
         intake.setDestination(port);
         player.func_146105_b(new TextComponentString("Intake linked to this output."), true);
      } else {
         player.func_146105_b(new TextComponentString("Output selected. Select an intake first to link the two."), true);
      }
   }

   public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
      if (!(Boolean)state.func_177229_b(DUAL)) {
         return super.removedByPlayer(state, world, pos, player, willHarvest);
      } else if (world.field_72995_K) {
         return false;
      } else {
         Vec3d eye = player.func_174824_e(1.0F);
         double reach = player.func_110148_a(EntityPlayer.REACH_DISTANCE).func_111126_e() + 1.0;
         RayTraceResult hit = this.func_180636_a(state, world, pos, eye, eye.func_178787_e(player.func_70676_i(1.0F).func_186678_a(reach)));
         if (hit != null && hit.hitInfo instanceof EnumFacing) {
            this.removePort(world, pos, state, (EnumFacing)hit.hitInfo, willHarvest && !player.field_71075_bZ.field_75098_d);
         }

         return false;
      }
   }

   private void removePort(World world, BlockPos pos, IBlockState state, EnumFacing mount, boolean drop) {
      if (drop) {
         this.func_176226_b(world, pos, state, 0);
      }

      TileEntity tile = world.func_175625_s(pos);
      if ((Boolean)state.func_177229_b(DUAL) && tile instanceof ItemTransfuserTile) {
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

         world.func_180501_a(pos, state.func_177226_a(MOUNT, mount.func_176734_d()).func_177226_a(DUAL, false), 3);
      } else {
         world.func_175698_g(pos);
      }
   }

   public void func_180663_b(World world, BlockPos pos, IBlockState state) {
      TileEntity tile = world.func_175625_s(pos);
      if (!world.field_72995_K && tile instanceof ItemTransfuserTile) {
         ItemTransfuserTile host = (ItemTransfuserTile)tile;
         this.dropContents(world, pos, host);
         if (host.opposite() != null) {
            this.dropContents(world, pos, host.opposite());
         }
      }

      super.func_180663_b(world, pos, state);
   }

   private void dropContents(World world, BlockPos pos, ItemTransfuserTile tile) {
      IItemHandler items = tile.buffer();

      for (int slot = 0; slot < items.getSlots(); slot++) {
         ItemStack stack = items.extractItem(slot, Integer.MAX_VALUE, false);
         if (!stack.func_190926_b()) {
            func_180635_a(world, pos, stack);
         }
      }
   }
}
