package dev.industrialoc;

import java.util.Collection;
import java.util.Map;
import li.cil.oc.api.machine.Machine;
import li.cil.oc.api.network.Component;
import li.cil.oc.api.network.Node;
import li.cil.oc.common.tileentity.Adapter;
import li.cil.oc.common.tileentity.Cable;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class CasePeripherals {
   static Map<String, PeripheralCalls.Endpoint> discover(IndustrialCase host) throws Exception {
      Map<String, PeripheralCalls.Endpoint> devices = NativePeripherals.discover(host.func_145831_w(), host.func_174877_v(), IndustrialOC.ADAPTER);
      Node root = host.node();
      scanPorts(devices, root, host.func_145831_w(), host.func_174877_v());
      addNetwork(devices, root, host.machine());
      host.relayInternet.discover(devices, () -> PatchLinks.relay(host));
      return devices;
   }

   static void scanPorts(Map<String, PeripheralCalls.Endpoint> devices, Node root, World world, BlockPos hostPos) throws Exception {
      if (root != null && root.network() != null) {
         int ports = 0;

         for (Node n : root.reachableNodes()) {
            Object device = n.host();
            if (device instanceof IndustrialScreenBuffer) {
               device = ((IndustrialScreenBuffer)device).host();
            }

            boolean adapter = device instanceof Adapter;
            boolean cable = device instanceof Cable || device instanceof OcBusCable;
            boolean speaker = device instanceof TileEntity && NativePeripherals.isComputronicsSpeaker((TileEntity)device);
            if ((adapter || cable || speaker || device instanceof IndustrialMonitor || device instanceof OpticalTray)
               && (!(n instanceof Component) || ((Component)n).canBeSeenFrom(root))) {
               TileEntity port = (TileEntity)device;
               if (!port.func_145837_r() && port.func_145831_w() == world && port.func_145831_w().func_175667_e(port.func_174877_v())) {
                  if (++ports > 128) {
                     break;
                  }

                  if (speaker || port instanceof OpticalTray) {
                     NativePeripherals.scanCCFace(devices, world, port.func_174877_v().func_177977_b(), EnumFacing.UP, hostPos);
                  }

                  for (EnumFacing side : EnumFacing.values()) {
                     if (speaker) {
                        break;
                     }

                     if (cable) {
                        BlockPos pos = port.func_174877_v().func_177972_a(side);
                        if (!world.func_175667_e(pos)
                           || !NativePeripherals.isAudioBlock(
                              String.valueOf(world.func_180495_p(pos).func_177230_c().getRegistryName()), world.func_175625_s(pos)
                           )) {
                           continue;
                        }
                     }

                     if (!adapter || ((Adapter)device).isSideOpen(side)) {
                        NativePeripherals.scanCCFace(devices, world, port.func_174877_v(), side, hostPos);
                     }
                  }
               }
            }
         }
      }
   }

   static Map<String, PeripheralCalls.Endpoint> addNetwork(Map<String, PeripheralCalls.Endpoint> devices, Node root, final Machine context) {
      if (root != null && root.network() != null) {
         for (Node node : root.reachableNodes()) {
            if (node instanceof Component && node != root) {
               final Component c = (Component)node;
               if (c.address() != null && !"internet".equals(c.name()) && c.canBeSeenFrom(root)) {
                  devices.put(c.address(), new PeripheralCalls.Endpoint() {
                     @Override
                     public String type() {
                        return c.name();
                     }

                     @Override
                     public Collection<String> methods() {
                        return c.methods();
                     }

                     @Override
                     public Object[] call(String m, Object[] args) throws Exception {
                        for (int i = 0; i < args.length; i++) {
                           if (args[i] instanceof Number) {
                              args[i] = ((Number)args[i]).doubleValue();
                           }
                        }

                        return c.invoke(m, context, args);
                     }
                  });
               }
            }
         }

         return devices;
      } else {
         return devices;
      }
   }
}
