package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;

import org.apache.logging.log4j.LogManager;

final class PeripheralAsync {
   private final Map<String, PeripheralAsync.Ticket> live = new HashMap<>();
   private CompoundTag records = new CompoundTag();
   private long epoch;
   private long sequence;

   void startEpoch(CompoundTag previous) {
      this.records = previous.getCompound("Tokens").copy();
      this.epoch = previous.getLong("Epoch") + 1L;
      this.sequence = previous.getLong("Sequence");

      for (String key : this.records.getAllKeys()) {
         CompoundTag r = this.records.getCompound(key);
         if (!r.contains("State")) {
            PeripheralAsync.Ticket t = this.live.get(key);
            byte[] answer = t == null ? null : t.result();
            if (answer != null) {
               r.putString("State", "completed");
               r.putByteArray("Reply", answer);
            } else {
               if (t != null && this.epoch < r.getLong("Deadline")) {
                  continue;
               }

               r.putString("State", t == null ? "interrupted, outcome unknown" : "timeout, outcome unknown");
            }

            if (t != null) {
               this.live.remove(key);
               t.close();
            }
         }
      }
   }

   long accept(PeripheralAsync.Endpoint e, String method, Object[] args, String event, int timeout) throws Exception {
      if (this.records.size() >= 8) {
         throw new IllegalStateException("Eight outstanding tokens; collect completed results");
      } else if (timeout >= 1 && timeout <= 4096 && !event.isEmpty() && event.length() <= 64) {
         long id = ++this.sequence;
         String key = Long.toString(id);
         PeripheralAsync.Ticket ticket = new PeripheralAsync.Ticket();
         CompoundTag r = new CompoundTag();
         r.putLong("Deadline", this.epoch + timeout);
         this.records.put(key, r);
         this.live.put(key, ticket);

         try {
            e.begin(method, args, event, ticket);
         } catch (Exception var12) {
            r.putString("State", "interrupted, outcome unknown");
            this.live.remove(key);
            ticket.close();
         }

         return id;
      } else {
         throw new IllegalArgumentException("Invalid event or epoch timeout");
      }
   }

   Object[] poll(long id) {
      String key = Long.toString(id);
      if (!this.records.contains(key)) {
         throw new IllegalArgumentException("Unknown or collected token");
      } else {
         CompoundTag r = this.records.getCompound(key);
         if (!r.contains("State")) {
            return new Object[]{"pending"};
         } else {
            this.records.remove(key);
            return r.contains("Reply") ? new Object[]{r.getString("State"), r.getByteArray("Reply")} : new Object[]{r.getString("State")};
         }
      }
   }

   CompoundTag checkpoint() {
      for (Entry<String, PeripheralAsync.Ticket> entry : new ArrayList<>(this.live.entrySet())) {
         byte[] answer = entry.getValue().result();
         if (answer != null) {
            CompoundTag r = this.records.getCompound(entry.getKey());
            r.putString("State", "completed");
            r.putByteArray("Reply", answer);
            this.live.remove(entry.getKey()).close();
         }
      }

      CompoundTag n = new CompoundTag();
      n.put("Tokens", this.records.copy());
      n.putLong("Epoch", this.epoch);
      n.putLong("Sequence", this.sequence);
      return n;
   }

   void detach() {
      for (PeripheralAsync.Ticket t : this.live.values()) {
         t.close();
      }

      this.live.clear();
   }

   interface Endpoint extends PeripheralCalls.Endpoint {
      void begin(String var1, Object[] var2, String var3, PeripheralAsync.Ticket var4) throws Exception;
   }

   static final class Ticket {
      private boolean closed;
      private byte[] reply;
      private Runnable cleanup;

      synchronized void complete(Object... values) {
         if (!this.closed && this.reply == null) {
            this.reply = PeripheralCalls.pack(values);
         }
      }

      synchronized void encoded(byte[] result) {
         if (!this.closed && this.reply == null) {
            this.reply = result;
         }
      }

      synchronized byte[] result() {
         return this.reply;
      }

      void onClose(Runnable action) {
         this.cleanup = action;
      }

      void close() {
         synchronized (this) {
            this.closed = true;
         }

         if (this.cleanup != null) {
            try {
               this.cleanup.run();
            } catch (RuntimeException var7) {
               LogManager.getLogger("industrialoc").warn("Peripheral detach failed", var7);
            } finally {
               this.cleanup = null;
            }
         }
      }
   }
}
