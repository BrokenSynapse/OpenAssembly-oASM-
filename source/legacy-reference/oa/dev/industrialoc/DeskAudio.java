package dev.industrialoc;

import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

final class DeskAudio extends FacingHardwareBlock {
   static final DeskAudio DAC = new DeskAudio("trs_box", Media.DA15);
   static final DeskAudio SPEAKER = new DeskAudio("desk_speaker", Media.TRS);
   static final DeskAudio RCA_SPEAKER = new DeskAudio("desk_speaker_rca", Media.RCA);
   static final List<DeskAudio> SPEAKERS = List.of(SPEAKER, RCA_SPEAKER);
   final Media input;

   private DeskAudio(String var1, Media var2) {
      this.input = var2;
      this.setRegistryName("industrialoc", var1);
      this.func_149663_c("industrialoc." + var1);
      this.func_149647_a(CreativeTabs.field_78028_d);
      this.func_149711_c(1.5F);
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

   public AxisAlignedBB func_185496_a(IBlockState var1, IBlockAccess var2, BlockPos var3) {
      double var4 = this == DAC ? 4.2 : 1.8;
      double var6 = this == DAC ? 2.8 : 2.1;
      if (((EnumFacing)var1.func_177229_b(FACING)).func_82601_c() != 0) {
         double var8 = var4;
         var4 = var6;
         var6 = var8;
      }

      return new AxisAlignedBB((8.0 - var4) / 16.0, 0.0, (8.0 - var6) / 16.0, (8.0 + var4) / 16.0, (this == DAC ? 2.4 : 6.5) / 16.0, (8.0 + var6) / 16.0);
   }

   static void align(PatchLinks.End var0, EnumFacing var1) {
      boolean var2 = var0.bay == -9;
      double var3 = var2 ? (Desk.dacX(var0.port) - 8.0) / 16.0 : 0.0;
      double var5 = (var2 ? (var0.port == 0 ? 3.1 : 2.95) : 2.25) / 16.0;
      var0.point = new Vec3d(
         var0.pos.func_177958_n() + 0.5 + var5 * var1.func_82601_c() + var3 * var1.func_82599_e(),
         var0.pos.func_177956_o() + (var2 ? 1.2 : 1.25) / 16.0,
         var0.pos.func_177952_p() + 0.5 + var5 * var1.func_82599_e() - var3 * var1.func_82601_c()
      );
   }

   public boolean func_180639_a(
      World var1, BlockPos var2, IBlockState var3, EntityPlayer var4, EnumHand var5, EnumFacing var6, float var7, float var8, float var9
   ) {
      if (this == DAC && var6 == EnumFacing.UP) {
         ItemStack var10 = var4.func_184586_b(var5);
         Block var11 = Block.func_149634_a(var10.func_77973_b());
         if (!(var11 instanceof DriveBlock)
            || var11 != IndustrialOC.CDROM && var11 != IndustrialOC.FLOPPY && (!(var11 instanceof WideDrive var12) || var12.mask != 4)) {
            return false;
         } else if (!var4.func_175151_a(var2, var6, var10)) {
            return false;
         } else {
            IBlockState var13 = var11.func_176223_P()
               .func_177226_a(FACING, (EnumFacing)var3.func_177229_b(FACING))
               .func_177226_a(DriveBlock.HIGH, false)
               .func_177226_a(DriveStack.BASE, true);
            if (!var1.field_72995_K && var1.func_180501_a(var2, var13, 3) && !var4.field_71075_bZ.field_75098_d) {
               var10.func_190918_g(1);
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public void func_180663_b(World var1, BlockPos var2, IBlockState var3) {
      if (this != DAC || !DriveStack.raised(var1.func_180495_p(var2))) {
         Wiring.cleanup(var1, var2);
      }

      super.func_180663_b(var1, var2, var3);
   }
}
