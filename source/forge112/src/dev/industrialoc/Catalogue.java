package dev.industrialoc;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.registries.IForgeRegistry;

/** Groups visible hardware by function. Retired IDs exist for saved worlds and external media only. */
final class Catalogue extends CreativeTabs {
   static Item vb16;
   static final Set<String> RETIRED = Set.of("openos_lts_cd","lua_cd","burmese_cd","python_cd","ubermacro_z11","timax_psy_7915x","rack_motherboard","socket370_board","server_motherboard","bitmax_z5","timax_s1540","buffered_dimm","memory_t4","memory_t45","tm_vb16", "server_rack", "chassis_4u", "openos_cd", "stitch_cd", "vm_memory", "patch_cable");
   private static final List<String> TYPES = List.of(
      "Case", "Rack", "Chassis", "Module", "Motherboard", "CPU", "RAM", "Power Supply", "GPU", "Expansion", "HDD", "SSD", "Firmware", "Cable"
   );
   private static final List<String> LEADS = List.of(
      "lead_cat3",
      "lead_cat5",
      "lead_cat5e",
      "lead_cat6",
      "lead_cat6a",
      "lead_cat8",
      "lead_rg11",
      "lead_dac",
      "lead_active",
      "lead_aoc",
      "lead_mmf",
      "lead_smf",
      "vga_cable",
      "lead_svideo",
      "lead_composite",
      "lead_da15",
      "lead_trs",
      "lead_rca",
      "lead_optical",
      "peripheral_cable",
      "lead_ps2",
      "bus_cable",
      "lead_iec"
   );

   Catalogue() {
      super("industrialoc");
   }

   public ItemStack func_78016_d() {
      return new ItemStack(ServerRack.TWO);
   }

   static String id(Item var0) {
      return var0.getRegistryName().func_110623_a();
   }

   static int group(Item var0) {
      String var1 = id(var0);
      if (LEADS.contains(var1)) {
         return 200 + LEADS.indexOf(var1);
      } else if (var1.endsWith("_cd") || var1.endsWith("_disc")) {
         return 170;
      } else if (var1.contains("speaker") || var1.equals("trs_box")) {
         return 153;
      } else if (var1.endsWith("_plate") || var1.endsWith("_outlet")) {
         return 152;
      } else if (var1.contains("monitor") || var1.equals("model_f") || var1.equals("boom_mouse") || var1.equals("office_chair")) {
         return 151;
      } else if (var1.startsWith("floppy_drive") || var1.equals("cdrom")) {
         return 150;
      } else if (var1.startsWith("floppy_")) {
         return 171;
      } else if (var1.equals("case")) {
         return 0;
      } else if (!var1.equals("ethernet_switch") && !var1.equals("satellite_relay")) {
         for (int var2 = 0; var2 < TYPES.size(); var2++) {
            if (HardwareItems.is(var0, TYPES.get(var2))) {
               return var2 * 10;
            }
         }

         return 160;
      } else {
         return 30;
      }
   }

   public void func_78018_a(NonNullList<ItemStack> var1) {
      int var2 = var1.size();
      super.func_78018_a(var1);
      var1.subList(var2, var1.size())
         .sort(
            Comparator.<ItemStack>comparingInt(var0 -> group(var0.func_77973_b()))
               .thenComparing(var0 -> HardwareItems.spec(var0.func_77973_b(), "Functions"))
               .thenComparing(var0 -> HardwareItems.spec(var0.func_77973_b(), "Socket"))
               .thenComparing(var0 -> HardwareItems.spec(var0.func_77973_b(), "Memory Type"))
               .thenComparingDouble(var0 -> HardwareItems.number(var0.func_77973_b(), "Mbps", 0.0))
               .thenComparing(var0 -> id(var0.func_77973_b()))
         );
   }

   static void organize(IForgeRegistry<Item> var0) {
      Catalogue var1 = new Catalogue();

      for (Item var3 : var0) {
         ResourceLocation var4 = var3.getRegistryName();
         if (var4 != null && "industrialoc".equals(var4.func_110624_b())) {
            String var5 = id(var3);
            if (var5.equals("tm_vb16")) {
               vb16 = var3;
            }

            Catalogue var6 = RETIRED.contains(var5) ? null : var1;
            if (var3 instanceof ItemBlock var7) {
               var7.func_179223_d().func_149647_a(var6);
            }

            var3.func_77637_a(var6);
            if (var5.endsWith("_cable") || HardwareItems.is(var3, "Cable")) {
               var3.func_77625_d(64);
            }
         }
      }
   }
}
