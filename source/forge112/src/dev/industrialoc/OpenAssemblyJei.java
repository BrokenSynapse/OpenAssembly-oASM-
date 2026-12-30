package dev.industrialoc;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import net.minecraft.item.ItemStack;

@JEIPlugin
public final class OpenAssemblyJei implements IModPlugin {
   public void register(IModRegistry registry) {
      for (String id : Catalogue.RETIRED) {
         net.minecraft.item.Item item = net.minecraftforge.fml.common.registry.ForgeRegistries.ITEMS
            .getValue(new net.minecraft.util.ResourceLocation("industrialoc", id));
         if (item != null) registry.getJeiHelpers().getIngredientBlacklist().addIngredientToBlacklist(new ItemStack(item));
      }
   }
}
