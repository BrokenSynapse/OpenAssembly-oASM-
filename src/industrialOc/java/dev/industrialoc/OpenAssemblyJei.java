package dev.industrialoc;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import net.minecraft.item.ItemStack;

@JEIPlugin
public final class OpenAssemblyJei implements IModPlugin {
    @Override public void register(IModRegistry registry) {
        registry.getJeiHelpers().getIngredientBlacklist()
                .addIngredientToBlacklist(new ItemStack(IndustrialOC.VM_MEMORY));
    }
}
