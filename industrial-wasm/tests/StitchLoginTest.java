package dev.industrialoc;
import net.minecraft.init.Bootstrap;
public class StitchLoginTest {
    public static void main(String[] args)throws Exception{
        Bootstrap.register();
        String dir=args[0];
        byte[] disk=StitchTest.disc(dir,"lua551").run("install",1,0,new byte[0],false).writes;
        disk=StitchTest.change(StitchTest.disc(dir,"openos-lts"),"install",disk);
        disk=StitchTest.change(StitchTest.disc(dir,"stitch"),"install",disk);
        CaseWasm vm=new CaseWasm();
        vm.hardware=new PeripheralConsoleTest.Fixture();
        try{
            net.minecraft.item.ItemStack hdd=new net.minecraft.item.ItemStack(new BootDrive());
            BootDrive.commit(hdd,disk);
            vm.coldBootDisk(BootDrive.read(hdd,0),1);vm.bindDrive(hdd);vm.power();
            PeripheralConsoleTest.await(vm,"/home #");
            PeripheralConsoleTest.press(vm,32,4);
            for(String command:new String[]{"cls","clear"}){
                vm.paste(command);PeripheralConsoleTest.press(vm,28,13);
                vm.paste("echo "+command+"_$STITCH_ACTIVE");PeripheralConsoleTest.press(vm,28,13);
                PeripheralConsoleTest.await(vm,command+"_Stitch\n/home #");
                if(vm.terminal().contains("OpenOS LTS"))throw new AssertionError("Screen was not cleared");
            }
            System.out.println("PASS login, Ctrl+D, cls and clear");
        }finally{vm.detach();}
    }
}

