package dev.industrialoc;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;


import net.minecraftforge.client.model.data.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class CrtView extends BakedModelWrapper<BakedModel> {
   private final List<List<BakedQuad>> speakers;

   private CrtView(BakedModel var1, List<List<BakedQuad>> var2) {
      super(var1);
      this.speakers = var2;
   }

   static void bake(ModelEvent.ModifyBakingResult var0) {
      var var1 = var0.getModels();

      for (Direction var3 : List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST)) {
         String var4 = "facing=" + var3.name().toLowerCase(Locale.ROOT);
         ArrayList var5 = new ArrayList();

         for (int var6 = 0; var6 < 2; var6++) {
            for (String var8 : List.of("desk_speaker", "desk_speaker_rca")) {
               BakedModel var9 = (BakedModel)var1.get(new ModelResourceLocation(new ResourceLocation("industrialoc", var8), var4));
               ArrayList var10 = new ArrayList();
               if (var9 != null) {
                  for (BakedQuad var12 : var9.getQuads(null, null, net.minecraft.util.RandomSource.create(0L))) {
                     var10.add(transform(var12, var3.getOpposite(), var6));
                  }
               }

               var5.add(List.copyOf(var10));
            }
         }

         for (int var13 = 2; var13 < 5; var13++) {
            String var15 = var13 == 2 ? "model_f" : "boom_mouse";
            BakedModel var17 = (BakedModel)var1.get(new ModelResourceLocation(new ResourceLocation("industrialoc", var15), var4));
            ArrayList var19 = new ArrayList();
            if (var17 != null) {
               for (BakedQuad var22 : var17.getQuads(null, null, net.minecraft.util.RandomSource.create(0L))) {
                  var19.add(transform(var22, var3.getOpposite(), var13));
               }
            }

            var5.add(List.copyOf(var19));
         }

         for (String var16 : List.of(var4 + ",input=true", var4 + ",input=false", var4)) {
            ModelResourceLocation var18 = new ModelResourceLocation(new ResourceLocation("industrialoc", "crt_monitor"), var16);
            BakedModel var20 = (BakedModel)var1.get(var18);
            if (var20 != null && !(var20 instanceof CrtView)) {
               var1.put(var18, new CrtView(var20, var5));
            }
         }
      }
   }

   static BakedQuad transform(BakedQuad var0, Direction var1, int var2) {
      int[] var3 = (int[])var0.getVertices().clone();
      int var4 = var1.getStepX();
      int var5 = var1.getStepZ();

      for (int var6 = 0; var6 < var3.length; var6 += var3.length / 4) {
         double var7 = Float.intBitsToFloat(var3[var6]) - 0.5;
         double var9 = Float.intBitsToFloat(var3[var6 + 2]) - 0.5;
         double var11 = var7 * var5 - var9 * var4;
         double var13 = var7 * var4 + var9 * var5;
         double var15 = Desk.speakerX(var2, var11, var13);
         double var17 = Desk.speakerZ(var2, var11, var13);
         if (var2 >= 2) {
            var15 = var11 + (var2 == 2 ? 0.0 : (var2 == 3 ? 0.40375 : -0.40375));
            var17 = var13 + -0.361875;
         }

         var3[var6] = Float.floatToRawIntBits((float)(0.5 + var15 * var5 + var17 * var4));
         if (var2 < 2) {
            var3[var6 + 1] = Float.floatToRawIntBits((float)(Float.intBitsToFloat(var3[var6 + 1]) * 0.72));
         }

         var3[var6 + 2] = Float.floatToRawIntBits((float)(0.5 - var15 * var4 + var17 * var5));
      }

      return new BakedQuad(var3, var0.getTintIndex(), var0.getDirection(), var0.getSprite(), var0.isShade(), var0.hasAmbientOcclusion());
   }

   private static final ModelProperty<Integer> PROP=new ModelProperty<>();
   @Override public ModelData getModelData(net.minecraft.world.level.BlockAndTintGetter level,net.minecraft.core.BlockPos pos, BlockState state, ModelData data){
      return data.derive().with(PROP,CrtDesk.pair(level,pos)).build();
   }
   @Override public List<BakedQuad> getQuads(BlockState var1, Direction var2, net.minecraft.util.RandomSource var3, net.minecraftforge.client.model.data.ModelData data, net.minecraft.client.renderer.RenderType layer) {
      List var5 = this.originalModel.getQuads(var1, var2, var3);
      if (var2 == null && data.has(PROP)) {
         Integer var7 = (Integer)data.get(PROP);
         if (var7 != null && var7 != 0) {
            ArrayList var8 = new ArrayList(var5);

            for (int var9 = 0; var9 < 2; var9++) {
               int var10 = CrtDesk.type(var7, var9);
               if (var10 != 0) {
                  var8.addAll(this.speakers.get(2 * var9 + var10 - 1));
               }
            }

            if ((var7 & 16) != 0) {
               var8.addAll(this.speakers.get(4));
            }

            if ((var7 & 32) != 0) {
               var8.addAll(this.speakers.get(5));
            }

            if ((var7 & 64) != 0) {
               var8.addAll(this.speakers.get(6));
            }

            return var8;
         } else {
            return var5;
         }
      } else {
         return var5;
      }
   }
}
