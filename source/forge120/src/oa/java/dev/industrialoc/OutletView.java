package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;

import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;




import net.minecraftforge.client.model.data.*;
import java.util.ArrayList;
import java.util.List;

final class OutletView extends BakedModelWrapper<BakedModel> {
   private OutletView(BakedModel var1) {super(var1);}
   public static void bake(ModelEvent.ModifyBakingResult var0) {
      CrtView.bake(var0);
      var var1 = var0.getModels();

      for (Outlet[] var5 : new Outlet[][]{{Outlet.INSTANCE}, Outlet.PLATES}) {
         for (Outlet var9 : var5) {
            for (String var13 : new String[]{"north", "south", "west", "east"}) {
               ModelResourceLocation var14 = new ModelResourceLocation(ForgeContent.key(var9), "facing=" + var13);
               BakedModel var15 = (BakedModel)var1.get(var14);
               if (var15 != null && !(var15 instanceof OutletView)) {
                  var1.put(var14, new OutletView(var15));
               }
            }
         }
      }
   }

   private static final ModelProperty<BlockState> PROP=new ModelProperty<>();
   @Override public ModelData getModelData(net.minecraft.world.level.BlockAndTintGetter level,net.minecraft.core.BlockPos pos, BlockState state, ModelData data){
      var face=state.getValue(FacingHardwareBlock.FACING);
      var counts=new java.util.LinkedHashMap<BlockState,Integer>();
      BlockState wall=net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
      int best=0;
      for(Direction d:List.of(face.getClockWise(),face.getCounterClockWise(),Direction.UP,Direction.DOWN)){
         var at=pos.relative(d);var choice=level.getBlockState(at);
         if(choice.getBlock() instanceof Outlet || !choice.isCollisionShapeFullBlock(level,at) || choice.hasBlockEntity())continue;
         int count=counts.merge(choice,1,Integer::sum);
         if(count>best){best=count;wall=choice;}
      }
      return data.derive().with(PROP,wall).build();
   }
   @Override public List<BakedQuad> getQuads(BlockState var1, Direction var2, net.minecraft.util.RandomSource var3, net.minecraftforge.client.model.data.ModelData data, net.minecraft.client.renderer.RenderType layer) {
      List var5 = this.originalModel.getQuads(var1, var2, var3);
      if (data.has(PROP)) {
         BlockState var7 = (BlockState)data.get(PROP);
         if (var7 != null && !(var7.getBlock() instanceof Outlet)) {
            BakedModel var8 = Minecraft.getInstance().getBlockRenderer().getBlockModel(var7);
            List var9 = var8.getQuads(var7, var2, var3);
            if (var5.isEmpty()) {
               return var9;
            } else if (var9.isEmpty()) {
               return var5;
            } else {
               ArrayList var10 = new ArrayList(var9.size() + var5.size());
               var10.addAll(var9);
               var10.addAll(var5);
               return var10;
            }
         } else {
            return var5;
         }
      } else {
         return var5;
      }
   }
}
