package dev.industrialoc;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;


import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

final class HardwareItems {
   private static final String RESOURCE = "/assets/industrialoc/hardware-items.json";
   private static final Map<String, JsonObject> SPECS = readSpecs();
   private static final Map<String, Item> ITEMS = new LinkedHashMap<>();

   private static Map<String, JsonObject> readSpecs() {
      try {
         Object var8;
         try (InputStream stream = HardwareItems.class.getResourceAsStream("/assets/industrialoc/hardware-items.json")) {
            if (stream == null) {
               throw new IllegalStateException("Missing /assets/industrialoc/hardware-items.json");
            }

            JsonObject json = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, JsonObject> result = new LinkedHashMap<>();

            for (Entry<String, JsonElement> entry : json.entrySet()) {
               result.put(entry.getKey(), entry.getValue().getAsJsonObject());
            }

            var8 = result;
         }

         return (Map<String, JsonObject>)var8;
      } catch (IOException var7) {
         throw new IllegalStateException("Could not read hardware catalogue", var7);
      }
   }

   static void register(ForgeContent.Entries<Item> registry) {
      LinkedHashMap specialized = new LinkedHashMap();
      SizedRack.register(specialized);

      for (Item item : new Item[]{
         ServerRack.ONE,
         ServerRack.TWO,
         ServerRack.GENERAL,
         IndustrialOC.MIDBOX.inventoryItem(),
         IndustrialOC.APOLLYON.inventoryItem(),
         IndustrialOC.GPU,
         IndustrialOC.GPU_8800,
         IndustrialOC.TITAN,
         IndustrialOC.QUINTO,
         IndustrialOC.TITAN_S,
         IndustrialOC.TORR,
         IndustrialOC.TORR_B105,
         IndustrialOC.DRIVE,
         IndustrialOC.BROWN32,
         IndustrialOC.VELOCIREX,
         IndustrialOC.X30K,
         IndustrialOC.SIMTONGUE,
         IndustrialOC.EEPROM,
         IndustrialOC.BUS
      }) {
         specialized.put(ForgeContent.key(item).getPath(), item);
      }

      SPECS.forEach(
         (id, spec) -> {
            Item itemx = (Item)specialized.get(id);
            if (itemx == null) {
               String name = spec.get("name").getAsString();
               String type = spec.get("type").getAsString();
               itemx = ForgeContent.name(!type.equals("CPU") && !type.equals("RAM") ? new HardwareItems.CatalogueItem(name,type) : new HardwareItems.BinnedCatalogueItem(name),id);
            }

            if (!registry.containsKey(ForgeContent.key(itemx))) {
               registry.register(itemx);
            } else if (registry.getValue(ForgeContent.key(itemx)) != itemx) {
               throw new IllegalStateException("Conflicting hardware item " + ForgeContent.key(itemx));
            }

            ITEMS.put(id, itemx);
         }
      );
      Catalogue.organize(registry);
   }

   static Iterable<Item> items() {
      return ITEMS.values();
   }

   private static JsonObject definition(Item item) {
      ResourceLocation id = ForgeContent.key(item);
      return id != null && "industrialoc".equals(id.getNamespace()) ? SPECS.get(id.getPath()) : null;
   }

   // Firmware and guest reports consume plain text. A dedicated server may have no item translations.
   static String displayName(ItemStack stack) {
      String text = stack.getHoverName().getString();
      if (stack.hasCustomHoverName() || !text.equals(stack.getDescriptionId())) return text;
      JsonObject hardware = definition(stack.getItem());
      return hardware == null ? text : hardware.get("name").getAsString();
   }

   static boolean is(Item item, String type) {
      JsonObject definition = definition(item);
      return definition != null && type.equals(definition.get("type").getAsString());
   }

   static String spec(Item item, String field) {
      JsonObject definition = definition(item);
      if (definition == null) {
         return "";
      } else {
         JsonElement value = definition.getAsJsonObject("specs").get(field);
         return value == null ? "" : value.getAsString();
      }
   }

   static double number(Item item, String field, double fallback) {
      String value = spec(item, field);
      if (value.isEmpty()) {
         return fallback;
      } else {
         try {
            return Double.parseDouble(value.replace(",", ""));
         } catch (NumberFormatException var6) {
            return fallback;
         }
      }
   }

   static int kibibytes(Item item, String field) {
      String value = spec(item, field);
      if (!value.endsWith("MiB") && !value.endsWith("KiB")) {
         return 0;
      } else {
         try {
            return (int)Math.round(Double.parseDouble(value.substring(0, value.length() - 3).strip()) * (value.endsWith("MiB") ? 1024 : 1));
         } catch (NumberFormatException var4) {
            return 0;
         }
      }
   }

   static void appendSpecs(ItemStack stack, List<String> lines) {
      StorageTags.describe(stack, lines);
      ResourceLocation id = ForgeContent.key(stack.getItem());
      if (id != null && "industrialoc".equals(id.getNamespace())) {
         JsonObject spec = SPECS.get(id.getPath());
         if (spec != null) {
            JsonObject fields = spec.getAsJsonObject("specs");

            for (Entry<String, JsonElement> field : fields.entrySet()) {
               String value = field.getValue().getAsString();
               if (!value.equalsIgnoreCase("N/A")) {
                  lines.add("Description".equals(field.getKey()) ? value : field.getKey() + ": " + value);
               }
            }
         }
      }
   }

   private static final class BinnedCatalogueItem extends SiliconPart.Binned {
      private final String name;

      BinnedCatalogueItem(String name) {
         this.name = name;
      }

      public net.minecraft.network.chat.Component getName(ItemStack stack) {
         return net.minecraft.network.chat.Component.literal(this.name);
      }
   }

   private static class CatalogueItem extends PartItem {
      private final String name;

      CatalogueItem(String name,String type) {
         super(type.equals("Cable")?64:1);
         this.name = name;
      }

      public net.minecraft.network.chat.Component getName(ItemStack stack) {
         return net.minecraft.network.chat.Component.literal(this.name);
      }
   }
}
