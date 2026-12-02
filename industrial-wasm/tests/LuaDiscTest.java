package dev.industrialoc;

import java.io.FileInputStream;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

/** Install from optical media and cold boot the same HDD twice. */
public final class LuaDiscTest {
    static void boot(ItemStack disk, String command, String expected) throws Exception {
        CaseWasm vm = new CaseWasm();
        vm.coldBootDisk(BootDrive.read(disk,0),2);
        vm.bindDrive(disk);
        vm.power();
        boolean sent=false;
        try {
            long deadline=System.nanoTime()+90000000000L;
            while (vm.active() && System.nanoTime()<deadline) {
                vm.tick();
                String output=vm.terminal();
                if (!sent && output.contains("Lua 5.5.1\nlua> ")) {
                    if (!vm.paste(command)) throw new AssertionError("Paste refused");
                    sent=true;
                }
                if (sent && output.contains(expected)) return;
                Thread.sleep(2);
            }
            throw new AssertionError(vm.status()+" "+vm.terminal());
        } finally { vm.detach(); }
    }
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        InstallationCD cd=new InstallationCD(new FileInputStream(args[0]));
        int target=cd.run("b",2,-1,new byte[0],false).target;
        if(target!=1) throw new AssertionError("Destination selection failed");
        InstallationCD.Reply r=cd.run("install",2,target,new byte[0],false);
        if(r.code!=0 || r.writes==null) throw new AssertionError(r.output);
        ItemStack disk=new ItemStack(new BootDrive());
        BootDrive.commit(disk,r.writes);
        boot(disk,"6*78\b\r\n","lua> 6*7\n42\nlua> ");
        boot(disk,"collectgarbage(); local c=require('computer'); local before=c.freeMemory(); local s=string.rep('x',131072); assert(before-c.freeMemory()>=131072 and c.totalMemory()<16777216); s=nil; collectgarbage(); assert(c.freeMemory()>before-4096); print('heap-ok')\n","\nheap-ok\nlua> ");
        boot(disk,"install('address')\n","\ntrue\nlua> ");
        boot(disk,"run('address')\n","\n00000000-0000-4000-8000-000000000000\nlua> ");
        System.out.println("Installed stock address.lua, cold booted HDD, executed saved program.");
    }
}

