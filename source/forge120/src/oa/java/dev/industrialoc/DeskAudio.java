package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class DeskAudio extends FacingHardwareBlock {
   static final DeskAudio DAC = new DeskAudio("trs_box", Media.DA15);
   static final DeskAudio SPEAKER = new DeskAudio("desk_speaker", Media.TRS);
   static final DeskAudio RCA_SPEAKER = new DeskAudio("desk_speaker_rca", Media.RCA);
   static final List<DeskAudio> SPEAKERS = List.of(SPEAKER, RCA_SPEAKER);
   final Media input;

   private DeskAudio(String var1, Media var2) {
      this.input = var2;
      ForgeContent.name(this, var1);



   }

   public boolean hasTileEntity(BlockState var1) {
      return false;
   }


   public RenderShape getRenderShape(BlockState var1) {
      return RenderShape.MODEL;
   }

   public boolean isOpaqueCube(BlockState var1) {
      return false;
   }

   public boolean isFullCube(BlockState var1) {
      return false;
   }

   public AABB getBoundingBox(BlockState var1, BlockGetter var2, BlockPos var3) {
      double var4 = this == DAC ? 4.2 : 1.8;
      double var6 = this == DAC ? 2.8 : 2.1;
      if (((Direction)var1.getValue(FACING)).getStepX() != 0) {
         double var8 = var4;
         var4 = var6;
         var6 = var8;
      }

      return new AABB((8.0 - var4) / 16.0, 0.0, (8.0 - var6) / 16.0, (8.0 + var4) / 16.0, (this == DAC ? 2.4 : 6.5) / 16.0, (8.0 + var6) / 16.0);
   }

   static void align(PatchLinks.End var0, Direction var1) {
      boolean var2 = var0.bay == -9;
      double var3 = var2 ? (Desk.dacX(var0.port) - 8.0) / 16.0 : 0.0;
      double var5 = (var2 ? (var0.port == 0 ? 3.1 : 2.95) : 2.25) / 16.0;
      var0.point = new Vec3(
         var0.pos.getX() + 0.5 + var5 * var1.getStepX() + var3 * var1.getStepZ(),
         var0.pos.getY() + (var2 ? 1.2 : 1.25) / 16.0,
         var0.pos.getZ() + 0.5 + var5 * var1.getStepZ() - var3 * var1.getStepX()
      );
   }

   public boolean onBlockActivated(
      Level var1, BlockPos var2, BlockState var3, Player var4, InteractionHand var5, Direction var6, float var7, float var8, float var9
   ) {
      if (this == DAC && var6 == Direction.UP) {
         ItemStack var10 = var4.getItemInHand(var5);
         Block var11 = Block.byItem(var10.getItem());
         if (!(var11 instanceof DriveBlock)
            || var11 != IndustrialOC.CDROM && var11 != IndustrialOC.FLOPPY && (!(var11 instanceof WideDrive var12) || var12.mask != 4)) {
            return false;
         } else if (!var4.mayUseItemAt(var2, var6, var10)) {
            return false;
         } else {
            BlockState var13 = var11.defaultBlockState()
               .setValue(FACING, (Direction)var3.getValue(FACING))
               .setValue(DriveBlock.HIGH, false)
               .setValue(DriveStack.BASE, true);
            if (!var1.isClientSide && var1.setBlock(var2, var13, 3) && !var4.getAbilities().instabuild) {
               var10.shrink(1);
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public void breakBlock(Level var1, BlockPos var2, BlockState var3) {
      if (this != DAC || !DriveStack.raised(var1.getBlockState(var2))) {
         Wiring.cleanup(var1, var2);
      }

      super.breakBlock(var1, var2, var3);
   }
}
