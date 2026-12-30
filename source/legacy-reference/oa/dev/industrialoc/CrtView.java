package dev.industrialoc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.IRegistry;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.common.property.IExtendedBlockState;

final class CrtView extends BakedModelWrapper<IBakedModel> {
   private final List<List<BakedQuad>> speakers;

   private CrtView(IBakedModel var1, List<List<BakedQuad>> var2) {
      super(var1);
      this.speakers = var2;
   }

   static void bake(ModelBakeEvent var0) {
      IRegistry var1 = var0.getModelRegistry();

      for (EnumFacing var3 : List.of(EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST)) {
         String var4 = "facing=" + var3.name().toLowerCase(Locale.ROOT);
         ArrayList var5 = new ArrayList();

         for (int var6 = 0; var6 < 2; var6++) {
            for (String var8 : List.of("desk_speaker", "desk_speaker_rca")) {
               IBakedModel var9 = (IBakedModel)var1.func_82594_a(new ModelResourceLocation(new ResourceLocation("industrialoc", var8), var4));
               ArrayList var10 = new ArrayList();
               if (var9 != null) {
                  for (BakedQuad var12 : var9.func_188616_a(null, null, 0L)) {
                     var10.add(transform(var12, var3.func_176734_d(), var6));
                  }
               }

               var5.add(List.copyOf(var10));
            }
         }

         for (int var13 = 2; var13 < 5; var13++) {
            String var15 = var13 == 2 ? "model_f" : "boom_mouse";
            IBakedModel var17 = (IBakedModel)var1.func_82594_a(new ModelResourceLocation(new ResourceLocation("industrialoc", var15), var4));
            ArrayList var19 = new ArrayList();
            if (var17 != null) {
               for (BakedQuad var22 : var17.func_188616_a(null, null, 0L)) {
                  var19.add(transform(var22, var3.func_176734_d(), var13));
               }
            }

            var5.add(List.copyOf(var19));
         }

         for (String var16 : List.of(var4 + ",input=true", var4 + ",input=false", var4)) {
            ModelResourceLocation var18 = new ModelResourceLocation(new ResourceLocation("industrialoc", "crt_monitor"), var16);
            IBakedModel var20 = (IBakedModel)var1.func_82594_a(var18);
            if (var20 != null && !(var20 instanceof CrtView)) {
               var1.func_82595_a(var18, new CrtView(var20, var5));
            }
         }
      }
   }

   static BakedQuad transform(BakedQuad var0, EnumFacing var1, int var2) {
      int[] var3 = (int[])var0.func_178209_a().clone();
      int var4 = var1.func_82601_c();
      int var5 = var1.func_82599_e();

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

      return new BakedQuad(var3, var0.func_178211_c(), var0.func_178210_d(), var0.func_187508_a(), var0.shouldApplyDiffuseLighting(), var0.getFormat());
   }

   public List<BakedQuad> func_188616_a(IBlockState var1, EnumFacing var2, long var3) {
      List var5 = this.originalModel.func_188616_a(var1, var2, var3);
      if (var2 == null && var1 instanceof IExtendedBlockState var6) {
         Integer var7 = (Integer)var6.getValue(CrtDesk.PAIR);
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
