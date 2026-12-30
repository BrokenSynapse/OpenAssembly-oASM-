package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.RecordItem;
import net.minecraft.world.level.block.entity.BlockEntity;

import dev.industrialoc.api.NativePeripheral;
import java.util.Arrays;
import java.util.Collection;
import java.util.UUID;

final class RecordDeck {

   UUID chassis;
   BlockPos sink = BlockPos.ZERO;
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
      return s.getItem() instanceof RecordItem ? ForgeContent.key(s.getItem()).toString() : "";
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

   void sync(BlockEntity t) {
      t.setChanged();
      AudioWire.send(t, this);
      if (t.getLevel() != null && !t.getLevel().isClientSide) {
         t.getLevel()
            .sendBlockUpdated(t.getBlockPos(), t.getLevel().getBlockState(t.getBlockPos()), t.getLevel().getBlockState(t.getBlockPos()), 2);
      }
   }

   void tick(RecordDeck.Port p) {
      BlockEntity t = (BlockEntity)p;
      if (!t.getLevel().isClientSide) {
         if (!this.state.equals("stopped")) {
            long now = t.getLevel().getGameTime();
            int length = p.medium().getItem() instanceof RecordItem song?song.getLengthInTicks():0;
            if (!p.doorOpen() && this.record.equals(record(p.medium())) && (length<=0 || this.position(now)<length)) {
               if (now % 20L == 0L) {
                  if (!AudioBus.valid(t.getLevel(), this, p)) {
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
      BlockEntity t = (BlockEntity)p;
      long now = t.getLevel().getGameTime();
      String id = record(p.medium());
      if (!method.equals("setVolume") && args.length != 0) {
         throw new IllegalArgumentException("Unexpected arguments");
      } else {
         switch (method) {
            case "getTitle":
               return new Object[]{
                  id.isEmpty() ? null : (p.medium().hasCustomHoverName() ? p.medium().getHoverName() : id.substring(id.indexOf(58) + 1).replaceFirst("^record_", ""))
               };
            case "getDuration":
               return new Object[]{p.medium().getItem() instanceof RecordItem song?song.getLengthInTicks()/20.0:null};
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

   CompoundTag save() {
      CompoundTag n = new CompoundTag();
      if (this.chassis != null) {
         n.putUUID("RackOwner", this.chassis);
      }

      n.putString("record", this.record);
      WorldPosition.save(n, "Sink", this.sink);
      WorldPosition.save(n, "Host", this.host);
      n.putString("Output", this.output);
      n.putBoolean("Notes", this.notes);
      n.putString("state", this.state);
      n.putLong("offset", this.offset);
      n.putLong("start", this.start);
      n.putFloat("volume", this.volume);
      n.putInt("serial", this.serial);
      return n;
   }

   void load(CompoundTag n) {
      this.chassis = n.hasUUID("RackOwner") ? n.getUUID("RackOwner") : null;
      this.sink = WorldPosition.load(n, "Sink");
      this.host = WorldPosition.load(n, "Host");
      this.output = n.getString("Output");
      this.notes = n.getBoolean("Notes");
      this.record = n.getString("record");
      this.state = n.contains("state") ? n.getString("state") : "stopped";
      this.offset = n.getLong("offset");
      this.start = n.getLong("start");
      this.volume = n.contains("volume") ? n.getFloat("volume") : 1.0F;
      this.serial = n.getInt("serial");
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
}
