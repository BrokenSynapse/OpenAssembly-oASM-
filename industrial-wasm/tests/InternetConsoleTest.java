package dev.industrialoc;

import java.util.*;
import java.nio.charset.StandardCharsets;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

/** Exercise the stock wget client against a deterministic, chunked guest-bus response. */
public final class InternetConsoleTest {
    public static void main(String[] args)throws Exception{
        Class<?> names=Class.forName("li.cil.oc.Constants$ItemName$");
        String installedName=(String)names.getMethod("InternetCard").invoke(names.getField("MODULE$").get(null));
        if(!IndustrialCase.isInternetCard(installedName) || IndustrialCase.isInternetCard("graphicscard"))
            throw new AssertionError("Card descriptor mismatch: "+installedName);
        Bootstrap.register();
        byte[] lua=StitchTest.disc(args[0],"lua551").run("install",1,0,new byte[0],false).writes;
        ItemStack disk=new ItemStack(new BootDrive());
        BootDrive.commit(disk,StitchTest.change(StitchTest.disc(args[0],"openos-lts"),"install",lua));
        final int[] reads={0},closes={0};
        CaseWasm vm=new CaseWasm();
        vm.hardware=new PeripheralConsoleTest.Fixture(){
            public Map<String,PeripheralCalls.Endpoint> discover(){
                return Collections.singletonMap("internet-test",new PeripheralCalls.Endpoint(){
                    public String type(){return "internet";}
                    public Collection<String> methods(){return Arrays.asList("request","iocStream","isHttpEnabled");}
                    public Object[] call(String m,Object[] a){
                        if(m.equals("isHttpEnabled"))return new Object[]{true};
                        if(m.equals("request")){reads[0]=0;return new Object[]{"test-token"};}
                        String op=new String((byte[])a[1],StandardCharsets.UTF_8);
                        if(op.equals("close")){closes[0]++;return new Object[0];}
                        if(!op.equals("read"))throw new AssertionError(op);
                        String[] chunks={"","IOC_","DOWNLOAD_OK",null};
                        return new Object[]{chunks[reads[0]++]};
                    }
                });
            }
        };
        try{
            vm.coldBootDisk(BootDrive.read(disk,0),1);vm.bindDrive(disk);vm.power();
            PeripheralConsoleTest.await(vm,"/home #");
            vm.paste("wget -q https://example.com/test downloaded.txt\n");
            PeripheralConsoleTest.await(vm,"downloaded.txt\n/home #");
            vm.paste("cat downloaded.txt\n");
            PeripheralConsoleTest.await(vm,"IOC_DOWNLOAD_OK\n/home #");
            if(reads[0]!=4 || closes[0]!=1)throw new AssertionError("Stream lifecycle");
            vm.paste("pastebin get FJCyZYWD library-test.lua\n");
            PeripheralConsoleTest.await(vm,"Saved data to /home/library-test.lua\n/home #");
            vm.paste("cat library-test.lua\n");
            PeripheralConsoleTest.await(vm,"IOC_DOWNLOAD_OK\n/home #");
            if(reads[0]!=4 || closes[0]!=2)throw new AssertionError("Pastebin stream lifecycle");
            System.out.println("Stock wget and pastebin saved the complete response and closed both handles.");
        }finally{vm.detach();}
    }
}
