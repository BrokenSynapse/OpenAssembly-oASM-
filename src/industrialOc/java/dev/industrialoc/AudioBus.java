package dev.industrialoc;

import java.util.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class AudioBus extends TreeMap<String,PeripheralCalls.Endpoint> {
    final Map<String,BlockPos> sinks=new TreeMap<>();
    final Set<String> notes=new HashSet<>();
    UUID chassis;
    final BlockPos host;
    AudioBus(BlockPos host){this.host=host;}
    Object[] drive(RecordDeck.Port drive,String method,Object[] args){
        RecordDeck deck=drive.deck();
        if(method.equals("listOutputs")){
            Map<String,String> out=new TreeMap<>();for(String id:sinks.keySet())out.put(id,notes.contains(id)?"notes":"audio");
            return new Object[]{out};
        }
        if(method.equals("setOutput")){
            if(args.length!=1)return new Object[]{false,"Expected a speaker address"};
            String id=args[0] instanceof byte[]?new String((byte[])args[0],java.nio.charset.StandardCharsets.UTF_8):String.valueOf(args[0]);
            if(!sinks.containsKey(id))return new Object[]{false,"Speaker disconnected"};
            if(!id.equals(deck.output)){deck.call(drive,"stop",new Object[0]);deck.output=id;deck.sync((TileEntity)drive);}
            return new Object[]{true};
        }
        if(method.equals("play")||method.equals("resume")){
            String id=deck.output;
            if(!sinks.containsKey(id) && !sinks.isEmpty()){
                if(!id.isEmpty() && sinks.size()>1)return new Object[]{false,"Selected speaker disconnected; choose an address from listOutputs() with setOutput()"};
                id=sinks.keySet().iterator().next();
            }
            if(!sinks.containsKey(id))return new Object[]{false,"Connect a speaker or select an available output"};
            deck.output=id;deck.sink=sinks.get(id);deck.host=host;deck.chassis=chassis;deck.notes=notes.contains(id);
        }
        return deck.call(drive,method,args);
    }
    static boolean valid(World w,RecordDeck d,RecordDeck.Port port){
        if(!w.isBlockLoaded(d.host) || !w.isBlockLoaded(d.sink))return false;
        TileEntity tile=w.getTileEntity(d.host);WasmHost host=tile instanceof WasmHost?(WasmHost)tile:null;
        if(tile instanceof RackTile && d.chassis!=null){
            for(RackBlade b:((RackTile)tile).blades)if(b!=null && d.chassis.equals(b.id)){host=b;break;}
        }
        if(host==null)return false;
        try{
            Map<String,PeripheralCalls.Endpoint> bus=host.discover();
            return bus instanceof AudioBus && d.sink.equals(((AudioBus)bus).sinks.get(d.output)) && ((AudioBus)bus).drives.contains(port);
        }catch(Exception e){return false;}
    }
    final Set<RecordDeck.Port> drives=new HashSet<>();
}
