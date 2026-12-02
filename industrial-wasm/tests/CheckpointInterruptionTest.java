package dev.industrialoc;

import java.io.*;
import java.nio.file.*;
import net.minecraft.nbt.*;

/** Interrupt a real native SMP child after a frame header and part of its body. */
public final class CheckpointInterruptionTest {
    static class Cut extends FilterInputStream {
        final Process worker;
        boolean armed, killed;
        int consumed;
        Cut(Process process){super(process.getInputStream());worker=process;}
        @Override public int read(byte[] b,int off,int len)throws IOException{
            int n=super.read(b,off,Math.min(len,256));
            if(armed && n>0 && (consumed+=n)>=512 && !killed){
                if(!worker.isAlive())throw new AssertionError("Worker ended before injection");
                killed=true;worker.destroyForcibly();
            }
            return n;
        }
    }
    static NBTTagCompound epoch(Path executable,Path module,Path restore,NBTTagCompound old,boolean kill,boolean pages)throws Exception{
        ProcessBuilder cmd=new ProcessBuilder(executable.toString(),module.toString(),restore.toString());
        cmd.environment().put("IOC_CHECKPOINT_PIPE","1");
        if(pages)cmd.environment().put("IOC_CHECKPOINT_PAGES","1");
        if(old.hasKey("Image")){
            CheckpointWire.writeGroup(old,restore);
            cmd.command().add(restore.toString());
            if(old.hasKey("RamPages"))cmd.environment().put("IOC_PAGE_BASE","1");
        }
        Process child=cmd.redirectError(ProcessBuilder.Redirect.INHERIT).start();
        Cut cut=new Cut(child);
        NBTTagCompound next=new NBTTagCompound();
        try(CheckpointWire wire=new CheckpointWire(cut)){
            String header=wire.readLine();cut.armed=kill;
            try{wire.readImage(header,old,next);}
            catch(CheckpointWire.InterruptedFrame e){
                if(!kill || !cut.killed || next.hasKey("Image") || next.hasKey("RamPages"))throw e;
                System.out.println("Killed worker after at least "+cut.consumed+" frame bytes; partial checkpoint discarded.");
                return null;
            }
            if(kill)throw new AssertionError("Incomplete frame accepted");
            int tick=old.getInteger("Tick")+20;
            String expected="SMP "+tick+" "+(tick-1)+" "+((tick-1)*3);
            if(!expected.equals(wire.readLine()) || child.waitFor()!=0)throw new AssertionError(expected);
            next.setInteger("Tick",tick);
            return next;
        }finally{child.destroyForcibly();child.waitFor();}
    }
    static byte[] executionState(NBTTagCompound state,Path scratch)throws IOException{
        CheckpointWire.writeGroup(state,scratch);
        byte[] group=Files.readAllBytes(scratch);
        // The test firmware uses IOCSMP1 with a 12-byte header and 64 KiB shared memory.
        int offset=12+65536;
        for(int core=0;core<2;core++){
            int size=BootDrive.word(group,offset);
            int start=offset+4;
            if(size<16 || start+size>group.length || group[start+1]!='d' ||
                    group[start+2]!='m' || group[start+3]!='p' || group[start+10]!=0)
                throw new IOException("Unexpected wasm3 diagnostic header");
            // wasm3 writes host capture time after flags and explicitly discards it on restore.
            int i=start+11;
            while(i<start+size && (group[i]&128)!=0)group[i++]=(byte)128;
            if(i==start+size)throw new IOException("Invalid timestamp");
            group[i]=0;
            offset=start+size;
        }
        if(offset!=group.length)throw new IOException("Unexpected group trailer");
        return group;
    }
    public static void main(String[] args)throws Exception{
        Path dir=Paths.get(args[0]), module=Paths.get(args[1]), restore=Files.createTempFile("ioc-fault",".vm");
        Path worker=dir.resolve("industrial-smp.exe");
        try{
            for(boolean pages:new boolean[]{false,true}){
                NBTTagCompound old=epoch(worker,module,restore,new NBTTagCompound(),false,pages);
                NBTTagCompound control=epoch(worker,module,restore,old,false,pages);
                if(epoch(worker,module,restore,old,true,pages)!=null)throw new AssertionError();
                ByteArrayOutputStream world=new ByteArrayOutputStream();
                CompressedStreamTools.writeCompressed(old,world);
                NBTTagCompound reload=CompressedStreamTools.readCompressed(new ByteArrayInputStream(world.toByteArray()));
                NBTTagCompound recovered=epoch(worker,module,restore,reload,false,pages);
                if(!java.util.Arrays.equals(executionState(control,restore),executionState(recovered,restore)))
                    throw new AssertionError("Recovered machine differs from uninterrupted control");
                epoch(worker,module,restore,recovered,false,pages);
                System.out.println((pages?"Paged":"Full")+" group restored: both continuations and RAM matched control; next barrier tick 60.");
            }
        }finally{Files.deleteIfExists(restore);}
    }
}

