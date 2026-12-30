package dev.industrialoc;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.FriendlyByteBuf;
import com.google.gson.JsonObject;
final class SiliconRecipe extends ShapedRecipe {
   static final RecipeSerializer<SiliconRecipe> SERIALIZER=new RecipeSerializer<>(){
      public SiliconRecipe fromJson(ResourceLocation id,JsonObject json){
         return new SiliconRecipe(RecipeSerializer.SHAPED_RECIPE.fromJson(id,json));
      }
      public SiliconRecipe fromNetwork(ResourceLocation id,FriendlyByteBuf buf){
         return new SiliconRecipe(RecipeSerializer.SHAPED_RECIPE.fromNetwork(id,buf));
      }
      public void toNetwork(FriendlyByteBuf buf,SiliconRecipe recipe){RecipeSerializer.SHAPED_RECIPE.toNetwork(buf,recipe);}
   };
   SiliconRecipe(ShapedRecipe base){super(base.getId(),base.getGroup(),base.category(),base.getWidth(),base.getHeight(),base.getIngredients(),base.getResultItem(RegistryAccess.EMPTY));}
   @Override public RecipeSerializer<?> getSerializer(){return SERIALIZER;}
   @Override public ItemStack assemble(CraftingContainer grid,RegistryAccess regs){
      ItemStack result=super.assemble(grid,regs);
      SiliconPart.bin(result);return result;
   }
}
