package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Collection;
import java.util.Map;
import li.cil.oc.api.machine.Machine;
import li.cil.oc.api.network.Component;
import li.cil.oc.api.network.Node;
import li.cil.oc.common.blockentity.Adapter;
import li.cil.oc.common.blockentity.Cable;

final class CasePeripherals {
   static Map<String, PeripheralCalls.Endpoint> discover(IndustrialCase host) throws Exception {
      Map<String, PeripheralCalls.Endpoint> devices = NativePeripherals.discover(host.getLevel(), host.getBlockPos(), IndustrialOC.ADAPTER);
      Node root = host.node();
      scanPorts(devices, root, host.getLevel(), host.getBlockPos());
      addNetwork(devices, root, host.machine());
      host.relayInternet.discover(devices, () -> PatchLinks.relay(host));
      return devices;
   }

   static void scanPorts(Map<String, PeripheralCalls.Endpoint> devices, Node root, Level world, BlockPos hostPos) throws Exception {
      if (root != null && root.network() != null) {
         int ports = 0;

         for (Node n : root.reachableNodes()) {
            Object device = n.host();
            if (device instanceof IndustrialScreenBuffer) {
               device = ((IndustrialScreenBuffer)device).host();
            }

            boolean adapter = device instanceof Adapter;
            boolean cable = device instanceof Cable || device instanceof OcBusCable;
            boolean speaker = device instanceof BlockEntity && NativePeripherals.isComputronicsSpeaker((BlockEntity)device);
            if ((adapter || cable || speaker || device instanceof IndustrialMonitor || device instanceof OpticalTray)
               && (!(n instanceof Component) || ((Component)n).canBeSeenFrom(root))) {
               BlockEntity port = (BlockEntity)device;
               if (!port.isRemoved() && port.getLevel() == world && port.getLevel().hasChunkAt(port.getBlockPos())) {
                  if (++ports > 128) {
                     break;
                  }

                  if (speaker || port instanceof OpticalTray) {
                     NativePeripherals.scanCCFace(devices, world, port.getBlockPos().below(), Direction.UP, hostPos);
                  }

                  for (Direction side : Direction.values()) {
                     if (speaker) {
                        break;
                     }

                     if (cable) {
                        BlockPos pos = port.getBlockPos().relative(side);
                        if (!world.hasChunkAt(pos)
                           || !NativePeripherals.isAudioBlock(
                              String.valueOf(ForgeContent.key(world.getBlockState(pos).getBlock())), world.getBlockEntity(pos)
                           )) {
                           continue;
                        }
                     }

                     if (!adapter || ((Adapter)device).isSideOpen(side)) {
                        NativePeripherals.scanCCFace(devices, world, port.getBlockPos(), side, hostPos);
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
