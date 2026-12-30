package dev.industrialoc;


import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;


import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.eventbus.api.SubscribeEvent;



import org.apache.commons.lang3.tuple.Pair;

import net.minecraftforge.client.event.ModelEvent;
public final class DiscPresentation {
   private static final String[] ITEMS = new String[]{"devkit_cd", "install_cd"};

   static void register(ModelEvent.RegisterAdditional event) {
      for(String name:ITEMS) event.register(new ResourceLocation("industrialoc","item/"+name+"_gui"));
   }
   static void bake(ModelEvent.ModifyBakingResult event) {
      for (String name:ITEMS) {
         var key = new ModelResourceLocation(new ResourceLocation("industrialoc",name),"inventory");
         var full=event.getModels().get(key);
         var small=event.getModels().get(new ResourceLocation("industrialoc","item/"+name+"_gui"));
         if(full!=null && small!=null)event.getModels().put(key,new BakedModelWrapper<BakedModel>(full){
             @Override public BakedModel applyTransform(net.minecraft.world.item.ItemDisplayContext type,com.mojang.blaze3d.vertex.PoseStack stack,boolean left){
                return (type==net.minecraft.world.item.ItemDisplayContext.GUI?small:full).applyTransform(type,stack,left);
             }
         });
      }
   }
}
