package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;

import java.util.WeakHashMap;

final class PeripheralBudget {
   private static final WeakHashMap<MinecraftServer, PeripheralBudget.Window> SERVERS = new WeakHashMap<>();
   private final PeripheralBudget.Window machine = new PeripheralBudget.Window();

   static boolean reserve(PeripheralBudget.Window machine, PeripheralBudget.Window server, int tick, int cost) {
      machine.advance(tick);
      server.advance(tick);
      if (machine.used + cost <= 32 && server.used + cost <= 128) {
         machine.used += cost;
         server.used += cost;
         return true;
      } else {
         return false;
      }
   }

   boolean reserve(MinecraftServer server, CompoundTag next) {
      if (server == null) {
         return true;
      } else {
         int cost = 0;

         for (int core = 0; core < 2; core++) {
            byte[] request = next.getByteArray("PeripheralCall" + core);
            if (request.length > 0) {
               cost += request[0] == 4 ? 4 * Math.min(4, Math.max(1, request.length > 1 ? request[1] & 255 : 1)) : (request[0] != 2 && request[0] != 5 ? 1 : 4);
            }
         }

         return cost == 0 || reserve(this.machine, SERVERS.computeIfAbsent(server, k -> new PeripheralBudget.Window()), server.m_129921_() /* MinecraftServer.getTickCount */, cost);
      }
   }

   static final class Window {
      int tick;
      int used;

      void advance(int now) {
         if (now != this.tick) {
            this.tick = now;
            this.used = 0;
         }
      }
   }
}
