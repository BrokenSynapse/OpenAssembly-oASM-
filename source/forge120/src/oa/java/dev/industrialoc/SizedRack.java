package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Map;
import java.util.Random;

public final class SizedRack extends ServerRack {
   static final int BASE_U = 2;
   static final double INLET_Y = 0.0625;
   static final IntegerProperty SIZE = IntegerProperty.create("size", 0, 2);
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

   static boolean reserved(RackTile var0, Player var1, int var2) {
      if (var2 < 2 && var0.at(var2) == null && (var0.overflow.isEmpty() || !var1.isShiftKeyDown() || !var1.getMainHandItem().isEmpty())) {
         Level var3 = var0.getLevel();
         if (var3 != null && var3.getBlockState(var0.getBlockPos()).getBlock() instanceof SizedRack) {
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
      Level var1 = var0.getLevel();
      if (var1 != null && !var1.isClientSide && var0.baseLive != var0.stored > 0) {
         if (var1.getBlockState(var0.getBlockPos()).getBlock() instanceof SizedRack) {
            var0.baseLive = var0.stored > 0;
            var0.changed();
         }
      }
   }

   SizedRack() {

   }

   @Override
   protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(FACING, TOP, SIZE);
   }

   @Override
   public int getMetaFromState(BlockState var1) {
      int var2 = (Integer)var1.getValue(SIZE);
      return var2 == 0 ? super.getMetaFromState(var1) : super.getMetaFromState(var1) & 3 | (var2 == 1 ? 8 : 12);
   }

   @Override
   public BlockState getStateFromMeta(int var1) {
      return super.getStateFromMeta(var1 < 8 ? var1 : var1 & 3).setValue(SIZE, var1 < 8 ? 0 : (var1 < 12 ? 1 : 2));
   }

   @Override
   public boolean canPlaceBlockAt(Level var1, BlockPos var2) {
      Integer var3 = placing.get();
      return var3 != null && var3 != 0 ? var1.getBlockState(var2).canBeReplaced() : super.canPlaceBlockAt(var1, var2);
   }

   @Override
   public BlockState getStateForPlacement(Level var1, BlockPos var2, Direction var3, float var4, float var5, float var6, int var7, LivingEntity var8) {
      Integer var9 = placing.get();
      return super.getStateForPlacement(var1, var2, var3, var4, var5, var6, var7, var8).setValue(SIZE, var9 == null ? 0 : var9);
   }

   @Override
   public void setPlacedBy(Level var1, BlockPos var2, BlockState var3, LivingEntity var4, ItemStack var5) {
      if ((Integer)var3.getValue(SIZE) == 0) {
         super.setPlacedBy(var1, var2, var3, var4, var5);
      }
   }


   public AABB getBoundingBox(BlockState var1, BlockGetter var2, BlockPos var3) {
      return new AABB(0.0, 0.0, 0.0, 1.0, var1.getValue(SIZE) == 2 ? 0.5 : 1.0, 1.0);
   }

   @Override
   public Item getItemDropped(BlockState var1, Random var2, int var3) {
      return var1.getValue(TOP) ? super.getItemDropped(var1, var2, var3) : items[var1.getValue(SIZE)];
   }

   @Override public ItemStack getCloneItemStack(net.minecraft.world.level.BlockGetter world, BlockPos pos, BlockState state) {
      return new ItemStack(items[state.getValue(SIZE)]);
   }

   public ItemStack getItem(Level var1, BlockPos var2, BlockState var3) {
      return new ItemStack(items[var3.getValue(SIZE)]);
   }

   static int units(RackTile var0) {
      Level var1 = var0.getLevel();
      if (var1 == null) {
         return 32;
      } else {
         BlockState var2 = var1.getBlockState(var0.getBlockPos());
         return var2.getBlock() instanceof SizedRack ? 32 >> (Integer)var2.getValue(SIZE) : 32;
      }
   }

   static boolean fourUnit(Item var0) {
      return var0 != null && (var0 == vault || var0 == compute);
   }

   static void register(Map<String, Item> var0) {
      var0.put("chassis_4u_compute", compute = ServerRack.module("chassis_4u_compute"));
      var0.put("chassis_4u_storage", vault = ServerRack.module("chassis_4u_storage"));
      BlockItem var1 = new BlockItem(DeskAudio.DAC,new Item.Properties());
      ForgeContent.name(var1, ForgeContent.key(DeskAudio.DAC));
      var0.put("trs_box", var1);

      for (int var2 = 0; var2 < 3; var2++) {
         String var3 = (32 >> var2) + "u_server_rack";
         SizedRack.Kit var4 = new SizedRack.Kit(var2);
         ForgeContent.name(var4, var3);


         var0.put(var3, items[var2] = var4);
      }
   }

   @Override
   public boolean onBlockActivated(
      Level var1, BlockPos var2, BlockState var3, Player var4, InteractionHand var5, Direction var6, float var7, float var8, float var9
   ) {
      if (var4.getMainHandItem().getItem() instanceof SizedRack.Kit var10) {
         if (var6 == Direction.UP && var10.index == 2 && (Integer)var3.getValue(SIZE) == 2) {
            if (!var1.isClientSide
               && var1.mayInteract(var4, var2)
               && var1.setBlock(var2, var3.setValue(SIZE, 1), 3)
               && !var4.getAbilities().instabuild) {
               var4.getMainHandItem().shrink(1);
            }

            return true;
         } else {
            return false;
         }
      } else {
         return super.onBlockActivated(var1, var2, var3, var4, var5, var6, var7, var8, var9);
      }
   }

   static final class Kit extends BlockItem {
      final int index;
      

      Kit(int var1) {
         super(IndustrialOC.RACK,new Properties().stacksTo(1));
         this.index = var1;
      }

      @Override public net.minecraft.network.chat.Component getName(ItemStack stack){return net.minecraft.network.chat.Component.literal(getItemStackDisplayName(stack));}
      @Override public void appendHoverText(ItemStack stack,Level level,List<net.minecraft.network.chat.Component> lines,TooltipFlag flag){
         List<String> text=new java.util.ArrayList<>();addInformation(stack,level,text,flag);
         for(String line:text)lines.add(net.minecraft.network.chat.Component.literal(line));
      }
      public String getItemStackDisplayName(ItemStack var1) {
         return (32 >> this.index) + "U Server Rack";
      }

      public void addInformation(ItemStack var1, Level var2, List<String> var3, TooltipFlag var4) {
         var3.add((32 >> this.index) - 2 + "U equipment / 2U power base");
         var3.add("IEC inlet at the bottom rear. Stacked racks share power.");
      }

      @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx){
         SizedRack.placing.set(index);
         try{return super.useOn(ctx);}finally{SizedRack.placing.remove();}
      }
   }
}
