package dev.industrialoc;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import java.util.regex.*;
/** Boot each OS without Stitch and verify its native system report. */
public final class OsFetchTest{
    public static void main(String[] args)throws Exception{
        Bootstrap.register();
        String dir="src/industrialOc/resources/assets/industrialoc/wasm";
        for(String os:new String[]{"openos-lts","burmese","cerberus"}){
            byte[] base=new byte[0];
            if(!os.equals("cerberus"))base=StitchTest.disc(dir,os.equals("burmese")?"python":"lua551").run("install",1,0,base,false).writes;
            byte[] image=StitchTest.disc(dir,os).run("install",1,0,base,base.length>0).writes;
            ItemStack drive=new ItemStack(new BootDrive());BootDrive.commit(drive,image);
            CaseWasm vm=BurmeseStitchTest.boot(drive,MediaView.NONE);
            try{
                if(!vm.terminal().contains("k RAM)") || !vm.terminal().contains("\u2552"))throw new AssertionError(vm.terminal());
                vm.paste("fastfetch\n");
                long end=System.nanoTime()+60_000_000_000L;
                while(vm.active() && System.nanoTime()<end){
                    vm.tick();String text=vm.terminal();
                    if(text.contains("Boot HDD") && text.trim().endsWith("/home #"))break;
                    Thread.sleep(3);
                }
                String result=vm.terminal();
                for(String key:new String[]{"OS","Host","Architecture","Runtime","Shell","Directory","Logical CPUs","RAM","Uptime","Linked GPUs","VRAM","Display","Boot HDD"}){
                    Matcher m=Pattern.compile("(?m)^.{20}"+key+" +\\S").matcher(result);
                    if(!m.find())throw new AssertionError(os+" missing "+key+"\n"+result);
                }
                int amber=0, white=0;
                for(int color:vm.cellColors(true)){
                    if(color==0xf0ab59)amber++;
                    if(color==0xffffff)white++;
                }
                if(amber<40 || white==0)throw new AssertionError(os+" missing report colors");
                System.out.println(os+" banner and native fastfetch passed");
            }finally{vm.detach();}
        }
    }
}
