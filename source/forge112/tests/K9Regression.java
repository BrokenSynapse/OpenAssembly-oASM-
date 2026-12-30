package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.minecraft.util.math.BlockPos;

public final class K9Regression {
    private static void pointer(int kind, int x, int y) {
        ByteBuf packet=Unpooled.buffer();
        ByteBuf copy=Unpooled.buffer();
        try {
            new RackDisplayPointer(new BlockPos(-100,85,17),kind,x,y,1).toBytes(packet);
            assert packet.readableBytes()==(kind<4?16:18);
            RackDisplayPointer decoded=new RackDisplayPointer();
            decoded.fromBytes(packet.duplicate());
            decoded.toBytes(copy);
            assert packet.equals(copy);
            packet.skipBytes(12);
            assert packet.readUnsignedByte()==kind;
            assert (kind<4?packet.readUnsignedByte():packet.readUnsignedShort())==x;
            assert (kind<4?packet.readUnsignedByte():packet.readUnsignedShort())==y;
            assert packet.readUnsignedByte()==1;
        } finally {
            packet.release();
            copy.release();
        }
    }
    private static void installation(byte[] binary,BootDrive.Model drive) {
        int size=(binary.length+1023)&~1023;
        var bus=new GuestBus(new net.minecraft.nbt.NBTTagCompound(),new byte[size],1,"",null,false,null);
        bus.diskCapacity=size;
        bus.driveModel=drive;
        bus.diskHead=-1;
        byte[] file=Arrays.copyOf(binary,size);
        long start=System.nanoTime();
        for(int i=0;i<size;i+=1024) {
            int written=bus.writeBlock(i,Arrays.copyOfRange(file,i,i+1024));
            assert written==1024;
        }
        long write=System.nanoTime();
        assert write-start >= (long)(1e9*(size/1024)/FastIo.rate(drive,1))-3_000_000;
        for(int i=0;i<size;i+=1024)bus.diskAccess(i,1024,false);
        long end=System.nanoTime();
        assert Arrays.equals(bus.blocks(),file);
        assert end-write >= (long)(1e9*(size/1024)/FastIo.rate(drive,0))-3_000_000;
        System.out.printf("K9 %s %d bytes, write %.1f ms, readback %.1f ms%n",drive,binary.length,
            (write-start)/1e6,(end-write)/1e6);
    }

