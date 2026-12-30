package dev.industrialoc;

import cofh.redstoneflux.api.IEnergyReceiver;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map.Entry;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.event.RegistryEvent.Register;
import net.minecraftforge.fml.common.Optional.Interface;
import net.minecraftforge.fml.common.registry.GameRegistry;

public final class Outlet extends FacingHardwareBlock {
   static final IUnlistedProperty<IBlockState> WALL = new IUnlistedProperty<IBlockState>() {
      public String getName() {
         return "wall";
      }

      public Class<IBlockState> getType() {
         return IBlockState.class;
      }

      public boolean isValid(IBlockState var1) {
         return var1 != null;
      }

      public String valueToString(IBlockState var1) {
         return String.valueOf(var1);
      }
   };
   static final Outlet INSTANCE = new Outlet();
   static final Outlet[] PLATES = new Outlet[]{new Outlet("coax_plate", "F"), new Outlet("rj45_plate", "RJ45"), new Outlet("qsfp_plate", "QSFP")};
   final String plug;

   @Override
   protected BlockStateContainer func_180661_e() {
      return new ExtendedBlockState(this, new IProperty[]{FACING}, new IUnlistedProperty[]{WALL});
   }

   public IBlockState getExtendedState(IBlockState var1, IBlockAccess var2, BlockPos var3) {
      if (var1 instanceof IExtendedBlockState var4) {
         EnumFacing var5 = (EnumFacing)var1.func_177229_b(FACING);
         LinkedHashMap var6 = new LinkedHashMap();
         EnumFacing var7 = var5.func_82601_c() == 0 ? EnumFacing.WEST : EnumFacing.NORTH;

         for (EnumFacing var11 : new EnumFacing[]{var7, var7.func_176734_d(), EnumFacing.UP, EnumFacing.DOWN}) {
            BlockPos var12 = var3.func_177972_a(var11);
            IBlockState var13 = var2.func_180495_p(var12);
            if (!(var13.func_177230_c() instanceof Outlet)
               && var13.func_185901_i() == EnumBlockRenderType.MODEL
               && var13.func_185913_b()
               && !var13.func_177230_c().hasTileEntity(var13)) {
               var6.merge(var13, 1, Integer::sum);
            }
         }

         IBlockState var14 = var6.entrySet().stream().max(Entry.comparingByValue()).map(Entry::getKey).orElseGet(() -> Block.func_149729_e(1).func_176223_P());
         return var4.withProperty(WALL, var14);
      } else {
         return var1;
      }
   }

   Outlet() {
      this("wall_outlet", "IEC");
   }

   Outlet(String var1, String var2) {
      this.plug = var2;
      this.setRegistryName("industrialoc", var1);
      this.func_149663_c("industrialoc." + var1);
      this.func_149647_a(CreativeTabs.field_78028_d);
      this.func_149711_c(1.5F);
   }

   static void blocks(Register<Block> var0) {
      var0.getRegistry().register(OfficeChair.INSTANCE);
      if (IndustrialOC.HAS_OC) {
         for (WideDrive var4 : FloppyMedia.LAYOUTS) {
            if (var4 != null) {
               var0.getRegistry().register(var4);
            }
         }
      }

      var0.getRegistry().register(INSTANCE);

      for (Outlet var12 : PLATES) {
         var0.getRegistry().register(var12);
      }

      var0.getRegistry().register(DeskAudio.DAC);

      for (DeskInput var9 : DeskInput.ITEMS) {
         var0.getRegistry().register(var9);
      }

      for (DeskAudio var10 : DeskAudio.SPEAKERS) {
         var0.getRegistry().register(var10);
      }
   }

   static void items(Register<Item> var0) {
      var0.getRegistry().register((Item)new ItemBlock(OfficeChair.INSTANCE).setRegistryName(OfficeChair.INSTANCE.getRegistryName()));

      for (DeskInput var2 : DeskInput.ITEMS) {
         var0.getRegistry().register((Item)new ItemBlock(var2).setRegistryName(var2.getRegistryName()));
      }

      if (IndustrialOC.HAS_OC) {
         for (WideDrive var4 : FloppyMedia.DRIVES) {
            var0.getRegistry().register((Item)new ItemBlock(var4).setRegistryName(var4.getRegistryName()));
         }

         for (FloppyMedia var15 : FloppyMedia.DISKS) {
            var0.getRegistry().register(var15);
         }
      }

      for (Outlet var16 : PLATES) {
         var0.getRegistry().register((Item)new ItemBlock(var16).setRegistryName(var16.getRegistryName()));
      }

      for (DeskAudio var12 : DeskAudio.SPEAKERS) {
         var0.getRegistry().register((Item)new ItemBlock(var12).setRegistryName(var12.getRegistryName()));
      }

      var0.getRegistry().register((Item)new ItemBlock(INSTANCE).setRegistryName(INSTANCE.getRegistryName()));
   }

