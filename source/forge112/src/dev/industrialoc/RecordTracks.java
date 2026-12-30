package dev.industrialoc;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.io.IOException;
import net.minecraft.util.ResourceLocation;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraft.item.ItemRecord;

/** Only a reference to the disc is readable. Minecraft resolves its sound
 * event locally and ejecting the disc invalidates its name immediately. */
final class RecordTracks {
    static final int TRACK=11;
    static boolean player(int[] palette){
        return palette.length==256&&(palette[255]&0xffffff)==0x4d444b;
    }
    static boolean player(CaseWasm vm){
        return player(vm.diskCommitted.func_74775_l("Graphics").func_74759_k("Palette"));
    }
    static String name(String id) {
        String stem=id.replaceFirst("^minecraft:","").replaceFirst("(^|:)music_disc_","$1")
            .replaceAll("[^a-z0-9_.-]","_");
        return stem.substring(0,Math.min(88,stem.length()))+".mdk";
    }
    static byte[] file(String id,int ticks,Removable.Request req) throws Removable.Error {
        String name=name(id);
        if(req.op()==Removable.WRITE||req.op()==Removable.REMOVE||req.op()==Removable.RENAME)throw new Removable.Error(-2);
        if(req.path().isEmpty()){
            if(req.op()==Removable.DIR)return Removable.EMPTY;
            if(req.op()==Removable.LIST)return (name+"\n").getBytes(StandardCharsets.US_ASCII);
        }
        if(req.op()!=Removable.READ||!name.equals(req.path()))throw new Removable.Error(-3);
        byte[] data=("Music disc  "+id+"\nDuration  "+ticks/20+" s\nRead-only\n").getBytes(StandardCharsets.US_ASCII);
        return Arrays.copyOfRange(data,Math.min(req.offset(),data.length),data.length);
    }

    // Track identity includes the absolute path, even for two copies of the same disc.
    record Track(int bay,String path,String record,int ticks,RecordDeck.Port port){
        String absolute(){return "/"+bay+"/"+path;}
    }

    private static void add(List<Track> tracks,Removable.Request req,int bay,Map<String,String> files){
        for(var file:files.entrySet()){
            if(!req.path().isEmpty()&&!file.getKey().equals(req.path())
                    && !(req.id()==0 && file.getKey().endsWith("/"+req.path())))continue;
            var key=new ResourceLocation(file.getValue());
            if(key!=null&&ForgeRegistries.ITEMS.getValue(key) instanceof ItemRecord song)
                tracks.add(new Track(bay,file.getKey(),file.getValue(),RecordDeck.ticks(file.getValue()),null));
        }
    }

    private static void fixed(List<Track> tracks,Removable.Request req,int bay,ItemStack disk){
        if(req.id()!=0&&req.id()!=bay)return;
        try{add(tracks,req,bay,TrackCatalog.disk(BootDrive.blocks(disk),bay==1));}
        catch(IOException|RuntimeException unavailable){/* skip blank or non-Cerberus volumes */}
    }
    static byte[] floppy(li.cil.oc.api.fs.FileSystem fs) throws IOException{
        var names=new StringBuilder();
        var dirs=new java.util.ArrayDeque<String>();
        dirs.add("");
        int budget=1024;
        while(!dirs.isEmpty()&&budget>0){
            String dir=dirs.removeFirst();
            String[] entries=fs.list(dir);
            if(entries==null)continue;
            for(String part:entries){
                if(--budget<0)break;
                if(part.endsWith("/"))part=part.substring(0,part.length()-1);
                String path=dir+part;
                if(path.length()>96||part.equals(".")||part.equals("..")||!part.matches("[A-Za-z0-9_.-]+"))continue;
                if(fs.isDirectory(path)){dirs.addLast(path+"/");continue;}
                if(!TrackCatalog.accepts(path))continue;
                var file=fs.getHandle(fs.open(path,li.cil.oc.api.fs.Mode.Read));
                try{
                    if(file.length()>TrackCatalog.MAX_BYTES)continue;
                    byte[] data=new byte[TrackCatalog.MAX_BYTES];
                    String id=TrackCatalog.record(data,0,file.read(data));
                    if(id!=null)names.append(path).append(' ').append(id).append('\n');
                }finally{file.close();}
            }
        }
        return names.toString().getBytes(StandardCharsets.US_ASCII);
    }

