package dev.industrialoc;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;
import net.minecraft.nbt.NBTTagCompound;

/** Baseline WASM boot ABI. A guest may return or suspend at any metered slice. */
final class DiskGuest {
    private static int leb(InputStream in) throws IOException {
        int value=0;
        for(int shift=0;shift<35;shift+=7){
            int b=in.read();
            if(b<0 || (shift==28 && (b&0xf0)!=0))throw new IOException("Malformed WASM length");
            value|=(b&127)<<shift;
            if(b<128 && value>=0)return value;
        }
        throw new IOException("Malformed WASM length");
    }
    static boolean secondary(byte[] module) throws IOException {
        if(module.length<8 || BootDrive.word(module,0)!=0x6d736100 || BootDrive.word(module,4)!=1)
            throw new IOException("Expected WebAssembly v1");
        ByteArrayInputStream in=new ByteArrayInputStream(module,8,module.length-8);
        while(in.available()>0){
            int type=in.read(), length=leb(in);
            if(length>in.available())throw new IOException("Truncated WASM section");
            if(type!=7){in.skip(length);continue;}
            DataInputStream exports=new DataInputStream(new ByteArrayInputStream(module,module.length-in.available(),length));
            int count=leb(exports);
            for(int i=0;i<count;i++){
                int n=leb(exports);
                if(n>exports.available())throw new IOException("Invalid export");
                byte[] name=new byte[n];exports.readFully(name);
                int kind=exports.readUnsignedByte();leb(exports);
                if(kind==0 && "industrial_secondary".equals(new String(name,StandardCharsets.UTF_8)))return true;
            }
            return false;
        }
        return false;
    }
    // An idle worker can only be reused with the exact checkpoint it produced.
    // An invalidated in-flight worker owns its own cleanup and never returns to the cache.
    private Live idle;
    private Process executing;
    private boolean retired;
    synchronized void retire() {
        retired=true;
        if(executing!=null)executing.destroyForcibly();
        if(idle!=null) { idle.close(); idle=null; }
    }
    private synchronized Live acquire(NBTTagCompound old) {
        Live live=idle; idle=null;
        if(live!=null && (old!=live.checkpoint || !live.child.isAlive())) { live.close(); live=null; }
        return live;
    }
    private synchronized void release(Live live,NBTTagCompound checkpoint) {
        executing=null;
        if(retired || checkpoint==null || checkpoint.getBoolean("Halted")) live.close();
        else { live.checkpoint=checkpoint; idle=live; }
    }
    private static final class Live {
        Path module,image,ram;
        Process child;
        CheckpointWire in;
        PrintWriter out;
        NBTTagCompound checkpoint;
        void start(byte[] program,NBTTagCompound old,IocClock clock) throws IOException {
            module=Files.createTempFile("ioc-boot",".wasm");
            image=Files.createTempFile("ioc-cpu",".vm");
            Files.write(module,program);
            ProcessBuilder launch=new ProcessBuilder(CaseWasm.assets().resolve("industrial-worker.exe").toString(),
                    module.toString(),"0",image.toString());
            clock.apply(launch);
            launch.environment().put("IOC_BATCH_CONSOLE","1");
            launch.environment().put("IOC_CHECKPOINT_PIPE","1");
            launch.environment().put("IOC_MEMORY_KIB",Integer.toString(clock.memoryKiB));
            launch.environment().put("IOC_CHECKPOINT_PAGES","1");
            launch.environment().remove("IOC_RESTORE_RAM");
            if(old.hasKey("RamPages")){
                ram=Files.createTempFile("ioc-ram",".bin");
                try(OutputStream target=new BufferedOutputStream(Files.newOutputStream(ram))){CheckpointWire.writeRam(old,target);}
                launch.environment().put("IOC_RESTORE_RAM",ram.toString());
            }
            if(old.hasKey("Image")) { Files.write(image,old.getByteArray("Image")); launch.command().add(image.toString()); }
            child=launch.redirectErrorStream(true).start();
            in=new CheckpointWire(child.getInputStream());
            out=new PrintWriter(child.getOutputStream(),true);
        }
        void close() {
            if(child!=null) child.destroyForcibly();
            if(out!=null) out.close();
            try { if(in!=null) in.close(); } catch(IOException ignored) {}
            for(Path path:new Path[]{module,image,ram}) if(path!=null) {
                try { Files.deleteIfExists(path); } catch(IOException locked) { path.toFile().deleteOnExit(); }
            }
        }
    }
    NBTTagCompound epoch(NBTTagCompound old,byte[] program,byte[] hdd,int sockets,CharSequence input,byte[] floppy,
                         boolean writable,MediaView optical,IocClock clock) throws Exception {
        Live live=acquire(old);
        if(live==null) live=new Live();
        java.util.concurrent.ScheduledFuture<?> timeout=null;
        NBTTagCompound completed=null;
        try {
            if(live.child==null) live.start(program,old,clock);
            synchronized(this){
                if(retired)throw new IOException("Task retired");
                executing=live.child;
            }
            timeout=CaseWasm.deadline(live.child,10);
            CheckpointWire in=live.in;
            PrintWriter out=live.out;
            out.println("CLOCK "+clock.system+" "+clock.uptime);
            NBTTagCompound next=new NBTTagCompound();
            byte[] programArgs=old.getByteArray("ProgramArgs");
            if(programArgs.length>0)next.setByteArray("ProgramArgs",programArgs);
            
            int tick=old.getInteger("Tick"),reply=old.getInteger("Reply");
            GuestBus bus=new GuestBus(old,hdd,sockets,input,floppy,writable,optical);
            bus.attachGpu(old,clock);
            // Amortize process startup and checkpointing over a burst of device calls.
            // Keep a wall-time and step budget even when a guest never waits for input.
            long stopAt=0;
            int emptyPolls=0; long remaining=clock.a;
            for(int slice=0;slice<2048 && remaining>0;slice++){
                if(stopAt!=0 && System.nanoTime()>=stopAt) break;
                out.println("STEP "+Integer.toUnsignedString(++tick)+" 1 "+Integer.toUnsignedString(reply)+" "+Math.min(32_000_000L,remaining));
                String line=in.readLine();
                if(line!=null && line.startsWith("CONSOLE ")) {
                    String[] writes=line.split(" ");
                    for(int i=1;i<writes.length;i+=3)
                        bus.request(0,8,Integer.parseInt(writes[i]),Integer.parseUnsignedInt(writes[i+1]),Integer.parseUnsignedInt(writes[i+2]));
                    line=in.readLine();
                    if(line!=null && line.startsWith("REPLY ")) {
                        reply=Integer.parseUnsignedInt(line.substring(6));
                        line=in.readLine();
                    }
                }
                if(line==null)throw new IOException("Guest worker stopped");
                if(line.startsWith("DONE ")){
                    next.setBoolean("Halted",true);
                    next.setInteger("Exit",Integer.parseUnsignedInt(line.substring(5)));break;
                }
                String[] args=line.split(" ");
                if(args.length!=7||!"PAUSED".equals(args[0]))throw new IOException("Guest trap: "+line);
                remaining-=Math.max(1,Long.parseLong(args[6]));
                if(stopAt==0) stopAt=System.nanoTime()+40_000_000L;
                if("0".equals(args[1])) continue;
                int dev=Integer.parseUnsignedInt(args[2]),op=Integer.parseUnsignedInt(args[3]),
                    addr=Integer.parseUnsignedInt(args[4]),value=Integer.parseUnsignedInt(args[5]);
                if(dev==13 && op==39){
                    next.setBoolean("OsUpgrade",true);
                    reply=0;
                    break;
                }else if(dev==8 && op>=44 && op<=47){
                    next.setInteger("TaskOp",op);
                    next.setInteger("TaskArg",addr);
                    next.setInteger("TaskLane",value);
                    break;
                }else if(dev==14 && op==2){
                    reply=-1;
                    if(addr>=0 && value>=9 && value<=4104 && addr<=Integer.MAX_VALUE-value){
                        out.println("DUMP "+addr+" "+value);
                        String hex=in.readLine();
                        if(hex==null)throw new EOFException("Program arguments transfer interrupted");
                        if(hex.length()==value*2){
                            byte[] request=java.util.HexFormat.of().parseHex(hex);
                            int at=BootDrive.word(request,0), length=BootDrive.word(request,4);
                            if(request[value-1]==0 && length>=8 && length<=1048576 && at>=0 && at<=bus.blocks().length-length){
                                next.setInteger("SpawnOffset",at);
                                next.setInteger("SpawnLength",length);
                                next.setByteArray("SpawnArgs",java.util.Arrays.copyOfRange(request,8,value));
                            }
                        }
                    }
                    break;
                }else if(dev==14 && op==3){
                    reply=programArgs.length;
                }else if(dev==14 && op==4){
                    reply=0;
                    if(addr>=0 && value==programArgs.length && value>0 && addr<=Integer.MAX_VALUE-value){
                        out.println("DATA "+addr+" "+java.util.HexFormat.of().withUpperCase().formatHex(programArgs));
                        if(!"OK".equals(in.readLine()))throw new IOException("Invalid program arguments buffer");
                        reply=value;
                    }
                }else if(dev==14 && op==0){
                    byte[] storage=bus.blocks();
                    reply=-1;
                    if(value>=8 && value<=1048576 && addr>=0 && addr<=storage.length-value){
                        next.setInteger("SpawnOffset",addr);
                        next.setInteger("SpawnLength",value);
                    }
                    break;
                }else if(dev==14 && op==1){
                    reply=-1;
                    if(value>0 && value<=1048576 && addr>=0 && addr<=Integer.MAX_VALUE-value){
                        byte[] encoded=new byte[value];
                        boolean valid=true;
                        for(int offset=0;offset<value;){
                            int count=Math.min(4096,value-offset);
                            out.println("DUMP "+(addr+offset)+" "+count);
                            String hex=in.readLine();
                            if(hex==null)throw new EOFException("Executable transfer interrupted");
                            if(hex.length()!=2*count){valid=false;break;}
                            byte[] part=java.util.HexFormat.of().parseHex(hex);
                            System.arraycopy(part,0,encoded,offset,count);
                            offset+=count;
                        }
                        if(valid)try{
                            String source=new String(encoded,StandardCharsets.US_ASCII).replaceAll("[ \\t\\r\\n]","");
                            byte[] child=java.util.Base64.getDecoder().decode(source);
                            if(child.length>=8 && child[0]==0 && child[1]=='a' && child[2]=='s' && child[3]=='m')
                                next.setByteArray("SpawnImage",child);
                        }catch(IllegalArgumentException invalid){ /* Invalid pasted Base64. */ }
                    }
                    break;
                }else if((dev==12 && op==5) || (dev==8 && op==37)){
                    int max=dev==12?PeripheralCalls.LIMIT:24000;
                    reply=0;
                    if(addr>=0 && value>0 && value<=max && addr<=Integer.MAX_VALUE-value){
                        byte[] payload=new byte[value];
                        boolean valid=true;
                        for(int offset=0;offset<value;offset+=4096){
                            int count=Math.min(4096,value-offset);
                            out.println("DUMP "+(addr+offset)+" "+count);
                            String hex=in.readLine();
                            if(hex==null)throw new EOFException("Bulk guest transfer interrupted");
                            if(hex.length()!=2*count){valid=false;break;}
                            System.arraycopy(java.util.HexFormat.of().parseHex(hex),0,payload,offset,count);
                        }
                        if(valid){
                            if(dev==12){
                                if(bus.submitPeripheral(payload)){reply=1;break;}
                            }else reply=bus.drawTextCells(payload);
                        }
                    }
                }else if(dev==12 && op==6){
                    byte[] result=bus.peripheralResult();
                    reply=0;
                    if(addr>=0 && value==result.length && value>0 && addr<=Integer.MAX_VALUE-value){
                        for(int offset=0;offset<value;offset+=1024){
                            int end=Math.min(offset+1024,value);
                            out.println("DATA "+(addr+offset)+" "+java.util.HexFormat.of().withUpperCase().formatHex(result,offset,end));
                            if(!"OK".equals(in.readLine()))throw new IOException("Invalid peripheral reply buffer");
                        }
                        reply=value;
                    }
                }else if(dev==13 && (op==7 || op==35 || op==36)){
                    reply=0;
                    if(op==7 ? bus.gpu.accepts(value) : op==35 ? bus.gpu.acceptsText(value) : bus.acceptsTerminalArt(value)){
                        out.println("DUMP "+Integer.toUnsignedString(addr)+" "+value);
                        String hex=in.readLine();
                        if(hex==null)throw new EOFException("Pixel transfer interrupted");
                        if(!hex.equals("INVALID")){
                            if(hex.length()!=2*value)throw new IOException("Invalid pixel transfer size");
                            byte[] payload=java.util.HexFormat.of().parseHex(hex);
                            reply=op==7 ? bus.gpu.upload(payload) : op==35 ? bus.gpu.drawText(payload) : bus.attachTerminalArt(payload);
                        }
                    }
                }else if(dev==9 && op==19){
                    out.println("DUMP "+Integer.toUnsignedString(value)+" 1024");
                    String hex=in.readLine();
                    if(hex==null)throw new EOFException("HDD transfer interrupted");
                    reply=hex.length()==2048?bus.writeBlock(addr,java.util.HexFormat.of().parseHex(hex)):0;
                }else if ((dev==9 || dev==10 || dev==11) && op==15) {
                    byte[] source=dev==9?bus.blocks():dev==11?optical.bytes:floppy;
                    reply=0;
                    if(addr>=0 && addr<source.length) {
                        reply=Math.min(1024,source.length-addr);
                        if(dev==9)bus.diskAccess(addr,reply,false);
                        String encoded=java.util.HexFormat.of().withUpperCase().formatHex(source,addr,addr+reply);
                        out.println("DATA "+Integer.toUnsignedString(value)+" "+encoded);
                        String ack=in.readLine(); if(!"OK".equals(ack)) throw new IOException("Invalid guest buffer: "+ack);
                    }
                } else reply=bus.request(0,dev,op,addr,value);
                if(dev==12 && op==2 && reply==1 || dev==8 && op==20) break;
                if(dev==8 && reply==0 && (op==13 || ((op==9 || op==17) && addr==1))) {
                    next.setBoolean("WaitingForKey",true); break;
                }
                if (dev==8 && (op==2 || op==9 || op==17) && reply==0) {
                    if (++emptyPolls>=32) { next.setBoolean("WaitingForKey",true); break; }
                } else emptyPolls=0;
                if ((dev==10 || dev==11) && op==6 && reply==0) break;
            }
            if(!next.getBoolean("Halted")){
                out.println("SAVE");in.readImage(in.readLine(),old,next);
            }
            
            next.setInteger("Tick",tick);next.setInteger("Reply",reply);bus.save(next);
            completed=next;
            return next;
        } finally {
            if(timeout!=null) timeout.cancel(false);
            release(live,completed);
        }
    }
}

