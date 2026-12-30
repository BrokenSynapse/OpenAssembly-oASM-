package dev.industrialoc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;


public final class OfficeChair extends FacingHardwareBlock {
   static final OfficeChair INSTANCE = new OfficeChair();

   private OfficeChair() {
      ForgeContent.name(this, "office_chair");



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

   @Override
   public BlockState getStateForPlacement(Level var1, BlockPos var2, Direction var3, float var4, float var5, float var6, int var7, LivingEntity var8) {
      return this.defaultBlockState().setValue(FACING, var8.getDirection());
   }

   public AABB getBoundingBox(BlockState var1, BlockGetter var2, BlockPos var3) {
      return new AABB(0.094, 0.0, 0.094, 0.906, 1.0, 0.906);
   }

   public AABB getCollisionBoundingBox(BlockState var1, BlockGetter var2, BlockPos var3) {
      return new AABB(0.13, 0.0, 0.16, 0.87, 0.415625, 0.84);
   }

   static double eye(Level var0, BlockPos var1, Direction var2) {
      BlockPos var3 = var1.above();

      for (int var4 = 0; var4 < 3; var4++) {
         var3 = var3.relative(var2);
         if (!var0.hasChunkAt(var3)) {
            break;
         }

         BlockState var5 = var0.getBlockState(var3);
         Block var6 = var5.getBlock();
         if (var6 == IndustrialOC.MONITOR) {
            return 1.0 + Desk.screenHeight(false);
         }

         if (var6 == IndustrialOC.CRT || var5.isCollisionShapeFullBlock(var0,var3)) {
            break;
         }
      }

      return 1.0 + Desk.screenHeight(true);
   }

   public boolean onBlockActivated(
      Level var1, BlockPos var2, BlockState var3, Player var4, InteractionHand var5, Direction var6, float var7, float var8, float var9
   ) {
      if (var5 == InteractionHand.MAIN_HAND && !var4.isShiftKeyDown()) {
         if (!var1.isClientSide && !var4.isPassenger()) {
            int var10 = var2.getX();
            int var11 = var2.getY();
            int var12 = var2.getZ();
            AABB var13 = new AABB(var10 + 0.2, var11 + 1, var12 + 0.2, var10 + 0.8, var11 + 1.65, var12 + 0.8);
            if (!var1.noCollision(var4,var13)) {
               return true;
            } else {
               for (OfficeChair.Seat var15 : var1.getEntitiesOfClass(OfficeChair.Seat.class, new AABB(var10, var11, var12, var10 + 1, var11 + 1, var12 + 1))) {
                  if (var15.isAlive() && var15.isVehicle()) {
                     return true;
                  }

                  var15.discard();
               }

               OfficeChair.Seat var16 = new OfficeChair.Seat(var1);
               var16.setPos(var10 + 0.5, var11 + eye(var1, var2, (Direction)var3.getValue(FACING)) - 1.62 + 0.35, var12 + 0.5);
               if (var1.addFreshEntity(var16) && !var4.startRiding(var16)) {
                  var16.discard();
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
      public Seat(Level var1) {
         super(ForgeContent.seat,var1);
         
         this.setInvisible(true);
      }

      protected void defineSynchedData() {
      }

      protected void readAdditionalSaveData(CompoundTag var1) {
      }

      protected void addAdditionalSaveData(CompoundTag var1) {
      }

      public boolean writeToNBTOptional(CompoundTag var1) {
         return false;
      }

      public boolean shouldRenderAtSqrDistance(double var1) {
         return false;
      }

      public double getPassengersRidingOffset() {
         return 0.0;
      }

      private BlockPos chair() {
         return new BlockPos((int)Math.floor(this.getX()), (int)Math.floor(this.getY()), (int)Math.floor(this.getZ()));
      }

      protected void addPassenger(Entity var1) {
         super.addPassenger(var1);
         BlockState var2 = this.level().getBlockState(this.chair());
         if (var2.getBlock() == OfficeChair.INSTANCE) {
            Direction var3 = (Direction)var2.getValue(FacingHardwareBlock.FACING);

            var1.yRotO = switch (var3) {
               case NORTH -> 180.0F;
               case WEST -> 90.0F;
               case EAST -> -90.0F;
               default -> 0.0F;
            };
            var1.setYRot(var1.yRotO); var1.setXRot(var1.xRotO=0);
         }
      }

      public void tick() {
         if (!this.level().isClientSide) {
            BlockPos var1 = this.chair();
            if (!this.isVehicle()
               || !this.level().hasChunkAt(var1)
               || this.level().getBlockState(var1).getBlock() != OfficeChair.INSTANCE) {
               this.ejectPassengers();
               this.discard();
            }
         }
      }
   }
}
