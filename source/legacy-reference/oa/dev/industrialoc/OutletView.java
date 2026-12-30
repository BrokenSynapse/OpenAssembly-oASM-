package dev.industrialoc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.registry.IRegistry;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.fml.client.registry.ClientRegistry;

public final class OutletView extends BakedModelWrapper<IBakedModel> {
   static void models() {
      ModelLoader.setCustomModelResourceLocation(
         Item.func_150898_a(OfficeChair.INSTANCE), 0, new ModelResourceLocation(OfficeChair.INSTANCE.getRegistryName(), "inventory")
      );

      for (DeskInput var1 : DeskInput.ITEMS) {
         ModelLoader.setCustomModelResourceLocation(Item.func_150898_a(var1), 0, new ModelResourceLocation(var1.getRegistryName(), "inventory"));
      }

      if (IndustrialOC.HAS_OC) {
         ClientRegistry.bindTileEntitySpecialRenderer(OcFloppyTray.class, new TileEntitySpecialRenderer<TileEntity>() {
            public void func_192841_a(TileEntity var1, double var2, double var4, double var6, float var8, int var9, float var10) {
            }
         });

         for (WideDrive var3 : FloppyMedia.DRIVES) {
            ModelLoader.setCustomModelResourceLocation(Item.func_150898_a(var3), 0, new ModelResourceLocation(var3.getRegistryName(), "inventory"));
         }

         for (FloppyMedia var14 : FloppyMedia.DISKS) {
            ModelLoader.setCustomModelResourceLocation(var14, 0, new ModelResourceLocation(var14.getRegistryName(), "inventory"));
         }
      }

      for (DeskAudio var10 : DeskAudio.SPEAKERS) {
         ModelLoader.setCustomModelResourceLocation(Item.func_150898_a(var10), 0, new ModelResourceLocation(var10.getRegistryName(), "inventory"));
      }

      for (Outlet var15 : Outlet.PLATES) {
         ModelLoader.setCustomModelResourceLocation(Item.func_150898_a(var15), 0, new ModelResourceLocation(var15.getRegistryName(), "inventory"));
      }

      ModelLoader.setCustomModelResourceLocation(
         Item.func_150898_a(Outlet.INSTANCE), 0, new ModelResourceLocation(Outlet.INSTANCE.getRegistryName(), "inventory")
      );
   }

   private OutletView(IBakedModel var1) {
      super(var1);
   }

   public static void bake(ModelBakeEvent var0) {
      CrtView.bake(var0);
      IRegistry var1 = var0.getModelRegistry();

      for (Outlet[] var5 : new Outlet[][]{{Outlet.INSTANCE}, Outlet.PLATES}) {
         for (Outlet var9 : var5) {
            for (String var13 : new String[]{"north", "south", "west", "east"}) {
               ModelResourceLocation var14 = new ModelResourceLocation(var9.getRegistryName(), "facing=" + var13);
               IBakedModel var15 = (IBakedModel)var1.func_82594_a(var14);
               if (var15 != null && !(var15 instanceof OutletView)) {
                  var1.func_82595_a(var14, new OutletView(var15));
               }
            }
         }
      }
   }

   public List<BakedQuad> func_188616_a(IBlockState var1, EnumFacing var2, long var3) {
      List var5 = this.originalModel.func_188616_a(var1, var2, var3);
      if (var1 instanceof IExtendedBlockState var6) {
         IBlockState var7 = (IBlockState)var6.getValue(Outlet.WALL);
         if (var7 != null && !(var7.func_177230_c() instanceof Outlet)) {
            IBakedModel var8 = Minecraft.func_71410_x().func_175602_ab().func_184389_a(var7);
            List var9 = var8.func_188616_a(var7, var2, var3);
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
