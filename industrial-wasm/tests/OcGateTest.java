package dev.industrialoc;
import java.util.*;
import net.minecraft.init.Bootstrap;
import com.brandon3055.draconicevolution.blocks.tileentity.flowgate.TileFluxGate;
import com.brandon3055.draconicevolution.integration.computers.oc.DEManagedPeripheral;
import li.cil.oc.api.network.*;

public final class OcGateTest {
    public static void main(String[] args)throws Exception{
        Bootstrap.register();
        li.cil.oc.Settings.load(new java.io.File(java.nio.file.Files.createTempDirectory("ioc-network-test").toFile(),"opencomputers.conf"));
        li.cil.oc.server.network.Network$ network=li.cil.oc.server.network.Network$.MODULE$;
        li.cil.oc.util.SideTracker.addServerThread();
        li.cil.oc.api.API.network=network;
        li.cil.oc.api.API.driver=li.cil.oc.server.driver.Registry$.MODULE$;
        DEManagedPeripheral gate=new DEManagedPeripheral(new TileFluxGate(),"test-adapter");
        Environment computer=new Environment(){
            final Node n=li.cil.oc.api.Network.newNode(this,Visibility.Network).create();
            public Node node(){return n;}public void onConnect(Node n){}public void onDisconnect(Node n){}public void onMessage(Message m){}
        };
        li.cil.oc.api.Network.joinNewNetwork(computer.node());
        computer.node().connect(gate.node());
        Map<String,PeripheralCalls.Endpoint> visible=CasePeripherals.addNetwork(new TreeMap<>(),computer.node(),null);
        PeripheralCalls.Endpoint p=visible.get(gate.node().address());
        if(p==null || !"flux_gate".equals(p.type()) || !p.methods().contains("getAdapterId"))throw new AssertionError(visible);
        p.call("setSignalLowFlow",new Object[]{2468});
        if(((Number)p.call("getSignalLowFlow",new Object[0])[0]).intValue()!=2468)throw new AssertionError();
        gate.node().remove();
        if(!CasePeripherals.addNetwork(new TreeMap<>(),computer.node(),null).isEmpty())throw new AssertionError("stale gate");
        System.out.println("Real OC network: DE managed gate address, methods, setter/getter and disconnect passed.");
    }
}
