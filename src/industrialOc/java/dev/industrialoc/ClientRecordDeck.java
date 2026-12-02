package dev.industrialoc;

import java.io.*;
import java.net.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.*;
import net.minecraft.client.resources.IResource;
import net.minecraft.item.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.relauncher.*;
import paulscode.sound.*;
import paulscode.sound.codecs.CodecJOrbis;

/** A positional streaming source in Minecraft's existing record mixer. */
@SideOnly(Side.CLIENT)
public final class ClientRecordDeck {
    private static final Map<net.minecraft.util.math.BlockPos,Voice> voices=new HashMap<>();
    private static net.minecraft.world.World lastWorld;
    private static long ticks;
    static void receive(AudioWire m){
        Minecraft mc=Minecraft.getMinecraft();
        mc.addScheduledTask(()->{
            if(mc.world==null || mc.world.provider.getDimension()!=m.dimension)return;
            RecordDeck deck=new RecordDeck();deck.load(m.data);tick(m.origin,deck,m.now);
        });
    }
    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public static void tickClient(net.minecraftforge.fml.common.gameevent.TickEvent.ClientTickEvent e){
        if(e.phase!=net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.isGamePaused())return;
        ticks++;
        for(net.minecraft.util.math.BlockPos id:new ArrayList<>(voices.keySet()))if(lastWorld!=mc.world || ticks-voices.get(id).last>65)remove(id);
        lastWorld=mc.world;
    }
    private static boolean registered;
    private static final class Voice {
        long last;SoundSystem system;String source;int serial;float gain=-1;
    }
    private static URL resource(ResourceLocation file,String kind,long pos)throws IOException {
        Minecraft mc=Minecraft.getMinecraft();
        return new URL(null,"ioc:/"+kind+".iocogg#"+pos,new URLStreamHandler(){
                    protected URLConnection openConnection(URL u){return new URLConnection(u){
                        public void connect(){}
                        public InputStream getInputStream() throws IOException {
                            IResource resource=mc.getResourceManager().getResource(file);
                            return new FilterInputStream(resource.getInputStream()){public void close()throws IOException{resource.close();}};
                        }
                    };}
                });
    }
    public static final class OffsetCodec extends CodecJOrbis {
        private long skip;private NoteApproximation notes;
        @Override public boolean initialize(URL url){
            if(!super.initialize(url))return false;
            if(url.getPath().contains("notes.iocogg"))notes=new NoteApproximation(f->resource(f,"sample",0));
            long ticks=Long.parseLong(url.getRef());
            skip=(long)(ticks*getAudioFormat().getFrameRate()/20)*getAudioFormat().getFrameSize();return true;
        }
        @Override public SoundBuffer read(){
            SoundBuffer b;
            while((b=super.read())!=null && skip>0){
                if(skip<b.audioData.length){b.audioData=Arrays.copyOfRange(b.audioData,(int)skip,b.audioData.length);skip=0;break;}
                skip-=b.audioData.length;b.cleanup();
            }
            if(b!=null && notes!=null)notes.render(b);
            return b;
        }
    }
    static void remove(net.minecraft.util.math.BlockPos t){
        Voice v=voices.remove(t);
        if(v!=null && v.source!=null){v.system.stop(v.source);v.system.removeSource(v.source);}
    }
    static void tick(net.minecraft.util.math.BlockPos t,RecordDeck deck,long now){
        if(!deck.state.equals("playing")){remove(t);return;}
        Minecraft mc=Minecraft.getMinecraft();SoundHandler handler=mc.getSoundHandler();
        SoundManager manager=ObfuscationReflectionHelper.getPrivateValue(SoundHandler.class,handler,"field_147694_f");
        SoundSystem system=ObfuscationReflectionHelper.getPrivateValue(SoundManager.class,manager,"field_148620_e");
        if(system==null)return;
        Voice v=voices.get(t);
        if(v==null || v.serial!=deck.serial || v.system!=system){
            remove(t);v=new Voice();v.system=system;v.serial=deck.serial;voices.put(t,v);
            Item item=Item.REGISTRY.getObject(new ResourceLocation(deck.record));
            if(!(item instanceof ItemRecord))return;
            SoundEventAccessor accessor=handler.getAccessor(((ItemRecord)item).getSound().getSoundName());
            if(accessor==null)return;
            final ResourceLocation file=accessor.cloneEntry().getSoundAsOggLocation();
            try {
                if(!registered){SoundSystemConfig.setCodec("iocogg",OffsetCodec.class);registered=true;}
                URL url=resource(file,deck.notes?"notes":"record",deck.position(now));
                v.source="ioc-record-"+UUID.randomUUID();
                system.newStreamingSource(false,v.source,url,"record.iocogg",false,deck.sink.getX()+.5f,deck.sink.getY()+.5f,deck.sink.getZ()+.5f,SoundSystemConfig.ATTENUATION_LINEAR,64);
                v.gain=deck.volume*mc.gameSettings.getSoundLevel(SoundCategory.RECORDS);
                system.setVolume(v.source,v.gain);system.play(v.source);
            }catch(Exception failure){org.apache.logging.log4j.LogManager.getLogger("industrialoc").warn("Record playback failed",failure);}
        }
        v.last=ticks;
        float gain=deck.volume*mc.gameSettings.getSoundLevel(SoundCategory.RECORDS);
        if(v.source!=null && gain!=v.gain){v.gain=gain;system.setVolume(v.source,gain);}
    }
}
