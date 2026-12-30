package dev.industrialoc;

import com.google.gson.JsonObject;
import java.util.Objects;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.util.NonNullList;
import net.minecraftforge.common.crafting.IRecipeFactory;
import net.minecraftforge.common.crafting.JsonContext;

public final class SiliconRecipe implements IRecipeFactory {
   public IRecipe parse(JsonContext context, JsonObject json) {
      ShapedRecipes base = ShapedRecipes.func_193362_a(json);
      return new ShapedRecipes(base.func_193358_e(), base.func_192403_f(), base.func_192404_g(), base.func_192400_c(), base.func_77571_b()) {
         {
            Objects.requireNonNull(SiliconRecipe.this);
         }

         public ItemStack func_77572_b(InventoryCrafting grid) {
            ItemStack result = super.func_77572_b(grid);
            SiliconPart.bin(result);
            return result;
         }
      };
   }
}
