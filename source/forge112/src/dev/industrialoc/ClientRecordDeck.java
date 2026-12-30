package dev.industrialoc;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundEventAccessor;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.item.Item;
import net.minecraft.item.ItemRecord;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.ClientTickEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import paulscode.sound.SoundBuffer;
import paulscode.sound.SoundSystem;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.codecs.CodecJOrbis;

@SideOnly(Side.CLIENT)
public final class ClientRecordDeck {
   private static final Map<BlockPos, ClientRecordDeck.Voice> voices = new HashMap<>();
   private static World lastWorld;
   private static long ticks;
   private static boolean registered;
   // Audio decoding runs on Paulscode's streaming thread. Only exchange
   // per-voice meter objects, never game state or PCM buffers, with the GUI.
   private static final java.util.concurrent.ConcurrentMap<Integer, DiscMeter> pending = new java.util.concurrent.ConcurrentHashMap<>();
   static long levels(int token){
      for(Voice voice:voices.values()) if(voice.token==token)return voice.meter.at(ticks-voice.begin);
      return 0;
   }

   static void receive(AudioWire m) {
      Minecraft mc = Minecraft.func_71410_x();
      mc.func_152344_a(() -> {
         if (mc.field_71441_e != null && mc.field_71439_g!=null && mc.field_71439_g.field_71093_bK == m.dimension) {
            RecordDeck deck = new RecordDeck();
            deck.load(m.data);
            tick(m.origin, deck, m.now);
         }
      });
   }

   @SubscribeEvent
   public static void tickClient(ClientTickEvent e) {
      if (e.phase == Phase.END) {
         Minecraft mc = Minecraft.func_71410_x();
         if (!mc.func_147113_T()) {
            ticks++;

            for (BlockPos id : new ArrayList<>(voices.keySet())) {
               if (lastWorld != mc.field_71441_e || ticks - voices.get(id).last > 65L) {
                  remove(id);
               }
            }

            lastWorld = mc.field_71441_e;
         }
      }
   }

   private static URL resource(final ResourceLocation file, String kind, long pos) throws IOException {
      final Minecraft mc = Minecraft.func_71410_x();
      return new URL(null, "ioc:/" + kind + ".iocogg#" + pos, new URLStreamHandler() {
         @Override
         protected URLConnection openConnection(URL u) {
            return new URLConnection(u) {
               {
                  
               }

               @Override
               public void connect() {
               }

               @Override
               public InputStream getInputStream() throws IOException {
                  final IResource resource = mc.func_110442_L().func_110536_a(file);
                  return new FilterInputStream(resource.func_110527_b()) {
                     {
                        
                     }

                     @Override
                     public void close() throws IOException {
                        resource.close();
                     }
                  };
               }
            };
         }
      });
   }

   static void remove(BlockPos t) {
      ClientRecordDeck.Voice v = voices.remove(t);
      if (v != null && v.source != null) {
         v.system.stop(v.source);
         v.system.removeSource(v.source);
      }
   }

   static void tick(BlockPos t, RecordDeck deck, long now) {
      if (!deck.state.equals("playing")) {
         remove(t);
      } else {
         Minecraft mc = Minecraft.func_71410_x();
         SoundHandler handler = mc.func_147118_V();
         SoundManager manager = (SoundManager)ObfuscationReflectionHelper.getPrivateValue(SoundHandler.class, handler, "field_147694_f");
         SoundSystem system = (SoundSystem)ObfuscationReflectionHelper.getPrivateValue(SoundManager.class, manager, "field_148620_e");
         if (system != null) {
            ClientRecordDeck.Voice v = voices.get(t);
            if (v == null || v.serial != deck.serial || v.system != system) {
               remove(t);
               v = new ClientRecordDeck.Voice();
               v.system = system;
               v.serial = deck.serial;
               v.token = deck.record.hashCode() & 0xffffff;
               voices.put(t, v);
               Item item = (Item)Item.field_150901_e.func_82594_a(new ResourceLocation(deck.record));
               if (!(item instanceof ItemRecord)) {
                  return;
               }

               SoundEventAccessor accessor = handler.func_184398_a(((ItemRecord)item).func_185075_h().func_187503_a());
               if (accessor == null) {
                  return;
               }

               ResourceLocation file = accessor.func_148720_g().func_188721_b();

               try {
                  if (!registered) {
                     SoundSystemConfig.setCodec("iocogg", ClientRecordDeck.OffsetCodec.class);
                     registered = true;
                  }

                  pending.put(v.token,v.meter);
                  URL url = resource(file, v.token + "/" + (deck.notes ? "notes" : "record"), deck.position(now));
                  v.source = "ioc-record-" + UUID.randomUUID();
                  system.newStreamingSource(
                     false,
                     v.source,
                     url,
                     "record.iocogg",
                     false,
                     deck.sink.func_177958_n() + 0.5F,
                     deck.sink.func_177956_o() + 0.5F,
                     deck.sink.func_177952_p() + 0.5F,
                     2,
                     64.0F
                  );
                  v.gain = deck.volume * mc.field_71474_y.func_186711_a(SoundCategory.RECORDS);
                  system.setVolume(v.source, v.gain);
                  system.play(v.source);
               } catch (Exception var13) {
                  LogManager.getLogger("industrialoc").warn("Record playback failed", var13);
               }
            }

            v.last = ticks;
            float gain = deck.volume * mc.field_71474_y.func_186711_a(SoundCategory.RECORDS);
            if (v.source != null && gain != v.gain) {
               v.gain = gain;
               system.setVolume(v.source, gain);
            }
         }
      }
   }

   public static final class OffsetCodec extends CodecJOrbis {
      DiscMeter meter;
      private long skip;
      private NoteApproximation notes;

      public boolean initialize(URL url) {
         if (!super.initialize(url)) {
            return false;
         } else {
            if (url.getPath().contains("notes.iocogg")) {
               this.notes = new NoteApproximation(f -> ClientRecordDeck.resource(f, "sample", 0L));
            }

            String[] parts=url.getPath().split("/");
            if(parts.length==3)meter=pending.remove(Integer.parseInt(parts[1]));
            long ticks = Long.parseLong(url.getRef());
            this.skip = (long)((float)ticks * this.getAudioFormat().getFrameRate() / 20.0F) * this.getAudioFormat().getFrameSize();
            return true;
         }
      }

      public SoundBuffer read() {
         SoundBuffer b;
         while ((b = super.read()) != null && this.skip > 0L) {
            if (this.skip < b.audioData.length) {
               b.audioData = Arrays.copyOfRange(b.audioData, (int)this.skip, b.audioData.length);
               this.skip = 0L;
               break;
            }

            this.skip = this.skip - b.audioData.length;
            b.cleanup();
         }

         if (b != null && this.notes != null) {
            this.notes.render(b);
         }

         if (b != null && meter!=null) meter.feed(java.nio.ByteBuffer.wrap(b.audioData),getAudioFormat());
         return b;
      }
   }

   private static final class Voice {
      long last;
      long begin=ticks;
      int token;
      DiscMeter meter=new DiscMeter();
      SoundSystem system;
      String source;
      int serial;
      float gain = -1.0F;
   }
}
