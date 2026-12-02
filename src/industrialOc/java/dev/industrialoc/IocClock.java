package dev.industrialoc;

import net.minecraftforge.common.config.Configuration;

/** Immutable hardware clock sample at dispatch; cycle budgets are per logical CPU. */
final class IocClock {
    int pixelScale=2;
    String pixelHeading="oASM";
    static final int HZ=20;
    static int workerThreads=Math.min(8,Math.max(1,Runtime.getRuntime().availableProcessors()-1));
    static int t4Budget=768_000_000;
    static void configure(java.io.File file) {
        Configuration cfg=new Configuration(file);
        cfg.load();
        workerThreads=cfg.getInt("hostWorkerThreads","clock",workerThreads,1,64,
                "Maximum concurrent host execution slices shared by all oASM computers. Restart to apply.");
        t4Budget=cfg.getInt("tier4FuelPerTick","clock",t4Budget,100000,1_000_000_000,
                "Maximum WASM fuel per logical Tier 4 CPU per simulation tick at stock clock.");
        RelayInternet.configure(cfg);
        if(cfg.hasChanged()) cfg.save();
    }
    int diskLanes=1;
    int diskCapacity=BootDrive.CAPACITY;
    BootDrive.Model driveModel;
    double gpuPercent=100,gpuMemoryPercent=100;
    void memoryClock(double percent){
        // Model a workload spending one quarter of stock execution time waiting on RAM.
        double factor=1.0/(0.75+25.0/percent);
        a=(long)Math.min(MAX_FUEL,a*factor);
        b=(long)Math.min(MAX_FUEL,b*factor);
    }
    int rasterSamples,graphicsBandwidth,videoBytes,linkedCards,linkLimit,additionalGpuPercent;
    int integratedCount,displayRoute=2;
    String cpuReport, gpuReport;

