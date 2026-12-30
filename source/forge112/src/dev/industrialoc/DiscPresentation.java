package dev.industrialoc;

import javax.vecmath.Matrix4f;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelBakery;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.apache.commons.lang3.tuple.Pair;

public final class DiscPresentation {
   private static final String[] ITEMS = new String[]{"devkit_cd", "install_cd"};

   @SubscribeEvent
   public static void register(ModelRegistryEvent event) {
      for (String name : ITEMS) {
         ResourceLocation base = new ResourceLocation("industrialoc", name);
         ModelBakery.registerItemVariants(
            (Item)Item.field_150901_e.func_82594_a(base), new ResourceLocation[]{base, new ResourceLocation("industrialoc", name + "_gui")}
         );
      }
   }

   @SubscribeEvent
   public static void bake(ModelBakeEvent event) {
      for (String name : ITEMS) {
         ModelResourceLocation key = new ModelResourceLocation("industrialoc:" + name, "inventory");
         final IBakedModel full = (IBakedModel)event.getModelRegistry().func_82594_a(key);
         final IBakedModel small = (IBakedModel)event.getModelRegistry().func_82594_a(new ModelResourceLocation("industrialoc:" + name + "_gui", "inventory"));
         if (full != null && small != null) {
            event.getModelRegistry().func_82595_a(key, new BakedModelWrapper<IBakedModel>(full) {
               public Pair<? extends IBakedModel, Matrix4f> handlePerspective(TransformType type) {
                  return (type == TransformType.GUI ? small : full).handlePerspective(type);
               }
            });
         }
      }
   }
}
