package dev.industrialoc;

import java.nio.*;
import java.nio.file.*;
import java.util.Arrays;
import net.minecraft.nbt.NBTTagCompound;
import javax.sound.sampled.AudioFormat;

public final class DesktopRegression {
    public static void main(String[] args) throws Exception {
        var box=new WindowGesture.Box(125,58,502,330);
        for(int x:new int[]{126,302,624})for(int y:new int[]{60,124,386}){
            var g=WindowGesture.begin(box,310,126,640,480,x,y,41);
            if(x==302&&y==124){assert g==null;continue;}
            var next=g.at(x-45,y+42);
            assert next.w()==(x==126?547:x==624?457:502);
            assert next.h()==(y==60?288:y==386?372:330);
            var clipped=g.at(0,9999);
            assert clipped.x()>=34&&clipped.y()+clipped.h()<=480;
            assert clipped.w()>=310&&clipped.h()>=126;
        }
        GameWindow game=new GameWindow();
        game.pointer(0,563,420,0,640,480);assert game.dragging;
        game.pointer(2,440,318,0,640,480);
        assert !game.captured&&!game.dragging;
        game.toggle();assert game.fullscreen;
        game.toggle();assert !game.fullscreen;
        game.pointer(0,440,318,0,640,480);assert game.dragging;
        System.out.println("Frame edges, corners, clamps, release without motion and fullscreen restore passed");

        DiscMeter spectrum=new DiscMeter();
        var pcm=ByteBuffer.allocate(44100*2).order(ByteOrder.LITTLE_ENDIAN);
        for(int i=0;i<44100;i++)pcm.putShort((short)(10000*Math.sin(2*Math.PI*1000*i/44100)));
        pcm.flip();
        spectrum.feed(pcm,new AudioFormat(44100,16,1,true,false));
        assert pcm.position()==0;
        assert ((spectrum.at(6)>>>32)&15)>8 && ((spectrum.at(6)>>>12)&15)<6;
        String id="minecraft:music_disc_cat";
        byte[] list=RecordTracks.file(id,3700,new Removable.Request(1,3,0,"",new byte[0]));
        assert new String(list).equals("cat.mdk\n");
        assert new String(RecordTracks.file(id,3700,new Removable.Request(2,3,0,"cat.mdk",new byte[0]))).contains(id);
        assert RecordTracks.file(id,3700,new Removable.Request(2,3,900,"cat.mdk",new byte[0])).length==0;
        for(int op:new int[]{3,4,12}){
            try{RecordTracks.file(id,3700,new Removable.Request(op,3,0,"cat.mdk",new byte[0]));throw new AssertionError();}
            catch(Removable.Error e){assert e.code==-2;}
        }
        assert TrackCatalog.disk(Files.readAllBytes(Path.of("work/track-boot.bin")),true).equals(java.util.Map.of("home/mix.mdk",id));
        assert TrackCatalog.disk(Files.readAllBytes(Path.of("work/track-data.bin")),false).equals(java.util.Map.of("mix.mdk",id));
        var data=RecordTracks.file(id,3700,new Removable.Request(2,3,0,"cat.mdk",new byte[0]));
        var single=new DiscFiles(new byte[0]).edit(new MDisc(0,0,MDisc.RW_CAPACITY),"cat.mdk",data);
        String other="minecraft:music_disc_pigstep";
        var two=new DiscFiles(single.image()).edit(single.state(),"pigstep.mdk",
            RecordTracks.file(other,2960,new Removable.Request(2,3,0,"pigstep.mdk",new byte[0])));
        var cd=new DiscFiles(two.image());
        try {cd.rename(two.state(),"cat.mdk","pigstep.mdk");throw new AssertionError();}
        catch(Removable.Error e){assert e.code==-8;}
        var renamed=cd.rename(two.state(),"cat.mdk","mix.mdk");
        assert TrackCatalog.optical(new DiscFiles(renamed.image())).equals(java.util.Map.of("mix.mdk",id,"pigstep.mdk",other));
        assert TrackCatalog.record("junk".getBytes(),0,4)==null;
        System.out.println("Boot and secondary disk scans, CD-RW rename, collision protection and multi-track indexing passed");

        // Reusing a patched config invokes the running Forge loader in an isolated test JVM.
        Path scratch = java.nio.file.Files.createTempDirectory(Path.of("work"), "oc-floppy-");
        li.cil.oc.Settings.load(scratch.resolve("test.conf").toFile());
        var fs=(li.cil.oc.api.fs.FileSystem)Class.forName("li.cil.oc.server.fs.FileSystem$RamFileSystem").getConstructor(long.class).newInstance(1440L*1024);
        try {
            Removable.Floppies.operation(fs,new Removable.Request(3,4,0,"cat.mdk",data));
            Removable.Floppies.operation(fs,new Removable.Request(12,4,0,"cat.mdk","mix.mdk".getBytes()));
            assert fs.makeDirectory("music");
            Removable.Floppies.operation(fs,new Removable.Request(3,4,0,"music/cat.mdk",data));
            var listTracks=new String(RecordTracks.floppy(fs));
            assert listTracks.contains("mix.mdk "+id+"\n") && listTracks.contains("music/cat.mdk "+id+"\n"):listTracks;
            assert Arrays.equals(data,Removable.Floppies.operation(fs,new Removable.Request(2,4,0,"mix.mdk",new byte[0])));
            System.out.println("OC floppy file write, rename, nested search and readback passed");
        } finally {fs.close();}
        AppWindows app=new AppWindows();
        app.fit(640,480);
        var start=app.bounds();
        assert start.w()<606 && start.h()<480 && start.x()>34;
        assert app.drag(0,start.x()+25,start.y()+10);
        assert app.drag(2,start.x()+16,start.y()+15);
        var moved=app.bounds();
        assert moved.x()==start.x()-9 && moved.y()==start.y()+5;
        assert app.drag(0,moved.x()+moved.w()-1,moved.y()+moved.h()-1);
        assert app.drag(2,moved.x()+moved.w()-41,moved.y()+moved.h()-71);
        var resized=app.bounds();
        assert resized.w()==start.w()-40 && resized.h()==start.h()-70;
        var view=app.viewport(640,480);
        assert view.x()>=resized.x()+4 && view.y()>=resized.y()+22;
        assert Math.abs(view.width()*3-view.height()*4)<=4;
        app.maximize();assert app.bounds().w()==606;
        app.maximize();assert app.bounds().equals(resized);
        var root=new PixelDisplay();
        root.w=2;root.h=1;root.f=1;root.pixels=new byte[]{1,2};
        root.guiText.func_74768_a("K9Active",1);
        root.guiText.func_74783_a("K9Apps",new int[]{1,-2});
        var howler=root.layer(2);howler.w=howler.h=howler.f=1;howler.pixels=new byte[]{9};
        root.layer(1).w=2;root.layer(1).h=1;root.layer(1).f=1;root.layer(1).pixels=new byte[]{3,4};
        var received=new PixelDisplay();
        received.receive(root.packet());
        assert Arrays.equals(received.layer(1).pixels,root.layer(1).pixels);
        var delta=root.layer(1).packet();
        delta.func_74757_a("PixelPatch",true);delta.func_74768_a("AppPatch",1);
        delta.func_74768_a("Offset",1);delta.func_74773_a("Data",new byte[]{5});
        received.receive(delta);
        assert Arrays.equals(received.pixels,root.pixels)&&Arrays.equals(received.layer(1).pixels,new byte[]{3,5});
        assert received.layer(2).pixels[0]==9;
        var stack=new AppWindows.Stack();
        stack.sync(received,0);
        var first=stack.byId.get(1);
        first.maximize();
        received.guiText.func_74768_a("K9Active",2);stack.sync(received,0);
        var second=stack.byId.get(2);second.maximize();
        assert first.bounds().equals(second.bounds())&&stack.order.equals(java.util.List.of(1,2));
        received.guiText.func_74768_a("K9Active",1);stack.sync(received,0);
        assert stack.order.equals(java.util.List.of(2,1))&&first.bounds().equals(second.bounds());
        received.palette=new int[256];received.palette[206]=0x4b3012;
        int mask=(1<<1)|(1<<3);
        assert AppWindows.taskAt(received,mask,12,350)==-1;
        assert AppWindows.taskAt(received,mask,12,320)==-3;
        assert AppWindows.taskAt(received,mask,12,285)==1;
        assert AppWindows.taskAt(received,mask,12,250)==2;
        root.layers.clear();root.guiText.func_82580_o("K9Active");root.guiText.func_82580_o("K9Apps");
        received.receive(root.packet());assert received.layers.isEmpty();
        System.out.println("K9 child window, movement, resize, maximize, restore and independent frame patches passed");
        Path local=Path.of(args[0]);
        assert new String(LocalGames.merge(local,new byte[0])).contains("player\t1.1\toasm-local:player/1.1.apc");
        assert LocalGames.read(local,"oasm-local:player/1.1.apc").length>4096;
        System.out.println("Standalone player catalog, read-only .mdk, spectrum and PCM preservation passed");
        byte[] packageBytes=LocalGames.read(local,"oasm-local:player/1.1.apc");
        runPlayer(Arrays.copyOfRange(packageBytes,"APC1\nplayer\n1.1\nhome/player.wasm\n\n\n".length(),packageBytes.length));
        byte[] catalog=new InstallationCD("ioc-cerberus").read("CATALOG.BIN;1");
        byte[] code=Arrays.copyOfRange(catalog,1536,1536+Integer.parseInt(new String(catalog,1024+124,11).trim(),8));
        var guest=new DiskGuest(new GuestRamPages.Owner());
        var state=new NBTTagCompound();
        var input=new KeyboardInput();
        byte[] disk=new byte[2048];
        disk[510]=0x55;disk[511]=(byte)0xaa;disk[466]=(byte)0xdb;disk[470]=2;disk[474]=2;
        int k=0,action=0;
        try {
            for(int epoch=0;epoch<300;epoch++){
                var clock=new IocClock(epoch,epoch,4,4,2,49152);
                clock.a=768_000_000;clock.videoBytes=8<<20;clock.diskCapacity=24<<20;
                clock.graphicsBandwidth=clock.rasterSamples=100_000_000;
                clock.logicalThreads=4;clock.physicalCores=2;clock.linkedCards=clock.linkLimit=1;
                clock.osMode=1+Resolution.tubeMode(MonitorModes.defaultIndex(true));
                if(state.func_74767_n("WaitingForKey")&&input.length()==0){
                    if(k<55)input.append("echo line"+k+"\n",false);
                    else {
                        String live=state.func_74779_i("TextCells");
                        String shown=state.func_74775_l("Graphics").func_74775_l("GuiText").func_74779_i("Cells");
                        switch(k){
                            case 55 -> {assert live.contains("line54");input.appendEvent((char)0,0x10070081);}
                            case 56 -> {assert state.func_74762_e("HistoryOffset")==4&&!shown.contains("line54")&&shown.contains("line50"):shown;
                                        input.appendEvent((char)0,0x40c90000);}
                            case 57 -> {assert state.func_74762_e("HistoryOffset")==28&&live.contains("line54");input.appendEvent((char)0,0x40d10000);}
                            case 58 -> {assert state.func_74762_e("HistoryOffset")==4;input.appendEvent((char)0,0x10030081);}
                            case 59 -> {assert shown.equals(live);input.append("play /3/cat.mdk\n",false);}
                            case 60 -> input.append("pause cat.mdk\n",false);
                            case 61 -> input.append("play cat.mdk\n",false);
                            case 62 -> input.append("stop /3/cat.mdk\n",false);
                            default -> {assert action==4:action;System.out.println("Native shell scrollback, wheel, pages, play, pause, resume, stop passed");return;}
                        }
                    }
                    k++;
                }
                state=guest.epoch(state,code,disk,1,input,new byte[0],false,MediaView.NONE,clock);
                if(state.func_74764_b("ApcSelect")){
                    int drive=state.func_74762_e("ApcSelect");
                    state.func_74768_a("Reply",state.func_74767_n("ApcProbe")?(drive==0?0x53544131:drive==1?24:0):(drive<=1?0x41504332:0));
                    state.func_82580_o("ApcSelect");state.func_82580_o("ApcProbe");state.func_82580_o("ApcCreate");
                }
                if(state.func_74764_b("RmOp")){
                    var request=Removable.Request.parse(state.func_74770_j("RmOp"));
                    state.func_82580_o("RmOp");state.func_74768_a("Reply",-1);
                    if(request.op()==11){
                        assert request.path().equals("cat.mdk") && request.offset()==new int[]{1,2,1,3}[action];
                        assert request.id()==(action==0||action==3?3:0);
                        var resp="/3/cat.mdk playing 15 3700 123\n".getBytes();
                        state.func_74768_a("Reply",resp.length);state.func_74773_a("RmReply",resp);action++;
                    }
                }
                input.consume(state.func_74762_e("Consumed"));
                assert !state.func_74767_n("Halted");
            }
            throw new AssertionError("Stopped at "+k);
        } finally {guest.retire();}
    }
    static void runPlayer(byte[] code) throws Exception {
        var guest=new DiskGuest(new GuestRamPages.Owner());
        var state=new NBTTagCompound();
        var input=new KeyboardInput();
        byte[] disk=new byte[2048];
        disk[510]=0x55;disk[511]=(byte)0xaa;disk[466]=(byte)0xdb;disk[470]=2;disk[474]=2;
        int action=0;
        boolean clicked=false;
        try {
            for(int epoch=0;epoch<300;epoch++){
                var clock=new IocClock(epoch,epoch,4,4,2,49152);
                clock.a=768_000_000;clock.videoBytes=8<<20;clock.diskCapacity=24<<20;
                clock.graphicsBandwidth=clock.rasterSamples=100_000_000;
                clock.logicalThreads=4;clock.physicalCores=2;clock.linkedCards=clock.linkLimit=1;
                clock.osMode=1+Resolution.tubeMode(MonitorModes.defaultIndex(true));
                if(!clicked&&state.func_74775_l("Graphics").func_74762_e("W")==640){
                    input.appendEvent((char)0,0x20000000|(350<<10)|205);
                    clicked=true;
                }
                if(action>0&&input.length()==0)input.appendEvent((char)0,0x40010000);
                state=guest.epoch(state,code,disk,1,input,new byte[0],false,MediaView.NONE,clock);
                input.consume(state.func_74762_e("Consumed"));
                if(state.func_74764_b("RmOp")){
                    var r=Removable.Request.parse(state.func_74770_j("RmOp"));
                    assert r.op()==11;
                    state.func_82580_o("RmOp");
                    if(r.offset()==1){assert r.id()==3&&r.path().equals("cat.mdk");action++;}
                    byte[] reply=("/3/cat.mdk "+(action>0?"playing":"stopped")+" 0 3700 123\n").getBytes();
                    state.func_74768_a("Reply",reply.length);state.func_74773_a("RmReply",reply);
                }
                if(state.func_74767_n("Halted")){
                    assert action==1;
                    System.out.println("Standalone native worker scan, pointer play and quit passed");
                    return;
                }
            }
            throw new AssertionError("Native player failed to close: "+action+" "+state.func_150296_c());
        } finally {guest.retire();}
    }
}
