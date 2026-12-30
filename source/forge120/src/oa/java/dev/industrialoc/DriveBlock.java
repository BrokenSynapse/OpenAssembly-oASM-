package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.*;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

class DriveBlock extends FacingHardwareBlock {
   static final BooleanProperty HIGH = BooleanProperty.create("raised");

   DriveBlock() {
      this.registerDefaultState(DriveStack.decode(this.defaultBlockState().setValue(HIGH, false), 0));
   }

   @Override
   protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(FACING,HIGH,DriveStack.BASE);
   }

   @Override
   public int getMetaFromState(BlockState s) {
      return DriveStack.encode(super.getMetaFromState(s) | (s.getValue(HIGH) ? 4 : 0), s);
   }

   @Override
   public BlockState getStateFromMeta(int m) {
      return DriveStack.decode(super.getStateFromMeta(m & 3).setValue(HIGH, (m & 4) != 0), m);
   }

   @Override
   public BlockState getStateForPlacement(Level w, BlockPos p, Direction side, float x, float y, float z, int meta, LivingEntity actor) {
      return super.getStateForPlacement(w, p, side, x, y, z, meta, actor)
         .setValue(HIGH, side == Direction.DOWN || side.getAxis().isHorizontal() && y > 0.5);
   }

   public AABB getBoundingBox(BlockState s, BlockGetter w, BlockPos p) {
      double inset = this == IndustrialOC.FLOPPY ? 0.359375 : 0.3359375;
      return DriveStack.bounds(new AABB(inset, 0.0, inset, 1.0 - inset, this == IndustrialOC.STACK ? 0.1875 : 0.09375, 1.0 - inset), s);
   }

   public boolean isFullCube(BlockState s) {
      return false;
   }

   public boolean isOpaqueCube(BlockState s) {
      return false;
   }

   public RenderShape getRenderShape(BlockState s) {
      return RenderShape.MODEL;
   }


   public boolean onBlockActivated(Level w, BlockPos p, BlockState s, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      Block held = WideDrive.held(Block.byItem(player.getItemInHand(hand).getItem()), this);
      if (held instanceof DriveBlock) {
         if (this != IndustrialOC.STACK && IndustrialOC.STACK != null && held != this && side == Direction.UP) {
            if (!w.isClientSide && player.mayUseItemAt(p, side, player.getItemInHand(hand))) {
               BlockEntity old = w.getBlockEntity(p);
               if (!(old instanceof DiscMenu.Tray)) {
                  return false;
               }

               CompoundTag data = old.saveWithFullMetadata();
               if (!w.setBlock(
                  p,
                  DriveStack.copy(
                     IndustrialOC.STACK
                        .defaultBlockState()
                        .setValue(FACING, (Direction)s.getValue(FACING))
                        .setValue(HIGH, this == IndustrialOC.FLOPPY),
                     s
                  ),
                  3
               )) {
                  return false;
               }

               PairedDrive pair = (PairedDrive)w.getBlockEntity(p);
               if (this == IndustrialOC.FLOPPY) {
                  pair.load(data);
               } else {
                  pair.restoreOptical(data);
               }

               pair.setChanged();
               if (!player.getAbilities().instabuild) {
                  player.getItemInHand(hand).shrink(1);
               }
            }

            return true;
         } else {
            return false;
         }
      } else if (this == IndustrialOC.STACK && y < 0.09375 + DriveStack.lift(s) == (Boolean)s.getValue(HIGH)) {
         if (!w.isClientSide) {
            ComputerMenus.open(player, 22, w, p.getX(), p.getY(), p.getZ());
         }

         return true;
      } else {
         if (!w.isClientSide) {
            ComputerMenus.open(player, 21, w, p.getX(), p.getY(), p.getZ());
         }

         return true;
      }
   }

   public void getDrops(NonNullList<ItemStack> drops, BlockGetter world, BlockPos pos, BlockState state, int fortune) {
      DriveStack.drops(drops, state);
      if (this == IndustrialOC.STACK) {
         drops.add(new ItemStack(IndustrialOC.CDROM));
         drops.add(new ItemStack(IndustrialOC.FLOPPY));
      } else {
         drops.add(new ItemStack(this));
      }
   }

   public void breakBlock(Level w, BlockPos p, BlockState s) {
      DriveStack.broken(w, p, s);
      BlockEntity t = w.getBlockEntity(p);
      if (!w.isClientSide && w.getBlockState(p).getBlock() != IndustrialOC.STACK && t instanceof DiscMenu.Tray tray) {
         ItemStack media = tray.medium();
         if (!media.isEmpty()) {
            tray.medium(ItemStack.EMPTY);
            Containers.dropItemStack(w, p.getX(), p.getY(), p.getZ(), media);
         }
      }

      if (!w.isClientSide && this == IndustrialOC.STACK && t instanceof PairedDrive pair) {
         ItemStack disk = pair.floppy.medium();
         if (!disk.isEmpty()) {
            pair.floppy.medium(ItemStack.EMPTY);
            Containers.dropItemStack(w, p.getX(), p.getY(), p.getZ(), disk);
         }
      }

      super.breakBlock(w, p, s);
   }

   public BlockHitResult collisionRayTrace(BlockState var1, Level var2, BlockPos var3, Vec3 var4, Vec3 var5) {
      return DesktopHit.trace(var1, var2, var3, var4, var5);
   }

   public void addCollisionBoxToList(BlockState var1, Level var2, BlockPos var3, AABB var4, List var5, Entity var6, boolean var7) {
      DesktopHit.collisions(var1, var2, var3, var4, var5);
   }

   public boolean triggerEvent(BlockState var1, Level var2, BlockPos var3, int var4, int var5) {
      if (var4 == DriveSounds.OPTICAL_EVENT) {
         net.minecraft.world.level.block.entity.BlockEntity tile = var2.getBlockEntity(var3);
         if (var2.isClientSide && tile != null)
            SpindleLoop.receive(tile, var5 == 0 ? 0 : 4);
         return true;
      }
      if (var4 == TrayMotion.EVENT) {
         TrayMotion.receive(var2, var3, var5);
         return true;
      } else {
         return super.triggerEvent(var1,var2,var3,var4,var5);
      }
   }

   @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
      return DesktopHit.shape(state, world, pos);
   }

   @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
      return getShape(state, world, pos, ctx);
   }
}
