package dev.industrialoc;

import java.nio.file.*;
import net.minecraft.nbt.NBTTagCompound;

/** Identical hardware time and workload with two BIOS multipliers. */
public final class ClockBudgetTest {
    static int epochs(byte[] program,int multiplier) throws Exception {
        DiskGuest runner=new DiskGuest();
        IocClock clock=new IocClock(0x100000007L,45,4,4,multiplier);
        NBTTagCompound image=new NBTTagCompound();
        try {
            for(int count=1;count<=200;count++) {
                image=runner.epoch(image,program,new byte[0],1,"",FloppyVolume.EMPTY,false,MediaView.NONE,clock);
                if(image.getBoolean("Halted")) {
                    if(image.getInteger("Exit")!=42) throw new AssertionError("Clock or calculation mismatch");
                    return count;
                }
            }
            throw new AssertionError("Timeout");
        } finally { runner.retire(); }
    }
    public static void main(String[] args) throws Exception {
        IocClock.t4Budget=1_000_000;
        byte[] program=Files.readAllBytes(Paths.get(args[0]));
        int slow=epochs(program,1),fast=epochs(program,4);
        if(slow<=fast) throw new AssertionError("CPU multiplier did not increase throughput");
        System.out.println("Same clock and computation: 0.5x="+slow+" epochs, 2x="+fast+" epochs.");
    }
}
