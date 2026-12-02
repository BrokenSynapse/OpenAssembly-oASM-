package dev.industrialoc;

import com.brandon3055.draconicevolution.blocks.tileentity.flowgate.TileFluxGate;
import com.brandon3055.draconicevolution.blocks.tileentity.flowgate.TileChaosFluxGate;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.EnumFacing;

/** Exercise the actual DE tile's computer interface without an OC adapter or Lua. */
public final class NativeGateTest {
    static class FixtureWorld extends net.minecraft.world.World {
        final TileFluxGate gate;
        final net.minecraft.util.math.BlockPos host=new net.minecraft.util.math.BlockPos(0,64,0);
        FixtureWorld(TileFluxGate gate){
            super(null,new net.minecraft.world.storage.WorldInfo(new net.minecraft.nbt.NBTTagCompound()),new net.minecraft.world.WorldProviderSurface(),new net.minecraft.profiler.Profiler(),false);
            this.gate=gate;
        }
        protected net.minecraft.world.chunk.IChunkProvider createChunkProvider(){return null;}
        protected boolean isChunkLoaded(int x,int z,boolean allowEmpty){return true;}
        public net.minecraft.block.state.IBlockState getBlockState(net.minecraft.util.math.BlockPos pos){
            return (pos.equals(host.east())?net.minecraft.init.Blocks.IRON_BLOCK:net.minecraft.init.Blocks.AIR).getDefaultState();
        }
        public net.minecraft.tileentity.TileEntity getTileEntity(net.minecraft.util.math.BlockPos pos){return pos.equals(host.east(2))?gate:null;}
    }
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        for(TileFluxGate tile:new TileFluxGate[]{new TileFluxGate(),new TileChaosFluxGate()}) {
            FixtureWorld world=new FixtureWorld(tile);
            java.util.Map<String,PeripheralCalls.Endpoint> found=NativePeripherals.discover(world,world.host,net.minecraft.init.Blocks.IRON_BLOCK);
            if(found.size()!=1)throw new AssertionError(found);
            PeripheralCalls.Endpoint gate=found.values().iterator().next();
            if(gate==null || !gate.methods().contains("getSignalLowFlow"))throw new AssertionError();
            gate.call("setSignalLowFlow",new Object[]{1234L});
            Object value=gate.call("getSignalLowFlow",new Object[0])[0];
            if(!"1234".equals(value.toString()))throw new AssertionError(value);
            System.out.println(gate.type()+" read back "+value);
        }
    }
}
