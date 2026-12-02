package dev.industrialoc;

import java.io.*;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;

/** Run boot and restore in separate JVMs, using the disk and case NBT on disk. */
public class RamResumeTest {
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        boolean fresh = args[0].equals("boot");
        int sockets = Integer.parseInt(args[1]);
        CaseWasm guest = new CaseWasm();
        ItemStack disk = new ItemStack(new BootDrive());
        String token=args[4];
        if (!token.matches("[0-9]{6}")) throw new IllegalArgumentException("Expected six digits");
        String core=sockets==2?"B":"A";
        String ready="Type 6 digits without Enter: \n"+core+" READY: save and quit now";
        byte[] installed=null;
        if(fresh) {
            InstallationCD cd=new InstallationCD(new FileInputStream(args[2]));
            InstallationCD.Reply install=cd.run("install",1,0,new byte[0],false);
            installed=install.writes.clone();
            BootDrive.commit(disk,install.writes);
            guest.coldBootDisk(BootDrive.read(disk,0),sockets);
            guest.power();
            for(char digit:token.toCharArray()) guest.input(digit);
        } else {
            try(InputStream in=new FileInputStream(args[3])){
                NBTTagCompound saved=CompressedStreamTools.readCompressed(in);
                disk.setTagCompound(saved.getCompoundTag("Drive"));
                guest.load(saved);
                guest.input('\n');
            }
        }
        guest.bindDrive(disk);
        long deadline=System.nanoTime()+90000000000L;
        while(guest.active() && System.nanoTime()<deadline) {
            guest.tick();
            Thread.sleep(10);
            int[] fields=new int[10];
            guest.monitorReadings(fields);
            if(fresh && guest.terminal().equals(ready)) {
                NBTTagCompound saved=new NBTTagCompound();
                guest.save(saved);
                saved.setTag("Drive",disk.getTagCompound().copy());
                try(OutputStream out=new FileOutputStream(args[3])){CompressedStreamTools.writeCompressed(saved,out);}
                
                if (!saved.getString("DiskInput").isEmpty()) throw new AssertionError("Unconsumed input");
                if (!java.util.Arrays.equals(BootDrive.blocks(disk), installed)) throw new AssertionError("Disk changed");

                System.out.println("Saved both machine and drive at slice "+fields[6]+"; guest output "+ready);
                guest.detach(); return;
            }
        }
        if(fresh || guest.active() || guest.exitCode()!=42 || !guest.terminal().equals(ready+"\nCPU "+core+": "+token)
                )
            throw new AssertionError(guest.status()+" exit="+guest.exitCode()+" terminal="+guest.terminal());
        System.out.println("Restored "+sockets+" socket(s); output "+guest.terminal()+", exit 42");
    }
}


