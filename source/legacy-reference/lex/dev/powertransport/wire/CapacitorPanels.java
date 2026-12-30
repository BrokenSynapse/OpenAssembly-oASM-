package dev.powertransport.wire;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BakedQuadRetextured;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.TextureStitchEvent.Pre;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

@EventBusSubscriber(modid = "superconductingwire", value = Side.CLIENT)
public final class CapacitorPanels {
   private static final TextureAtlasSprite[] PANELS = new TextureAtlasSprite[15];

   @SubscribeEvent
   public static void stitch(Pre event) {
      for (int edges = 0; edges < PANELS.length; edges++) {
         PANELS[edges] = event.getMap().func_174942_a(new ResourceLocation("superconductingwire", "blocks/capacitor_panel_" + edges));
      }
   }

   @SubscribeEvent
   public static void bake(ModelBakeEvent event) {
      for (CapacitorBlock bank : SuperconductingWire.CAPACITORS) {
         ModelResourceLocation model = new ModelResourceLocation(bank.getRegistryName(), "normal");
         IBakedModel base = (IBakedModel)event.getModelRegistry().func_82594_a(model);
         if (base != null) {
            event.getModelRegistry().func_82595_a(model, new CapacitorPanels.ConnectedModel(base, bank.func_176223_P()));
         }
      }
   }

   private static final class ConnectedModel extends BakedModelWrapper<IBakedModel> {
      private final List<List<BakedQuad>> panels = new ArrayList<>(90);

      ConnectedModel(IBakedModel base, IBlockState state) {
         super(base);

         for (EnumFacing face : EnumFacing.field_82609_l) {
            List<BakedQuad> quads = base.func_188616_a(state, face, 0L);

            for (TextureAtlasSprite sprite : CapacitorPanels.PANELS) {
               List<BakedQuad> retextured = new ArrayList<>(quads.size());

               for (BakedQuad quad : quads) {
                  retextured.add(new BakedQuadRetextured(quad, sprite));
               }

               this.panels.add(retextured);
            }
         }
      }

      public List<BakedQuad> func_188616_a(IBlockState state, EnumFacing side, long random) {
         if (side != null && state instanceof IExtendedBlockState) {
            Integer edges = (Integer)((IExtendedBlockState)state).getValue(CapacitorBlock.PANEL_EDGES);
            if (edges == null) {
               return super.func_188616_a(state, side, random);
            } else {
               int mask = edges >>> side.func_176745_a() * 4 & 15;
               return mask == 15 ? super.func_188616_a(state, side, random) : this.panels.get(side.func_176745_a() * 15 + mask);
            }
         } else {
            return super.func_188616_a(state, side, random);
         }
      }
   }
}