    private static void scheduling() {
        var turns = new CaseWasm.InputTurns();
        for (int i=0;i<5;i++) {
            var clock = new IocClock(12,12,4,4,2);
            clock.a=1000;
            assert turns.ready(12,true);
            turns.begin(12,clock,true);
            assert clock.a==1000-113*i;
            assert !turns.ready(12,true); // still running or out of fuel
            clock.unusedFuel=clock.a-113;
            assert !turns.ready(12,false);
        }
        assert !turns.ready(12,true) && turns.ready(13,false);
        assert HybridTasks.gameLane(new int[]{0},1)==0;
        assert HybridTasks.gameLane(new int[]{0,0},1)==1;
        int[] lanes=new int[8];
        for(int i=1;i<8;i++){
            int lane=HybridTasks.gameLane(lanes,4);
            assert lane>0 && lanes[lane]==0;
            if(i<4)assert lane%4!=0;
            lanes[lane]++;
        }
        assert HybridTasks.gameLane(lanes,4)>0;
        var doom=ClientWorker.gameExecutor("DOOM");
        var quake=ClientWorker.gameExecutor("Quake");
        var gate=new java.util.concurrent.CountDownLatch(2);
        java.util.concurrent.Callable<Thread> job=()->{
            gate.countDown();
            if(!gate.await(3,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("Games serialized");
            return Thread.currentThread();
        };
        try {
            var a=doom.submit(job);
            var b=quake.submit(job);
            assert a.get()!=b.get() && a.get().isDaemon() && b.get().isDaemon();
        } catch(Exception e){throw new AssertionError(e);}
        finally {doom.shutdownNow();quake.shutdownNow();}
        System.out.println("Keyboard wake budget, virtual game lanes and concurrent private workers passed.");
    }

    private static void movedIcon() throws java.io.IOException {
        var dir=java.nio.file.Files.createTempDirectory("k9-icons-");
        var file=dir.resolve("quake.png");
        try {
            var art=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);
            art.setRGB(0,0,0x334455);
            javax.imageio.ImageIO.write(art,"png",file.toFile());
            var icons=new K9Icons(dir);
            PixelDisplay display=new PixelDisplay();
            display.w=800;display.h=600;display.f=1;
            display.palette=new int[256];
            display.pixels=new byte[800*600];
            int[] output=new int[800*600];
            assert K9Icons.logicalWidth(display)==800 && K9Icons.logicalHeight(display)==600;
            display.palette[239]=0x4b3901;
            display.palette[238]=640<<12|480;
            display.palette[255]=2<<22;
            display.palette[211]=1<<23|240<<11|80;
            assert K9Icons.logicalWidth(display)==640 && K9Icons.logicalHeight(display)==480;
            int first=100*800+300;
            display.pixels[first]=(byte)249;
            display.pixels[first+2]=(byte)251;
            display.pixels[first+3]=(byte)240;
            icons.composite(display,output,100,101,0);
            assert output[first]==0xff334455 && output[first+2]==0xff334455;
            assert output[first+1]==0 && output[first+3]==0;
        } finally {
            java.nio.file.Files.deleteIfExists(file);
            java.nio.file.Files.deleteIfExists(dir);
        }
    }
    private static void display() {
        int ram = 16 << 20, i50 = MonitorModes.INTERLACE | 50;
        assert MonitorModes.defaultIndex(true)==3;
        int crt=1+2*Resolution.WIDTHS.length;
        assert MonitorModes.gameMode(crt+3)==crt+3;
        assert MonitorModes.gameMode(crt+12)==crt+8;
        assert MonitorModes.geometry(3,true)==Resolution.pack(800,600);
        assert MonitorModes.supports(true,9,60,ram,0,2);
        assert !MonitorModes.supports(true,9,75,ram,0,2);
        assert MonitorModes.lineHz(9,60)==67500 && MonitorModes.clockHz(9,60)==126900000;
        assert MonitorModes.clockHz(9,60)==2*MonitorModes.clockHz(9,MonitorModes.INTERLACE|60);
        assert MonitorModes.geometry(12,true)==Resolution.pack(2160,1440);
        assert MonitorModes.supports(true,12,i50,ram,0,2);
        assert MonitorModes.lineHz(12,i50)==37500 && MonitorModes.clockHz(12,i50)==114000000;
        assert !MonitorModes.supports(true,12,MonitorModes.INTERLACE|60,ram,0,2);
        assert !MonitorModes.supports(true,12,60,ram,0,2);
        assert !MonitorModes.supports(true,12,i50,ram/2,0,2);
        assert !MonitorModes.supports(false,12,i50,ram,0,2);
        assert !MonitorModes.supports(true,3,i50,ram,0,2);
        GameWindow game = new GameWindow();
        assert !game.pointer(0,125,66,0,640,480) && game.dragging;
        game.pointer(1,59,15,0,640,480);
        game.pointer(2,59,15,0,640,480);
        assert !game.dragging && !game.captured;
        game.pointer(0,60,80,0,640,480);
        game.pointer(2,60,80,0,640,480);
        assert game.captured;
        game.release();
        assert game.pointer(0,486,18,0,640,480);
        game.pointer(0,465,18,0,640,480);
        assert game.maximized && !game.fullscreen && !game.captured;
        assert game.bounds().equals(new WindowGesture.Box(34,0,606,480));
        game.fit(800,600);
        assert game.maximized && game.bounds().equals(new WindowGesture.Box(34,0,766,600));
        game.toggle();
        assert game.fullscreen && game.captured && game.maximized;
        game.toggle();
        assert !game.fullscreen && !game.captured;
        PixelDisplay src=new PixelDisplay(),dst=new PixelDisplay();
        src.w=2160;src.h=1440;src.f=2;
        src.pixels=new byte[src.w*src.h*src.f];
        Arrays.fill(src.pixels,120,2100000,(byte)77);
        var tag=src.packet();
        assert tag.func_74770_j("ZPixels").length>0;
        dst.receive(tag);
        assert Arrays.equals(src.pixels,dst.pixels);
        tag.func_74768_a("RawBytes",src.pixels.length+1);
        dst.receive(tag);
        assert dst.revision==1;
        System.out.println("CRT field rate, pixel clock, VRAM, game window and high-resolution scanout passed.");
    }
    private static void upgrade(String previous,String current) throws java.io.IOException {
        byte[] before=java.nio.file.Files.readAllBytes(java.nio.file.Path.of(previous));
        byte[] release=java.nio.file.Files.readAllBytes(java.nio.file.Path.of(current));
        int data=BootDrive.word(before,470)*512;
        int changed=BootDrive.word(release,470)*512;
        // Simulate an edited home/readme on a separate in-memory instance.
        before[data+512]='K';
        byte[] updated=StockOsUpgrade.apply("ioc-cerberus",before,release,48<<20);
        assert Arrays.equals(updated,512,changed,release,512,changed);
        assert Arrays.equals(updated,changed,updated.length,before,data,before.length);
        System.out.println("Cerberus upgrade installed the new boot partition and preserved the data partition.");
    }
    private static void numaLaunch() {
        int node = Numa.socketKiB(3*8192, 12288, 1, true);
        assert node+node == 49152;
        assert node+Numa.socketKiB(8192, 12288, 1, true) == 32768;
        assert Numa.socketKiB(0, 12288, 1, true) == 0;
        assert Numa.socketKiB(24576, 12288, 1, false) == 12288;
        assert Numa.socketKiB(24576, 32768, 2, false) == 16384;
        assert Numa.factor(node,node)<1 && Numa.factor(node,node)>Numa.factor(node,8192);
        ByteBuf packet = Unpooled.buffer();
        try {
            var token = java.util.UUID.randomUUID();
            var msg = new ClientGrant(token,token,17L,3,ClientGrant.FAILED,0,0L,0,0);
            msg.reason = "Quake   Need 25792 KiB RAM, 24576 KiB installed.";
            msg.toBytes(packet);
            var result = new ClientGrant();
            result.fromBytes(packet);
            assert !packet.isReadable() && result.op==ClientGrant.FAILED && result.panel==17;
            assert result.reason.equals(msg.reason);
        } finally { packet.release(); }
        System.out.println("NUMA bank addressing and launcher error messages passed.");
    }
    public static void main(String[] args) throws java.io.IOException {
        numaLaunch();
        assert HybridTasks.button(DoomLaunch.DEFAULT)==1;
        assert HybridTasks.button(DoomLaunch.parse("-doom2\0".getBytes(StandardCharsets.US_ASCII)))==2;
        assert HybridTasks.button(QuakeLaunch.ID1)==3;
        assert HybridTasks.button(DoomLaunch.parse("-plutonia\0".getBytes(StandardCharsets.US_ASCII)))==4;
        assert HybridTasks.button(DoomLaunch.parse("-tnt\0".getBytes(StandardCharsets.US_ASCII)))==5;
        for(int h : new int[]{270,480,600,1080,1440}) {
            for(int mask : new int[]{2,4,8,10,14,62,62|5<<8})for(int id=1;id<=5;id++){
                if((mask&(1<<id))==0)continue;
                var rail=new PixelDisplay();
                rail.w=640;rail.h=h;
                int y=K9Icons.buttonY(rail,mask,Integer.bitCount(mask&((1<<id)-1)));
                assert y>268 && y+30<K9Icons.height(h)-35;
                assert AppWindows.taskAt(rail,mask,17,y+15)==-id;
                assert AppWindows.taskAt(rail,mask,17,y-1)==0;
                assert AppWindows.taskAt(rail,mask,34,y+10)==0;
            }
        }
        pointer(RackDisplayPointer.K9_FOCUS,3,0);
        pointer(RackDisplayPointer.K9_FOCUS,0,3);
        if(args.length==2){upgrade(args[0],args[1]);return;}
        byte[] masks=TerminalGlyphs.desktopMasks(6990);
        assert masks.length==6990;
        if(args.length==1){
            var atlas=java.nio.file.Path.of(args[0]);
            java.nio.file.Files.write(atlas,masks);
            for(int scale:new int[]{110,125,150,175,200,225,250,275,300}){
                int w=(6*scale+50)/100,b=(7*scale+50)/100,h=(8*scale+50)/100;
                int len=95*(w+b)*h;
                byte[] ui=TerminalGlyphs.desktopMasks(len);
                assert ui!=null&&ui.length==len;
                java.nio.file.Files.write(atlas.resolveSibling("k9-"+len+".bin"),ui);
            }
            for(int w=6;w<=42;w++){
                int len=190*w*w+10*(w/2)*(w-1);
                java.nio.file.Files.write(atlas.resolveSibling("k9-"+len+".bin"),TerminalGlyphs.desktopMasks(len));
            }
        }
        display();
        scheduling();
        movedIcon();
        for(int release:new int[]{13,14,15}){
            var previous=java.nio.file.Path.of("out/OpenAssembly-1.20.1-1.0."+release+".jar");
            if(java.nio.file.Files.isRegularFile(previous))try(var jar=new java.util.zip.ZipFile(previous.toFile())){
                byte[] old=jar.getInputStream(jar.getEntry("assets/industrialoc/apc/k9.apc")).readAllBytes();
                int start="APC1\nk9\n1.0\nhome/k9.wasm\n\n\n".getBytes(StandardCharsets.US_ASCII).length;
                byte[] exe=Arrays.copyOfRange(old,start,old.length);
                assert K9Package.matches(exe);
                exe[256]^=1;
                assert !K9Package.matches(exe);
            }
        }
        byte[] archive=K9Package.data();
        int n="APC1\nk9\n1.0\nhome/k9.wasm\n\n\n".getBytes(StandardCharsets.US_ASCII).length;
        assert archive.length>n && archive.length<=1048576;
        byte[] binary=Arrays.copyOfRange(archive,n,archive.length);
        assert K9Package.matches(binary);
        installation(binary,BootDrive.Model.BROWN);
        installation(binary,BootDrive.Model.SSD);
        binary[binary.length-1]^=1;
        assert !K9Package.matches(binary);
        assert !K9Package.matches(new byte[0]);
        for(int i=0;i<4;i++){
            pointer(i,120,36);
            pointer(i+4,0,0);
            pointer(i+4,639,479);
            pointer(i+4,2159,1439);
        }
        System.out.println("K9 package identity and legacy cell and full VGA mouse packet tests passed.");
    }
}
