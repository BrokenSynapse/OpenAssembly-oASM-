package dev.industrialoc;

import java.io.*;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;

/** Run boot and restore in separate JVMs, using the disk and case NBT on disk. */
public class MulticoreReloadTest {
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        boolean fresh = args[0].equals("boot");
        int sockets = Integer.parseInt(args[1]);
        CaseWasm guest = new CaseWasm();
        ItemStack disk = new ItemStack(new BootDrive());
        if(fresh) {
            InstallationCD cd=new InstallationCD(new FileInputStream(args[2]));
            InstallationCD.Reply install=cd.run("install",1,0,new byte[0],false);
            BootDrive.commit(disk,install.writes);
            guest.coldBootDisk(BootDrive.read(disk,0),sockets);
            guest.power();
        } else {
            try(InputStream in=new FileInputStream(args[3])){
                NBTTagCompound saved=CompressedStreamTools.readCompressed(in);
                disk.setTagCompound(saved.getCompoundTag("Drive"));
                guest.load(saved);
                guest.input('\n');
            }
        }
        guest.bindDrive(disk);
        long deadline=System.nanoTime()+30000000000L;
        while(guest.active() && System.nanoTime()<deadline) {
            guest.tick();
            Thread.sleep(10);
            int[] fields=new int[10];
            guest.monitorReadings(fields);
            if(fresh && fields[6]>=60) {
                NBTTagCompound saved=new NBTTagCompound();
                guest.save(saved);
                saved.setTag("Drive",disk.getTagCompound().copy());
                try(OutputStream out=new FileOutputStream(args[3])){CompressedStreamTools.writeCompressed(saved,out);}
                String expected=sockets==2?"PS":"P";
                if(!expected.equals(guest.terminal()))throw new AssertionError(guest.terminal());
                System.out.println("Saved both machine and drive at slice "+fields[6]+"; guest output "+expected);
                guest.detach(); return;
            }
        }
        if(fresh || guest.active() || guest.exitCode()!=42 || !guest.terminal().equals(sockets==2?"PSB":"PA")
                || BootDrive.word(BootDrive.blocks(disk),32768)!=800)
            throw new AssertionError(guest.status()+" exit="+guest.exitCode()+" terminal="+guest.terminal());
        System.out.println("Restored "+sockets+" socket(s); output "+guest.terminal()+", HDD result 800, exit 42");
    }
}