   static void init() {
      OfficeChair.init();
      if (IndustrialOC.HAS_OC) {
         FloppyDriver.install();
      }

      GameRegistry.registerTileEntity(Outlet.Through.class, new ResourceLocation("industrialoc", "wall_plate"));
      GameRegistry.registerTileEntity(Outlet.Socket.class, new ResourceLocation("industrialoc", "wall_outlet"));
   }

   @Override
   public IBlockState func_180642_a(World var1, BlockPos var2, EnumFacing var3, float var4, float var5, float var6, int var7, EntityLivingBase var8) {
      return var3 != EnumFacing.UP && var3 != EnumFacing.DOWN
         ? this.func_176203_a(var3.func_176734_d().func_176736_b())
         : super.func_180642_a(var1, var2, var3, var4, var5, var6, var7, var8);
   }

   public TileEntity func_149915_a(World var1, int var2) {
      return (TileEntity)(this == INSTANCE ? new Outlet.Socket() : new Outlet.Through());
   }

   public EnumBlockRenderType func_149645_b(IBlockState var1) {
      return EnumBlockRenderType.MODEL;
   }

   public boolean func_149662_c(IBlockState var1) {
      return true;
   }

   public boolean func_149686_d(IBlockState var1) {
      return true;
   }

   public void func_180663_b(World var1, BlockPos var2, IBlockState var3) {
      Wiring.cleanup(var1, var2);
      super.func_180663_b(var1, var2, var3);
   }

   @Interface(iface = "cofh.redstoneflux.api.IEnergyReceiver", modid = "redstoneflux")
   public static final class Socket extends TileEntity implements WideRfInput, IEnergyStorage, IEnergyReceiver {
      static final long CAP = 16000000000L;

      public boolean canConnectEnergy(EnumFacing var1) {
         return true;
      }

      public int receiveEnergy(EnumFacing var1, int var2, boolean var3) {
         return this.acceptRf(var1, var2, var3);
      }

      public int getEnergyStored(EnumFacing var1) {
         return this.getEnergyStored();
      }

      public int getMaxEnergyStored(EnumFacing var1) {
         return this.getMaxEnergyStored();
      }

      long stored() {
         return Math.clamp(this.getTileData().func_74763_f("OutletRF"), 0L, 16000000000L);
      }

      void set(long var1) {
         this.getTileData().func_74772_a("OutletRF", var1);
         this.func_70296_d();
      }

      @Override
      public long receiveLong(EnumFacing var1, long var2, boolean var4) {
         long var5 = this.stored();
         long var7 = Math.clamp(var2, 0L, 16000000000L - var5);
         if (var7 > 0L && !var4) {
            this.set(var5 + var7);
         }

         return var7;
      }

      @Override
      public BigInteger receiveWide(EnumFacing var1, BigInteger var2, boolean var3) {
         return BigInteger.valueOf(
            this.receiveLong(var1, var2 == null ? 0L : var2.max(BigInteger.ZERO).min(BigInteger.valueOf(16000000000L)).longValue(), var3)
         );
      }

      @Override
      public int acceptRf(EnumFacing var1, int var2, boolean var3) {
         return (int)this.receiveLong(var1, var2, var3);
      }

      public int receiveEnergy(int var1, boolean var2) {
         return this.acceptRf(null, var1, var2);
      }

      public boolean canReceive() {
         return true;
      }

      public boolean canExtract() {
         return false;
      }

      public int extractEnergy(int var1, boolean var2) {
         return 0;
      }

      public int getEnergyStored() {
         return (int)Math.min(this.stored(), 2147483647L);
      }

      public int getMaxEnergyStored() {
         return Integer.MAX_VALUE;
      }

      public boolean hasCapability(Capability<?> var1, EnumFacing var2) {
         return var1 == CapabilityEnergy.ENERGY || super.hasCapability(var1, var2);
      }

      public <T> T getCapability(Capability<T> var1, EnumFacing var2) {
         return (T)(var1 == CapabilityEnergy.ENERGY ? this : super.getCapability(var1, var2));
      }
   }

   public static final class Through extends TileEntity {
   }
}
