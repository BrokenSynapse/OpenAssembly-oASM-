package dev.industrialoc;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

final class SiliconPart extends Item {
   static final String BIN = "IOCFactoryBin";

   public void func_77622_d(ItemStack stack, World world, EntityPlayer player) {
      if (!world.field_72995_K) {
         bin(stack);
      }
   }

   public void func_77624_a(ItemStack stack, World world, List<String> lines, ITooltipFlag flag) {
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
      NBTTagCompound tag = stack.func_77978_p();
      if (tag == null) {
         tag = new NBTTagCompound();
         stack.func_77982_d(tag);
      }

      if (!tag.func_150297_b("IOCFactoryBin", 3)) {
         tag.func_74768_a("IOCFactoryBin", ThreadLocalRandom.current().nextInt(750, 1251));
      }

      return Math.max(750, Math.min(1250, tag.func_74762_e("IOCFactoryBin")));
   }

   static double cpuLoad(int base, double speed, int bin) {
      if (speed <= 1.0) {
         return base * speed;
      } else {
         double headroom = bin >= 1249 ? 16 + (bin - 1249) * 4 : 0.4 + 0.6 * (bin - 750) / 498.0;
         return base * (1.0 + Math.pow((speed - 1.0) / headroom, 2.0));
      }
   }

   static class Binned extends Item {
      public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound capabilities) {
         if (!stack.func_190926_b()) {
            SiliconPart.bin(stack);
         }

         return super.initCapabilities(stack, capabilities);
      }

      public void func_150895_a(CreativeTabs tab, NonNullList<ItemStack> items) {
         int previous = items.size();
         super.func_150895_a(tab, items);

         for (int i = previous; i < items.size(); i++) {
            ((ItemStack)items.get(i)).func_77982_d(null);
         }
      }
   }
}
