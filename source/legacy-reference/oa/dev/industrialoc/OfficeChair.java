package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.EntityRegistry;

public final class OfficeChair extends FacingHardwareBlock {
   static final OfficeChair INSTANCE = new OfficeChair();

   private OfficeChair() {
      this.setRegistryName("industrialoc", "office_chair");
      this.func_149663_c("industrialoc.office_chair");
      this.func_149647_a(CreativeTabs.field_78028_d);
      this.func_149711_c(1.5F);
   }

   static void init() {
      EntityRegistry.registerModEntity(
         new ResourceLocation("industrialoc", "chair_seat"), OfficeChair.Seat.class, "chair_seat", 0, IndustrialOC.instance, 64, 20, false
      );
   }

   public boolean hasTileEntity(IBlockState var1) {
      return false;
   }

   public TileEntity func_149915_a(World var1, int var2) {
      return null;
   }

   public EnumBlockRenderType func_149645_b(IBlockState var1) {
      return EnumBlockRenderType.MODEL;
   }

   public boolean func_149662_c(IBlockState var1) {
      return false;
   }

   public boolean func_149686_d(IBlockState var1) {
      return false;
   }

   @Override
   public IBlockState func_180642_a(World var1, BlockPos var2, EnumFacing var3, float var4, float var5, float var6, int var7, EntityLivingBase var8) {
      return this.func_176223_P().func_177226_a(FACING, var8.func_174811_aO());
   }

   public AxisAlignedBB func_185496_a(IBlockState var1, IBlockAccess var2, BlockPos var3) {
      return new AxisAlignedBB(0.094, 0.0, 0.094, 0.906, 1.0, 0.906);
   }

   public AxisAlignedBB func_180646_a(IBlockState var1, IBlockAccess var2, BlockPos var3) {
      return new AxisAlignedBB(0.13, 0.0, 0.16, 0.87, 0.415625, 0.84);
   }

   static double eye(World var0, BlockPos var1, EnumFacing var2) {
      BlockPos var3 = var1.func_177984_a();

      for (int var4 = 0; var4 < 3; var4++) {
         var3 = var3.func_177972_a(var2);
         if (!var0.func_175667_e(var3)) {
            break;
         }

         IBlockState var5 = var0.func_180495_p(var3);
         Block var6 = var5.func_177230_c();
         if (var6 == IndustrialOC.MONITOR) {
            return 1.0 + Desk.screenHeight(false);
         }

         if (var6 == IndustrialOC.CRT || var5.func_185913_b()) {
            break;
         }
      }

      return 1.0 + Desk.screenHeight(true);
   }

   public boolean func_180639_a(
      World var1, BlockPos var2, IBlockState var3, EntityPlayer var4, EnumHand var5, EnumFacing var6, float var7, float var8, float var9
   ) {
      if (var5 == EnumHand.MAIN_HAND && !var4.func_70093_af()) {
         if (!var1.field_72995_K && !var4.func_184218_aH()) {
            int var10 = var2.func_177958_n();
            int var11 = var2.func_177956_o();
            int var12 = var2.func_177952_p();
            AxisAlignedBB var13 = new AxisAlignedBB(var10 + 0.2, var11 + 1, var12 + 0.2, var10 + 0.8, var11 + 1.65, var12 + 0.8);
            if (!var1.func_184144_a(var4, var13).isEmpty()) {
               return true;
            } else {
               for (OfficeChair.Seat var15 : var1.func_72872_a(OfficeChair.Seat.class, new AxisAlignedBB(var10, var11, var12, var10 + 1, var11 + 1, var12 + 1))) {
                  if (var15.func_70089_S() && var15.func_184207_aI()) {
                     return true;
                  }

                  var15.func_70106_y();
               }

               OfficeChair.Seat var16 = new OfficeChair.Seat(var1);
               var16.func_70107_b(var10 + 0.5, var11 + eye(var1, var2, (EnumFacing)var3.func_177229_b(FACING)) - 1.62 + 0.35, var12 + 0.5);
               if (var1.func_72838_d(var16) && !var4.func_184220_m(var16)) {
                  var16.func_70106_y();
               }

               return true;
            }
         } else {
            return true;
         }
      } else {
         return false;
      }
   }

   public static final class Seat extends Entity {
      public Seat(World var1) {
         super(var1);
         this.func_70105_a(0.01F, 0.01F);
         this.func_82142_c(true);
      }

      protected void func_70088_a() {
      }

      protected void func_70037_a(NBTTagCompound var1) {
      }

      protected void func_70014_b(NBTTagCompound var1) {
      }

      public boolean func_70039_c(NBTTagCompound var1) {
         return false;
      }

      public boolean func_70112_a(double var1) {
         return false;
      }

      public double func_70042_X() {
         return 0.0;
      }

      private BlockPos chair() {
         return new BlockPos((int)Math.floor(this.field_70165_t), (int)Math.floor(this.field_70163_u), (int)Math.floor(this.field_70161_v));
      }

      protected void func_184200_o(Entity var1) {
         super.func_184200_o(var1);
         IBlockState var2 = this.field_70170_p.func_180495_p(this.chair());
         if (var2.func_177230_c() == OfficeChair.INSTANCE) {
            EnumFacing var3 = (EnumFacing)var2.func_177229_b(FacingHardwareBlock.FACING);

            var1.field_70177_z = var1.field_70126_B = switch (var3) {
               case NORTH -> 180.0F;
               case WEST -> 90.0F;
               case EAST -> -90.0F;
               default -> 0.0F;
            };
            var1.field_70125_A = var1.field_70127_C = 0.0F;
         }
      }

      public void func_70071_h_() {
         if (!this.field_70170_p.field_72995_K) {
            BlockPos var1 = this.chair();
            if (!this.func_184207_aI()
               || !this.field_70170_p.func_175667_e(var1)
               || this.field_70170_p.func_180495_p(var1).func_177230_c() != OfficeChair.INSTANCE) {
               this.func_184226_ay();
               this.func_70106_y();
            }
         }
      }
   }
}
