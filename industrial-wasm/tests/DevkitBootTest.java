package dev.industrialoc;
import java.nio.file.*;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

public final class DevkitBootTest {
    static void command(CaseWasm vm,String cmd,String expected)throws Exception{
        vm.paste(cmd+"\n");
        long end=System.nanoTime()+120_000_000_000L;
        while(System.nanoTime()<end && vm.active()){
            vm.tick();Thread.sleep(2);
            String out=vm.terminal();
            if(out.contains(expected) && out.trim().endsWith("DEVKIT>") && out.lastIndexOf(cmd)>=0)return;
            if(out.contains("Command failed"))throw new AssertionError(out);
        }
        throw new AssertionError(vm.status()+" "+vm.terminal());
    }
    public static void main(String[] args)throws Exception{
        Bootstrap.register();if(args.length>1)Files.copy(Paths.get(args[1]),CaseWasm.assets().resolve("industrial-worker.exe"),StandardCopyOption.REPLACE_EXISTING);
        byte[] iso=Files.readAllBytes(Paths.get(args[0]));
        MediaView view=new MediaView(true,false,new MDisc(iso.length,iso.length,MDisc.BD_CAPACITY),iso);
        CaseWasm vm=new CaseWasm();
        vm.hardware=new PeripheralConsoleTest.Fixture(){public MediaView mountMedia(){return view;}};
        byte[] kernel=new InstallationCD(new java.io.ByteArrayInputStream(iso)).system();
        try{
            vm.coldBootDisk(kernel,1);vm.power();PeripheralConsoleTest.await(vm,"DEVKIT>");
            System.out.println("Diskless BIOS module boot: "+vm.terminal());
            ItemStack hdd=new ItemStack(new BootDrive());vm.bindDrive(hdd);
            command(vm,"install confirm","Installed. HDD is bootable.");
            if(!java.util.Arrays.equals(BootDrive.read(hdd,0),kernel))throw new AssertionError("Wrong installed kernel");
            command(vm,"bat /build.bat","Hello from oASM guest C");
            vm.paste("edit /bench.c\nint main(void){int v=7; if(v*6==42) puts(\"T4 guest binary ran\"); return 0;}\n.\n");
            PeripheralConsoleTest.await(vm,".\nDEVKIT>");
            command(vm,"cc /bench.c -o /bench.wasm","cc /bench.c -o /bench.wasm");
            command(vm,"exec /bench.wasm","\nT4 guest binary ran\n");
            command(vm,"asm /add.wat -o /add.wasm","asm /add.wat -o /add.wasm\nDEVKIT>");
            System.out.println(vm.terminal());
        }finally{vm.detach();}
    }
}


