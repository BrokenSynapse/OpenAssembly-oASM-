package dev.industrialoc;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;

public final class RackPowerTap extends TileEntity implements WideRfInput {
   @Override
   public int acceptRf(EnumFacing side, int amount, boolean simulate) {
      RackTile rack = this.base();
      return rack == null ? 0 : rack.acceptRf(side, amount, simulate);
   }

   private RackTile base() {
      TileEntity t = this.field_145850_b == null ? null : this.field_145850_b.func_175625_s(this.field_174879_c.func_177977_b());
      return t instanceof RackTile ? (RackTile)t : null;
   }

   public boolean hasCapability(Capability<?> c, EnumFacing f) {
      return c == CapabilityEnergy.ENERGY && this.base() != null || super.hasCapability(c, f);
   }

   public <T> T getCapability(Capability<T> c, EnumFacing f) {
      RackTile t = this.base();
      return (T)(c == CapabilityEnergy.ENERGY && t != null ? t.getCapability(c, f) : super.getCapability(c, f));
   }
}