    private static int packageThreads(net.minecraft.item.ItemStack cpu) {
        return cpu.getItem()==IndustrialOC.PSY?32:cpu.getItem()==IndustrialOC.TIMAX?4:1;
    }
    void describeCpu(net.minecraft.item.ItemStack first,net.minecraft.item.ItemStack second,int clockTenths) {
        java.util.Set<String> names=new java.util.LinkedHashSet<>();
        int count=0;
        for(net.minecraft.item.ItemStack cpu:new net.minecraft.item.ItemStack[]{first,second}){
            if(cpu.isEmpty())continue;
            names.add(partName(cpu));
            count+=packageThreads(cpu);
        }
        if(count==0)return;
        String frequency=clockTenths<=0?"unknown":(clockTenths/10)+
                (clockTenths%10==0?"":"."+(clockTenths%10))+" MHz";
        cpuReport=String.join(" + ",names)+" ("+count+") @ "+frequency;
    }
    private static String partName(net.minecraft.item.ItemStack stack) {
        net.minecraft.item.Item item=stack.getItem();
        if(item==IndustrialOC.BITMAX)return "Bitmax Z5";
        if(item==IndustrialOC.TIMAX)return "Timax S1540";
        if(item==IndustrialOC.PSY)return "Timax Psy 7915X";
        if(item==IndustrialOC.GPU)return "TTX 680 Pi";
        if(item==IndustrialOC.GPU_8800)return "8800 TTX";
        if(item==IndustrialOC.TITAN)return "TTX Titan B";
        if(item==IndustrialOC.TITAN_S)return "TTX Titan S";
        if(item==IndustrialOC.QUINTO)return "TTX Quinto BG100";
        if(item==IndustrialOC.TORR)return "TTX Torr T30";
        return item.getItemStackDisplayName(stack);
    }
    boolean routed;
    static boolean hasDisplayController(net.minecraftforge.items.ItemStackHandler inventory,int last){
        if(!inventory.getStackInSlot(1).isEmpty() || !inventory.getStackInSlot(2).isEmpty())return true;
        for(int i=5;i<=last;i++){
            net.minecraft.item.Item item=inventory.getStackInSlot(i).getItem();
            if(item instanceof GraphicsCard && ((GraphicsCard)item).displayOutput)return true;
        }
        return false;
    }
    void scanGraphics(net.minecraftforge.items.ItemStackHandler inventory,int last){
        GraphicsCard display=null, accelerator=null;
        integratedCount=0;
        for(int slot=1;slot<=2;slot++)if(!inventory.getStackInSlot(slot).isEmpty())integratedCount++;
        for(int slot=5;slot<=last;slot++){
            net.minecraft.item.Item item=inventory.getStackInSlot(slot).getItem();
            if(!(item instanceof GraphicsCard))continue;
            GraphicsCard card=(GraphicsCard)item;
            if(card.displayOutput && display==null)display=card;
            if(!card.displayOutput && accelerator==null)accelerator=card;
        }
        GraphicsCard primary=accelerator!=null?accelerator:display;
        displayRoute=display!=null?2:integratedCount>0?1:0;
        routed=accelerator!=null;
        linkedCards=0;
        gpuReport=primary!=null?partName(new net.minecraft.item.ItemStack(primary)):
                integratedCount>0?"Integrated graphics":"None";
        if(primary!=null){
            for(int slot=5;slot<=last;slot++)if(inventory.getStackInSlot(slot).getItem()==primary && linkedCards<primary.linkLimit)linkedCards++;
            videoBytes=primary.vram;graphicsBandwidth=primary.bandwidth;rasterSamples=primary.rasterSamples;
            linkLimit=primary.linkLimit;additionalGpuPercent=primary.additionalPercent;
        }else if(integratedCount>0){
            videoBytes=4<<20;graphicsBandwidth=2<<20;rasterSamples=320*1024;
            linkedCards=linkLimit=1;additionalGpuPercent=0;
        }
    }
    final long system, uptime;
    static final long MAX_FUEL=32_000_000_000L;
    long a,b;
    final int memoryKiB;
    void socket370(int fsb, int ratioTenths) {
        a=(long)Math.min(MAX_FUEL, Math.round(t4Budget * (fsb / 66.0) * (ratioTenths / 45.0)));
        b=0;
    }
    IocClock(long system,long uptime,int tierA,int tierB,int multiplier) {
        this(system,uptime,tierA,tierB,multiplier,16*1024);
    }
    IocClock(long system,long uptime,int tierA,int tierB,int multiplier,int installedKiB) {
        memoryKiB=Math.max(1,Math.min(32*1024,installedKiB));
        this.system=system; this.uptime=uptime;
        a=budget(tierA,multiplier);b=budget(tierB,multiplier);
    }
    private static int budget(int tier,int multiplier) {
        return (int)((long)t4Budget*Math.max(1,Math.min(4,tier))*Math.max(1,Math.min(4,multiplier))/8);
    }
    void psyStock(){a=t4Budget/40;b=a;}
    private String threadFuel;
    int physicalCores,logicalThreads;
    int coreFor(int lane){return lane%Math.max(1,physicalCores);}

    void setPackages(net.minecraft.item.ItemStack first,net.minecraft.item.ItemStack second){
        StringBuilder limits=new StringBuilder();
        for(net.minecraft.item.ItemStack cpu:new net.minecraft.item.ItemStack[]{first,second}){
            if(cpu.isEmpty())continue;
            boolean psy=cpu.getItem()==IndustrialOC.PSY;
            boolean smt=cpu.getItem()==IndustrialOC.TIMAX;
            physicalCores+=psy?8:smt?2:1;logicalThreads+=packageThreads(cpu);
            for(int i=0;i<packageThreads(cpu);i++){
                if(limits.length()>0)limits.append(',');
                limits.append(psy?a/40:smt?a/2:a);
            }
        }
        threadFuel=limits.toString();
    }
    void apply(ProcessBuilder pb) {
        java.util.Map<String,String> env=pb.environment();
        if(threadFuel!=null && !threadFuel.isEmpty())env.put("IOC_THREAD_FUEL",threadFuel);
        env.put("IOC_MEMORY_KIB",Integer.toString(memoryKiB));
        env.put("IOC_WORLD_TICKS",Long.toString(system));
        env.put("IOC_UPTIME_TICKS",Long.toString(uptime));
        env.put("IOC_FUEL_A",Long.toString(a)); env.put("IOC_FUEL_B",Long.toString(b));
    }
}


