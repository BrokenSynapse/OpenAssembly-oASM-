package dev.industrialoc;

import java.io.FileInputStream;
import java.nio.file.*;
import java.util.*;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

public final class PeripheralConsoleTest {
    static class Fixture implements WasmHost {
        Thread server=Thread.currentThread();
        int calls;
        public void markChanged(){}
        public IocClock clock(long up){return new IocClock(up,up,4,4,2);}
        public Map<String,PeripheralCalls.Endpoint> discover(){
            if(Thread.currentThread()!=server)throw new AssertionError("World operation on worker");
            return Collections.singletonMap("gate-test",new PeripheralCalls.Endpoint(){
                public String type(){return "flux_gate";}
                public Collection<String> methods(){return Arrays.asList("getSignalLowFlow","getTestMap");}
                public Object[] call(String method,Object[] args){calls++;return new Object[]{method.equals("getTestMap")?Collections.singletonMap("status","running"):42L};}
            });
        }
    }
    static void await(CaseWasm vm,String text) throws Exception {
        long end=System.nanoTime()+15_000_000_000L;
        while(vm.active() && System.nanoTime()<end){vm.tick();if(vm.terminal().trim().endsWith(text.trim()))return;Thread.sleep(4);}
        throw new AssertionError("Expected "+text+" in "+vm.terminal());
    }
    static void press(CaseWasm vm,int key,int c){vm.key((char)c,key,true);vm.key((char)c,key,false);}
    public static void main(String[] args)throws Exception{
        Bootstrap.register();
        Fixture hardware=new Fixture();
        CaseWasm vm=new CaseWasm();vm.hardware=hardware;
        vm.coldBootDisk(Files.readAllBytes(Paths.get(args[2])),1);vm.power();
        for(int i=0;i<500 && vm.active();i++){vm.tick();Thread.sleep(5);}
        if(vm.active() || vm.exitCode()!=0 || hardware.calls!=1)throw new AssertionError("C guest "+vm.status());
        vm.detach();
        InstallationCD lua=new InstallationCD(new FileInputStream(args[0])),lts=new InstallationCD(new FileInputStream(args[1]));
        byte[] base=lua.run("install",1,0,new byte[0],false).writes;
        ItemStack disk=new ItemStack(new BootDrive());
        BootDrive.commit(disk,lts.run("install",1,0,base,true).writes);
        vm=new CaseWasm();vm.hardware=hardware;
        try{
            vm.coldBootDisk(BootDrive.read(disk,0),1);vm.bindDrive(disk);vm.power();
            await(vm,"/home #");vm.paste("lua\n");await(vm,"lua>");
            int pos=vm.terminal().lastIndexOf("lua>");
            net.minecraft.nbt.NBTTagCompound saved=new net.minecraft.nbt.NBTTagCompound();vm.save(saved);
            String cells=saved.getCompoundTag("DiskCheckpoint").getString("TextCells");
            int idx=cells.lastIndexOf("lua>");
            if(pos<0 || idx<0 || vm.cellColors(true)[idx]==0xffffff || vm.cellColors(true)[idx]==0)
                throw new AssertionError("Prompt lost color");
            vm.paste("13\n");await(vm,"13\nlua>");
            press(vm,200,0);await(vm,"lua> 13");
            press(vm,208,0);await(vm,"lua>");
            press(vm,200,0);press(vm,203,0);press(vm,3,'2');press(vm,205,0);press(vm,28,13);await(vm,"123\nlua>");
            vm.paste("return component.proxy('gate-test').getTestMap().status,component.invoke('gate-test','getSignalLowFlow')\n");
            await(vm,"lua>");long limit=System.nanoTime()+5_000_000_000L;
            while(hardware.calls<3 && System.nanoTime()<limit){vm.tick();Thread.sleep(5);}
            if(hardware.calls<3)throw new AssertionError(vm.terminal());
            vm.paste("local r=component.invokeBatch({{'gate-test','getSignalLowFlow'},{'gate-test','getSignalLowFlow'}}); print(r[1][2]+r[2][2])\n");
            await(vm,"84\nlua>");
            vm.key((char)0,29,true);press(vm,32,4);vm.key((char)0,29,false);await(vm,"/home #");
            vm.paste("home\n");await(vm,"/home #");
            if(vm.terminal().contains("stack traceback") || vm.terminal().contains("nil value"))throw new AssertionError(vm.terminal());
            System.out.println("Independent C discovery/invoke, Lua proxy and map, colored LTS lua>, history, arrows, insertion and Ctrl+D passed.");
        } finally {vm.detach();}
    }
}
