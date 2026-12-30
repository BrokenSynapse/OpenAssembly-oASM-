package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;



import net.minecraftforge.energy.IEnergyStorage;





import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map.Entry;

public final class Outlet extends FacingHardwareBlock {
   static final Outlet INSTANCE = new Outlet();
   static final Outlet[] PLATES = new Outlet[]{new Outlet("coax_plate", "F"), new Outlet("rj45_plate", "RJ45"), new Outlet("qsfp_plate", "QSFP")};
   final String plug;

   Outlet() {
      this("wall_outlet", "IEC");
   }

   Outlet(String var1, String var2) {
      this.plug = var2;
      ForgeContent.name(this, var1);



   }

   static void blocks(ForgeContent.Entries<Block> var0) {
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

   static void items(ForgeContent.Entries<Item> var0) {
      var0.getRegistry().register((Item)ForgeContent.blockItem(OfficeChair.INSTANCE));

      for (DeskInput var2 : DeskInput.ITEMS) {
         var0.getRegistry().register((Item)ForgeContent.blockItem(var2));
      }

      if (IndustrialOC.HAS_OC) {
         for (WideDrive var4 : FloppyMedia.DRIVES) {
            var0.getRegistry().register((Item)ForgeContent.blockItem(var4));
         }

         for (FloppyMedia var15 : FloppyMedia.DISKS) {
            var0.getRegistry().register(var15);
         }
      }

      for (Outlet var16 : PLATES) {
         var0.getRegistry().register((Item)ForgeContent.blockItem(var16));
      }

      for (DeskAudio var12 : DeskAudio.SPEAKERS) {
         var0.getRegistry().register((Item)ForgeContent.blockItem(var12));
      }

      var0.getRegistry().register((Item)ForgeContent.blockItem(INSTANCE));
   }

   static void init() {
      
      if (IndustrialOC.HAS_OC) {
         FloppyDriver.install();
      }


   }

   @Override
   public BlockState getStateForPlacement(Level var1, BlockPos var2, Direction var3, float var4, float var5, float var6, int var7, LivingEntity var8) {
      return var3 != Direction.UP && var3 != Direction.DOWN
         ? this.getStateFromMeta(var3.getOpposite().get2DDataValue())
         : super.getStateForPlacement(var1, var2, var3, var4, var5, var6, var7, var8);
   }


   public RenderShape getRenderShape(BlockState var1) {
      return RenderShape.MODEL;
   }

   public boolean isOpaqueCube(BlockState var1) {
      return true;
   }

   public boolean isFullCube(BlockState var1) {
      return true;
   }

   public void breakBlock(Level var1, BlockPos var2, BlockState var3) {
      Wiring.cleanup(var1, var2);
      super.breakBlock(var1, var2, var3);
   }

   public static final class Socket extends BlockEntity implements WideRfInput, IEnergyStorage {
   public Socket(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(Socket.class),bp,state);}
      static final long CAP = 16000000000L;

      public boolean canConnectEnergy(Direction var1) {
         return true;
      }

      public int receiveEnergy(Direction var1, int var2, boolean var3) {
         return this.acceptRf(var1, var2, var3);
      }

      public int getEnergyStored(Direction var1) {
         return this.getEnergyStored();
      }

      public int getMaxEnergyStored(Direction var1) {
         return this.getMaxEnergyStored();
      }

      long stored() {
         return Bounds.clamp(this.getPersistentData().getLong("OutletRF"), 0L, 16000000000L);
      }

      void set(long var1) {
         this.getPersistentData().putLong("OutletRF", var1);
         this.setChanged();
      }

      @Override
      public long receiveLong(Direction var1, long var2, boolean var4) {
         long var5 = this.stored();
         long var7 = Bounds.clamp(var2, 0L, 16000000000L - var5);
         if (var7 > 0L && !var4) {
            this.set(var5 + var7);
         }

         return var7;
      }

      @Override
      public BigInteger receiveWide(Direction var1, BigInteger var2, boolean var3) {
         return BigInteger.valueOf(
            this.receiveLong(var1, var2 == null ? 0L : var2.max(BigInteger.ZERO).min(BigInteger.valueOf(16000000000L)).longValue(), var3)
         );
      }

      @Override
      public int acceptRf(Direction var1, int var2, boolean var3) {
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

      
    private final java.util.Map<Direction,net.minecraftforge.common.util.LazyOptional<IEnergyStorage>> energyCaps=new java.util.HashMap<>();
    @Override public void invalidateCaps(){
        super.invalidateCaps();
        energyCaps.values().forEach(net.minecraftforge.common.util.LazyOptional::invalidate);
        energyCaps.clear();
    }
    @Override public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(Capability<T> c,Direction f){
        if(c!=ForgeCapabilities.ENERGY || isRemoved())return super.getCapability(c,f);
        return energyCaps.computeIfAbsent(f,d->net.minecraftforge.common.util.LazyOptional.of(()->this)).cast();
    }

   }

   public static final class Through extends BlockEntity {
   public Through(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(Through.class),bp,state);}
   }
}
