package dev.industrialoc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.nbt.NBTTagCompound;
import org.apache.logging.log4j.LogManager;

final class PeripheralAsync {
   private final Map<String, PeripheralAsync.Ticket> live = new HashMap<>();
   private NBTTagCompound records = new NBTTagCompound();
   private long epoch;
   private long sequence;

   void startEpoch(NBTTagCompound previous) {
      this.records = previous.func_74775_l("Tokens").func_74737_b();
      this.epoch = previous.func_74763_f("Epoch") + 1L;
      this.sequence = previous.func_74763_f("Sequence");

      for (String key : this.records.func_150296_c()) {
         NBTTagCompound r = this.records.func_74775_l(key);
         if (!r.func_74764_b("State")) {
            PeripheralAsync.Ticket t = this.live.get(key);
            byte[] answer = t == null ? null : t.result();
            if (answer != null) {
               r.func_74778_a("State", "completed");
               r.func_74773_a("Reply", answer);
            } else {
               if (t != null && this.epoch < r.func_74763_f("Deadline")) {
                  continue;
               }

               r.func_74778_a("State", t == null ? "interrupted, outcome unknown" : "timeout, outcome unknown");
            }

            if (t != null) {
               this.live.remove(key);
               t.close();
            }
         }
      }
   }

   long accept(PeripheralAsync.Endpoint e, String method, Object[] args, String event, int timeout) throws Exception {
      if (this.records.func_186856_d() >= 8) {
         throw new IllegalStateException("Eight outstanding tokens; collect completed results");
      } else if (timeout >= 1 && timeout <= 4096 && !event.isEmpty() && event.length() <= 64) {
         long id = ++this.sequence;
         String key = Long.toString(id);
         PeripheralAsync.Ticket ticket = new PeripheralAsync.Ticket();
         NBTTagCompound r = new NBTTagCompound();
         r.func_74772_a("Deadline", this.epoch + timeout);
         this.records.func_74782_a(key, r);
         this.live.put(key, ticket);

         try {
            e.begin(method, args, event, ticket);
         } catch (Exception var12) {
            r.func_74778_a("State", "interrupted, outcome unknown");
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
      if (!this.records.func_74764_b(key)) {
         throw new IllegalArgumentException("Unknown or collected token");
      } else {
         NBTTagCompound r = this.records.func_74775_l(key);
         if (!r.func_74764_b("State")) {
            return new Object[]{"pending"};
         } else {
            this.records.func_82580_o(key);
            return r.func_74764_b("Reply") ? new Object[]{r.func_74779_i("State"), r.func_74770_j("Reply")} : new Object[]{r.func_74779_i("State")};
         }
      }
   }

   NBTTagCompound checkpoint() {
      for (Entry<String, PeripheralAsync.Ticket> entry : new ArrayList<>(this.live.entrySet())) {
         byte[] answer = entry.getValue().result();
         if (answer != null) {
            NBTTagCompound r = this.records.func_74775_l(entry.getKey());
            r.func_74778_a("State", "completed");
            r.func_74773_a("Reply", answer);
            this.live.remove(entry.getKey()).close();
         }
      }

      NBTTagCompound n = new NBTTagCompound();
      n.func_74782_a("Tokens", this.records.func_74737_b());
      n.func_74772_a("Epoch", this.epoch);
      n.func_74772_a("Sequence", this.sequence);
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
