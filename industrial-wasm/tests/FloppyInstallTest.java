package dev.industrialoc;

import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import li.cil.oc.api.fs.FileSystem;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

public final class FloppyInstallTest {
    static void execute(ItemStack disk,byte[] media,String prompt,String command,String expected) throws Exception {
        CaseWasm vm=new CaseWasm();
        vm.coldBootDisk(BootDrive.read(disk,0),2);
        vm.bindDrive(disk);vm.floppy=media;vm.power();
        boolean sent=false;
        long deadline=System.nanoTime()+150000000000L;
        try {
            while(vm.active() && System.nanoTime()<deadline) {
                vm.tick();
                String output=vm.terminal();
                if(!sent && output.contains(prompt)) {
                    if (!vm.paste(command)) throw new AssertionError("Clipboard input rejected");
                    sent=true;
                }
                if(sent && output.contains(expected)) return;
                Thread.sleep(1);
            }
            throw new AssertionError(vm.status()+" "+vm.terminal());
        } finally {vm.detach();}
    }
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        FileSystem fs=li.cil.oc.server.fs.ZipFileInputStreamFileSystem.fromFile(new java.io.File(args[1]),"assets/opencomputers/loot/openos/");
        byte[] media=FloppyVolume.image(fs);
        li.cil.oc.Settings.load(new java.io.File(java.nio.file.Files.createTempDirectory("ioc-floppy-test").toFile(),"opencomputers.conf"));
        FileSystem blank=li.cil.oc.server.fs.FileSystem.fromMemory(65536);
        byte[] packet={1,0,'a','1','2'};
        FloppyVolume.writeFile(blank,packet);
        li.cil.oc.api.fs.Handle h=blank.getHandle(blank.open("a",li.cil.oc.api.fs.Mode.Read)); byte[] result=new byte[2]; try { if(h.read(result)!=2 || !Arrays.equals(result,new byte[]{49,50})) throw new AssertionError(); } finally {h.close();}
        packet[4]=51; FloppyVolume.writeFile(blank,packet);
        InstallationCD cd=new InstallationCD(new FileInputStream(args[0]));
        InstallationCD.Reply installed=cd.run("install",1,0,new byte[0],false);
        ItemStack disk=new ItemStack(new BootDrive());
        BootDrive.commit(disk,installed.writes);
        execute(disk,media,"lua> ","install('openos')\n","Installation complete.");
        execute(disk,FloppyVolume.EMPTY,"/home #","echo FLOPPY_OK\n","\nFLOPPY_OK\n");
        System.out.println("Writable floppy round trip; installed stock OpenOS, removed floppy, cold booted Lua HDD and executed echo.");
    }
}





