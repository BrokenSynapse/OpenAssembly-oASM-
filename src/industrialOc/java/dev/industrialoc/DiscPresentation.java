package dev.industrialoc;

import javax.vecmath.Matrix4f;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.apache.commons.lang3.tuple.Pair;

public final class DiscPresentation {
    private static final String[] ITEMS = {"devkit_cd", "lua_cd", "openos_lts_cd", "openos_cd", "install_cd"};

    @SubscribeEvent
    public static void register(ModelRegistryEvent event) {
        for (String name : ITEMS) {
            ResourceLocation base = new ResourceLocation("industrialoc", name);
            ModelBakery.registerItemVariants(Item.REGISTRY.getObject(base), base,
                    new ResourceLocation("industrialoc", name + "_gui"));
        }
    }

    @SubscribeEvent
    public static void bake(ModelBakeEvent event) {
        for (String name : ITEMS) {
            ModelResourceLocation key = new ModelResourceLocation("industrialoc:" + name, "inventory");
            IBakedModel full = event.getModelRegistry().getObject(key);
            IBakedModel small = event.getModelRegistry().getObject(
                    new ModelResourceLocation("industrialoc:" + name + "_gui", "inventory"));
            if (full == null || small == null) continue;
            event.getModelRegistry().putObject(key, new BakedModelWrapper<IBakedModel>(full) {
                @Override
                public Pair<? extends IBakedModel, Matrix4f> handlePerspective(ItemCameraTransforms.TransformType type) {
                    return (type == ItemCameraTransforms.TransformType.GUI ? small : full).handlePerspective(type);
                }
            });
        }
    }
}
