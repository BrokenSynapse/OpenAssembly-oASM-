package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class DesktopHit {
   private final BlockPos pos;
   private final Vec3 start;
   private final double x;
   private final double y;
   private final double z;
   private final double dx;
   private final double dy;
   private final double dz;
   private double nearest = Double.POSITIVE_INFINITY;
   private Direction side;

   private DesktopHit(BlockPos var1, Vec3 var2, Vec3 var3) {
      this.pos = var1;
      this.start = var2;
      this.x = var2.x - var1.getX();
      this.dx = var3.x - var2.x;
      this.y = var2.y - var1.getY();
      this.dy = var3.y - var2.y;
      this.z = var2.z - var1.getZ();
      this.dz = var3.z - var2.z;
   }

   private void face(double var1, Direction var3, double var4, double var6, double var8, double var10) {
      if (var1 >= 0.0 && var1 <= 1.0 && var1 < this.nearest && Math.abs(var4) <= var8 && Math.abs(var6) <= var10) {
         this.nearest = var1;
         this.side = var3;
      }
   }

   private void box(double var1, double var3, double var5, double var7, double var9, double var11) {
      for (int var13 = -1; var13 <= 1; var13 += 2) {
         if (this.dx != 0.0) {
            double var14 = (var1 + var13 * var7 - this.x) / this.dx;
            this.face(
               var14,
               var13 < 0 ? Direction.WEST : Direction.EAST,
               this.y + var14 * this.dy - var3 - var9 / 2.0,
               this.z + var14 * this.dz - var5,
               var9 / 2.0,
               var11
            );
         }

         if (this.dy != 0.0) {
            double var16 = (var3 + (var13 < 0 ? 0.0 : var9) - this.y) / this.dy;
            this.face(var16, var13 < 0 ? Direction.DOWN : Direction.UP, this.x + var16 * this.dx - var1, this.z + var16 * this.dz - var5, var7, var11);
         }

         if (this.dz != 0.0) {
            double var17 = (var5 + var13 * var11 - this.z) / this.dz;
            this.face(
               var17,
               var13 < 0 ? Direction.NORTH : Direction.SOUTH,
               this.x + var17 * this.dx - var1,
               this.y + var17 * this.dy - var3 - var9 / 2.0,
               var7,
               var9 / 2.0
            );
         }
      }
   }

   static void collisions(BlockState var0, Level var1, BlockPos var2, AABB var3, List<AABB> var4) {
      shapes(var0, var1, var2, (var3x, var5, var7, var9, var11, var13) -> {
         double var15 = var2.getX() + var3x;
         double var17 = var2.getY() + var5;
         double var19 = var2.getZ() + var7;
         AABB var21 = new AABB(var15 - var9, var17, var19 - var13, var15 + var9, var17 + var11, var19 + var13);
         if (var21.intersects(var3)) {
            var4.add(var21);
         }
      });
   }

   static BlockHitResult trace(BlockState var0, Level var1, BlockPos var2, Vec3 var3, Vec3 var4) {
      DesktopHit var5 = new DesktopHit(var2, var3, var4);
      shapes(var0, var1, var2, var5::box);
      return var5.result();
   }

   static VoxelShape shape(BlockState state, BlockGetter world, BlockPos pos) {
      List<VoxelShape> parts = new java.util.ArrayList<>();
      shapes(state, world, pos, (x,y,z,rx,h,rz) ->
         parts.add(Shapes.box(x-rx, y, z-rz, x+rx, y+h, z+rz)));
      return Shapes.or(Shapes.empty(), parts.toArray(VoxelShape[]::new));
   }

   private static void shapes(BlockState var0, BlockGetter var1, BlockPos var2, DesktopHit.Boxes var3) {
      Direction var4 = ((Direction)var0.getValue(FacingHardwareBlock.FACING)).getOpposite();
      int var5 = var4.getStepX();
      int var6 = var4.getStepZ();
      Block var7 = var0.getBlock();
      if (var7 instanceof WideDrive var20) {
         double var22 = 0.0;

         for (int var30 : var20.parts(var0)) {
            double var15 = Desk.layerWidth(var30) / 2.0;
            double var17 = Desk.layerHeight(var30);
            var3.box(0.5, var22, 0.5, var30 == 16 && var5 != 0 ? 0.175 : var15, var17, var30 == 16 && var5 == 0 ? 0.175 : var15);
            var22 += var17;
         }
      } else {
         if (var7 instanceof DriveBlock) {
            double var8 = DriveStack.lift(var0);
            double var10 = 0.09375;
            if (var8 > 0.0) {
               var3.box(0.5, 0.0, 0.5, (var5 == 0 ? 4.2 : 2.8) / 16.0, var8, (var5 == 0 ? 2.8 : 4.2) / 16.0);
            }

            for (int var12 = 0; var12 < (var7 == IndustrialOC.STACK ? 2 : 1); var12++) {
               boolean var13 = var7 == IndustrialOC.FLOPPY || var7 == IndustrialOC.STACK && var12 == 1 != (Boolean)var0.getValue(DriveBlock.HIGH);
               double var14 = 0.375 * (var13 ? 0.375 : 0.4375);
               var3.box(0.5, var8 + var12 * var10, 0.5, var14, var10, var14);
            }
         } else {
            var3.box(0.5 + var5 * 0.17, 0.0, 0.5 + var6 * 0.17, (var5 == 0 ? 7.75 : 8.0) * 0.625 / 16.0, 0.60546875, (var5 == 0 ? 8.0 : 7.75) * 0.625 / 16.0);
            int var19 = CrtDesk.pair(var1, var2);

            for (int var9 = 0; var9 < 2; var9++) {
               if (DeskInput.present(var19, var9)) {
                  double var23 = DeskInput.u(var19, var9);
                  double var25 = -0.361875;
                  double var29 = DeskInput.half(var9);
                  double var16 = DeskInput.depth(var9);
                  var3.box(
                     0.5 + var5 * var25 + var6 * var23,
                     0.0,
                     0.5 + var6 * var25 - var5 * var23,
                     var5 == 0 ? var29 : var16,
                     DeskInput.high(var9),
                     var5 == 0 ? var16 : var29
                  );
               }
            }

            for (int var21 = 0; var21 < 2; var21++) {
               if (CrtDesk.type(var19, var21) != 0) {
                  double var24 = Desk.speakerX(var21, 0.0, 0.0);
                  double var26 = 0.21700000000000003;
                  var3.box(
                     0.5 + var5 * var26 + var6 * var24, 0.0, 0.5 + var6 * var26 - var5 * var24, var5 == 0 ? 0.091 : 0.108, 0.2925, var5 == 0 ? 0.108 : 0.091
                  );
               }
            }
         }
      }
   }

   private BlockHitResult result() {
      return this.side == null
         ? null
         : new BlockHitResult(
            new Vec3(
               this.start.x + this.nearest * this.dx,
               this.start.y + this.nearest * this.dy,
               this.start.z + this.nearest * this.dz
            ),
            this.side,
            this.pos,false
         );
   }

   private interface Boxes {
      void box(double var1, double var3, double var5, double var7, double var9, double var11);
   }
}
