package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.Random;

public class ServerRack extends FacingHardwareBlock {
   static final BooleanProperty TOP = BooleanProperty.create("top");
   static Item ONE;
   static Item TWO;
   static Item FOUR;
   static Item SWITCH;
   static Item PERIPHERAL;
   static Item VGA;
   static Item PATCH;
   static Item GENERAL;
   static final int UNITS_PER_BLOCK = 16;
   static final int CAPACITY = 32;
   static final double UNIT_HEIGHT = 0.0625;

   static void modules(){
      ONE = module("chassis_1u");
      TWO = module("chassis_2u");
      FOUR = module("chassis_4u");
      SWITCH = module("ethernet_switch");
      PERIPHERAL = module("peripheral_cable");
      VGA = module("vga_cable");
      PATCH = module("patch_cable");
      GENERAL = module("chassis_4u_general");
   }
   static Item module(String id) {
      Item hardware = (Item)(id.startsWith("chassis_") ? new ServerRack.ChassisItem() : new PartItem(id.endsWith("_cable")?64:1));
      return ((Item)ForgeContent.name(hardware,id));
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
      } else if (Block.byItem(i) instanceof DesktopCaseBlock) {
         return 16;
      } else {
         return i == FOUR || i == GENERAL ? 4 : (i == TWO ? 2 : (i != ONE && Wiring.module(i) != SWITCH ? 0 : 1));
      }
   }

   ServerRack() {
      this.registerDefaultState(this.defaultBlockState().setValue(TOP, false));

      ForgeContent.name(this, "server_rack");


   }

   @Override
   protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(FACING, TOP);
   }

   @Override
   public int getMetaFromState(BlockState s) {
      return super.getMetaFromState(s) | (s.getValue(TOP) ? 4 : 0);
   }

   @Override
   public BlockState getStateFromMeta(int m) {
      return super.getStateFromMeta(m & 3).setValue(TOP, (m & 4) != 0);
   }

   public boolean canPlaceBlockAt(Level w, BlockPos p) {
      return p.getY() < w.getMaxBuildHeight() - 1
         && super.canPlaceBlockAt(w, p)
         && w.getBlockState(p.above()).canBeReplaced();
   }

   public void setPlacedBy(Level w, BlockPos p, BlockState s, LivingEntity e, ItemStack i) {
      w.setBlock(p.above(), s.setValue(TOP, true), 3);
   }

   public boolean hasTileEntity(BlockState s) {
      return true;
   }


   public RenderShape getRenderShape(BlockState s) {
      return RenderShape.MODEL;
   }

   public boolean isOpaqueCube(BlockState s) {
      return false;
   }

   public boolean isFullCube(BlockState s) {
      return false;
   }

   public Item getItemDropped(BlockState s, Random r, int f) {
      return s.getValue(TOP) ? Items.AIR : Item.byBlock(this);
   }

   public void breakBlock(Level w, BlockPos p, BlockState s) {
      BlockEntity te = w.getBlockEntity(p);
      if (!w.isClientSide && te instanceof RackTile) {
         ((RackTile)te).dropAll();
      }

      super.breakBlock(w, p, s);
      BlockPos other = s.getValue(TOP) ? p.below() : p.above();
      if (!w.isClientSide && w.getBlockState(other).getBlock() == this && w.getBlockState(other).getValue(TOP) != s.getValue(TOP)) {
         w.destroyBlock(other, (Boolean)s.getValue(TOP));
      }
   }

   public boolean onBlockActivated(Level w, BlockPos p, BlockState s, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      if (hand != InteractionHand.MAIN_HAND) {
         return false;
      } else if (w.isClientSide) {
         return true;
      } else {
         boolean top = (Boolean)s.getValue(TOP);
         if (!(w.getBlockEntity(top ? p.below() : p) instanceof RackTile rack)) {
            return false;
         } else {
            Direction front = (Direction)s.getValue(FACING);
            int unit = hitUnit(top, y);
            double u = side == Direction.NORTH ? 1.0F - x : (side == Direction.SOUTH ? x : (side == Direction.EAST ? 1.0F - z : z));
            if (side == front.getOpposite() && player.isShiftKeyDown()) {
               if (VgaCable.click(w, p, player, side, x, y, z)) {
                  return true;
               }

               if (!rack.portClick(player, unit, u, (top ? 1 : 0) + y)) {
                  PatchLinks.get(w).unplugAimed(player);
               }
            } else if ((!player.isShiftKeyDown() || !PatchLinks.get(w).unplugAimed(player)) && side == front) {
               rack.frontClick(player, unit);
            }

            return true;
         }
      }
   }

   static void give(Player p, ItemStack s) {
      if (!p.getInventory().add(s)) {
         p.drop(s,false);
      }
   }

   static void say(Player p, String s) {
      p.displayClientMessage(Component.literal(s), true);
   }

   static final class ChassisItem extends PartItem {
      @Override public CompoundTag getShareTag(ItemStack stack) {
         CompoundTag src = stack.getTag();
         if (src == null) {
            return null;
         } else {
            CompoundTag view = new CompoundTag();
            if (src.contains("display")) {
               view.put("display", src.get("display").copy());
            }

            if (src.contains("Chassis")) {
               view.putBoolean("Populated", true);
            }

            return view;
         }
      }
   }
}
