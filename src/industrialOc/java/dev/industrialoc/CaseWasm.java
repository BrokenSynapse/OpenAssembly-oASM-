package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.*;

/** A committed epoch is immutable. Native execution never references a tile or world. */
final class CaseWasm {
    private static final ThreadPoolExecutor POOL = new ThreadPoolExecutor(IocClock.workerThreads, IocClock.workerThreads, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<Runnable>(16), r -> {
                Thread t = new Thread(r, "OpenAssembly WASM");
                t.setDaemon(true);
                return t;
            });
    private static final ScheduledExecutorService WATCHDOG = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread=new Thread(r,"OpenAssembly guest deadline");
        thread.setDaemon(true);
        return thread;
    });
    static ScheduledFuture<?> deadline(Process child, int seconds) {
        return WATCHDOG.schedule(() -> child.destroyForcibly(),seconds,TimeUnit.SECONDS);
    }
    static Future<InstallationCD.Reply> runCD(String media,int recorded,String command, int bays, int selected,byte[] base,boolean occupied,int capacity) {
        return POOL.submit(() -> {
            InstallationCD disk=new InstallationCD(media);
            if(!media.isEmpty()&&!media.startsWith("ioc-"))return disk.run(command,bays,selected,base,occupied,recorded,capacity);
            String cmd=command.trim().toLowerCase(java.util.Locale.ROOT);
            if(cmd.equals("boot")||cmd.equals("drives")){
                StringBuilder list=new StringBuilder("Select drive number:");
                for(int i=0;i<31;i++)if((bays&(1<<i))!=0)list.append(" ").append(i+1);
                if(bays==0)list.append(" (no drives)");
                return new InstallationCD.Reply(0,selected,list.toString(),null);
            }
            if(cmd.matches("[0-9]{1,2}")||cmd.matches("[a-d]")){
                int n=Character.isDigit(cmd.charAt(0))?Integer.parseInt(cmd)-1:cmd.charAt(0)-'a';
                if(n<0||n>=31||(bays&(1<<n))==0)return new InstallationCD.Reply(0,selected,"That drive is empty.",null);
                return new InstallationCD.Reply(0,n,"Drive "+(n+1)+" selected. Type install or upgrade.",null);
            }
            if(selected<0||(bays&(1<<selected))==0)return new InstallationCD.Reply(0,-1,"Select a drive number first.",null);
            if(media.equals("ioc-python") && cmd.equals("install") && !occupied){
                int required=BootDrive.word(disk.read("CATALOG.BIN;1"),0);
                if(required>capacity)return new InstallationCD.Reply(0,selected,"Python needs "+((required+1023)/1024)+" KiB; drive "+(selected+1)+" has "+(capacity/1024)+" KiB.",null);
            }
            InstallationCD.Reply reply=disk.run(cmd,1,0,base,occupied,recorded,capacity);
            return new InstallationCD.Reply(reply.code,selected,reply.output,reply.writes);
        });
    }
    private static final byte[] BOOT = ("local n=0 while true do n=n+1 " +
            "industrial_request(1,1,0,n) end").getBytes(StandardCharsets.US_ASCII);
    private static Path assets;
    private volatile NBTTagCompound committed = new NBTTagCompound();
    private NBTTagCompound smpCommitted = new NBTTagCompound();
    private boolean smp;
    private byte[] diskImage = new byte[0];
    private NBTTagCompound suspendedShell;
    private byte[] shellImage;
    private int diskCores;
    private final java.util.LinkedHashMap<Integer,CaseWasm> jobs=new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<Integer,Integer> completedJobs=new java.util.LinkedHashMap<>();
    private CaseWasm owner;
    private int lane,parentTask;
    private int taskId,nextTask=1,focused,diskVersion,dispatchVersion;
    private boolean focusChanged;
    private long slideSerial;
    private int slideDirection;
    private NBTTagCompound slideSource, slideOutput;
    private boolean peripheralContinuation;
    private long lastPeripheralTick=Long.MIN_VALUE;

    // Only VMs already making world calls are candidates for same-tick completion.
    private static final java.util.Map<net.minecraft.server.MinecraftServer,java.util.Set<CaseWasm>> PERIPHERAL_FLIGHTS =
        new java.util.WeakHashMap<>();

    private static final java.util.Map<net.minecraft.server.MinecraftServer,java.util.Set<CaseWasm>> REACTOR_FLIGHTS =
        new java.util.WeakHashMap<>();

    static void flushPeripherals(net.minecraft.server.MinecraftServer server, boolean beforeWorld) {
        var flights=beforeWorld?REACTOR_FLIGHTS:PERIPHERAL_FLIGHTS;
        java.util.Set<CaseWasm> pending=flights.remove(server);
        if(pending==null) return;
        long deadline=System.nanoTime()+6_000_000L;
        while(!pending.isEmpty() && System.nanoTime()<deadline){
            boolean progressed=false;
            for(var it=pending.iterator();it.hasNext() && System.nanoTime()<deadline;){
                CaseWasm vm=it.next();
                if(!vm.active || vm.flight==null){it.remove();continue;}
                if(!vm.flight.isDone()) continue;
                if(!vm.collect(beforeWorld)){
                    if(beforeWorld && vm.flight!=null)
                        REACTOR_FLIGHTS.computeIfAbsent(server,k->new java.util.LinkedHashSet<>()).add(vm);
                    it.remove();
                    continue;
                }
                progressed=true;
                vm.hardware.markChanged();
                if(vm.active && vm.peripheralContinuation) vm.dispatch();
                else it.remove();
            }
            if(!progressed && !pending.isEmpty()){
                if(beforeWorld) Thread.yield();
                else java.util.concurrent.locks.LockSupport.parkNanos(100_000L);
            }
        }
        if(beforeWorld && !pending.isEmpty())
            REACTOR_FLIGHTS.computeIfAbsent(server,k->new java.util.LinkedHashSet<>()).addAll(pending);
    }
    private CaseWasm root(){return owner==null?this:owner;}
    private CaseWasm visible(){return jobs.getOrDefault(focused,this);}
    static int chord(int scan){return scan==203?130:scan==205?131:scan==20?132:scan==46?133:0;}
    boolean taskControl(int action){
        if(!active || !diskBoot() || action<130 || action>133)return false;
        int previousFocus=focused;
        if(action==132)focused=0;
        else if(action==133){
            if(focused==0){
                if(suspendedShell==null)return false;
                discardFlight();
                diskCommitted=resumeShell(130);
            }else finishJob(focused,130);
        }else{
            java.util.List<Integer> ids=new java.util.ArrayList<>(jobs.keySet());
            java.util.Collections.sort(ids);
            ids.add(0,0);
            focused=ids.get(Math.floorMod(ids.indexOf(focused)+(action==131?1:-1),ids.size()));
        }
        if(focused!=previousFocus && action!=133){
            slideSerial=System.nanoTime();
            slideDirection=action==130?-1:1;
        }
        focusChanged=true;
        return true;
    }
    private void finishJob(int id,int status){
        CaseWasm task=jobs.remove(id);
        if(task==null)return;
        for(CaseWasm job:new java.util.ArrayList<>(jobs.values()))if(job.parentTask==id)finishJob(job.taskId,130);
        task.active=false;task.discardFlight();
        if(focused==id)focused=0;
        completedJobs.put(id,status);
        if(completedJobs.size()>128)completedJobs.remove(completedJobs.keySet().iterator().next());
        focusChanged=true;
    }
    private void clearJobs(){
        for(CaseWasm job:jobs.values())job.discardFlight();
        jobs.clear();completedJobs.clear();focused=0;nextTask=1;
        slideSerial=0;slideSource=slideOutput=null;
    }
    private void taskRequest(NBTTagCompound next){
        int op=next.getInteger("TaskOp"),arg=next.getInteger("TaskArg");
        next.removeTag("TaskOp");next.removeTag("TaskArg");
        CaseWasm host=root();
        int reply=-1;
        int preference=next.getInteger("TaskLane");next.removeTag("TaskLane");
        IocClock sample=hardware!=null && op==44?hardware.clock(poweredTicks):null;
        int lanes=sample!=null && sample.logicalThreads>0?sample.logicalThreads:Math.max(1,diskCores);
        if(op==44 && preference>=0 && preference<=lanes && host.jobs.size()<Math.max(8,lanes)){
            CaseWasm child=new CaseWasm();
            child.owner=host;child.taskId=host.nextTask++;child.parentTask=taskId;
            if(preference>0)child.lane=preference-1;
            else {
                int cores=sample!=null && sample.physicalCores>0?Math.min(lanes,sample.physicalCores):lanes;
                int[] laneLoad=new int[lanes],coreLoad=new int[cores];
                if(host.runnableLane()){laneLoad[0]++;coreLoad[0]++;}
                for(CaseWasm other:host.jobs.values())if(other.runnableLane()){
                    int index=other.lane%lanes;
                    laneLoad[index]++;coreLoad[index%cores]++;
                }
                for(int i=1;i<lanes;i++){
                    int best=child.lane;
                    if(coreLoad[i%cores]<coreLoad[best%cores] ||
                            (coreLoad[i%cores]==coreLoad[best%cores] && laneLoad[i]<laneLoad[best]))child.lane=i;
                }
            }
            child.selected=selected;child.smp=smp;child.baseline=baseline;
            child.active=true;child.diskCores=diskCores;child.diskImage=diskImage;
            child.bootMedium=bootMedium;child.checkpointDrive=checkpointDrive;
            child.hardware=hardware;child.poweredTicks=poweredTicks;
            child.diskCommitted=next.copy();
            child.diskCommitted.setInteger("Reply",0);
            host.jobs.put(child.taskId,child);
            if(arg!=0 && host.focused==taskId)host.focused=child.taskId;
            host.focusChanged=true;reply=child.taskId;
        }else if(op==45 && owner!=null){
            next.setBoolean("Halted",true);next.setInteger("Exit",arg);reply=0;
        }else if(op==46){
            reply=host.jobs.containsKey(arg)?0:host.completedJobs.containsKey(arg)?1:-1;
        }else if(op==47 && host.completedJobs.containsKey(arg)){
            reply=host.completedJobs.remove(arg);
        }
        next.setInteger("Reply",reply);
    }
    private boolean baseline;
    private net.minecraft.item.ItemStack bootMedium = net.minecraft.item.ItemStack.EMPTY;
    private KeyboardInput pendingInput = new KeyboardInput();
    private java.util.UUID checkpointDrive;
    void bindDrive(net.minecraft.item.ItemStack drive) { bindDrive(drive,0); }
    boolean bindDrive(net.minecraft.item.ItemStack drive,int entry) {
        if(!diskBoot()) { bootMedium=drive; return true; }
        java.util.UUID id=BootDrive.identity(drive);
        if(checkpointDrive!=null && !checkpointDrive.equals(id)) {
            boolean running=active;
            discardFlight();
            try {
                coldBootDisk(BootDrive.read(drive,entry),diskCores);
                active=running;
            } catch(IOException fault) {
                active=false; error=fault.getMessage(); return false;
            }
        }
        bootMedium=drive; checkpointDrive=id;
        return true;
    }
    boolean baseline() { return diskBoot() && baseline; }
    // The server owns the durable queue. A running disk epoch may also see newly
    // arrived keys until it checkpoints its consumed prefix.
    private KeyboardInput liveKeys;
    void key(char c,int scan,boolean down) {
        if(focused!=0){visible().key(c,scan,down);return;}
        if(pendingInput.length()>=8192 || scan<0 || scan>255) return;
        char fallback=!down?0:scan==28 || scan==156?10:scan==14?8:scan==15?9:scan==200?16:scan==208?14:scan==203?2:scan==205?6:c;
        char guestChar=scan==14?'\b':scan==15?'\t':scan==28 || scan==156?'\r':c;
        int code=0x40000000|(down?0:0x20000000)|(scan<<16)|guestChar;
        pendingInput.appendEvent(fallback,code);
        if(liveKeys!=null)liveKeys.appendEvent(fallback,code);
        wakeForInput();
    }
    void pointer(int kind,int x,int y,int button) {
        if(focused!=0){visible().pointer(kind,x,y,button);return;}
        if(pendingInput.length()>=8192)return;
        int code=0x10000000|(button<<18)|(kind<<16)|(y<<7)|x;
        pendingInput.appendEvent((char)0,code);
        if(liveKeys!=null)liveKeys.appendEvent((char)0,code);
        wakeForInput();
    }
    void input(char c) {
        if(focused!=0){visible().input(c);return;}
        if(pendingInput.length()<8192) {
            pendingInput.append(String.valueOf(c),false);
            if(liveKeys!=null) liveKeys.append(String.valueOf(c),false);
            wakeForInput();
        }
    }
    boolean paste(String text) {
        if(focused!=0){return visible().paste(text);}
        text=text.replace("\r\n","\n").replace('\r','\n');
        if(text.length()>8192-pendingInput.length()) return false;
        pendingInput.append(text,true);
        if(liveKeys!=null) liveKeys.append(text,true);
        wakeForInput();
        return true;
    }
    private long lastDispatchTick=Long.MIN_VALUE;
    private void wakeForInput() {
        cooldown=0;
        if(hardware!=null && active && baseline()) hardware.requestInputFlush();
        if(!active || !baseline() || lastDispatchTick==poweredTicks) return;
        if(collect() && hardware!=null) hardware.markChanged();
        if(active && flight==null) dispatch();
    }
    private NBTTagCompound routedSource,routedOutput;
    NBTTagCompound scanout(){
        NBTTagCompound image=visible().localScanout();
        if(slideSerial==0 || !active)return image;
        if(image==slideSource && slideOutput!=null && slideOutput.getLong("SlideSerial")==slideSerial)
            return slideOutput;
        NBTTagCompound output=new NBTTagCompound();
        if(image!=null)for(String key:image.getKeySet())output.setTag(key,image.getTag(key));
        NBTTagCompound view=output.getCompoundTag("GuiText").copy();
        view.setLong("SlideSerial",slideSerial);
        view.setInteger("SlideDirection",slideDirection);
        view.setInteger("WindowId",focused);
        output.setTag("GuiText",view);
        slideSource=image;slideOutput=output;
        return output;
    }
    private NBTTagCompound localScanout(){if(!active || !diskCommitted.hasKey("Graphics"))return null;
        NBTTagCompound g=diskCommitted.getCompoundTag("Graphics");
        if(!g.hasKey("OutputRoute")){routedSource=routedOutput=null;return g;}
        if(g==routedSource)return routedOutput;
        if(g.getInteger("OutputRoute")==0)return null;
        // The output controller imports only the immutable presented page and palette.
        NBTTagCompound display=new NBTTagCompound();
        for(String field:new String[]{"W","H","F","Seq","GuiText"})if(g.hasKey(field))display.setTag(field,g.getTag(field));
        String page=g.hasKey("Front")?"Front":"Back",palette=g.hasKey("VisiblePalette")?"VisiblePalette":"Palette";
        if(g.hasKey(page))display.setTag("Front",g.getTag(page));
        if(g.hasKey(palette))display.setTag("VisiblePalette",g.getTag(palette));
        routedSource=g;routedOutput=display;return display;}
    int[] cellColors(boolean foreground) {if(focused!=0)return visible().cellColors(foreground);return diskCommitted.getIntArray(foreground?"CellFG":"CellBG");}
    String terminal() { return terminal(false); }
    String displayTerminal() { return terminal(true); }
    private String terminal(boolean caret) {
        if(focused!=0)return visible().terminal(caret);
        String stream = diskCommitted.getString("Terminal");
        String screen = diskCommitted.getString("TextCells");
        int tail=diskCommitted.getInteger("SerialCaret");
        if(caret && tail>0) {
            int at=Math.max(0,stream.length()-tail+1);
            stream=stream.substring(0,at)+"\u258f"+stream.substring(at);
        }
        int cell=diskCommitted.getInteger("ScreenCaret")-1;
        if(caret && cell>=0 && cell<screen.length())
            screen=screen.substring(0,cell)+"\u258f"+screen.substring(cell+1);
        int width=diskCommitted.getInteger("TextColumns")==120?120:80;
        if (screen.length() != width*(width==120?36:25)) return stream;
        int[] bg=cellColors(false);
        StringBuilder rows = new StringBuilder();
        for (int pos=0; pos<screen.length(); pos+=width) {
            int end=pos+width;
            while (end>pos && screen.charAt(end-1)==' ' && (!caret || bg.length!=screen.length() || bg[end-1]==0)) --end;
            rows.append(screen,pos,end).append('\n');
        }
        while (rows.length()>0 && rows.charAt(rows.length()-1)=='\n') rows.setLength(rows.length()-1);
        return rows.append(stream).toString();
    }
    String stopReason() {
        return error.isEmpty() ? "Guest stopped: "+exitCode() : "Guest fault: "+error;
    }
    int exitCode() { return diskCommitted.getInteger("Exit"); }
    private NBTTagCompound diskCommitted = new NBTTagCompound();
    boolean diskBoot() { return diskCores > 0; }
    int diskCores() { return diskCores; }
    private boolean opticalProgram;
    void coldBootOptical(byte[] image,int cores)throws IOException{
        coldBootDisk(image,cores);opticalProgram=true;
    }
    boolean takeDiskBootRequest(){
        if(!opticalProgram || active || !diskCommitted.getBoolean("Halted") || exitCode()!=82)return false;
        opticalProgram=false;return true;
    }
    void coldBootDisk(byte[] image, int cores) throws IOException {
        clearJobs();
        opticalProgram=false;
        suspendedShell=null; shellImage=null;
        baseline = !DiskGuest.secondary(image);
        discardFlight(); checkpointDrive=null;
        poweredTicks=0;lastPeripheralTick=Long.MIN_VALUE;
        pendingInput = new KeyboardInput();
        diskImage = image.clone();
        diskCores = cores;
        diskCommitted = new NBTTagCompound();
        selected = smp = true;
    }
    private NBTTagCompound group() { return diskBoot() ? diskCommitted : smpCommitted; }
    private int worldRestores;
    private Future<NBTTagCompound> flight;
    private record Upgrade(byte[] blocks, byte[] boot) {}
    private Future<Upgrade> upgrade;
    private net.minecraft.item.ItemStack upgradeDrive;
    private byte[] upgradeSnapshot;
    private MediaView upgradeMedia;

    private void beginUpgrade() {
        if(owner!=null || suspendedShell!=null || !jobs.isEmpty() || !baseline ||
                opticalProgram || !mountedOptical.present || !BootDrive.occupied(bootMedium)) return;
        byte[] disc=mountedOptical.bytes;
        byte[] snapshot=BootDrive.blocks(bootMedium);
        int capacity=BootDrive.capacity(bootMedium);
        try {
            upgrade=POOL.submit(() -> {
                for(String os : java.util.List.of("ioc-cerberus","ioc-selene","ioc-burmese")){
                    if(!java.util.Arrays.equals(disc,InstallationCD.imageBytes(os))) continue;
                    byte[] updated=new InstallationCD(os).upgrade(snapshot,-1,capacity);
                    byte[] boot=BootDrive.readImage(updated,0,capacity);
                    if(DiskGuest.secondary(boot)) throw new IOException("Invalid upgraded boot image");
                    return new Upgrade(updated,boot);
                }
                return null;
            });
            upgradeDrive=bootMedium;
            upgradeSnapshot=snapshot;
            upgradeMedia=mountedOptical;
        } catch(RejectedExecutionException busy) {
            // The shell resumes with its unsuccessful reply.
        }
    }

    private boolean finishUpgrade() {
        if(upgrade==null || !upgrade.isDone()) return false;
        Future<Upgrade> completed=upgrade;
        upgrade=null;
        net.minecraft.item.ItemStack drive=upgradeDrive;
        byte[] snapshot=upgradeSnapshot;
        MediaView disc=upgradeMedia;
        upgradeDrive=null;
        upgradeSnapshot=null;
        upgradeMedia=null;
        try {
            Upgrade result=completed.get();
            if(result==null || bootMedium!=drive || hardware==null || hardware.mountMedia()!=disc ||
                    !java.util.Arrays.equals(snapshot,BootDrive.blocks(drive))) return false;
            BootDrive.commit(drive,result.blocks());
            diskVersion++;
            coldBootDisk(result.boot(),diskCores);
            bindDrive(drive);
            return true;
        } catch(IOException | ExecutionException failure) {
            return false;
        } catch(InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
    private int cooldown;
    private boolean retriedTransfer;
    private long poweredTicks;
    private DiskGuest diskWorker=new DiskGuest();
    private boolean selected, active;
    private String error = "";

    static synchronized Path assets() throws IOException {
        if (assets != null) return assets;
        if (!System.getProperty("os.name").startsWith("Windows") ||
                !System.getProperty("os.arch").equals("amd64"))
            throw new IOException("This worker requires Windows x64");
        Path dir = Files.createTempDirectory("industrialoc-runtime");
        dir.toFile().deleteOnExit();
        for (String name : new String[]{"industrial-worker.exe", "lua-ioc.wasm", "industrial-smp.exe", "smp.wasm"}) {
            Path path = dir.resolve(name);
            try (InputStream in = CaseWasm.class.getResourceAsStream("/assets/industrialoc/wasm/" + name)) {
                if (in == null) throw new IOException("Missing " + name);
                Files.copy(in, path);
            }
            path.toFile().deleteOnExit();
        }
        assets = dir;
        return dir;
    }

    private static NBTTagCompound epoch(NBTTagCompound old) throws Exception {
        Path dir = assets();
        Path image = Files.createTempFile("industrialoc-core", ".vm");
        Process p = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(dir.resolve("industrial-worker.exe").toString(),
                    dir.resolve("lua-ioc.wasm").toString(), "0", image.toString());
            if (old.hasKey("Image")) {
                Files.write(image, old.getByteArray("Image"));
                builder.command().add(image.toString());
            }
            p = builder.redirectErrorStream(true).start();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.US_ASCII));
                 PrintWriter out = new PrintWriter(p.getOutputStream(), true)) {
                int tick = old.getInteger("Tick"), reply = old.getInteger("Reply");
                int count = old.getInteger("Count"), total = old.getInteger("Total");
                for (int slice = 0; slice < 20; slice++) {
                    out.println("STEP " + Integer.toUnsignedString(++tick) + " 1 " + Integer.toUnsignedString(reply));
                    String line = in.readLine();
                    if (line == null || !line.startsWith("PAUSED ")) throw new IOException("Worker: " + line);
                    String[] fields = line.split(" ");
                    if (fields[1].equals("0")) continue;
                    int dev = Integer.parseInt(fields[2]), op = Integer.parseInt(fields[3]);
                    int addr = Integer.parseUnsignedInt(fields[4]), arg = Integer.parseUnsignedInt(fields[5]);
                    if (dev == 3 && op == 0) reply = BOOT.length;
                    else if (dev == 3 && op == 1 && addr >= 0 && addr < BOOT.length) {
                        reply = 0;
                        for (int i=0; i<4 && addr+i<BOOT.length; i++)
                            reply |= (BOOT[addr+i] & 255) << (8*i);
                    } else if (dev == 1 && op == 1 && addr == 0) {
                        if (arg != count + 1) throw new IOException("Guest continuation counter mismatch");
                        count = arg;
                        reply = total;
                        total += arg;
                    } else throw new IOException("Unsupported diagnostic hardware request");
                }
                out.println("SAVE");
                if (!"SAVED".equals(in.readLine())) throw new IOException("Mnemosyne save failed");
                NBTTagCompound next = new NBTTagCompound();
                next.setInteger("Tick", tick);
                next.setInteger("Count", count);
                next.setInteger("Total", total);
                next.setInteger("Reply", reply);
                next.setByteArray("Image", Files.readAllBytes(image));
                return next;
            }
        } finally {
            if (p != null) { p.destroyForcibly(); p.waitFor(); }
            Files.deleteIfExists(image);
        }
    }

    private static NBTTagCompound smpEpoch(NBTTagCompound old, byte[] disk, int sockets, byte[] blocks, String keys,byte[] floppy,boolean writable,MediaView optical,IocClock clock) throws Exception {
        Path dir = assets();
        Path image = Files.createTempFile("industrialoc-smp", ".vm");
        Path module = null;
        Process process = null;
        ScheduledFuture<?> timer=null;
        try {
            if (sockets > 0) {

                module = Files.createTempFile("industrialoc-os", ".wasm");
                Files.write(module, disk);
            }
            ProcessBuilder command = new ProcessBuilder(dir.resolve("industrial-smp.exe").toString(),
                    (module == null ? dir.resolve("smp.wasm") : module).toString(), image.toString());
            command.environment().put("IOC_CHECKPOINT_PIPE","1");
            command.environment().put("IOC_CHECKPOINT_PAGES","1");
            command.environment().remove("IOC_PAGE_BASE");
            if(old.hasKey("RamPages"))command.environment().put("IOC_PAGE_BASE","1");
            if(sockets>0) clock.apply(command);
            if (sockets > 0) command.environment().put("INDUSTRIALOC_DISK_CORES", Integer.toString(sockets));
            else command.environment().remove("INDUSTRIALOC_DISK_CORES");
            if (old.hasKey("Image")) {
                CheckpointWire.writeGroup(old,image);
                command.command().add(image.toString());
            }
            process = command.redirectErrorStream(true).start();
            timer=deadline(process,10);
            try (PrintWriter out = new PrintWriter(process.getOutputStream(),true);
                 CheckpointWire in = new CheckpointWire(process.getInputStream())) {
                GuestBus bus=new GuestBus(old,blocks,sockets,keys,floppy,writable,optical);
                bus.attachGpu(old,clock);
                NBTTagCompound next=new NBTTagCompound();
                String line = in.readLine();
                while(line!=null && line.startsWith("IO ")) {
                    String[] io=line.split(" ");
                    if(io.length==7 && io[2].equals("13") && io[3].equals("7")){
                        int n=Integer.parseUnsignedInt(io[5]);
                        int reply=bus.gpu.accepts(n) && io[6].length()==n*2?bus.gpu.upload(java.util.HexFormat.of().parseHex(io[6])):0;
                        out.println("REPLY "+reply);line=in.readLine();continue;
                    }
                    if(io.length!=6)throw new IOException("Invalid CPU device request");
                    int reply=bus.request(Integer.parseInt(io[1]),Integer.parseUnsignedInt(io[2]),Integer.parseUnsignedInt(io[3]),
                            Integer.parseUnsignedInt(io[4]),Integer.parseUnsignedInt(io[5]));
                    out.println("REPLY "+Integer.toUnsignedString(reply));
                    line=in.readLine();
                }
                in.readImage(line,old,next);
                line=in.readLine();
                if(line!=null && line.startsWith("HALT ")) {
                    next.setBoolean("Halted",true);next.setInteger("Exit",Integer.parseUnsignedInt(line.substring(5)));
                    line=in.readLine();
                }
                if (process.waitFor() != 0 || line == null || !line.startsWith("SMP "))
                    throw new IOException("SMP worker: " + line);
                String[] fields = line.split(" ");
                int tick = Integer.parseUnsignedInt(fields[1]);
                int completed = Integer.parseUnsignedInt(fields[2]);
                int result = Integer.parseUnsignedInt(fields[3]);
                if (tick != old.getInteger("Tick") + 20 || (sockets == 0 && (completed != tick - 1 || result != completed * 3)))
                    throw new IOException("Group checkpoint failed sequence check");
                bus.save(next);
                next.setInteger("Tick", tick);
                next.setInteger("Completed", completed);
                next.setInteger("Result", result);

                return next;
            }
        } finally {
            if(timer!=null)timer.cancel(false);
            if (process != null) { process.destroyForcibly(); process.waitFor(); }
            if (module != null) Files.deleteIfExists(module);
            Files.deleteIfExists(image);
        }
    }

    void selectBoot(int mode) { diskCores = 0; selected = true; smp = mode == 2; }
    boolean smp() { return selected && smp; }
    void monitorReadings(int[] values) {
        values[MonitorMenu.ISSUED] = (smp ? group() : committed).getInteger("Tick");
        values[MonitorMenu.COMPLETED] = smp ? group().getInteger("Completed") : committed.getInteger("Count");
        values[MonitorMenu.RESULT] = group().getInteger("Result");
        values[MonitorMenu.RESTORES] = worldRestores;
    }

    boolean selected() { return selected; }
    boolean active() { return active; }
    String select() {
        if (active) return "Power down before switching architecture.";
        diskCores = 0;
        if (!selected) { selected = true; smp = false; }
        else if (!smp) smp = true;
        else { selected = false; smp = false; }
        return selected ? (smp ? "WASM two-core diagnostic selected" : "WASM Lua diagnostic selected") : "OpenComputers selected";
    }
    String power() {
        if (!active && !error.isEmpty()) error = "";
        if(active){detach();active=false;}else active=true;
        return status();
    }
    String status() {
        if (!selected) return "OpenComputers";
        if (smp) return "WASM SMP " + (active ? "running" : "paused")
                + " | A issued " + Integer.toUnsignedString(group().getInteger("Tick"))
                + " | B completed " + Integer.toUnsignedString(group().getInteger("Completed"))
                + " | shared result " + Integer.toUnsignedString(group().getInteger("Result"))
                + " | NBT restores " + worldRestores + (error.isEmpty() ? "" : " (" + error + ")");
        return "WASM " + (active ? "running" : "paused") + ", committed counter " +
                committed.getInteger("Count") + ", slice " + committed.getInteger("Tick") +
                (error.isEmpty() ? "" : " (" + error + ")");
    }
    boolean collectInput() {
        if(focused!=0)return visible().collectInput();
        return pendingInput.length()>0 && collect();
    }
    private boolean collect() { return collect(false); }
    private boolean collect(boolean beforeWorld) {
        if (flight == null || !flight.isDone() || hardware!=null && !hardware.onSimulationThread()) return false;
        peripheralContinuation=false;
        try { if (diskBoot()) {
                NBTTagCompound next=flight.get();
                {
                    if(next.hasKey("Writes") && dispatchVersion!=root().diskVersion){
                        // Another task committed first. Re-run this uncommitted epoch from its checkpoint.
                        diskWorker.retire();diskWorker=new DiskGuest();liveKeys=null;flight=null;
                        return false;
                    }
                    if(hardware!=null){
                        var server=hardware.simulationServer();
                        if(server!=null && !beforeWorld &&
                                (PeripheralCalls.reactorPhase(next.getByteArray("PeripheralCall0")) ||
                                 PeripheralCalls.reactorPhase(next.getByteArray("PeripheralCall1")))){
                            REACTOR_FLIGHTS.computeIfAbsent(server,k->new java.util.LinkedHashSet<>()).add(this);
                            return false;
                        }
                        if(!root().peripheralBudget.reserve(server,next))return false;
                    }
                    if(next.hasKey("MediaCommand")) {
                        int command=next.getInteger("MediaCommand");
                        byte[] data=next.getByteArray("MediaData");
                        int result=hardware==null?-1:hardware.commitMedia(mountedOptical,command,data);
                        next.setInteger("MediaStatus",result);
                        next.removeTag("MediaCommand");next.removeTag("MediaData");
                    }
                    if(next.hasKey("Writes")){
                        BootDrive.commit(bootMedium,next.getByteArray("Writes"));
                        root().diskVersion++;next.removeTag("Writes");
                    }
                    async.startEpoch(diskCommitted.getCompoundTag("PeripheralAsync"));
                    for(int core=0;core<2;core++) {
                        String key="PeripheralCall"+core;
                        if(next.hasKey(key)) {
                            peripheralContinuation=true;lastPeripheralTick=poweredTicks;
                            byte[] result=PeripheralCalls.execute(next.getByteArray(key),()->hardware==null?
                                java.util.Collections.emptyMap():hardware.discover(),async);
                            next.removeTag(key);next.setByteArray("PeripheralResult"+core,result);
                        }
                    }
                    next.setTag("PeripheralAsync",async.checkpoint());
                    pendingInput.consume(Math.min(pendingInput.length(),next.getInteger("Consumed")));
                    if(next.getBoolean("OsUpgrade")){
                        next.removeTag("OsUpgrade");
                        next.setInteger("Reply",0);
                        beginUpgrade();
                    }
                    if(next.hasKey("TaskOp"))taskRequest(next);
                    if(next.hasKey("SpawnOffset") || next.hasKey("SpawnImage")){
                        byte[] child=next.getByteArray("SpawnImage");
                        byte[] programArgs=next.getByteArray("SpawnArgs");
                        next.removeTag("SpawnArgs");
                        if(next.hasKey("SpawnOffset")){
                            int at=next.getInteger("SpawnOffset"), length=next.getInteger("SpawnLength");
                            byte[] blocks=BootDrive.blocks(bootMedium);
                            if(at>=0 && length>=8 && length<=1048576 && at<=blocks.length-length)
                                child=java.util.Arrays.copyOfRange(blocks,at,at+length);
                        }
                        next.removeTag("SpawnOffset");next.removeTag("SpawnLength");next.removeTag("SpawnImage");
                        if(suspendedShell==null && child.length>=8 && child.length<=1048576){
                            try{
                                if(!DiskGuest.secondary(child)){
                                    suspendedShell=next;shellImage=diskImage;
                                    diskImage=child;next=new NBTTagCompound();
                                    if(programArgs.length>0)next.setByteArray("ProgramArgs",programArgs);
                                }
                            }catch(IOException invalid){next.setInteger("Reply",-1);}
                        }
                    }else if(next.getBoolean("Halted")){
                        if(suspendedShell==null){active=false;if(owner==null)clearJobs();}
                        else next=resumeShell(next.getInteger("Exit"));
                    }
                }
                if (baseline && next.getBoolean("WaitingForKey") && pendingInput.length()==0) cooldown=next.hasKey("TextCells") ? 2 : 12;
                diskCommitted=next;
            } else if (smp) smpCommitted = flight.get(); else committed = flight.get();
            retriedTransfer=false;
        }
        catch (Exception e) {
            if(!retriedTransfer && e.getCause() instanceof CheckpointWire.InterruptedFrame){
                retriedTransfer=true;
                org.apache.logging.log4j.LogManager.getLogger(IndustrialOC.ID).warn("Retrying incomplete checkpoint from committed epoch",e.getCause());
            }else{
                if(suspendedShell!=null){
                    diskCommitted=resumeShell(-1);
                }else{
                    active=false;
                    error=String.valueOf(e.getCause());
                }
                org.apache.logging.log4j.LogManager.getLogger(IndustrialOC.ID).error("Case WASM failed",e);
            }
        }
        liveKeys=null;
        flight = null;
        return true;
    }
    private NBTTagCompound resumeShell(int exit){
        NBTTagCompound parent=suspendedShell;
        parent.setInteger("Reply",exit);
        diskImage=shellImage;
        suspendedShell=null;shellImage=null;
        return parent;
    }
    private final PeripheralAsync async=new PeripheralAsync();
    private final PeripheralBudget peripheralBudget=new PeripheralBudget();
    WasmHost hardware;
    MediaView mountedOptical=MediaView.NONE;
    byte[] floppy=new byte[0];
    boolean tick() {
        if(active && diskBoot()) ++poweredTicks;
        boolean changed = collect();
        if(finishUpgrade()) changed=true;
        if (active && flight == null && --cooldown <= 0) dispatch();
        if(active && flight!=null && hardware!=null && lastPeripheralTick!=Long.MIN_VALUE &&
                poweredTicks-lastPeripheralTick<=2){
            net.minecraft.server.MinecraftServer server=hardware.simulationServer();
            if(server!=null)
                PERIPHERAL_FLIGHTS.computeIfAbsent(server,k->new java.util.LinkedHashSet<>()).add(this);
        }
        if(owner==null && active){
            for(CaseWasm job:new java.util.ArrayList<>(jobs.values())){
                job.hardware=hardware;job.bootMedium=bootMedium;job.floppy=floppy;
                boolean updated=job.tick();
                if(focused==job.taskId && updated)changed=true;
                if(!job.active)finishJob(job.taskId,job.error.isEmpty()?job.exitCode():-1);
            }
            if(focusChanged){changed=true;focusChanged=false;}
        }
        return changed;
    }
    private boolean runnableLane(){return active && (!diskCommitted.getBoolean("WaitingForKey") || pendingInput.length()!=0);}
    private void dispatch() {
            if(upgrade!=null)return;
            dispatchVersion=root().diskVersion;
            final boolean twoCores = smp;
            final NBTTagCompound baseline = twoCores ? group() : committed;
            final int sockets = diskCores;
            final byte[] os = diskImage;
            final boolean generic = baseline();
            final DiskGuest runner=diskWorker;
            final byte[] blocks=diskBoot() && bootMedium.getItem() instanceof BootDrive ? BootDrive.blocks(bootMedium) : null;
            IocClock clock=hardware==null?new IocClock(poweredTicks,poweredTicks,4,4,2):
                    hardware.clock(poweredTicks);
            if(!root().jobs.isEmpty()){
                int cores=clock.physicalCores>0?clock.physicalCores:Math.max(1,sockets);
                int core=lane%cores,sharing=core==0 && root().runnableLane()?1:0;
                for(CaseWasm job:root().jobs.values())if(job.lane%cores==core && job.runnableLane())sharing++;
                clock.a=Math.max(1,clock.a/Math.max(1,sharing));
            }
            clock.diskCapacity=BootDrive.capacity(bootMedium);clock.diskLanes=StripedDrive.get(bootMedium)==null?1:2;
            if(bootMedium.getItem() instanceof BootDrive)clock.driveModel=((BootDrive)bootMedium.getItem()).driveModel;
            final String keys=generic ? "" : pendingInput.toString();
            final MediaView optical=hardware==null?MediaView.NONE:hardware.mountMedia();
            final byte[] medium=floppy;
            boolean writable=hardware!=null && hardware.floppyWritable();
            mountedOptical=optical;
            final KeyboardInput epochKeys=generic ? pendingInput.copy() : null;
            try { flight = POOL.submit(() -> generic ? runner.epoch(baseline,os,blocks,sockets,epochKeys,medium,writable,optical,clock) : twoCores ? smpEpoch(baseline, os, sockets,blocks,keys,medium,writable,optical,clock) : epoch(baseline)); liveKeys=epochKeys; lastDispatchTick=poweredTicks; }
            catch (RejectedExecutionException busy) { /* Retry on the next epoch. */ }
            if(generic && hardware!=null && pendingInput.length()>0) hardware.requestInputFlush();
            cooldown = diskBoot() ? 1 : 20;
    }
    void detach() {
        collect();
        for(CaseWasm job:new java.util.ArrayList<>(jobs.values()))job.detach();
        discardFlight();
    }
    private void discardFlight() {
        if(upgrade!=null)upgrade.cancel(false);
        upgrade=null;upgradeDrive=null;upgradeSnapshot=null;upgradeMedia=null;
        async.detach();
        diskWorker.retire(); diskWorker=new DiskGuest();
        if (flight != null) flight.cancel(false);
        liveKeys=null;
        flight = null;
    }
    void save(NBTTagCompound tag) {
        collect();
        for(CaseWasm job:new java.util.ArrayList<>(jobs.values()))job.collect();
        saveCommitted(tag);
    }
    private void saveCommitted(NBTTagCompound tag){
        if (diskBoot()) {
            if(checkpointDrive!=null) tag.setUniqueId("CheckpointDrive",checkpointDrive);
            tag.setBoolean("OpticalProgram",opticalProgram);tag.setBoolean("DiskBaseline",baseline);tag.setString("DiskInput",pendingInput.toString());
            tag.setIntArray("KeyboardEvents",pendingInput.eventData());
            tag.setByteArray("PasteFlags",pendingInput.flags());
            tag.setByteArray("PasteStarts",pendingInput.boundaries());
            tag.setLong("PoweredTicks",poweredTicks);
            tag.setInteger("DiskCores", diskCores);
            if(suspendedShell!=null){
                tag.setTag("SuspendedShell",suspendedShell);
                tag.setByteArray("ShellImage",shellImage);
            }else{
                tag.removeTag("SuspendedShell");tag.removeTag("ShellImage");
            }
            tag.setByteArray("DiskImage", diskImage);
            tag.setTag("DiskCheckpoint", diskCommitted);
        }
        if(owner==null){
            NBTTagCompound tasks=new NBTTagCompound();
            for(CaseWasm job:jobs.values()){
                NBTTagCompound state=new NBTTagCompound();job.saveCommitted(state);
                if(job.diskImage==diskImage){state.removeTag("DiskImage");state.setBoolean("UseMainImage",true);}
                tasks.setTag(Integer.toString(job.taskId),state);
            }
            tag.setTag("NativeJobs",tasks);tag.setInteger("FocusedJob",focused);tag.setInteger("NextJob",nextTask);
            NBTTagCompound results=new NBTTagCompound();
            for(java.util.Map.Entry<Integer,Integer> e:completedJobs.entrySet())results.setInteger(e.getKey().toString(),e.getValue());
            tag.setTag("JobResults",results);
        }
        tag.setInteger("TaskLaneIndex",lane);tag.setInteger("ParentTask",parentTask);
        tag.setBoolean("WasmSmp", smp);
        tag.setInteger("WasmRestores", worldRestores);
        if (smpCommitted.hasKey("Image")) tag.setTag("MnemosyneSMP1", smpCommitted);
        tag.setBoolean("WasmSelected", selected);
        tag.setBoolean("WasmActive", active);
        if (committed.hasKey("Image")) tag.setTag("MnemosyneV1", committed);
    }
    void load(NBTTagCompound tag) {
        detach();clearJobs();
        checkpointDrive=tag.hasUniqueId("CheckpointDrive")?tag.getUniqueId("CheckpointDrive"):null;
        opticalProgram=tag.getBoolean("OpticalProgram");baseline=tag.getBoolean("DiskBaseline");pendingInput=new KeyboardInput(tag.getString("DiskInput"),tag.getByteArray("PasteFlags"),tag.getByteArray("PasteStarts"),tag.getIntArray("KeyboardEvents"));
        diskCores = tag.getInteger("DiskCores");
        suspendedShell=tag.hasKey("SuspendedShell")?tag.getCompoundTag("SuspendedShell"):null;
        shellImage=suspendedShell!=null?tag.getByteArray("ShellImage"):null;
        diskImage = tag.getByteArray("DiskImage");
        diskCommitted = tag.getCompoundTag("DiskCheckpoint");
        poweredTicks=tag.hasKey("PoweredTicks")?tag.getLong("PoweredTicks"):Integer.toUnsignedLong(diskCommitted.getInteger("Tick"))/40;
        lane=tag.getInteger("TaskLaneIndex");parentTask=tag.getInteger("ParentTask");
        smp = tag.getBoolean("WasmSmp");
        smpCommitted = tag.getCompoundTag("MnemosyneSMP1");
        worldRestores = tag.getInteger("WasmRestores");
        if (smp && group().hasKey("Image")) worldRestores++;
        selected = tag.getBoolean("WasmSelected");
        active = selected && tag.getBoolean("WasmActive");
        committed = tag.getCompoundTag("MnemosyneV1");
        if(owner==null){
            nextTask=Math.max(1,tag.getInteger("NextJob"));
            NBTTagCompound tasks=tag.getCompoundTag("NativeJobs");
            for(String key:new java.util.TreeSet<>(tasks.getKeySet())){
                CaseWasm job=new CaseWasm();job.owner=this;job.taskId=Integer.parseInt(key);
                NBTTagCompound state=tasks.getCompoundTag(key);
                job.load(state);
                if(state.getBoolean("UseMainImage"))job.diskImage=diskImage;
                jobs.put(job.taskId,job);
            }
            int view=tag.getInteger("FocusedJob");focused=jobs.containsKey(view)?view:0;
            NBTTagCompound results=tag.getCompoundTag("JobResults");
            for(String key:results.getKeySet())completedJobs.put(Integer.parseInt(key),results.getInteger(key));
        }
    }
}

