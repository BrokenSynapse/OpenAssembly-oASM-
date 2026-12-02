package dev.industrialoc;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

/** Drive both packaged shells through the internet-card stream protocol without network access. */
public final class GuestDownloadTest {
    static class Card extends PeripheralConsoleTest.Fixture implements PeripheralCalls.Endpoint {
        int reads, closes;
        String url;
        public String type(){return "internet";}
        public Collection<String> methods(){return Arrays.asList("request","iocStream");}
        public Map<String,PeripheralCalls.Endpoint> discover(){return Collections.singletonMap("test-card",this);}
        public Object[] call(String method,Object[] args){
            if(method.equals("request")){
                reads=0;
                url=new String((byte[])args[0],StandardCharsets.UTF_8);
                return new Object[]{"stream"};
            }
            String op=new String((byte[])args[1],StandardCharsets.UTF_8);
            switch(op){
                case "finishConnect":return new Object[]{true};
                case "response":return new Object[]{200,"OK"};
                case "read":return ++reads==1 ? new Object[]{new byte[0]} :
                    reads==2 ? new Object[]{"Downloaded through card"} : new Object[0];
                case "close":closes++;return new Object[0];
                default:throw new AssertionError(op);
            }
        }
    }
    public static void main(String[] args)throws Exception{
        Bootstrap.register();
        for(String system:new String[]{"cerberus","burmese"}){
            byte[] disk=new byte[0];
            if(system.equals("burmese"))disk=new InstallationCD("ioc-python").run("install",1,0,disk,false).writes;
            disk=new InstallationCD("ioc-"+system).run("install",1,0,disk,disk.length>0).writes;
            ItemStack drive=new ItemStack(new BootDrive());
            BootDrive.commit(drive,disk);
            Card card=new Card();
            CaseWasm vm=new CaseWasm();
            vm.hardware=card;
            try{
                vm.coldBootDisk(BootDrive.read(drive,0),1);
                vm.bindDrive(drive);vm.power();
                BurmeseStitchTest.waitFor(vm,"/home #");
                vm.paste("pastebin get Example result\n");
                BurmeseStitchTest.waitFor(vm,system.equals("cerberus")?"Saved.\n/home #":"bytes to /home/result\n/home #");
                if(card.closes!=1 || !"https://pastebin.com/raw/Example".equals(card.url))throw new AssertionError(card.url);
                vm.paste("cat result\n");
                BurmeseStitchTest.waitFor(vm,system.equals("cerberus")?"Downloaded through card\n/home #":"Downloaded through card/home #");
                System.out.println(system+" saved and read the complete download");
            }finally{vm.detach();}
        }
    }
}
