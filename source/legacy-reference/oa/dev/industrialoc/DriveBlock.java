package dev.industrialoc;

import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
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

class DriveBlock extends FacingHardwareBlock {
   static final PropertyBool HIGH = PropertyBool.func_177716_a("raised");

   DriveBlock() {
      this.func_180632_j(DriveStack.decode(this.func_176223_P().func_177226_a(HIGH, false), 0));
   }

   @Override
   protected BlockStateContainer func_180661_e() {
      return DriveStack.states(this);
   }

   @Override
   public int func_176201_c(IBlockState s) {
      return DriveStack.encode(super.func_176201_c(s) | (s.func_177229_b(HIGH) ? 4 : 0), s);
   }

   @Override
   public IBlockState func_176203_a(int m) {
      return DriveStack.decode(super.func_176203_a(m & 3).func_177226_a(HIGH, (m & 4) != 0), m);
   }

   @Override
   public IBlockState func_180642_a(World w, BlockPos p, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase actor) {
      return super.func_180642_a(w, p, side, x, y, z, meta, actor)
         .func_177226_a(HIGH, side == EnumFacing.DOWN || side.func_176740_k().func_176722_c() && y > 0.5);
   }

   public AxisAlignedBB func_185496_a(IBlockState s, IBlockAccess w, BlockPos p) {
      double inset = this == IndustrialOC.FLOPPY ? 0.359375 : 0.3359375;
      return DriveStack.bounds(new AxisAlignedBB(inset, 0.0, inset, 1.0 - inset, this == IndustrialOC.STACK ? 0.1875 : 0.09375, 1.0 - inset), s);
   }

   public boolean func_149686_d(IBlockState s) {
      return false;
   }

   public boolean func_149662_c(IBlockState s) {
      return false;
   }

   public EnumBlockRenderType func_149645_b(IBlockState s) {
      return EnumBlockRenderType.MODEL;
   }

   public TileEntity func_149915_a(World w, int m) {
      return (TileEntity)(this == IndustrialOC.STACK
         ? OcPlatform.stack()
         : (this == IndustrialOC.FLOPPY ? OcPlatform.floppy() : (IndustrialOC.HAS_OC ? OcPlatform.optical() : new NativeTray())));
   }

   public boolean func_180639_a(World w, BlockPos p, IBlockState s, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      Block held = WideDrive.held(Block.func_149634_a(player.func_184586_b(hand).func_77973_b()), this);
      if (held instanceof DriveBlock) {
         if (this != IndustrialOC.STACK && IndustrialOC.STACK != null && held != this && side == EnumFacing.UP) {
            if (!w.field_72995_K && player.func_175151_a(p, side, player.func_184586_b(hand))) {
               TileEntity old = w.func_175625_s(p);
               if (!(old instanceof DiscMenu.Tray)) {
                  return false;
               }

               NBTTagCompound data = old.func_189515_b(new NBTTagCompound());
               if (!w.func_180501_a(
                  p,
                  DriveStack.copy(
                     IndustrialOC.STACK
                        .func_176223_P()
                        .func_177226_a(FACING, (EnumFacing)s.func_177229_b(FACING))
                        .func_177226_a(HIGH, this == IndustrialOC.FLOPPY),
                     s
                  ),
                  3
               )) {
                  return false;
               }

               PairedDrive pair = (PairedDrive)w.func_175625_s(p);
               if (this == IndustrialOC.FLOPPY) {
                  pair.func_145839_a(data);
               } else {
                  pair.restoreOptical(data);
               }

               pair.func_70296_d();
               if (!player.field_71075_bZ.field_75098_d) {
                  player.func_184586_b(hand).func_190918_g(1);
               }
            }

            return true;
         } else {
            return false;
         }
      } else if (this == IndustrialOC.STACK && y < 0.09375 + DriveStack.lift(s) == (Boolean)s.func_177229_b(HIGH)) {
         if (!w.field_72995_K) {
            player.openGui(IndustrialOC.instance, 22, w, p.func_177958_n(), p.func_177956_o(), p.func_177952_p());
         }

         return true;
      } else {
         if (!w.field_72995_K) {
            player.openGui(IndustrialOC.instance, 21, w, p.func_177958_n(), p.func_177956_o(), p.func_177952_p());
         }

         return true;
      }
   }

   public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
      DriveStack.drops(drops, state);
      if (this == IndustrialOC.STACK) {
         drops.add(new ItemStack(IndustrialOC.CDROM));
         drops.add(new ItemStack(IndustrialOC.FLOPPY));
      } else {
         super.getDrops(drops, world, pos, state, fortune);
      }
   }

   public void func_180663_b(World w, BlockPos p, IBlockState s) {
      DriveStack.broken(w, p, s);
      TileEntity t = w.func_175625_s(p);
      if (!w.field_72995_K && w.func_180495_p(p).func_177230_c() != IndustrialOC.STACK && t instanceof DiscMenu.Tray tray) {
         ItemStack media = tray.medium();
         if (!media.func_190926_b()) {
            tray.medium(ItemStack.field_190927_a);
            InventoryHelper.func_180173_a(w, p.func_177958_n(), p.func_177956_o(), p.func_177952_p(), media);
         }
      }

      if (!w.field_72995_K && this == IndustrialOC.STACK && t instanceof PairedDrive pair) {
         ItemStack disk = pair.floppy.medium();
         if (!disk.func_190926_b()) {
            pair.floppy.medium(ItemStack.field_190927_a);
            InventoryHelper.func_180173_a(w, p.func_177958_n(), p.func_177956_o(), p.func_177952_p(), disk);
         }
      }

      super.func_180663_b(w, p, s);
   }

   public RayTraceResult func_180636_a(IBlockState var1, World var2, BlockPos var3, Vec3d var4, Vec3d var5) {
      return DesktopHit.trace(var1, var2, var3, var4, var5);
   }

   public void func_185477_a(IBlockState var1, World var2, BlockPos var3, AxisAlignedBB var4, List var5, Entity var6, boolean var7) {
      DesktopHit.collisions(var1, var2, var3, var4, var5);
   }

   public boolean func_189539_a(IBlockState var1, World var2, BlockPos var3, int var4, int var5) {
      if (var4 == TrayMotion.EVENT) {
         TrayMotion.receive(var2, var3, var5);
         return true;
      } else {
         return super.func_189539_a(var1, var2, var3, var4, var5);
      }
   }
}
