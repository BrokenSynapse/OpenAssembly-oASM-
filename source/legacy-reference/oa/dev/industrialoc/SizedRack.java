package dev.industrialoc;

import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public final class SizedRack extends ServerRack {
   static final int BASE_U = 2;
   static final double INLET_Y = 0.0625;
   static final PropertyInteger SIZE = PropertyInteger.func_177719_a("size", 0, 2);
   static final ThreadLocal<Integer> placing = new ThreadLocal<>();
   static final Item[] items = new Item[3];
   private static Item vault;
   private static Item compute;

   static boolean occupiedBase(RackTile var0) {
      return var0.at(0) != null || var0.at(1) != null;
   }

   static double inletX(RackTile var0) {
      return occupiedBase(var0) ? 0.047 : 0.807;
   }

   static boolean reserved(RackTile var0, EntityPlayer var1, int var2) {
      if (var2 < 2 && var0.at(var2) == null && (var0.overflow.isEmpty() || !var1.func_70093_af() || !var1.func_184614_ca().func_190926_b())) {
         World var3 = var0.func_145831_w();
         if (var3 != null && var3.func_180495_p(var0.func_174877_v()).func_177230_c() instanceof SizedRack) {
            ServerRack.say(var1, "2U power base | " + var0.stored + " RF | " + (units(var0) - 2) + "U for equipment");
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   static void updateLamp(RackTile var0) {
      World var1 = var0.func_145831_w();
      if (var1 != null && !var1.field_72995_K && var0.baseLive != var0.stored > 0) {
         if (var1.func_180495_p(var0.func_174877_v()).func_177230_c() instanceof SizedRack) {
            var0.baseLive = var0.stored > 0;
            var0.changed();
         }
      }
   }

   SizedRack() {
      this.func_149647_a(null);
   }

   @Override
   protected BlockStateContainer func_180661_e() {
      return new BlockStateContainer(this, new IProperty[]{FACING, TOP, SIZE});
   }

   @Override
   public int func_176201_c(IBlockState var1) {
      int var2 = (Integer)var1.func_177229_b(SIZE);
      return var2 == 0 ? super.func_176201_c(var1) : super.func_176201_c(var1) & 3 | (var2 == 1 ? 8 : 12);
   }

   @Override
   public IBlockState func_176203_a(int var1) {
      return super.func_176203_a(var1 < 8 ? var1 : var1 & 3).func_177226_a(SIZE, var1 < 8 ? 0 : (var1 < 12 ? 1 : 2));
   }

   @Override
   public boolean func_176196_c(World var1, BlockPos var2) {
      Integer var3 = placing.get();
      return var3 != null && var3 != 0 ? var1.func_180495_p(var2).func_177230_c().func_176200_f(var1, var2) : super.func_176196_c(var1, var2);
   }

   @Override
   public IBlockState func_180642_a(World var1, BlockPos var2, EnumFacing var3, float var4, float var5, float var6, int var7, EntityLivingBase var8) {
      Integer var9 = placing.get();
      return super.func_180642_a(var1, var2, var3, var4, var5, var6, var7, var8).func_177226_a(SIZE, var9 == null ? 0 : var9);
   }

   @Override
   public void func_180633_a(World var1, BlockPos var2, IBlockState var3, EntityLivingBase var4, ItemStack var5) {
      if ((Integer)var3.func_177229_b(SIZE) == 0) {
         super.func_180633_a(var1, var2, var3, var4, var5);
      }
   }

   @Override
   public TileEntity func_149915_a(World var1, int var2) {
      return super.func_149915_a(var1, var2 < 8 ? var2 : 0);
   }

   public AxisAlignedBB func_185496_a(IBlockState var1, IBlockAccess var2, BlockPos var3) {
      return new AxisAlignedBB(0.0, 0.0, 0.0, 1.0, var1.func_177229_b(SIZE) == 2 ? 0.5 : 1.0, 1.0);
   }

   @Override
   public Item func_180660_a(IBlockState var1, Random var2, int var3) {
      return var1.func_177229_b(TOP) ? super.func_180660_a(var1, var2, var3) : items[var1.func_177229_b(SIZE)];
   }

   public ItemStack func_185473_a(World var1, BlockPos var2, IBlockState var3) {
      return new ItemStack(items[var3.func_177229_b(SIZE)]);
   }

   static int units(RackTile var0) {
      World var1 = var0.func_145831_w();
      if (var1 == null) {
         return 32;
      } else {
         IBlockState var2 = var1.func_180495_p(var0.func_174877_v());
         return var2.func_177230_c() instanceof SizedRack ? 32 >> (Integer)var2.func_177229_b(SIZE) : 32;
      }
   }

   static boolean fourUnit(Item var0) {
      return var0 != null && (var0 == vault || var0 == compute);
   }

   static void register(Map<String, Item> var0) {
      var0.put("chassis_4u_compute", compute = ServerRack.module("chassis_4u_compute"));
      var0.put("chassis_4u_storage", vault = ServerRack.module("chassis_4u_storage"));
      ItemBlock var1 = new ItemBlock(DeskAudio.DAC);
      var1.setRegistryName(DeskAudio.DAC.getRegistryName());
      var0.put("trs_box", var1);

      for (int var2 = 0; var2 < 3; var2++) {
         String var3 = (32 >> var2) + "u_server_rack";
         SizedRack.Kit var4 = new SizedRack.Kit(var2);
         var4.setRegistryName("industrialoc", var3);
         var4.func_77637_a(CreativeTabs.field_78028_d);
         var4.func_77625_d(1);
         var0.put(var3, items[var2] = var4);
      }
   }

   @Override
   public boolean func_180639_a(
      World var1, BlockPos var2, IBlockState var3, EntityPlayer var4, EnumHand var5, EnumFacing var6, float var7, float var8, float var9
   ) {
      if (var4.func_184614_ca().func_77973_b() instanceof SizedRack.Kit var10) {
         if (var6 == EnumFacing.UP && var10.index == 2 && (Integer)var3.func_177229_b(SIZE) == 2) {
            if (!var1.field_72995_K
               && var1.func_175660_a(var4, var2)
               && var1.func_180501_a(var2, var3.func_177226_a(SIZE, 1), 3)
               && !var4.field_71075_bZ.field_75098_d) {
               var4.func_184614_ca().func_190918_g(1);
            }

            return true;
         } else {
            return false;
         }
      } else {
         return super.func_180639_a(var1, var2, var3, var4, var5, var6, var7, var8, var9);
      }
   }

   static final class Kit extends Item {
      final int index;
      final ItemBlock placer = new ItemBlock(IndustrialOC.RACK);

      Kit(int var1) {
         this.index = var1;
      }

      public String func_77653_i(ItemStack var1) {
         return (32 >> this.index) + "U Server Rack";
      }

      public void func_77624_a(ItemStack var1, World var2, List<String> var3, ITooltipFlag var4) {
         var3.add((32 >> this.index) - 2 + "U equipment / 2U power base");
         var3.add("IEC inlet at the bottom rear. Stacked racks share power.");
      }

      public EnumActionResult func_180614_a(EntityPlayer var1, World var2, BlockPos var3, EnumHand var4, EnumFacing var5, float var6, float var7, float var8) {
         SizedRack.placing.set(this.index);

         EnumActionResult var9;
         try {
            var9 = this.placer.func_180614_a(var1, var2, var3, var4, var5, var6, var7, var8);
         } finally {
            SizedRack.placing.remove();
         }

         return var9;
      }
   }
}
