package dev.industrialoc;
import java.io.*;
import java.util.*;
import net.minecraft.init.*;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

public class TrackEndTest {
    public static void main(String[] args)throws Exception{
        Bootstrap.register();
        long[] time={1};
        NativeGateTest.FixtureWorld world=new NativeGateTest.FixtureWorld(null){
            public long getTotalWorldTime(){return time[0];}
            public void markChunkDirty(BlockPos pos,net.minecraft.tileentity.TileEntity tile){}
        };
        NativeTray tray=new NativeTray();tray.setWorld(world);tray.disc=new ItemStack(Items.RECORD_11);
        AudioBus bus=new AudioBus(world.host);
        bus.sinks.put("remote",world.host.east(12));
        bus.put("tray",new PeripheralCalls.Endpoint(){
            public String type(){return tray.type();}
            public Collection<String> methods(){return tray.methods();}
            public Object[] call(String method,Object[] args){return bus.drive(tray,method,args);}
        });
        CaseWasm vm=new CaseWasm();
        vm.hardware=new PeripheralConsoleTest.Fixture(){
            public Map<String,PeripheralCalls.Endpoint> discover(){return bus;}
        };
        InstallationCD lua=new InstallationCD(new FileInputStream(args[0])),lts=new InstallationCD(new FileInputStream(args[1]));
        ItemStack disk=new ItemStack(new BootDrive());
        BootDrive.commit(disk,lts.run("install",1,0,lua.run("install",1,0,new byte[0],false).writes,true).writes);
        try{
            vm.coldBootDisk(BootDrive.read(disk,0),1);vm.bindDrive(disk);vm.power();
            PeripheralConsoleTest.await(vm,"/home #");vm.paste("lua\n");PeripheralConsoleTest.await(vm,"lua>");
            vm.paste("d=require('component').optical_drive; print(d.play(),d.getState())\n");
            PeripheralConsoleTest.await(vm,"playing\nlua>");
            time[0]+=1423;tray.update();
            if(!tray.deck().state.equals("stopped"))throw new AssertionError(tray.deck().state);
            vm.paste("print(d.getState(),6*7)");PeripheralConsoleTest.press(vm,28,13);
            PeripheralConsoleTest.await(vm,"42\nlua>");
            vm.key((char)0,29,true);PeripheralConsoleTest.press(vm,32,4);vm.key((char)0,29,false);
            PeripheralConsoleTest.await(vm,"/home #");
            System.out.println("Record ended naturally. Enter returned 42 and Ctrl+D returned to the OpenOS shell.");
        }finally{vm.detach();}
    }
}
