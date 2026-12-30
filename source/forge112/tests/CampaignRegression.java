package dev.industrialoc;

import java.nio.file.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import io.netty.buffer.Unpooled;

/** Optional test with local IWADs and add-ons. No existing saves or receipts are opened. */
final class CampaignRegression {
    static DoomLaunch launch(String command) {
        return DoomLaunch.parse((command.replace(' ','\0')+"\0").getBytes(StandardCharsets.US_ASCII));
    }
    public static void main(String... args)throws Exception {
        assert DoomLaunch.DEFAULT.next().equals(launch("-sigil"));
        assert launch("-sigil").next().equals(launch("-sigil2"));
        assert launch("-sigil2").next()==null && launch("-doom2").next()==null;
        assert launch("-doom -file DTWID.WAD").equals(launch("-dtwid"));
        assert launch("-id1").equals(launch("-rust")) && launch("-nerve").equals(launch("-nrftl"));
        var root=Files.createTempDirectory("oasm-campaign-");
        var folders = new HashSet<String>();
        try {
            Path folder=root.resolve("import/doom");
            Files.createDirectories(folder.resolve("extra"));
            for(String file:List.of("doom.wad","doom2.wad"))
                Files.copy(Path.of(args[0],file), folder.resolve(file));
            assert DoomWad.load(DoomWad.inputs(root,DoomLaunch.DEFAULT),DoomLaunch.DEFAULT).setup()[5]==0;
            for(DoomLaunch.Campaign item:DoomLaunch.Campaign.values()) {
                String file=item.launch.patches().get(0);
                assert folders.add(item.launch.saves());
                Files.copy(Path.of(args[1],file),folder.resolve("extra").resolve(file));
            }
            assert DoomWad.load(DoomWad.inputs(root,DoomLaunch.DEFAULT),DoomLaunch.DEFAULT).setup()[5]==2;
            for(int i=2;i<args.length;i++) play(root,launch("-"+args[i]));
        } finally {
            try(var files=Files.walk(root)) {
                for(var f:files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(f);
            }
        }
    }
    static void play(Path root, DoomLaunch game)throws Exception {
        UUID machine=UUID.randomUUID(),player=UUID.randomUUID();
        var grant=new ClientGrant(UUID.randomUUID(),machine,0,game.app().id(),ClientGrant.START,3,768000000,16777216,5000000);
        grant.media=new ClientGrant.Import(game,BootDrive.Model.BROWN,1,0);
        var wire=new ClientGrant();
        var buf=Unpooled.buffer();
        grant.toBytes(buf);
        wire.fromBytes(buf);
        buf.release();
        assert grant.media.equals(wire.media);
        var copy=new PrivateImport(root,player,machine,wire.media);
        assert copy.advance(1)==null;
        assert copy.advance(500000001)==null && copy.writing;
        var disk=copy.advance(300000000001L);
        assert disk!=null && !copy.writing;
        var worker=new ClientWorker(wire.media.launch().app(),null,()->disk);
        if (game.equals(DoomLaunch.DEFAULT)) {
            try {
                worker.input(3);
                for(int i=0;i<11000&&!worker.finished;i++) {
                    worker.step(wire);
                    var screen=worker.view(null);
                    if(i%1000==0) System.out.println("E4 exit test epoch "+i+", frame "+(screen==null?0:screen.revision)+", "+worker.loading());
                    Thread.sleep(10);
                }
                assert worker.continuation()==3 : worker.continuation();
                System.out.println("E4M8 finale returned skill 3 through the native worker.");
            } finally {
                var state=worker.close();
                System.out.println("Halted "+state.func_74767_n("Halted")+" code "+state.func_74762_e("Exit")+" "+state.func_74779_i("TextCells").trim());
            }
            return;
        }
        int frames=0,last=-1,colors=0,first=-1;
        boolean testMenu = Boolean.getBoolean("oasm.checkMenu");
        try {
            worker.input(3);
            for(int i=0;i<1200 && frames<(testMenu?235:125);i++) {
                worker.step(wire);
                assert !worker.finished : "Guest halted";
                var screen=worker.view(null);
                if(screen!=null && screen.w>0 && screen.revision!=last) {
                    last=screen.revision;
                    assert screen.w==320 && screen.h==240 && screen.f==2;
                    assert screen.pixels.length==153600;
                    if(frames==6) first=Arrays.hashCode(screen.pixels);
                    if(frames==10 || frames==30 || frames==58 || frames==84)
                        worker.key((char)(frames==10?0:13),frames==10?1:28);
                    if(frames==120) {
                        assert first!=Arrays.hashCode(screen.pixels);
                        var rgb=new HashSet<Short>();
                        var data=java.nio.ByteBuffer.wrap(screen.pixels);
                        while(data.hasRemaining()) rgb.add(data.getShort());
                        colors=rgb.size();
                    }
                    if(testMenu) {
                        switch(frames) {
                            case 140 -> worker.key((char)0,60);  // F2
                            case 160,200 -> worker.key((char)13,28);
                            case 180 -> worker.key('a',30);
                        }
                        if(frames==121 || frames==159 || frames==198 || frames==232) {
                            var img = new java.awt.image.BufferedImage(screen.w,screen.h,java.awt.image.BufferedImage.TYPE_INT_RGB);
                            for(int j=0;j<screen.w*screen.h;j++) img.setRGB(j%screen.w,j/screen.w,screen.rgb(j));
                            javax.imageio.ImageIO.write(img,"png",Path.of("work/menu-"+game.campaign()+frames+".png").toFile());
                        }
                    }
                    frames++;
                }
                Thread.sleep(10);
            }
        } finally {
            var state=worker.close();
            System.out.println(game.campaign()+" "+frames+" frames, "+colors+" colors, "+state.func_74762_e("RamBytes")+" B, "+state.func_74779_i("TextCells").trim());
        }
        assert frames==(testMenu?235:125) && colors>10;
        if(testMenu) {
            var save = root.resolve("private-saves/"+game.saves()+"/"+player+"/"+machine+".bin");
            assert Files.isRegularFile(save) && Files.size(save)>1024 : "Missing saved game";
        }
    }
}
