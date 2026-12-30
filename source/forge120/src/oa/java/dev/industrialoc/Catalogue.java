package dev.industrialoc;

import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;


import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Groups visible hardware by function. Retired IDs exist for saved worlds and external media only. */
final class Catalogue {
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
      
   }

   public ItemStack createIcon() {
      return new ItemStack(ServerRack.TWO);
   }

   static String id(Item var0) {
      return ForgeContent.key(var0).getPath();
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

   public void displayAllRelevantItems(NonNullList<ItemStack> var1) {
      int var2 = var1.size();
      for(Item item: ForgeContent.items.values()) if(!RETIRED.contains(id(item))) var1.add(new ItemStack(item));
      var1.subList(var2, var1.size())
         .sort(
            Comparator.<ItemStack>comparingInt(var0 -> group(var0.getItem()))
               .thenComparing(var0 -> HardwareItems.spec(var0.getItem(), "Functions"))
               .thenComparing(var0 -> HardwareItems.spec(var0.getItem(), "Socket"))
               .thenComparing(var0 -> HardwareItems.spec(var0.getItem(), "Memory Type"))
               .thenComparingDouble(var0 -> HardwareItems.number(var0.getItem(), "Mbps", 0.0))
               .thenComparing(var0 -> id(var0.getItem()))
         );
   }

   static void organize(ForgeContent.Entries<Item> var0) {
      Catalogue var1 = new Catalogue();

      for (Item var3 : var0) {
         ResourceLocation var4 = ForgeContent.key(var3);
         if (var4 != null && "industrialoc".equals(var4.getNamespace())) {
            String var5 = id(var3);
            if (var5.equals("tm_vb16")) {
               vb16 = var3;
            }

         }
      }
   }
}
