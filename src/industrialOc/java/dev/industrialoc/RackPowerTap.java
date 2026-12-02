package dev.industrialoc;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
/** The upper half exposes the lower half's energy receiver and owns no stored energy. */
public final class RackPowerTap extends TileEntity implements WideRfInput {
    @Override public int acceptRf(EnumFacing side,int amount,boolean simulate){
        RackTile rack=base();
        return rack==null?0:rack.acceptRf(side,amount,simulate);
    }
    private RackTile base(){TileEntity t=world==null?null:world.getTileEntity(pos.down());return t instanceof RackTile?(RackTile)t:null;}
    public boolean hasCapability(Capability<?> c,EnumFacing f){return c==CapabilityEnergy.ENERGY && base()!=null || super.hasCapability(c,f);}
    public <T>T getCapability(Capability<T> c,EnumFacing f){RackTile t=base();return c==CapabilityEnergy.ENERGY && t!=null?t.getCapability(c,f):super.getCapability(c,f);}
}
