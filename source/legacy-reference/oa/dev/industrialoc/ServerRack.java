package dev.industrialoc;

import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

public class ServerRack extends FacingHardwareBlock {
   static final PropertyBool TOP = PropertyBool.func_177716_a("top");
   static final Item ONE = module("chassis_1u");
   static final Item TWO = module("chassis_2u");
   static final Item FOUR = module("chassis_4u");
   static final Item SWITCH = module("ethernet_switch");
   static final Item PERIPHERAL = module("peripheral_cable").func_77625_d(64);
   static final Item VGA = module("vga_cable").func_77625_d(64);
   static final Item PATCH = module("patch_cable").func_77625_d(64);
   static final Item GENERAL = module("chassis_4u_general");
   static final int UNITS_PER_BLOCK = 16;
   static final int CAPACITY = 32;
   static final double UNIT_HEIGHT = 0.0625;

   static Item module(String id) {
      Item hardware = (Item)(id.startsWith("chassis_") ? new ServerRack.ChassisItem() : new Item());
      return ((Item)hardware.setRegistryName("industrialoc", id)).func_77655_b("industrialoc." + id).func_77625_d(1).func_77637_a(CreativeTabs.field_78028_d);
   }

   static double portY(int bay) {
      return (bay + 0.5) * 0.0625;
   }

   static int hitUnit(boolean top, float y) {
      return (top ? 16 : 0) + Math.min(15, Math.max(0, (int)(y * 16.0F)));
   }

   static int units(Item i) {
      if (SizedRack.fourUnit(i)) {
         return 4;
      } else if (Block.func_149634_a(i) instanceof DesktopCaseBlock) {
         return 16;
      } else {
         return i == FOUR || i == GENERAL ? 4 : (i == TWO ? 2 : (i != ONE && Wiring.module(i) != SWITCH ? 0 : 1));
      }
   }

   ServerRack() {
      this.func_180632_j(this.func_176223_P().func_177226_a(TOP, false));
      this.func_149711_c(3.0F);
      this.setRegistryName("industrialoc", "server_rack");
      this.func_149663_c("industrialoc.server_rack");
      this.func_149647_a(CreativeTabs.field_78028_d);
   }

   @Override
   protected BlockStateContainer func_180661_e() {
      return new BlockStateContainer(this, new IProperty[]{FACING, TOP});
   }

   @Override
   public int func_176201_c(IBlockState s) {
      return super.func_176201_c(s) | (s.func_177229_b(TOP) ? 4 : 0);
   }

   @Override
   public IBlockState func_176203_a(int m) {
      return super.func_176203_a(m & 3).func_177226_a(TOP, (m & 4) != 0);
   }

   public boolean func_176196_c(World w, BlockPos p) {
      return p.func_177956_o() < w.func_72800_K() - 1
         && super.func_176196_c(w, p)
         && w.func_180495_p(p.func_177984_a()).func_177230_c().func_176200_f(w, p.func_177984_a());
   }

   public void func_180633_a(World w, BlockPos p, IBlockState s, EntityLivingBase e, ItemStack i) {
      w.func_180501_a(p.func_177984_a(), s.func_177226_a(TOP, true), 3);
   }

   public boolean hasTileEntity(IBlockState s) {
      return true;
   }

   public TileEntity func_149915_a(World w, int m) {
      return (TileEntity)((m & 4) == 0 ? new RackTile() : new RackPowerTap());
   }

   public EnumBlockRenderType func_149645_b(IBlockState s) {
      return EnumBlockRenderType.MODEL;
   }

   public boolean func_149662_c(IBlockState s) {
      return false;
   }

   public boolean func_149686_d(IBlockState s) {
      return false;
   }

   public Item func_180660_a(IBlockState s, Random r, int f) {
      return s.func_177229_b(TOP) ? Items.field_190931_a : Item.func_150898_a(this);
   }

   public void func_180663_b(World w, BlockPos p, IBlockState s) {
      TileEntity te = w.func_175625_s(p);
      if (!w.field_72995_K && te instanceof RackTile) {
         ((RackTile)te).dropAll();
      }

      super.func_180663_b(w, p, s);
      BlockPos other = s.func_177229_b(TOP) ? p.func_177977_b() : p.func_177984_a();
      if (!w.field_72995_K && w.func_180495_p(other).func_177230_c() == this && w.func_180495_p(other).func_177229_b(TOP) != s.func_177229_b(TOP)) {
         w.func_175655_b(other, (Boolean)s.func_177229_b(TOP));
      }
   }

   public boolean func_180639_a(World w, BlockPos p, IBlockState s, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      if (hand != EnumHand.MAIN_HAND) {
         return false;
      } else if (w.field_72995_K) {
         return true;
      } else {
         boolean top = (Boolean)s.func_177229_b(TOP);
         if (!(w.func_175625_s(top ? p.func_177977_b() : p) instanceof RackTile rack)) {
            return false;
         } else {
            EnumFacing front = (EnumFacing)s.func_177229_b(FACING);
            int unit = hitUnit(top, y);
            double u = side == EnumFacing.NORTH ? 1.0F - x : (side == EnumFacing.SOUTH ? x : (side == EnumFacing.EAST ? 1.0F - z : z));
            if (side == front.func_176734_d() && player.func_70093_af()) {
               if (VgaCable.click(w, p, player, side, x, y, z)) {
                  return true;
               }

               if (!rack.portClick(player, unit, u, (top ? 1 : 0) + y)) {
                  PatchLinks.get(w).unplugAimed(player);
               }
            } else if ((!player.func_70093_af() || !PatchLinks.get(w).unplugAimed(player)) && side == front) {
               rack.frontClick(player, unit);
            }

            return true;
         }
      }
   }

   static void give(EntityPlayer p, ItemStack s) {
      if (!p.field_71071_by.func_70441_a(s)) {
         p.func_71019_a(s, false);
      }
   }

   static void say(EntityPlayer p, String s) {
      p.func_146105_b(new TextComponentString(s), true);
   }

   static final class ChassisItem extends Item {
      public NBTTagCompound getNBTShareTag(ItemStack stack) {
         NBTTagCompound src = stack.func_77978_p();
         if (src == null) {
            return null;
         } else {
            NBTTagCompound view = new NBTTagCompound();
            if (src.func_74764_b("display")) {
               view.func_74782_a("display", src.func_74781_a("display").func_74737_b());
            }

            if (src.func_74764_b("Chassis")) {
               view.func_74757_a("Populated", true);
            }

            return view;
         }
      }
   }
}
