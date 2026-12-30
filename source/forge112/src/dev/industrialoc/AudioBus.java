package dev.industrialoc;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class AudioBus extends TreeMap<String, PeripheralCalls.Endpoint> {
   final Map<String, BlockPos> sinks = new TreeMap<>();
   final Set<String> notes = new HashSet<>();
   UUID chassis;
   final BlockPos host;
   final Set<RecordDeck.Port> drives = new HashSet<>();

   AudioBus(BlockPos host) {
      this.host = host;
   }

   Object[] drive(RecordDeck.Port drive, String method, Object[] args) {
      RecordDeck deck = drive.deck();
      if (method.equals("listOutputs")) {
         Map<String, String> out = new TreeMap<>();

         for (String id : this.sinks.keySet()) {
            out.put(id, this.notes.contains(id) ? "notes" : "audio");
         }

         return new Object[]{out};
      } else if (method.equals("setOutput")) {
         if (args.length != 1) {
            return new Object[]{false, "Expected a speaker address"};
         } else {
            String id = args[0] instanceof byte[] ? new String((byte[])args[0], StandardCharsets.UTF_8) : String.valueOf(args[0]);
            if (!this.sinks.containsKey(id)) {
               return new Object[]{false, "Speaker disconnected"};
            } else {
               if (!id.equals(deck.output)) {
                  deck.call(drive, "stop", new Object[0]);
                  deck.output = id;
                  deck.sync((TileEntity)drive);
               }

               return new Object[]{true};
            }
         }
      } else {
         if (method.equals("play") || method.equals("resume")) {
            String id = deck.output;
            if (!this.sinks.containsKey(id) && !this.sinks.isEmpty()) {
               if (!id.isEmpty() && this.sinks.size() > 1) {
                  return new Object[]{false, "Selected speaker disconnected; choose an address from listOutputs() with setOutput()"};
               }

               id = this.sinks.keySet().iterator().next();
            }

            if (!this.sinks.containsKey(id)) {
               return new Object[]{false, "Connect a speaker or select an available output"};
            }

            deck.output = id;
            deck.sink = this.sinks.get(id);
            deck.host = this.host;
            deck.chassis = this.chassis;
            deck.notes = this.notes.contains(id);
         }

         return deck.call(drive, method, args);
      }
   }

   static boolean valid(World w, RecordDeck d, RecordDeck.Port port) {
      if (w.func_175667_e(d.host) && w.func_175667_e(d.sink)) {
         TileEntity tile = w.func_175625_s(d.host);
         WasmHost host = tile instanceof WasmHost ? (WasmHost)tile : null;
         if (tile instanceof RackTile && d.chassis != null) {
            for (RackBlade b : ((RackTile)tile).blades) {
               if (b != null && d.chassis.equals(b.id)) {
                  host = b;
                  break;
               }
            }
         }

         if (host == null) {
            return false;
         } else {
            try {
               Map<String, PeripheralCalls.Endpoint> bus = host.discover();
               return bus instanceof AudioBus && d.sink.equals(((AudioBus)bus).sinks.get(d.output)) && ((AudioBus)bus).drives.contains(port);
            } catch (Exception var9) {
               return false;
            }
         }
      } else {
         return false;
      }
   }
   String route(RecordDeck deck) {
      String id = deck.output;
      if (!this.sinks.containsKey(id) && !this.sinks.isEmpty()) {
         if (!id.isEmpty() && this.sinks.size() > 1) {
            return "Selected speaker disconnected; choose an address from listOutputs() with setOutput()";
         }

         id = this.sinks.keySet().iterator().next();
      }

      if (!this.sinks.containsKey(id)) {
         return "Connect a speaker or select an available output";
      }

      deck.output = id;
      deck.sink = this.sinks.get(id);
      deck.host = this.host;
      deck.chassis = this.chassis;
      deck.notes = this.notes.contains(id);
      return null;
   }
}
