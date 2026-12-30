package dev.industrialoc;

import net.minecraft.client.Minecraft;


import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.RecordItem;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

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

import org.apache.logging.log4j.LogManager;





@OnlyIn(Dist.CLIENT)
public final class ClientRecordDeck {
   private record Source(BlockPos origin,UUID blade) {}
   private static final Map<Source, ClientRecordDeck.Voice> voices = new HashMap<>();
   private static Level lastWorld;
   private static long ticks;
   private static boolean registered;

   static void receive(AudioWire m) {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         if (mc.level != null && mc.level.dimension().location().toString().hashCode() == m.dimension) {
            RecordDeck deck = new RecordDeck();
            deck.load(m.data);
            tick(m.origin, deck, m.now);
         }
      });
   }

   @SubscribeEvent
   public static void tickClient(ClientTickEvent e) {
      if (e.phase == Phase.END) {
         Minecraft mc = Minecraft.getInstance();
         if (!mc.isPaused()) {
            ticks++;

            for (Source id : new ArrayList<>(voices.keySet())) {
               if (lastWorld != mc.level || ticks - voices.get(id).last > 65L) {
                  remove(id);
               }
            }

            lastWorld = mc.level;
         }
      }
   }

   private static void remove(Source pos){
      Voice v=voices.remove(pos);
      if(v!=null)Minecraft.getInstance().getSoundManager().stop(v);
   }
   private static void tick(BlockPos origin,RecordDeck deck,long now){
      // Virtual decks share a rack position, physical trays have their own block.
      Source pos=new Source(origin,origin.equals(deck.host)?deck.chassis:null);
      if(!deck.state.equals("playing")){remove(pos);return;}
      Voice v=voices.get(pos);
      if(v==null || v.serial!=deck.serial){
         remove(pos);
         if(!(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new ResourceLocation(deck.record)) instanceof RecordItem item))return;
         v=new Voice(item,deck,now);
         voices.put(pos,v);
         Minecraft.getInstance().getSoundManager().play(v);
      }
      v.last=ticks;v.gain(deck.volume);
   }
   static long levels(int token){
      for(Voice v:voices.values())if(v.token==token)return v.meter.at(ticks-v.begin);
      return 0;
   }
   private static final class Voice extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
      long serial,last,offset;
      final DiscMeter meter=new DiscMeter();
      final long begin=ticks;
      final int token;
      boolean notes;
      Voice(RecordItem item,RecordDeck deck,long now){
         super(item.getSound(),SoundSource.RECORDS,net.minecraft.util.RandomSource.create());
         token=deck.record.hashCode()&0xffffff;serial=deck.serial;offset=deck.position(now);notes=deck.notes;
         x=deck.sink.getX()+.5;y=deck.sink.getY()+.5;z=deck.sink.getZ()+.5;
         gain(deck.volume);
      }
      void gain(float gain){volume=gain;}
      public void tick(){}
      @Override public java.util.concurrent.CompletableFuture<net.minecraft.client.sounds.AudioStream> getStream(
         net.minecraft.client.sounds.SoundBufferLibrary library, net.minecraft.client.resources.sounds.Sound sound, boolean loop) {
         return library.getStream(sound.getPath(),false).thenApply(stream->new OffsetStream(stream,offset,notes,meter));
      }
   }
   private static final class OffsetStream implements net.minecraft.client.sounds.AudioStream {
      final net.minecraft.client.sounds.AudioStream stream;
      final NoteApproximation notes;
      long skip;
      final DiscMeter meter;
      OffsetStream(net.minecraft.client.sounds.AudioStream stream,long offset,boolean approx,DiscMeter meter){
         this.meter=meter;
         this.stream=stream;
         skip=(long)(offset*getFormat().getFrameRate()/20)*getFormat().getFrameSize();
         notes=approx?new NoteApproximation(file->Minecraft.getInstance().getResourceManager().open(file)):null;
      }
      public javax.sound.sampled.AudioFormat getFormat(){return stream.getFormat();}
      public void close() throws IOException{stream.close();}
      public java.nio.ByteBuffer read(int size)throws IOException{
         java.nio.ByteBuffer data;
         do{
            data=stream.read(size);
            if(!data.hasRemaining())return data;
            int n=(int)Math.min(skip,data.remaining());data.position(data.position()+n);skip-=n;
         }while(!data.hasRemaining());
         if(notes!=null){var b=new NoteApproximation.SoundBuffer(data,getFormat());notes.render(b);data.duplicate().put(b.audioData);}
         meter.feed(data,getFormat());
         return data;
      }
   }
}
