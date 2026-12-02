package dev.industrialoc;

import dan200.computercraft.ComputerCraft;
import dan200.computercraft.shared.peripheral.speaker.SpeakerPeripheral;
import java.util.Map;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Installed CC speaker and provider registry, using a world with no players. */
public final class ComputerCraftSpeakerTest {
    private static void waitFor(CaseWasm vm,String text)throws Exception{
        long end=System.nanoTime()+180_000_000_000L;
        while(vm.active() && System.nanoTime()<end){
            vm.tick();
            if(vm.terminal().trim().endsWith(text))return;
            Thread.sleep(4);
        }
        throw new AssertionError(vm.status()+" "+vm.terminal());
    }
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        NativeGateTest.FixtureWorld world = new NativeGateTest.FixtureWorld(null);
        BlockPos pos = world.host.east(2);
        SpeakerPeripheral speaker = new SpeakerPeripheral() {
            public net.minecraft.util.math.Vec3d getPosition() { return new net.minecraft.util.math.Vec3d(pos); }
            public World getWorld() { return world; }
            public BlockPos getPos() { return pos; }
            public boolean equals(dan200.computercraft.api.peripheral.IPeripheral other) { return this == other; }
        };
        ComputerCraft.registerPeripheralProvider((w, p, side) -> p.equals(pos) ? speaker : null);
        ComputerCraft.maxNotesPerTick = 8;
        for (int i=0;i<40;i++) speaker.update();
        Map<String,PeripheralCalls.Endpoint> devices = NativePeripherals.discover(world,world.host,Blocks.IRON_BLOCK);
        if (devices.size()!=1) throw new AssertionError(devices);
        PeripheralCalls.Endpoint endpoint=devices.values().iterator().next();
        if (!endpoint.type().equals("speaker") || !endpoint.methods().contains("playNote")) throw new AssertionError();
        if(args.length>=2 && args[0].equals("--burmese")){
            InstallationCD media=new InstallationCD(new java.io.FileInputStream(args[1]));
            byte[] empty=new byte[0];
            int bay=media.run("b",3,-1,empty,false).target;
            if(bay!=1)throw new AssertionError("Drive selection");
            InstallationCD runtime=new InstallationCD(new java.io.FileInputStream(
                new java.io.File(new java.io.File(args[1]).getParent(),"python.iso")));
            if(media.run("install",3,bay,empty,false).writes!=null)throw new AssertionError("Blank HDD accepted");
            byte[] base=runtime.run("install",3,bay,empty,false).writes;
            net.minecraft.item.ItemStack disk=new net.minecraft.item.ItemStack(new BootDrive());
            BootDrive.commit(disk,base);
            CaseWasm standalone=new CaseWasm();
            standalone.hardware=new PeripheralConsoleTest.Fixture();
            try{
                standalone.coldBootDisk(BootDrive.read(disk,0),1);standalone.bindDrive(disk);standalone.power();
                waitFor(standalone,">>>");standalone.paste("6*7\n");waitFor(standalone,"42\n>>>");
            }finally{standalone.detach();}
            if(args.length==3){
                InstallationCD legacy=new InstallationCD(new java.io.FileInputStream(args[2]));
                byte[] previous=legacy.run("install",3,bay,empty,false).writes;
                byte[] upgraded=runtime.run("upgrade",3,bay,previous,true).writes;
                if(upgraded==null)throw new AssertionError("Legacy runtime upgrade");
                if(media.run("install",3,bay,upgraded,true).writes==null)throw new AssertionError("Legacy OS migration");
                int oldBase=BootDrive.word(previous,470)*512,newBase=BootDrive.word(upgraded,470)*512;
                int size=BootDrive.word(previous,474)*512;
                for(int i=0;i<size;i++)if(previous[oldBase+i]!=upgraded[newBase+i])throw new AssertionError("Legacy files changed");
            }
            byte[] installed=media.run("install",3,bay,base,true).writes;
            int start=BootDrive.word(base,470)*512, size=BootDrive.word(base,474)*512;
            int delta=BootDrive.word(installed,474)*512-size;
            for(int i=0;i<size;i++)if(base[start+i]!=installed[start+delta+i])throw new AssertionError("Runtime files changed");
            if(!java.util.Arrays.equals(installed,media.run("upgrade",3,bay,installed,true).writes))throw new AssertionError("Repeated OS install");
            BootDrive.commit(disk,installed);
            CaseWasm vm=new CaseWasm();
            vm.hardware=new PeripheralConsoleTest.Fixture(){
                public IocClock clock(long tick){IocClock c=super.clock(tick);c.videoBytes=PixelGpu.T4_BYTES;return c;}
                public Map<String,PeripheralCalls.Endpoint> discover(){return devices;}
            };
            try {
                vm.coldBootDisk(BootDrive.read(disk,0),1);vm.bindDrive(disk);vm.power();
                waitFor(vm,"/home #");
                if(vm.scanout()==null)throw new AssertionError("Missing T4 framebuffer");
                vm.paste("pythxn"); PeripheralConsoleTest.press(vm,203,0);
                PeripheralConsoleTest.press(vm,14,8); vm.paste("o"); PeripheralConsoleTest.press(vm,205,0);
                PeripheralConsoleTest.press(vm,28,13); waitFor(vm,">>>");
                vm.paste("6*7\n");waitFor(vm,"42\n>>>");
                PeripheralConsoleTest.press(vm,200,0);waitFor(vm,">>> 6*7");
                PeripheralConsoleTest.press(vm,208,0);waitFor(vm,">>>");
                PeripheralConsoleTest.press(vm,32,4);waitFor(vm,"/home #");
                vm.paste("cd /\n");waitFor(vm,"/ #");
                vm.paste("/bin/spe");PeripheralConsoleTest.press(vm,15,9);
                waitFor(vm,"/ # /bin/speaker.py");PeripheralConsoleTest.press(vm,28,13);
                waitFor(vm,"Played harp on "+devices.keySet().iterator().next()+"\n/ #");
                if(!speaker.madeSound(1))throw new AssertionError("No speaker output");
                System.out.println(vm.terminal());
            } finally {vm.detach();}
            return;
        }
        if (args.length==1 && args[0].equals("--packet-server")) {
            java.io.DataInputStream requests=new java.io.DataInputStream(System.in);
            java.io.DataOutputStream replies=new java.io.DataOutputStream(System.out);
            System.out.println("IOC_PACKET_READY"); System.out.flush();
            while (true) {
                int size;
                try { size=requests.readUnsignedShort(); } catch(java.io.EOFException done){break;}
                if(size>PeripheralCalls.LIMIT)throw new java.io.IOException("Oversized packet");
                byte[] packet=new byte[size]; requests.readFully(packet);
                byte[] response=PeripheralCalls.execute(packet,()->devices);
                replies.writeShort(response.length); replies.write(response); replies.flush();
            }
            if(!speaker.madeSound(1))throw new AssertionError("No speaker output");
            return;
        }
        Object[] result=endpoint.call("playNote",new Object[]{"harp".getBytes("UTF-8"),1L,12L});
        if (!Boolean.TRUE.equals(result[0]) || !speaker.madeSound(1)) throw new AssertionError();
        for(int i=0;i<40;i++)speaker.update();
        PeripheralAsync async=new PeripheralAsync();async.startEpoch(new net.minecraft.nbt.NBTTagCompound());
        long token=async.accept((PeripheralAsync.Endpoint)endpoint,"playNote",new Object[]{"harp".getBytes("UTF-8"),1L,12L},"task_complete",8);
        net.minecraft.nbt.NBTTagCompound cut=async.checkpoint();async.startEpoch(cut);
        if(!"completed".equals(async.poll(token)[0]))throw new AssertionError("Missing CC task completion");
        final dan200.computercraft.api.peripheral.IComputerAccess[] attachment={null};
        dan200.computercraft.api.peripheral.IPeripheral delayed=new dan200.computercraft.api.peripheral.IPeripheral(){
            public String getType(){return "delayed";}
            public String[] getMethodNames(){return new String[]{"start"};}
            public Object[] callMethod(dan200.computercraft.api.peripheral.IComputerAccess access,
                    dan200.computercraft.api.lua.ILuaContext context,int index,Object[] values){
                attachment[0]=access;return new Object[]{17};
            }
            public boolean equals(dan200.computercraft.api.peripheral.IPeripheral other){return this==other;}
        };
        PeripheralAsync.Endpoint events=(PeripheralAsync.Endpoint)ComputerCraftBridge.endpoint(delayed,1,"port");
        token=async.accept(events,"start",new Object[0],"done",3);
        cut=async.checkpoint();attachment[0].queueEvent("done",new Object[]{18,"wrong"});
        async.startEpoch(cut);if(!"pending".equals(async.poll(token)[0]))throw new AssertionError();
        attachment[0].queueEvent("done",new Object[]{17,"original"});cut=async.checkpoint();
        async.detach();async=new PeripheralAsync();async.startEpoch(cut);
        Object[] event=async.poll(token);
        if(!"completed".equals(event[0]) || !java.util.Arrays.equals((byte[])event[1],PeripheralCalls.pack(new Object[]{17,"original"})))throw new AssertionError();
        li.cil.oc.Settings.load(new java.io.File(java.nio.file.Files.createTempDirectory("ioc-cc-port").toFile(),"opencomputers.conf"));
        li.cil.oc.util.SideTracker.addServerThread();
        li.cil.oc.api.API.network=li.cil.oc.server.network.Network$.MODULE$;
        OpticalTray origin=new OpticalTray(),tray=new OpticalTray();
        origin.setWorld(world);origin.setPos(world.host);tray.setWorld(world);tray.setPos(pos.up());
        li.cil.oc.api.Network.joinNewNetwork(origin.node());origin.node().connect(tray.node());
        devices.clear();CasePeripherals.scanPorts(devices,origin.node(),world,world.host);
        if(devices.size()!=1 || !devices.values().iterator().next().type().equals("speaker"))throw new AssertionError("Tray route "+devices);
        tray.node().remove();devices.clear();CasePeripherals.scanPorts(devices,origin.node(),world,world.host);
        if(!devices.isEmpty())throw new AssertionError("Detached tray");
        System.out.println("CC speaker discovered through an oASM adapter and accepted playNote.");
    }
}



