package dev.industrialoc;

import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.block.Block;

/** Forge-only side of the bus. Walk IOC adapter blocks without loading chunks. */
final class NativePeripherals {
    private static final String API="com.brandon3055.draconicevolution.integration.computers.";
    private static Class<?> device;
    private static Method name,methods,call;
    private static Constructor<?> arguments;
    static {
        try {
            Class<?> contract=Class.forName(API+"IDEPeripheral");
            Class<?> arg=Class.forName(API+"ArgHelper");
            name=contract.getMethod("getPeripheralName"); methods=contract.getMethod("getMethodNames");
            call=contract.getMethod("callMethod",String.class,arg);arguments=arg.getConstructor(Object[].class);
            device=contract;
        } catch(ReflectiveOperationException absent) { /* DE is optional. */ }
    }
    static Map<String,PeripheralCalls.Endpoint> discover(World world,BlockPos host,Block adapter) throws Exception {
        Map<String,PeripheralCalls.Endpoint> found=new AudioBus(host);

        for(BlockPos at:BusCable.ports(world,host,adapter)){
            for(EnumFacing side:EnumFacing.values()){
                BlockPos pos=at.offset(side);
                if(pos.equals(host) || !world.isBlockLoaded(pos))continue;
                Block block=world.getBlockState(pos).getBlock();
                if(block==adapter || block instanceof BusCable)continue;
                TileEntity tile=world.getTileEntity(pos);
                
                PeripheralCalls.Endpoint endpoint=tile==null?null:bind(tile,side.getOpposite());
                addFace(found,world,pos,side,host,tile,endpoint);
            }
        }
        collectWires(world,host,(AudioBus)found,FireWire.devices(world,host));
        return found;
    }
    static void fireWire(RackBlade blade,Map<String,PeripheralCalls.Endpoint> devices)throws Exception{
        World w=blade.rack.getWorld();BlockPos host=blade.rack.getPos();
        AudioBus bus=(AudioBus)devices;bus.chassis=blade.id;
        collectWires(w,host,bus,FireWire.devices(blade));
    }
    private static void collectWires(World w,BlockPos host,AudioBus bus,List<BlockPos> positions)throws Exception{
        for(BlockPos pos:positions){
            if(w.getBlockState(pos).getBlock()==IndustrialOC.ADAPTER){
                for(EnumFacing side:EnumFacing.values()){
                    BlockPos q=pos.offset(side);if(!w.isBlockLoaded(q))continue;
                    TileEntity t=w.getTileEntity(q);addFace(bus,w,q,side,host,t,t==null?null:bind(t,side.getOpposite()));
                }
            }else{
                TileEntity t=w.getTileEntity(pos);addFace(bus,w,pos,EnumFacing.NORTH,host,t,null);
            }
        }

    }
    static void scanCCFace(Map<String,PeripheralCalls.Endpoint> found,World world,BlockPos port,EnumFacing side,BlockPos host) throws Exception {
        BlockPos pos=port.offset(side);
        if(pos.equals(host) || !world.isBlockLoaded(pos))return;
        addFace(found,world,pos,side,host,world.getTileEntity(pos),null);
    }
    static boolean isComputronicsSpeaker(TileEntity tile) {
        return tile!=null && tile.getClass().getName().equals("pl.asie.computronics.tile.TileSpeaker");
    }
    static boolean isAudioBlock(String block,TileEntity tile) {
        return block.equals("industrialoc:speaker") || block.equals("computronics:speaker") ||
                block.equals("minecraft:noteblock") || isComputronicsSpeaker(tile);
    }
    private static void addFace(Map<String,PeripheralCalls.Endpoint> found,World world,BlockPos pos,EnumFacing side,BlockPos host,TileEntity tile,PeripheralCalls.Endpoint endpoint)throws Exception {
        var state=world.getBlockState(pos);
        if(state.getBlock() instanceof PanelIO.Wing wing){
            BlockPos center=wing.center(pos,state);
            if(!world.isBlockLoaded(center) || !(world.getTileEntity(center) instanceof PanelIO.Port panel))return;
            pos=center;tile=panel;endpoint=bind(tile,side.getOpposite());
        }
        if(tile instanceof GaugeDisplay.Port gauge){
            BlockPos anchor=gauge.group().anchor();
            if(!anchor.equals(pos) && world.getTileEntity(anchor) instanceof GaugeDisplay.Port owner){
                pos=anchor;tile=owner;endpoint=bind(tile,side.getOpposite());
            }
        }
        if(endpoint==null && (tile instanceof ControlPeripheral || tile instanceof RedstoneIO.Port))
            endpoint=bind(tile,side.getOpposite());
        PeripheralCalls.Endpoint cc=ComputerCraftBridge.find(world,pos,side.getOpposite(),host);
        String block=String.valueOf(world.getBlockState(pos).getBlock().getRegistryName());
        boolean notes=block.equals("minecraft:noteblock");
        boolean audioBlock=isAudioBlock(block,tile);
        boolean sink=audioBlock || cc!=null && cc.type().equals("speaker");
        if(sink && found instanceof AudioBus){
            String key=UUID.nameUUIDFromBytes(("audio/"+world.provider.getDimension()+"/"+WorldPosition.key(pos)+"/"+block).getBytes(StandardCharsets.UTF_8)).toString();
            AudioBus bus=(AudioBus)found;bus.sinks.put(key,pos);
            if(notes || !audioBlock && cc!=null && !cc.methods().contains("playSound"))bus.notes.add(key);
        }
        if(tile instanceof RecordDeck.Port && found instanceof AudioBus){
            RecordDeck.Port drive=(RecordDeck.Port)tile;AudioBus bus=(AudioBus)found;bus.drives.add(drive);
            endpoint=new PeripheralCalls.Endpoint(){
                public String type(){return drive.type();}
                public Collection<String> methods(){return drive.methods();}
                public Object[] call(String m,Object[] args){return bus.drive(drive,m,args);}
            };
        }
        if(endpoint==null && cc==null)return;
        String location="ioc/"+world.provider.getDimension()+"/"+WorldPosition.key(pos)+"/";
        if(tile!=null){
            net.minecraft.nbt.NBTTagCompound tag=tile.getTileData();
            if(!tag.hasUniqueId("IndustrialOCPeripheral")){
                tag.setUniqueId("IndustrialOCPeripheral",UUID.randomUUID());
                tile.markDirty();
            }
            location+=tag.getUniqueId("IndustrialOCPeripheral")+"/";
        }
        if(endpoint!=null)add(found,location,endpoint);
        if(cc!=null && (endpoint==null || !cc.type().equals(endpoint.type())))add(found,location+"cc/",cc);
    }
    private static void add(Map<String,PeripheralCalls.Endpoint> found,String location,PeripheralCalls.Endpoint endpoint) {
        String address=UUID.nameUUIDFromBytes((location+endpoint.type()).getBytes(StandardCharsets.UTF_8)).toString();
        found.putIfAbsent(address,endpoint);
    }
    private static PeripheralCalls.Endpoint leviathanBank(TileEntity tile) throws ReflectiveOperationException {
        Class<?> type=tile.getClass();
        var stored=type.getDeclaredMethod("stored");
        var capacity=type.getDeclaredMethod("capacity");
        var leader=type.getDeclaredMethod("leader");
        stored.setAccessible(true);
        capacity.setAccessible(true);
        leader.setAccessible(true);
        return new PeripheralCalls.Endpoint(){
            public String type(){return "leviathan_capacitor";}
            public String replay(String method){return "read";}
            public Collection<String> methods(){return java.util.List.of("getBankEnergy");}
            public Object[] call(String method,Object[] args) throws ReflectiveOperationException {
                TileEntity anchor=(TileEntity)leader.invoke(tile);
                return new Object[]{java.util.Map.of(
                    "stored",stored.invoke(tile).toString(),
                    "capacity",capacity.invoke(tile).toString(),
                    "bank","leviathan/"+tile.getWorld().provider.getDimension()+"/"+WorldPosition.key(anchor.getPos()))};
            }
        };
    }

