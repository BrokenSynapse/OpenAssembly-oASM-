package dev.industrialoc;
@mezz.jei.api.JeiPlugin
public final class OpenAssemblyJei implements mezz.jei.api.IModPlugin {
    public net.minecraft.resources.ResourceLocation getPluginUid(){return ForgeContent.id("assembly");}
    public void onRuntimeAvailable(mezz.jei.api.runtime.IJeiRuntime runtime){
        runtime.getIngredientManager().removeIngredientsAtRuntime(mezz.jei.api.constants.VanillaTypes.ITEM_STACK,ForgeContent.items.values().stream().filter(i->Catalogue.RETIRED.contains(Catalogue.id(i))).map(net.minecraft.world.item.ItemStack::new).toList());
    }
}