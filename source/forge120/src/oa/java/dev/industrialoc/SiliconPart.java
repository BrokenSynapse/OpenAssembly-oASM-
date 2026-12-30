package dev.industrialoc;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

final class SiliconPart extends PartItem {
   static final String BIN = "IOCFactoryBin";

   @Override public void onCraftedBy(ItemStack stack, Level world, Player player) {
      if (!world.isClientSide) {
         bin(stack);
      }
   }

   @Override public void appendHoverText(ItemStack stack,Level level,List<net.minecraft.network.chat.Component> lines,TooltipFlag flag){
       List<String> text=new java.util.ArrayList<>();addInformation(stack,level,text,flag);
       for(String line:text)lines.add(net.minecraft.network.chat.Component.literal(line));
   }
   public void addInformation(ItemStack stack, Level world, List<String> lines, TooltipFlag flag) {
      if (this == IndustrialOC.Z11) {
         lines.add("100 MHz FSB | 2 CPU sockets | 16 DIMMs");
         lines.add("3 GPU or expansion slots + 2 expansion-only slots | 8 drives");
      } else if (this == IndustrialOC.PSY) {
         lines.add("200 MHz (100 MHz x 2.0) | 8 cores / 32 threads | SMT4");
      } else if (this == IndustrialOC.TIMAX) {
         lines.add("266 MHz (133 MHz x 2.0) | 2 cores / 4 threads | SMT2");
      } else if (this == IndustrialOC.BITMAX) {
         lines.add("297 MHz (66 MHz x 4.5) | 1 core / 1 thread");
      }
   }

   static int bin(ItemStack stack) {
      CompoundTag tag = stack.getTag();
      if (tag == null) {
         tag = new CompoundTag();
         stack.setTag(tag);
      }

      if (!tag.contains("IOCFactoryBin", 3)) {
         tag.putInt("IOCFactoryBin", ThreadLocalRandom.current().nextInt(750, 1251));
      }

      return Math.max(750, Math.min(1250, tag.getInt("IOCFactoryBin")));
   }

   static double cpuLoad(int base, double speed, int bin) {
      if (speed <= 1.0) {
         return base * speed;
      } else {
         double headroom = bin >= 1249 ? 16 + (bin - 1249) * 4 : 0.4 + 0.6 * (bin - 750) / 498.0;
         return base * (1.0 + Math.pow((speed - 1.0) / headroom, 2.0));
      }
   }

   static class Binned extends PartItem {
      public ICapabilityProvider initCapabilities(ItemStack stack, CompoundTag capabilities) {
         if (!stack.isEmpty()) {
            SiliconPart.bin(stack);
         }

         return super.initCapabilities(stack, capabilities);
      }

   }
}
