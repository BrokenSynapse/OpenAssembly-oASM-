package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;

import dev.industrialoc.api.NativePeripheral;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class NativePeripherals {
   private static final String API = "com.brandon3055.draconicevolution.integration.computers.";
   private static Class<?> device;
   private static Method name;
   private static Method methods;
   private static Method call;
   private static Constructor<?> arguments;

   static Map<String, PeripheralCalls.Endpoint> discover(Level world, BlockPos host, Block adapter) throws Exception {
      Map<String, PeripheralCalls.Endpoint> found = new AudioBus(host);

      for (BlockPos at : BusCable.ports(world, host, adapter)) {
         for (Direction side : Direction.values()) {
            BlockPos pos = at.relative(side);
            if (!pos.equals(host) && world.hasChunkAt(pos)) {
               Block block = world.getBlockState(pos).getBlock();
               if (block != adapter && !(block instanceof BusCable)) {
                  BlockEntity tile = world.getBlockEntity(pos);
                  PeripheralCalls.Endpoint endpoint = tile == null ? null : bind(tile, side.getOpposite());
                  addFace(found, world, pos, side, host, tile, endpoint);
               }
            }
         }
      }

      collectWires(world, host, (AudioBus)found, FireWire.devices(world, host));
      return found;
   }

   static void fireWire(RackBlade blade, Map<String, PeripheralCalls.Endpoint> devices) throws Exception {
      Level w = blade.rack.getLevel();
      BlockPos host = blade.rack.getBlockPos();
      AudioBus bus = (AudioBus)devices;
      bus.chassis = blade.id;
      collectWires(w, host, bus, Wiring.speakers(FireWire.devices(blade), blade));
      // Include the cabled desktop and monitor speakers, even on shared blocks.
      for(var output:GameAudio.outputs(w,blade)){
         BlockPos pos=output.pos();
         if(!bus.sinks.containsValue(pos))
            bus.sinks.put("audio-"+output.port()+"-"+output.speaker(),pos);
      }
   }

   private static void collectWires(Level w, BlockPos host, AudioBus bus, List<BlockPos> positions) throws Exception {
      for (BlockPos pos : positions) {
         if (w.getBlockState(pos).getBlock() == IndustrialOC.ADAPTER) {
            for (Direction side : Direction.values()) {
               BlockPos q = pos.relative(side);
               if (w.hasChunkAt(q)) {
                  BlockEntity t = w.getBlockEntity(q);
                  addFace(bus, w, q, side, host, t, t == null ? null : bind(t, side.getOpposite()));
               }
            }
         } else {
            BlockEntity t = w.getBlockEntity(pos);
            addFace(bus, w, pos, Direction.NORTH, host, t, null);
         }
      }
   }

   static void scanCCFace(Map<String, PeripheralCalls.Endpoint> found, Level world, BlockPos port, Direction side, BlockPos host) throws Exception {
      BlockPos pos = port.relative(side);
      if (!pos.equals(host) && world.hasChunkAt(pos)) {
         addFace(found, world, pos, side, host, world.getBlockEntity(pos), null);
      }
   }

   static boolean isComputronicsSpeaker(BlockEntity tile) {
      return tile != null && tile.getClass().getName().equals("pl.asie.computronics.tile.TileSpeaker");
   }

   static boolean isAudioBlock(String block, BlockEntity tile) {
      return block.equals("industrialoc:speaker") || block.equals("computronics:speaker") || block.equals("minecraft:noteblock") || isComputronicsSpeaker(tile);
   }

   private static void addFace(
      Map<String, PeripheralCalls.Endpoint> found,
      Level world,
      BlockPos pos,
      Direction side,
      BlockPos host,
      BlockEntity tile,
      PeripheralCalls.Endpoint endpoint
   ) throws Exception {
      BlockState state = world.getBlockState(pos);
      if (state.getBlock() instanceof PanelIO.Wing wing) {
         BlockPos center = wing.center(pos, state);
         if (!world.hasChunkAt(center) || !(world.getBlockEntity(center) instanceof PanelIO.Port panel)) {
            return;
         }

         pos = center;
         tile = panel;
         endpoint = bind(panel, side.getOpposite());
      }

      if (tile instanceof GaugeDisplay.Port gauge) {
         BlockPos anchor = gauge.group().anchor();
         if (!anchor.equals(pos) && world.getBlockEntity(anchor) instanceof GaugeDisplay.Port owner) {
            pos = anchor;
            tile = owner;
            endpoint = bind(owner, side.getOpposite());
         }
      }

      if (endpoint == null && (tile instanceof ControlPeripheral || tile instanceof RedstoneIO.Port)) {
         endpoint = bind(tile, side.getOpposite());
      }

      PeripheralCalls.Endpoint cc = ComputerCraftBridge.find(world, pos, side.getOpposite(), host);
      String block = String.valueOf(ForgeContent.key(world.getBlockState(pos).getBlock()));
      boolean notes = block.equals("minecraft:noteblock");
      boolean audioBlock = isAudioBlock(block, tile);
      boolean sink = audioBlock || cc != null && cc.type().equals("speaker");
      if (sink && found instanceof AudioBus) {
         String key = UUID.nameUUIDFromBytes(
               ("audio/" + world.dimension().location().toString().hashCode() + "/" + WorldPosition.key(pos) + "/" + block).getBytes(StandardCharsets.UTF_8)
            )
            .toString();
         AudioBus bus = (AudioBus)found;
         bus.sinks.put(key, pos);
         if (notes || !audioBlock && cc != null && !cc.methods().contains("playSound")) {
            bus.notes.add(key);
         }
      }

      if (tile instanceof RecordDeck.Port && found instanceof AudioBus) {
         final RecordDeck.Port drive = (RecordDeck.Port)tile;
         final AudioBus bus = (AudioBus)found;
         bus.drives.add(drive);
         endpoint = new PeripheralCalls.Endpoint() {
            @Override
            public String type() {
               return drive.type();
            }

            @Override
            public Collection<String> methods() {
               return drive.methods();
            }

            @Override
            public Object[] call(String m, Object[] args) {
               return bus.drive(drive, m, args);
            }
         };
      }

      if (endpoint != null || cc != null) {
         String location = "ioc/" + world.dimension().location().toString().hashCode() + "/" + WorldPosition.key(pos) + "/";
         if (tile != null) {
            CompoundTag tag = tile.getPersistentData();
            if (!tag.hasUUID("IndustrialOCPeripheral")) {
               tag.putUUID("IndustrialOCPeripheral", UUID.randomUUID());
               tile.setChanged();
            }

            location = location + tag.getUUID("IndustrialOCPeripheral") + "/";
         }

         if (endpoint != null) {
            add(found, location, endpoint);
         }

         if (cc != null && (endpoint == null || !cc.type().equals(endpoint.type()))) {
            add(found, location + "cc/", cc);
         }
      }
   }

   private static void add(Map<String, PeripheralCalls.Endpoint> found, String location, PeripheralCalls.Endpoint endpoint) {
      String address = UUID.nameUUIDFromBytes((location + endpoint.type()).getBytes(StandardCharsets.UTF_8)).toString();
      found.putIfAbsent(address, endpoint);
   }

   private static PeripheralCalls.Endpoint leviathanBank(final BlockEntity tile) throws ReflectiveOperationException {
      Class<?> type = tile.getClass();
      final Method stored = type.getDeclaredMethod("stored");
      final Method capacity = type.getDeclaredMethod("capacity");
      final Method leader = type.getDeclaredMethod("leader");
      stored.setAccessible(true);
      capacity.setAccessible(true);
      leader.setAccessible(true);
      return new PeripheralCalls.Endpoint() {
         @Override
         public String type() {
            return "leviathan_capacitor";
         }

         @Override
         public String replay(String method) {
            return "read";
         }

         @Override
         public Collection<String> methods() {
            return List.of("getBankEnergy");
         }

         @Override
         public Object[] call(String method, Object[] args) throws ReflectiveOperationException {
            BlockEntity anchor = (BlockEntity)leader.invoke(tile);
            return new Object[]{
               Map.of(
                  "stored",
                  stored.invoke(tile).toString(),
                  "capacity",
                  capacity.invoke(tile).toString(),
                  "bank",
                  "leviathan/" + tile.getLevel().dimension().location().toString().hashCode() + "/" + WorldPosition.key(anchor.getBlockPos())
               )
            };
         }
      };
   }

   static PeripheralCalls.Endpoint bind(final BlockEntity tile, Direction side) throws Exception {
      if (tile.getClass().getName().equals("dev.powertransport.wire.CapacitorTile")) {
         try {
            return leviathanBank(tile);
         } catch (NoSuchMethodException var4) {
         }
      }

      if (tile instanceof NativePeripheral p) {
         return new PeripheralCalls.Endpoint() {
            @Override
            public String replay(String method) {
               if (!(p instanceof RedstoneIO.Port) && !(p instanceof ControlPeripheral)) {
                  return "at-least-once";
               } else {
                  return !method.startsWith("set") && !method.equals("clear") ? "read" : "idempotent-set";
               }
            }

            @Override
            public String type() {
               return p.type();
            }

            @Override
            public Collection<String> methods() {
               return p.methods();
            }

            @Override
            public Object[] call(String m, Object[] args) throws Exception {
               return p.call(m, args);
            }
         };
      } else if (device != null && device.isInstance(tile)) {
         final String type = (String)name.invoke(tile);
         return new PeripheralCalls.Endpoint() {
            @Override
            public String type() {
               return type;
            }

            @Override
            public String replay(String method) {
               String implementation = tile.getClass().getName();
               String prefix = "com.brandon3055.draconicevolution.blocks.tileentity.flowgate.Tile";
               if (implementation.equals(prefix + "FluxGate") || implementation.equals(prefix + "ChaosFluxGate")) {
                  switch (method) {
                     case "getSignalLowFlow":
                     case "getSignalHighFlow":
                        return "read";
                     case "setSignalLowFlow":
                     case "setSignalHighFlow":
                        return "idempotent-set";
                  }
               }

               return "at-least-once";
            }

            @Override
            public Collection<String> methods() {
               try {
                  return Arrays.asList((String[])NativePeripherals.methods.invoke(tile));
               } catch (ReflectiveOperationException var2) {
                  throw new IllegalStateException(var2);
               }
            }

            @Override
            public Object[] call(String method, Object[] args) throws Exception {
               for (int i = 0; i < args.length; i++) {
                  if (args[i] instanceof Number) {
                     args[i] = ((Number)args[i]).doubleValue();
                  }
               }

               try {
                  return (Object[])NativePeripherals.call.invoke(tile, method, NativePeripherals.arguments.newInstance((Object)args));
               } catch (InvocationTargetException var4) {
                  throw new Exception(var4.getCause().getMessage(), var4.getCause());
               }
            }
         };
      } else {
         Capability<IEnergyStorage> cap = ForgeCapabilities.ENERGY;
         if (cap != null && tile.getCapability(cap,side).isPresent()) {
            final IEnergyStorage port = (IEnergyStorage)tile.getCapability(cap, side).orElse(null);
            return port == null ? null : new PeripheralCalls.Endpoint() {
               @Override
               public String type() {
                  return "energy_storage";
               }

               @Override
               public String replay(String m) {
                  return "read";
               }

               @Override
               public Collection<String> methods() {
                  return Arrays.asList("getEnergyStored", "getMaxEnergyStored", "canExtract", "canReceive");
               }

               @Override
               public Object[] call(String m, Object[] args) {
                  switch (m) {
                     case "getEnergyStored":
                        return new Object[]{port.getEnergyStored()};
                     case "getMaxEnergyStored":
                        return new Object[]{port.getMaxEnergyStored()};
                     case "canExtract":
                        return new Object[]{port.canExtract()};
                     case "canReceive":
                        return new Object[]{port.canReceive()};
                     default:
                        throw new IllegalArgumentException(m);
                  }
               }
            };
         } else {
            return null;
         }
      }
   }

   static {
      try {
         Class<?> contract = Class.forName("com.brandon3055.draconicevolution.integration.computers.IDEPeripheral");
         Class<?> arg = Class.forName("com.brandon3055.draconicevolution.integration.computers.ArgHelper");
         name = contract.getMethod("getPeripheralName");
         methods = contract.getMethod("getMethodNames");
         call = contract.getMethod("callMethod", String.class, arg);
         arguments = arg.getConstructor(Object[].class);
         device = contract;
      } catch (ReflectiveOperationException var2) {
      }
   }
}
