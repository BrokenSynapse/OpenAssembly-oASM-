package dev.industrialoc;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import java.util.Arrays;

public class BootAssemblyTest {
    private static void check(boolean condition) { if (!condition) throw new AssertionError(); }
    static final class Redstone implements BootAssembly.Pins {
        int input, output;
        public int read(int side) { check(side == 2); return input; }
        public void write(int side, int value) { check(side == 3); output = value; }
    }
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        ItemStack chip = new ItemStack(new AssemblyEeprom()), disk = new ItemStack(new BootDrive());
        InstallationCD cd = new InstallationCD();
        byte[] empty=new byte[0];
        check(cd.run("boot",3,-1,empty,false).output.contains("AB"));
        check(cd.run("install",3,-1,empty,false).writes==null);
        check(cd.run("c",3,-1,empty,false).target==-1);
        int target=cd.run("b",3,-1,empty,false).target;
        check(target==1);
        ItemStack untouched=new ItemStack(new BootDrive());
        InstallationCD.Reply copied=cd.run("install",3,target,empty,false);
        check(copied.code==0 && copied.writes!=null);
        BootDrive.commit(disk,copied.writes);
        check(!BootDrive.present(untouched,0)&&BootDrive.present(disk,0)&&BootDrive.present(disk,1));
        check(cd.run("install",3,target,copied.writes,true).writes==null);
        System.out.println("Guest partitioned and formatted drive B; drive A untouched.");
        NBTTagCompound originalDisk = disk.getTagCompound().copy();
        byte[] factory = AssemblyEeprom.image(chip).clone();
        check(!Arrays.equals(BootDrive.read(disk, 0), BootDrive.read(disk, 1)));
        for (int entry = 0; entry < 2; entry++) {
            for (int cores = 1; cores <= 2; cores++) {
                check(BootAssembly.boot(AssemblyEeprom.image(chip), cores) == BootAssembly.DISK);
                CaseWasm os = new CaseWasm();
                os.coldBootDisk(BootDrive.read(disk, entry), cores);
                os.power();
                int[] fields = new int[10];
                for (int i = 0; i < 500 && fields[MonitorMenu.ISSUED] == 0; i++) {
                    os.tick(); Thread.sleep(10); os.monitorReadings(fields);
                    if (!os.active()) throw new AssertionError(os.status());
                }
                check(fields[6] == 20 && fields[7] == (cores == 2 ? 19 : 0));
                check(fields[8] == (cores == 2 ? 57 : 60));
                System.out.println(BootDrive.label(disk,entry) + " cores=" + cores + " " + os.status());
                os.detach();
            }
        }
        check(originalDisk.equals(disk.getTagCompound()) && Arrays.equals(factory, AssemblyEeprom.image(chip)));
        if(args.length>0) {
            InstallationCD custom=new InstallationCD(new java.io.FileInputStream(args[0]));
            InstallationCD.Reply result=custom.run("install",1,0,empty,false);
            check(result.code==0 && result.writes!=null);
            ItemStack thirdParty=new ItemStack(new BootDrive());
            BootDrive.commit(thirdParty,result.writes);
            check("OutsideOS".equals(BootDrive.label(thirdParty,0)));
            CaseWasm guest=new CaseWasm();
            guest.bindDrive(thirdParty);
            guest.coldBootDisk(BootDrive.read(thirdParty,0),2);
            guest.power();
            for(int t=0;t<1000 && guest.active();t++){guest.tick();Thread.sleep(10);}
            check(!guest.active() && guest.exitCode()==42 && guest.terminal().equals("OK"));
            check(BootDrive.word(BootDrive.blocks(thirdParty),32768)==123456);
            System.out.println("Third-party ISO installed and booted OutsideOS; console OK, raw HDD read/write verified, exit 42.");
        }
        AssemblyEeprom.flash(chip, "loop:\nIN NORTH\nOUT SOUTH\nWAIT\nJMP loop");
        Redstone pins = new Redstone();
        BootAssembly.State state = new BootAssembly.State();
        for (int level : new int[]{0, 15, 4, 0}) {
            pins.input = level;
            check(BootAssembly.run(AssemblyEeprom.image(chip), 1, state, pins) == BootAssembly.YIELD);
            check(pins.output == level);
        }
        System.out.println("Flashed diskless ROM mirrored north input to south output: 0, 15, 4, 0");
    }
}
