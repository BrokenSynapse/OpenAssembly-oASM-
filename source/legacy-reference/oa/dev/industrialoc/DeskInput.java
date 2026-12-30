package dev.industrialoc;

import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;

final class DeskInput extends FacingHardwareBlock {
   static final DeskInput KEYS = new DeskInput(0, "model_f");
   static final DeskInput MOUSE = new DeskInput(1, "boom_mouse");
   static final List<DeskInput> ITEMS = List.of(KEYS, MOUSE);
   static final int KEY = 16;
   static final int LEFT = 32;
   static final int RIGHT = 64;
   static final int DEVICE = -11;
   static final int BUILTIN = -12;
   final int port;

   DeskInput(int var1, String var2) {
      this.port = var1;
      this.setRegistryName("industrialoc", var2);
      this.func_149663_c("industrialoc." + var2);
      this.func_149647_a(CreativeTabs.field_78028_d);
      this.func_149711_c(1.0F);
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

   static double u(int var0, int var1) {
      return var1 == 0 ? 0.0 : ((var0 & 32) != 0 ? 0.40375 : -0.40375);
   }

   static double half(int var0) {
      return (var0 == 0 ? 5.08 : 1.18) / 16.0;
   }

   static double depth(int var0) {
      return (var0 == 0 ? 1.97 : 1.9) / 16.0;
   }

   static double high(int var0) {
      return (var0 == 0 ? 0.9 : 1.07) / 16.0;
   }

   public AxisAlignedBB func_185496_a(IBlockState var1, IBlockAccess var2, BlockPos var3) {
      double var4 = half(this.port);
      double var6 = depth(this.port);
      if (((EnumFacing)var1.func_177229_b(FACING)).func_82601_c() != 0) {
         double var8 = var4;
         var4 = var6;
         var6 = var8;
      }

      return new AxisAlignedBB(0.5 - var4, 0.0, 0.5 - var6, 0.5 + var4, high(this.port), 0.5 + var6);
   }

   public void func_180663_b(World var1, BlockPos var2, IBlockState var3) {
      Wiring.cleanup(var1, var2);
      super.func_180663_b(var1, var2, var3);
   }

   public void func_180633_a(World var1, BlockPos var2, IBlockState var3, EntityLivingBase var4, ItemStack var5) {
      if (!var1.field_72995_K && var4 instanceof EntityPlayer var6) {
         prompt(var6, var2, this.port, var3);
      }
   }

   static boolean present(int var0, int var1) {
      return (var0 & (var1 == 0 ? 16 : 96)) != 0;
   }

   static boolean present(World var0, PatchLinks.End var1) {
      if (var1.port >= 0 && var1.port <= 1 && var0.func_175667_e(var1.pos)) {
         Block var2 = var0.func_180495_p(var1.pos).func_177230_c();
         return var2 == ITEMS.get(var1.port) || var2 == IndustrialOC.CRT && present(CrtDesk.pair(var0, var1.pos), var1.port);
      } else {
         return false;
      }
   }

   static void align(PatchLinks.End var0, IBlockState var1, World var2) {
      boolean var3 = var1.func_177230_c() == IndustrialOC.CRT;
      EnumFacing var4 = ((EnumFacing)var1.func_177229_b(FACING)).func_176734_d();
      int var5 = var0.port;
      double var6 = var3 ? u(CrtDesk.pair(var2, var0.pos), var5) : 0.0;
      double var8 = var6 + (var5 == 0 ? 0.24875 : 0.0);
      double var10 = (var3 ? -0.361875 : 0.0) + depth(var5);
      double var12 = (var5 == 0 ? 0.41 : 0.36) / 16.0;
      if (var0.bay == -12) {
         var8 = var5 == 0 ? -0.1 : -0.045;
         var12 = 0.735;
         var10 = 0.51;
      }

      var0.point = new Vec3d(
         var0.pos.func_177958_n() + 0.5 + var8 * var4.func_82599_e() + var10 * var4.func_82601_c(),
         var0.pos.func_177956_o() + var12,
         var0.pos.func_177952_p() + 0.5 - var8 * var4.func_82601_c() + var10 * var4.func_82599_e()
      );
   }

   static int hit(Vec3d var0, BlockPos var1, EnumFacing var2, int var3) {
      double var4 = CrtDesk.lateral(var0, var1, var2);
      double var6 = (var0.field_72450_a - var1.func_177958_n() - 0.5) * var2.func_82601_c()
         + (var0.field_72449_c - var1.func_177952_p() - 0.5) * var2.func_82599_e();

      for (int var8 = 0; var8 < 2; var8++) {
         if (present(var3, var8)
            && Math.abs(var4 - u(var3, var8)) <= half(var8) + 0.001
            && Math.abs(var6 - -0.361875) <= depth(var8) + 0.001
            && var0.field_72448_b - var1.func_177956_o() <= high(var8) + 0.001) {
            return var8;
         }
      }

      return -1;
   }

   static ItemStack item(int var0) {
      return new ItemStack(Item.func_150898_a((Block)ITEMS.get(var0)));
   }

   static void prompt(EntityPlayer var0, BlockPos var1, int var2, IBlockState var3) {
      PatchLinks.End var4 = Wiring.fixed(var1, -11, var2, ((EnumFacing)var3.func_177229_b(FACING)).func_176734_d());
      align(var4, var3, var0.field_70170_p);
      NBTTagCompound var5 = var0.getEntityData();
      var5.func_74782_a("OasmLead", var4.save());
      var5.func_74778_a("OasmLeadType", Media.PS2.name());
      var5.func_74768_a("OasmLeadDim", var0.field_70170_p.field_73011_w.getDimension());
      ServerRack.say(var0, "Hold a PS/2 cable and click the " + (var2 == 0 ? "purple keyboard" : "green mouse") + " port on the computer.");
   }

   static boolean interact(RightClickBlock var0, IBlockState var1, int var2, int var3, double var4, TileEntity var6) {
      World var7 = var0.getWorld();
      BlockPos var8 = var0.getPos();
      EntityPlayer var9 = var0.getEntityPlayer();
      ItemStack var10 = var0.getItemStack();
      boolean var11 = var3 >= 0 && var10.func_190926_b() && var9.func_70093_af();
      int var12 = var11 ? var3 : (Block.func_149634_a(var10.func_77973_b()) instanceof DeskInput var13 ? var13.port : -1);
      if (var12 < 0) {
         return false;
      } else if (!var7.field_72995_K && var7.func_175660_a(var9, var8) && var9.func_175151_a(var8, var0.getFace(), var10)) {
         if (var11) {
            PatchLinks var16 = PatchLinks.get(var7);
            PatchLinks.Link var17 = var16.occupied(Wiring.fixed(var8, -11, var12, EnumFacing.NORTH));
            if (var17 != null) {
               if (!var7.func_175660_a(var9, var17.a.pos) || !var7.func_175660_a(var9, var17.b.pos)) {
                  return true;
               }

               var16.remove(var7, var17);
               ServerRack.give(var9, new ItemStack(var17.cable()));
            }

            var2 &= ~(var12 == 0 ? 16 : 96);
            if (!var9.field_71075_bZ.field_75098_d) {
               ServerRack.give(var9, item(var12));
            }
         } else {
            if (present(var2, var12)) {
               return true;
            }

            var2 |= var12 == 0 ? 16 : (var4 > 0.0 ? 32 : 64);
            if (!var9.field_71075_bZ.field_75098_d) {
               var10.func_190918_g(1);
            }
         }

         var6.getTileData().func_74768_a("OasmDesktopSpeakers", var2);
         var6.func_70296_d();
         var7.func_184138_a(var8, var1, var1, 3);
         if (!var11) {
            prompt(var9, var8, var12, var1);
         }

         return true;
      } else {
         return true;
      }
   }
}
