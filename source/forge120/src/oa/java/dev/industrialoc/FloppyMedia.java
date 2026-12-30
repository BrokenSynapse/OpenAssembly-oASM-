package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.UUID;

final class FloppyMedia extends PartItem {
   static final String[] SIZE = new String[]{"3.5", "5.25", "8"};
   static final int[] KIB = new int[]{1440, 1200, 250};
   static FloppyMedia[] DISKS;
   static void disks(){DISKS = new FloppyMedia[]{new FloppyMedia(0, "35"), new FloppyMedia(1, "525"), new FloppyMedia(2, "8")};}
   static final WideDrive[] LAYOUTS = new WideDrive[16];
   static final WideDrive[] DRIVES;
   final int format;

   private FloppyMedia(int var1, String var2) {
      this.format = var1;
      ForgeContent.name(this, "floppy_" + var2);



   }

   static boolean locked(ItemStack var0) {
      return var0.hasTag() && var0.getTag().getBoolean("OasmWriteProtect");
   }

   static UUID identity(ItemStack var0) {
      CompoundTag var1 = var0.getOrCreateTagElement("OasmFloppy");
      if (!var1.hasUUID("Id")) {
         var1.putUUID("Id", UUID.randomUUID());
      }

      return var1.getUUID("Id");
   }

   @Override public InteractionResultHolder<ItemStack> use(Level var1, Player var2, InteractionHand var3) {
      ItemStack var4 = var2.getItemInHand(var3);
      if (!var2.isShiftKeyDown()) {
         return new InteractionResultHolder(InteractionResult.PASS, var4);
      } else {
         if (!var1.isClientSide) {
            identity(var4);
            boolean var5 = !locked(var4);
            var4.getTag().putBoolean("OasmWriteProtect", var5);
            var2.displayClientMessage(Component.literal(SIZE[this.format] + " in floppy  /  " + (var5 ? "Read-only" : "Read/write")), true);
         }

         return new InteractionResultHolder(InteractionResult.SUCCESS, var4);
      }
   }

   @Override public void appendHoverText(ItemStack stack,Level level,List<net.minecraft.network.chat.Component> lines,TooltipFlag flag){
       List<String> text=new java.util.ArrayList<>();addInformation(stack,level,text,flag);
       for(String line:text)lines.add(net.minecraft.network.chat.Component.literal(line));
   }
   public void addInformation(ItemStack var1, Level var2, List<String> var3, TooltipFlag var4) {
      var3.add(KIB[this.format] + " KiB   /   " + (locked(var1) ? "Read-only" : "Read/write"));
      var3.add("Sneak + right-click in air to toggle write protection");
      var3.add("Fits a " + SIZE[this.format] + " in FireWire floppy drive");
   }

   static boolean fits(BlockEntity var0, ItemStack var1) {
      Level var2 = var0.getLevel();
      if (var2 != null && !var1.isEmpty()) {
         Block var3 = var2.getBlockState(var0.getBlockPos()).getBlock();
         return matches(var3, var1);
      } else {
         return true;
      }
   }

   static boolean matches(Block var0, ItemStack var1) {
      int var2 = WideDrive.diskBit(format(var1));
      return var0 instanceof WideDrive var3 ? (var3.mask & var2) != 0 : var2 == 1;
   }

   static int format(ItemStack var0) {
      return var0.getItem() instanceof FloppyMedia var1 ? var1.format : 0;
   }

   static {
      for (int var0 = 4; var0 < 16; var0++) {
         LAYOUTS[var0] = new WideDrive(var0);
      }

      DRIVES = new WideDrive[]{LAYOUTS[4], LAYOUTS[8]};
   }
}
