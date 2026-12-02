package dev.industrialoc;

import java.util.WeakHashMap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;

/** Server-thread admission control. Reserve all calls before committing any part of an epoch. */
final class PeripheralBudget {
    private static final WeakHashMap<MinecraftServer,Window> SERVERS=new WeakHashMap<>();
    private final Window machine=new Window();

    static final class Window {
        int tick, used;
        void advance(int now){if(now!=tick){tick=now;used=0;}}
    }
    static boolean reserve(Window machine,Window server,int tick,int cost){
        machine.advance(tick);
        server.advance(tick);
        if(machine.used+cost>32 || server.used+cost>128)return false;
        machine.used+=cost;
        server.used+=cost;
        return true;
    }
    boolean reserve(MinecraftServer server,NBTTagCompound next){
        if(server==null)return true;
        int cost=0;
        for(int core=0;core<2;core++){
            byte[] request=next.getByteArray("PeripheralCall"+core);
            if(request.length>0)cost+=request[0]==4?4*Math.min(4,Math.max(1,request.length>1?request[1]&255:1)):(request[0]==2 || request[0]==5)?4:1;
        }
        return cost==0 || reserve(machine,SERVERS.computeIfAbsent(server,k->new Window()),server.getTickCounter(),cost);
    }
}
