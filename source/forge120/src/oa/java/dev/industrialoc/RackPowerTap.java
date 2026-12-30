package dev.industrialoc;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

public final class RackPowerTap extends BlockEntity implements WideRfInput {
   public RackPowerTap(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(RackPowerTap.class),bp,state);}
   @Override
   public int acceptRf(Direction side, int amount, boolean simulate) {
      RackTile rack = this.base();
      return rack == null ? 0 : rack.acceptRf(side, amount, simulate);
   }

   private RackTile base() {
      BlockEntity t = this.level == null ? null : this.level.getBlockEntity(this.worldPosition.below());
      return t instanceof RackTile ? (RackTile)t : null;
   }

   public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(Capability<T> c,Direction f){
        RackTile t=base();
        return c==ForgeCapabilities.ENERGY && t!=null?t.getCapability(c,f):super.getCapability(c,f);
    }

}