    static List<Track> discover(CaseWasm vm,Removable.Request req){
        var found=new ArrayList<Track>();
        int bay=1;
        fixed(found,req,bay,vm.bootMedium);
        if(vm.hardware instanceof RackBlade blade)for(int i=1;i<=blade.slots(19);i++){
            var medium=AppDrive.resolve(vm,i);
            if(!medium.func_190926_b())fixed(found,req,++bay,medium);
        }
        if(req.id()>0&&req.id()<=bay)return found;
        for(var device:Removable.bays(vm)){
            if(++bay>96)break;
            if(req.id()!=0&&req.id()!=bay)continue;
            try{
                if(device.format()>=0){
                    byte[] listing=Removable.Floppies.access(device,req);
                    var files=new TreeMap<String,String>();
                    for(String line:new String(listing,StandardCharsets.US_ASCII).split("\n")){
                        int at=line.indexOf(' ');
                        if(at>0)files.put(line.substring(0,at),line.substring(at+1));
                    }
                    add(found,req,bay,files);
                    continue;
                }
                var port=(RecordDeck.Port)device.tile();
                if(port.doorOpen())continue;
                var medium=port.medium();
                if(medium.func_77973_b() instanceof ItemRecord song){
                    String id=RecordDeck.record(medium);
                    String name=name(id);
                    if(req.path().isEmpty()||name.equals(req.path()))found.add(new Track(bay,name,id,RecordDeck.ticks(RecordDeck.record(medium)),port));
                }else if(medium.func_77942_o()&&medium.func_77978_p().func_74767_n("OasmDataDisc"))
                    add(found,req,bay,TrackCatalog.optical(Removable.dataDisc(device.tile(),medium)));
            }catch(IOException|RuntimeException unavailable){/* one empty bay must not hide other volumes */}
        }
        return found;
    }

    // Copied files have no optical tray. Route their stream from the computer
    // through the same sound card and speaker selection used by a real disc.
    static final class Playback {
        final RecordDeck deck=new RecordDeck();
        final TileEntity source;
        Track track;
        Playback(TileEntity source){this.source=source;}
        boolean matches(Track t){return t.equals(track);}
        long now(){return source.func_145831_w().func_82737_E();}
        void stop(){
            deck.reset();track=null;
            AudioWire.silence(source,deck);
        }
        void tick(CaseWasm host){
            if(track==null)return;
            long time=now();
            if(!host.active()||deck.position(time)>=track.ticks()){stop();return;}
            if(time%20!=0)return;
            try{
                var query=new Removable.Request(TRACK,track.bay(),0,track.path(),Removable.EMPTY);
                if(!discover(host,query).contains(track)||!(host.hardware.discover() instanceof AudioBus bus)
                    ||!deck.sink.equals(bus.sinks.get(deck.output))){stop();return;}
                if(deck.state.equals("playing"))AudioWire.send(source,deck);
            }catch(Exception disconnected){stop();}
        }
        void action(Track t,int action,AudioBus bus)throws Removable.Error{
            if(action==1){
                boolean resume=matches(t)&&deck.state.equals("paused");
                if(bus.route(deck)!=null)throw new Removable.Error(-6);
                track=t;deck.record=t.record();
                if(!resume)deck.offset=0;
                deck.start=now();deck.state="playing";
            }else if(!matches(t))throw new Removable.Error(-7);
            else if(action==3){stop();return;}
            else if(action==2&&deck.state.equals("playing")){
                deck.offset=deck.position(now());deck.state="paused";
            }else throw new Removable.Error(-7);
            deck.serial++;
            AudioWire.send(source,deck);
        }
    }

    static byte[] request(CaseWasm vm,Removable.Request req)throws Removable.Error{
        var host=vm.root();
        var found=discover(host,req);
        if(req.offset()!=0){
            if(found.isEmpty())throw new Removable.Error(-3);
            if(found.size()!=1)throw new Removable.Error(-5);
            Track t=found.get(0);
            try{
                if(!(host.hardware.discover() instanceof AudioBus bus))throw new Removable.Error(-6);
                if(t.port()==null){
                    if(host.music==null)host.music=new Playback(host.hardware instanceof RackBlade blade?blade.rack:(TileEntity)host.hardware);
                    host.music.action(t,req.offset(),bus);
                }else{
                    var port=t.port();
                    if(!bus.drives.contains(port))throw new Removable.Error(-3);
                    String method=switch(req.offset()){
                        case 1 -> "paused".equals(port.deck().state)?"resume":"play";
                        case 2 -> "pause";
                        case 3 -> "stop";
                        default -> throw new Removable.Error(-4);
                    };
                    Object[] result=bus.drive(port,method,new Object[0]);
                    if(!Boolean.TRUE.equals(result[0]))throw new Removable.Error(req.offset()==1?-6:-7);
                }
            }catch(Removable.Error e){throw e;}
            catch(Exception e){throw new Removable.Error(-4);}
        }
        StringBuilder out=new StringBuilder();
        for(var t:found){
            if(t.absolute().length()>100)continue;
            var d=t.port()!=null?t.port().deck():host.music!=null&&host.music.matches(t)?host.music.deck:null;
            long at=d==null?0:d.position(t.port()==null?host.music.now():((TileEntity)t.port()).func_145831_w().func_82737_E());
            String row=t.absolute()+" "+(d==null?"stopped":d.state)+" "+at+" "+t.ticks()+" "+(t.record().hashCode()&0xffffff)+"\n";
            if(out.length()+row.length()>Removable.CHUNK)break;
            out.append(row);
        }
        return out.toString().getBytes(StandardCharsets.US_ASCII);
    }
}