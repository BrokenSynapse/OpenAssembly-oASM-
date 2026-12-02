package dev.industrialoc;

import com.google.gson.JsonObject;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraftforge.common.crafting.IRecipeFactory;
import net.minecraftforge.common.crafting.JsonContext;

/** Roll each manufactured part, including outputs taken by automated crafting. */
public final class SiliconRecipe implements IRecipeFactory {
    public IRecipe parse(JsonContext context, JsonObject json) {
        ShapedRecipes base = ShapedRecipes.deserialize(json);
        return new ShapedRecipes(base.getGroup(), base.getWidth(), base.getHeight(), base.getIngredients(), base.getRecipeOutput()) {
            @Override public ItemStack getCraftingResult(InventoryCrafting grid) {
                ItemStack result = super.getCraftingResult(grid);
                SiliconPart.bin(result);
                return result;
            }
        };
    }
}