    static PeripheralCalls.Endpoint bind(TileEntity tile,EnumFacing side) throws Exception {
        if(tile.getClass().getName().equals("dev.powertransport.wire.CapacitorTile")){
            try { return leviathanBank(tile); }
            catch(NoSuchMethodException incompatible){ /* Fall back to its Forge Energy capability. */ }
        }
        if(tile instanceof dev.industrialoc.api.NativePeripheral) {
            dev.industrialoc.api.NativePeripheral p=(dev.industrialoc.api.NativePeripheral)tile;
            return new PeripheralCalls.Endpoint(){
                public String replay(String method){
                    if(p instanceof RedstoneIO.Port || p instanceof ControlPeripheral)
                        return method.startsWith("set") || method.equals("clear") ? "idempotent-set" : "read";
                    return "at-least-once";
                }
                public String type(){return p.type();}
                public Collection<String> methods(){return p.methods();}
                public Object[] call(String m,Object[] args)throws Exception{return p.call(m,args);}
            };
        }
        if(device!=null && device.isInstance(tile)) {
            String type=(String)name.invoke(tile);
            return new PeripheralCalls.Endpoint() {
                public String type(){return type;}
                public String replay(String method){
                    String implementation=tile.getClass().getName();
                    String prefix="com.brandon3055.draconicevolution.blocks.tileentity.flowgate.Tile";
                    if(implementation.equals(prefix+"FluxGate") || implementation.equals(prefix+"ChaosFluxGate")){
                        switch(method){
                            case "getSignalLowFlow":case "getSignalHighFlow":return "read";
                            case "setSignalLowFlow":case "setSignalHighFlow":return "idempotent-set";
                        }
                    }
                    return "at-least-once";
                }
                public Collection<String> methods(){
                    try{return Arrays.asList((String[])NativePeripherals.methods.invoke(tile));}
                    catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
                }
                public Object[] call(String method,Object[] args) throws Exception {
                    for(int i=0;i<args.length;i++) if(args[i] instanceof Number)args[i]=((Number)args[i]).doubleValue();
                    try{return (Object[])NativePeripherals.call.invoke(tile,method,arguments.newInstance((Object)args));}
                    catch(InvocationTargetException e){throw new Exception(e.getCause().getMessage(),e.getCause());}
                }
            };
        }
        net.minecraftforge.common.capabilities.Capability<net.minecraftforge.energy.IEnergyStorage> cap=net.minecraftforge.energy.CapabilityEnergy.ENERGY;
        if(cap==null || !tile.hasCapability(cap,side))return null;
        net.minecraftforge.energy.IEnergyStorage port=tile.getCapability(cap,side);
        if(port==null)return null;
        return new PeripheralCalls.Endpoint(){
            public String type(){return "energy_storage";}
            public String replay(String m){return "read";}
            public Collection<String> methods(){return Arrays.asList("getEnergyStored","getMaxEnergyStored","canExtract","canReceive");}
            public Object[] call(String m,Object[] args){
                switch(m){case "getEnergyStored":return new Object[]{port.getEnergyStored()};case "getMaxEnergyStored":return new Object[]{port.getMaxEnergyStored()};
                    case "canExtract":return new Object[]{port.canExtract()};case "canReceive":return new Object[]{port.canReceive()};default:throw new IllegalArgumentException(m);}
            }
        };
    }
}
