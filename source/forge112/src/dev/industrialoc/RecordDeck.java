package dev.industrialoc;

import dev.industrialoc.api.NativePeripheral;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

final class RecordDeck {
   private static final Map<String, Double> lengths = new HashMap<>();
   UUID chassis;
   BlockPos sink = BlockPos.field_177992_a;
   BlockPos host = this.sink;
   boolean notes;
   String output = "";
   String record = "";
   String state = "stopped";
   long offset;
   long start;
   float volume = 1.0F;
   int serial;

   static String record(ItemStack s) {
      return s.func_77973_b() instanceof ItemRecord ? s.func_77973_b().getRegistryName().toString() : "";
   }

   long position(long now) {
      return this.offset + ("playing".equals(this.state) ? Math.max(0L, now - this.start) : 0L);
   }

   void reset() {
      this.record = "";
      this.state = "stopped";
      this.offset = 0L;
      this.serial++;
   }

   void sync(TileEntity t) {
      t.func_70296_d();
      AudioWire.send(t, this);
      if (t.func_145831_w() != null && !t.func_145831_w().field_72995_K) {
         t.func_145831_w()
            .func_184138_a(t.func_174877_v(), t.func_145831_w().func_180495_p(t.func_174877_v()), t.func_145831_w().func_180495_p(t.func_174877_v()), 2);
      }
   }

   void tick(RecordDeck.Port p) {
      TileEntity t = (TileEntity)p;
      if (!t.func_145831_w().field_72995_K) {
         if (!this.state.equals("stopped")) {
            long now = t.func_145831_w().func_82737_E();
            Double length = lengths.get(this.record);
            if (!p.doorOpen() && this.record.equals(record(p.medium())) && (length == null || !(this.position(now) >= Math.ceil(length * 20.0)))) {
               if (now % 20L == 0L) {
                  if (!AudioBus.valid(t.func_145831_w(), this, p)) {
                     this.reset();
                     this.sync(t);
                     return;
                  }

                  AudioWire.send(t, this);
               }
            } else {
               this.reset();
               this.sync(t);
            }
         }
      }
   }

   Object[] call(RecordDeck.Port p, String method, Object[] args) {
      TileEntity t = (TileEntity)p;
      long now = t.func_145831_w().func_82737_E();
      String id = record(p.medium());
      if (!method.equals("setVolume") && args.length != 0) {
         throw new IllegalArgumentException("Unexpected arguments");
      } else {
         switch (method) {
            case "getTitle":
               return new Object[]{
                  id.isEmpty() ? null : (p.medium().func_82837_s() ? p.medium().func_82833_r() : id.substring(id.indexOf(58) + 1).replaceFirst("^record_", ""))
               };
            case "getDuration":
               return new Object[]{lengths.get(id)};
            case "getPosition":
               return new Object[]{this.position(now) / 20.0};
            case "getState":
               return new Object[]{this.state};
            case "getVolume":
               return new Object[]{(double)this.volume};
            case "setVolume":
               if (args.length != 1 || !(args[0] instanceof Number)) {
                  throw new IllegalArgumentException("Expected volume from 0 to 1");
               }

               double v = ((Number)args[0]).doubleValue();
               if (!Double.isFinite(v) || v < 0.0 || v > 1.0) {
                  throw new IllegalArgumentException("Volume outside 0 to 1");
               }

               this.volume = (float)v;
               break;
            case "play":
               if (id.isEmpty() || p.doorOpen()) {
                  return new Object[]{false, "Insert a music record and close the tray"};
               }

               this.record = id;
               this.state = "playing";
               this.offset = 0L;
               this.start = now;
               this.serial++;
               break;
            case "pause":
               if (!this.state.equals("playing")) {
                  return new Object[]{false};
               }

               this.offset = this.position(now);
               this.state = "paused";
               this.serial++;
               break;
            case "resume":
               if (!this.state.equals("paused") || !id.equals(this.record) || p.doorOpen()) {
                  return new Object[]{false};
               }

               this.start = now;
               this.state = "playing";
               this.serial++;
               break;
            case "stop":
               this.reset();
               break;
            default:
               throw new IllegalArgumentException("Unknown playback method");
         }

         this.sync(t);
         return new Object[]{true};
      }
   }

   NBTTagCompound save() {
      NBTTagCompound n = new NBTTagCompound();
      if (this.chassis != null) {
         n.func_186854_a("RackOwner", this.chassis);
      }

      n.func_74778_a("record", this.record);
      WorldPosition.save(n, "Sink", this.sink);
      WorldPosition.save(n, "Host", this.host);
      n.func_74778_a("Output", this.output);
      n.func_74757_a("Notes", this.notes);
      n.func_74778_a("state", this.state);
      n.func_74772_a("offset", this.offset);
      n.func_74772_a("start", this.start);
      n.func_74776_a("volume", this.volume);
      n.func_74768_a("serial", this.serial);
      return n;
   }

   void load(NBTTagCompound n) {
      this.chassis = n.func_186855_b("RackOwner") ? n.func_186857_a("RackOwner") : null;
      this.sink = WorldPosition.load(n, "Sink");
      this.host = WorldPosition.load(n, "Host");
      this.output = n.func_74779_i("Output");
      this.notes = n.func_74767_n("Notes");
      this.record = n.func_74779_i("record");
      this.state = n.func_74764_b("state") ? n.func_74779_i("state") : "stopped";
      this.offset = n.func_74763_f("offset");
      this.start = n.func_74763_f("start");
      this.volume = n.func_74764_b("volume") ? n.func_74760_g("volume") : 1.0F;
      this.serial = n.func_74762_e("serial");
   }

   static {
      String[] names = new String[]{"11", "13", "blocks", "cat", "chirp", "far", "mall", "mellohi", "stal", "strad", "wait", "ward"};
      double[] seconds = new double[]{71.111, 178.085, 345.913, 185.343, 185.583, 174.462, 197.218, 96.198, 150.857, 188.167, 237.885, 251.393};

      for (int i = 0; i < names.length; i++) {
         lengths.put("minecraft:record_" + names[i], seconds[i]);
      }
   }

   interface Port extends DiscMenu.Tray, NativePeripheral {
      RecordDeck deck();

      boolean doorOpen();

      void setDoorOpen(boolean var1);

      @Override
      default String type() {
         return "optical_drive";
      }

      @Override
      default Collection<String> methods() {
         return Arrays.asList(
            "play", "pause", "resume", "stop", "getTitle", "getDuration", "getPosition", "setVolume", "getVolume", "getState", "setOutput", "listOutputs"
         );
      }

      @Override
      default Object[] call(String method, Object[] args) {
         return this.deck().call(this, method, args);
      }
   }
   static int ticks(String id){return (int)Math.ceil(20*lengths.getOrDefault(id,180.0));}
}
