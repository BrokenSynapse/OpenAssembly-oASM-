package dev.industrialoc;

import java.util.*;
import li.cil.oc.api.network.*;

final class CasePeripherals {
    static Map<String,PeripheralCalls.Endpoint> discover(IndustrialCase host) throws Exception {
        Map<String,PeripheralCalls.Endpoint> devices=NativePeripherals.discover(host.getWorld(),host.getPos(),IndustrialOC.ADAPTER);
        Node root=host.node();
        scanPorts(devices,root,host.getWorld(),host.getPos());
        addNetwork(devices,root,host.machine());
        host.relayInternet.discover(devices,()->PatchLinks.relay(host));
        return devices;
    }
    static void scanPorts(Map<String,PeripheralCalls.Endpoint> devices,Node root,net.minecraft.world.World world,net.minecraft.util.math.BlockPos hostPos)throws Exception{
        if(root!=null && root.network()!=null){
            int ports=0;
            for(Node n:root.reachableNodes()){
                Object device=n.host();
                if(device instanceof IndustrialScreenBuffer)device=((IndustrialScreenBuffer)device).host();
                boolean adapter=device instanceof li.cil.oc.common.tileentity.Adapter;
                boolean cable=device instanceof li.cil.oc.common.tileentity.Cable || device instanceof OcBusCable;
                boolean speaker=device instanceof net.minecraft.tileentity.TileEntity &&
                        NativePeripherals.isComputronicsSpeaker((net.minecraft.tileentity.TileEntity)device);
                if(!(adapter || cable || speaker || device instanceof IndustrialMonitor || device instanceof OpticalTray))continue;
                if(n instanceof Component && !((Component)n).canBeSeenFrom(root))continue;
                net.minecraft.tileentity.TileEntity port=(net.minecraft.tileentity.TileEntity)device;
                if(port.isInvalid() || port.getWorld()!=world || !port.getWorld().isBlockLoaded(port.getPos()))continue;
                if(++ports>128)break;
                if(speaker || port instanceof OpticalTray)NativePeripherals.scanCCFace(devices,world,port.getPos().down(),net.minecraft.util.EnumFacing.UP,hostPos);
                for(net.minecraft.util.EnumFacing side:net.minecraft.util.EnumFacing.values()){
                    if(speaker)break;
                    if(cable){
                        net.minecraft.util.math.BlockPos pos=port.getPos().offset(side);
                        if(!world.isBlockLoaded(pos) || !NativePeripherals.isAudioBlock(String.valueOf(world.getBlockState(pos).getBlock().getRegistryName()),world.getTileEntity(pos)))continue;
                    }
                    if(adapter && !((li.cil.oc.common.tileentity.Adapter)device).isSideOpen(side))continue;
                    NativePeripherals.scanCCFace(devices,world,port.getPos(),side,hostPos);
                }
            }
        }
    }
    static Map<String,PeripheralCalls.Endpoint> addNetwork(Map<String,PeripheralCalls.Endpoint> devices,Node root,li.cil.oc.api.machine.Machine context) {
        if(root==null || root.network()==null)return devices;
        for(Node node:root.reachableNodes()) {
            if(!(node instanceof Component) || node==root)continue;
            Component c=(Component)node;
            if(c.address()==null || "internet".equals(c.name()) || !c.canBeSeenFrom(root))continue;
            devices.put(c.address(),new PeripheralCalls.Endpoint() {
                public String type(){return c.name();}
                public Collection<String> methods(){return c.methods();}
                public Object[] call(String m,Object[] args) throws Exception {
                    for(int i=0;i<args.length;i++)if(args[i] instanceof Number)args[i]=((Number)args[i]).doubleValue();
                    return c.invoke(m,context,args);
                }
            });
        }
        return devices;
    }
}
