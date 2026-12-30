package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;

import java.util.List;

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
      ForgeContent.name(this, var2);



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

   public AABB getBoundingBox(BlockState var1, BlockGetter var2, BlockPos var3) {
      double var4 = half(this.port);
      double var6 = depth(this.port);
      if (((Direction)var1.getValue(FACING)).getStepX() != 0) {
         double var8 = var4;
         var4 = var6;
         var6 = var8;
      }

      return new AABB(0.5 - var4, 0.0, 0.5 - var6, 0.5 + var4, high(this.port), 0.5 + var6);
   }

   public void breakBlock(Level var1, BlockPos var2, BlockState var3) {
      Wiring.cleanup(var1, var2);
      super.breakBlock(var1, var2, var3);
   }

   public void setPlacedBy(Level var1, BlockPos var2, BlockState var3, LivingEntity var4, ItemStack var5) {
      if (!var1.isClientSide && var4 instanceof Player var6) {
         prompt(var6, var2, this.port, var3);
      }
   }

   static boolean present(int var0, int var1) {
      return (var0 & (var1 == 0 ? 16 : 96)) != 0;
   }

   static boolean present(Level var0, PatchLinks.End var1) {
      if (var1.port >= 0 && var1.port <= 1 && var0.hasChunkAt(var1.pos)) {
         Block var2 = var0.getBlockState(var1.pos).getBlock();
         return var2 == ITEMS.get(var1.port) || var2 == IndustrialOC.CRT && present(CrtDesk.pair(var0, var1.pos), var1.port);
      } else {
         return false;
      }
   }

   static void align(PatchLinks.End var0, BlockState var1, Level var2) {
      boolean var3 = var1.getBlock() == IndustrialOC.CRT;
      Direction var4 = ((Direction)var1.getValue(FACING)).getOpposite();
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

      var0.point = new Vec3(
         var0.pos.getX() + 0.5 + var8 * var4.getStepZ() + var10 * var4.getStepX(),
         var0.pos.getY() + var12,
         var0.pos.getZ() + 0.5 - var8 * var4.getStepX() + var10 * var4.getStepZ()
      );
   }

   static int hit(Vec3 var0, BlockPos var1, Direction var2, int var3) {
      double var4 = CrtDesk.lateral(var0, var1, var2);
      double var6 = (var0.x - var1.getX() - 0.5) * var2.getStepX()
         + (var0.z - var1.getZ() - 0.5) * var2.getStepZ();

      for (int var8 = 0; var8 < 2; var8++) {
         if (present(var3, var8)
            && Math.abs(var4 - u(var3, var8)) <= half(var8) + 0.001
            && Math.abs(var6 - -0.361875) <= depth(var8) + 0.001
            && var0.y - var1.getY() <= high(var8) + 0.001) {
            return var8;
         }
      }

      return -1;
   }

   static ItemStack item(int var0) {
      return new ItemStack(Item.byBlock((Block)ITEMS.get(var0)));
   }

   static void prompt(Player var0, BlockPos var1, int var2, BlockState var3) {
      PatchLinks.End var4 = Wiring.fixed(var1, -11, var2, ((Direction)var3.getValue(FACING)).getOpposite());
      align(var4, var3, var0.level());
      CompoundTag var5 = var0.getPersistentData();
      var5.put("OasmLead", var4.save());
      var5.putString("OasmLeadType", Media.PS2.name());
      var5.putInt("OasmLeadDim", var0.level().dimension().location().toString().hashCode());
      ServerRack.say(var0, "Hold a PS/2 cable and click the " + (var2 == 0 ? "purple keyboard" : "green mouse") + " port on the computer.");
   }

   static boolean interact(RightClickBlock var0, BlockState var1, int var2, int var3, double var4, BlockEntity var6) {
      Level var7 = var0.getLevel();
      BlockPos var8 = var0.getPos();
      Player var9 = var0.getEntity();
      ItemStack var10 = var0.getItemStack();
      boolean var11 = var3 >= 0 && var10.isEmpty() && var9.isShiftKeyDown();
      int var12 = var11 ? var3 : (Block.byItem(var10.getItem()) instanceof DeskInput var13 ? var13.port : -1);
      if (var12 < 0) {
         return false;
      } else if (!var7.isClientSide && var7.mayInteract(var9, var8) && var9.mayUseItemAt(var8, var0.getFace(), var10)) {
         if (var11) {
            PatchLinks var16 = PatchLinks.get(var7);
            PatchLinks.Link var17 = var16.occupied(Wiring.fixed(var8, -11, var12, Direction.NORTH));
            if (var17 != null) {
               if (!var7.mayInteract(var9, var17.a.pos) || !var7.mayInteract(var9, var17.b.pos)) {
                  return true;
               }

               var16.remove(var7, var17);
               ServerRack.give(var9, new ItemStack(var17.cable()));
            }

            var2 &= ~(var12 == 0 ? 16 : 96);
            if (!var9.getAbilities().instabuild) {
               ServerRack.give(var9, item(var12));
            }
         } else {
            if (present(var2, var12)) {
               return true;
            }

            var2 |= var12 == 0 ? 16 : (var4 > 0.0 ? 32 : 64);
            if (!var9.getAbilities().instabuild) {
               var10.shrink(1);
            }
         }

         var6.getPersistentData().putInt("OasmDesktopSpeakers", var2);
         var6.setChanged();
         var7.sendBlockUpdated(var8, var1, var1, 3);
         if (!var11) {
            prompt(var9, var8, var12, var1);
         }

         return true;
      } else {
         return true;
      }
   }
}
