package dev.industrialoc;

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
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

final class NativePeripherals {
   private static final String API = "com.brandon3055.draconicevolution.integration.computers.";
   private static Class<?> device;
   private static Method name;
   private static Method methods;
   private static Method call;
   private static Constructor<?> arguments;

   static Map<String, PeripheralCalls.Endpoint> discover(World world, BlockPos host, Block adapter) throws Exception {
      Map<String, PeripheralCalls.Endpoint> found = new AudioBus(host);

      for (BlockPos at : BusCable.ports(world, host, adapter)) {
         for (EnumFacing side : EnumFacing.values()) {
            BlockPos pos = at.func_177972_a(side);
            if (!pos.equals(host) && world.func_175667_e(pos)) {
               Block block = world.func_180495_p(pos).func_177230_c();
               if (block != adapter && !(block instanceof BusCable)) {
                  TileEntity tile = world.func_175625_s(pos);
                  PeripheralCalls.Endpoint endpoint = tile == null ? null : bind(tile, side.func_176734_d());
                  addFace(found, world, pos, side, host, tile, endpoint);
               }
            }
         }
      }

      collectWires(world, host, (AudioBus)found, FireWire.devices(world, host));
      return found;
   }

   static void fireWire(RackBlade blade, Map<String, PeripheralCalls.Endpoint> devices) throws Exception {
      World w = blade.rack.func_145831_w();
      BlockPos host = blade.rack.func_174877_v();
      AudioBus bus = (AudioBus)devices;
      bus.chassis = blade.id;
      collectWires(w, host, bus, Wiring.speakers(FireWire.devices(blade), blade));
   }

   private static void collectWires(World w, BlockPos host, AudioBus bus, List<BlockPos> positions) throws Exception {
      for (BlockPos pos : positions) {
         if (w.func_180495_p(pos).func_177230_c() == IndustrialOC.ADAPTER) {
            for (EnumFacing side : EnumFacing.values()) {
               BlockPos q = pos.func_177972_a(side);
               if (w.func_175667_e(q)) {
                  TileEntity t = w.func_175625_s(q);
                  addFace(bus, w, q, side, host, t, t == null ? null : bind(t, side.func_176734_d()));
               }
            }
         } else {
            TileEntity t = w.func_175625_s(pos);
            addFace(bus, w, pos, EnumFacing.NORTH, host, t, null);
         }
      }
   }

   static void scanCCFace(Map<String, PeripheralCalls.Endpoint> found, World world, BlockPos port, EnumFacing side, BlockPos host) throws Exception {
      BlockPos pos = port.func_177972_a(side);
      if (!pos.equals(host) && world.func_175667_e(pos)) {
         addFace(found, world, pos, side, host, world.func_175625_s(pos), null);
      }
   }

   static boolean isComputronicsSpeaker(TileEntity tile) {
      return tile != null && tile.getClass().getName().equals("pl.asie.computronics.tile.TileSpeaker");
   }

   static boolean isAudioBlock(String block, TileEntity tile) {
      return block.equals("industrialoc:speaker") || block.equals("computronics:speaker") || block.equals("minecraft:noteblock") || isComputronicsSpeaker(tile);
   }

   private static void addFace(
      Map<String, PeripheralCalls.Endpoint> found,
      World world,
      BlockPos pos,
      EnumFacing side,
      BlockPos host,
      TileEntity tile,
      PeripheralCalls.Endpoint endpoint
   ) throws Exception {
      IBlockState state = world.func_180495_p(pos);
      if (state.func_177230_c() instanceof PanelIO.Wing wing) {
         BlockPos center = wing.center(pos, state);
         if (!world.func_175667_e(center) || !(world.func_175625_s(center) instanceof PanelIO.Port panel)) {
            return;
         }

         pos = center;
         tile = panel;
         endpoint = bind(panel, side.func_176734_d());
      }

      if (tile instanceof GaugeDisplay.Port gauge) {
         BlockPos anchor = gauge.group().anchor();
         if (!anchor.equals(pos) && world.func_175625_s(anchor) instanceof GaugeDisplay.Port owner) {
            pos = anchor;
            tile = owner;
            endpoint = bind(owner, side.func_176734_d());
         }
      }

      if (endpoint == null && (tile instanceof ControlPeripheral || tile instanceof RedstoneIO.Port)) {
         endpoint = bind(tile, side.func_176734_d());
      }

      PeripheralCalls.Endpoint cc = ComputerCraftBridge.find(world, pos, side.func_176734_d(), host);
      String block = String.valueOf(world.func_180495_p(pos).func_177230_c().getRegistryName());
      boolean notes = block.equals("minecraft:noteblock");
      boolean audioBlock = isAudioBlock(block, tile);
      boolean sink = audioBlock || cc != null && cc.type().equals("speaker");
      if (sink && found instanceof AudioBus) {
         String key = UUID.nameUUIDFromBytes(
               ("audio/" + world.field_73011_w.getDimension() + "/" + WorldPosition.key(pos) + "/" + block).getBytes(StandardCharsets.UTF_8)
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
         String location = "ioc/" + world.field_73011_w.getDimension() + "/" + WorldPosition.key(pos) + "/";
         if (tile != null) {
            NBTTagCompound tag = tile.getTileData();
            if (!tag.func_186855_b("IndustrialOCPeripheral")) {
               tag.func_186854_a("IndustrialOCPeripheral", UUID.randomUUID());
               tile.func_70296_d();
            }

            location = location + tag.func_186857_a("IndustrialOCPeripheral") + "/";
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

   private static PeripheralCalls.Endpoint leviathanBank(final TileEntity tile) throws ReflectiveOperationException {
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
            TileEntity anchor = (TileEntity)leader.invoke(tile);
            return new Object[]{
               Map.of(
                  "stored",
                  stored.invoke(tile).toString(),
                  "capacity",
                  capacity.invoke(tile).toString(),
                  "bank",
                  "leviathan/" + tile.func_145831_w().field_73011_w.getDimension() + "/" + WorldPosition.key(anchor.func_174877_v())
               )
            };
         }
      };
   }

   static PeripheralCalls.Endpoint bind(final TileEntity tile, EnumFacing side) throws Exception {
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
         Capability<IEnergyStorage> cap = CapabilityEnergy.ENERGY;
         if (cap != null && tile.hasCapability(cap, side)) {
            final IEnergyStorage port = (IEnergyStorage)tile.getCapability(cap, side);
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
