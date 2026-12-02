package dev.industrialoc;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.ItemStackHandler;

/** CMOS settings and deterministic board regulator load. Clock targets are stored in MHz. */
final class ClockTuning {
    static final int GPU_CORE_STOCK=250, GPU_MEMORY_STOCK=200, DRAM_STOCK=200;
    private int gpuCoreMHz=GPU_CORE_STOCK, gpuMemoryMHz=GPU_MEMORY_STOCK, dramMHz=DRAM_STOCK;

    private static int min(BiosSetup.Field field){
        return field==BiosSetup.Field.GPU?25:field==BiosSetup.Field.GPU_MEMORY?100:33;
    }
    private static int max(BiosSetup.Field field){
        return field==BiosSetup.Field.GPU?600:field==BiosSetup.Field.GPU_MEMORY?1000:450;
    }
    static boolean handles(BiosSetup.Field field){
        return field==BiosSetup.Field.GPU || field==BiosSetup.Field.GPU_MEMORY || field==BiosSetup.Field.DRAM;
    }
    static int choices(BiosSetup.Field field){return max(field)-min(field)+1;}
    int value(BiosSetup.Field field){
        int mhz=field==BiosSetup.Field.GPU?gpuCoreMHz:field==BiosSetup.Field.GPU_MEMORY?gpuMemoryMHz:dramMHz;
        return mhz-min(field);
    }
    void apply(BiosSetup.Field field,int index){
        int mhz=clamp(field,min(field)+index);
        switch(field){
            case GPU:gpuCoreMHz=mhz;break;
            case GPU_MEMORY:gpuMemoryMHz=mhz;break;
            case DRAM:dramMHz=mhz;break;
            default:throw new IllegalArgumentException("Not a clock field");
        }
    }
    private static int clamp(BiosSetup.Field field,int mhz){
        return Math.max(min(field),Math.min(max(field),mhz));
    }
    static String describe(BiosSetup.Field field,int index,int fsb,int stockFsb){
        int target=min(field)+index;
        if(field==BiosSetup.Field.GPU)return target+" MHz";
        long actual=field==BiosSetup.Field.DRAM?Math.round((double)target*fsb/stockFsb):target;
        return actual+" MHz / "+(2*actual)+" MT/s";
    }
    double gpuCorePercent(){return gpuCoreMHz*100.0/GPU_CORE_STOCK;}
    double gpuMemoryPercent(){return gpuMemoryMHz*100.0/GPU_MEMORY_STOCK;}
    private double dramScale(int fsb,int stockFsb){
        return (double)dramMHz*fsb/(DRAM_STOCK*(double)stockFsb);
    }
    void applyClocks(IocClock clock,int fsb,int stockFsb){
        clock.gpuPercent=gpuCorePercent();
        clock.gpuMemoryPercent=gpuMemoryPercent();
        clock.memoryClock(dramScale(fsb,stockFsb)*100);
    }
    private double gpuPowerScale(){
        return Math.max((double)gpuCoreMHz/GPU_CORE_STOCK,(double)gpuMemoryMHz/GPU_MEMORY_STOCK);
    }
    private final int[][] rails=new int[2][19];
    private static final int[] SLOTS={0,1,2,5,6,7,8,3,4,17,18};
    static boolean installed(ItemStackHandler parts,int slot){
        ItemStack part=parts.getStackInSlot(slot);
        return !part.isEmpty() && (slot<5 || slot>8 || part.getItem() instanceof GraphicsCard);
    }
    private static int stock(ItemStackHandler parts,int slot){
        if(slot==0)return 8;
        if(slot<=2)return parts.getStackInSlot(slot).getItem()==IndustrialOC.TIMAX?48:24;
        return slot>=5 && slot<=8?16:4;
    }
    private static int cpuLimit(ItemStack cpu){
        if(cpu.getItem()==IndustrialOC.PSY)return 245;
        if(cpu.getItem()==IndustrialOC.TIMAX)return 150;
        if(cpu.getItem()==IndustrialOC.BITMAX)return 115;
        return 48;
    }
    int supply(boolean server,ItemStackHandler parts,int slot){
        int value=rails[server?1:0][slot];
        return value>0?value:stock(parts,slot);
    }
    void setSupply(boolean server,int slot,int rf){rails[server?1:0][slot]=rf;}
    int total(boolean server,ItemStackHandler parts){
        long sum=0;
        for(int slot:SLOTS)if(installed(parts,slot))sum+=supply(server,parts,slot);
        return (int)Math.min(Integer.MAX_VALUE,sum);
    }
    boolean stable(boolean server,ItemStackHandler parts,int fsb,int stockFsb,int ratio){
        double bus=(double)fsb/stockFsb;
        double speed=bus*ratio/(server?20.0:45.0);
        if(!passes(parts.getStackInSlot(0),server,total(server,parts)))return false;
        for(int slot:SLOTS){
            if(!installed(parts,slot))continue;
            int rf=supply(server,parts,slot), base=stock(parts,slot);
            double required;
            if(slot==0)required=8*bus+48*Math.pow(Math.max(0,bus-1),2)*Math.pow(1000.0/SiliconPart.bin(parts.getStackInSlot(0)),4);
            else if(slot<=2){
                if(rf>cpuLimit(parts.getStackInSlot(slot)))return false;
                required=SiliconPart.cpuLoad(base,speed,SiliconPart.bin(parts.getStackInSlot(slot)));
            }else required=base*Math.pow(slot>=5 && slot<=8?gpuPowerScale():dramScale(fsb,stockFsb),2);
            if(rf+1e-9<required)return false;
        }
        return true;
    }
    private void loadRails(NBTTagCompound n,int index,String key){
        int[] saved=n.getIntArray(key);
        java.util.Arrays.fill(rails[index],0);
        if(saved.length==rails[index].length)System.arraycopy(saved,0,rails[index],0,saved.length);
    }
    static int ratioTenths(NBTTagCompound tag,String key,int stock){
        if(tag.hasKey(key+"Tenths"))return Math.max(1,tag.getInteger(key+"Tenths"));
        if(!tag.hasKey(key))return stock;
        return (int)Math.min(Integer.MAX_VALUE,5L*Math.max(1,tag.getInteger(key)));
    }
    boolean failed;
    void clear(){gpuCoreMHz=GPU_CORE_STOCK;gpuMemoryMHz=GPU_MEMORY_STOCK;dramMHz=DRAM_STOCK;for(int[] board:rails)java.util.Arrays.fill(board,0);failed=false;}
    void save(NBTTagCompound n){n.setIntArray("ZRails",rails[0].clone());n.setIntArray("S2Rails",rails[1].clone());n.setInteger("MemoryClockModel",2);n.setInteger("GpuCoreMHz",gpuCoreMHz);n.setInteger("GpuMemoryMHz",gpuMemoryMHz);n.setInteger("DramTargetMHz",dramMHz);n.setBoolean("FailedPOST",failed);}
    private static int loadPercent(NBTTagCompound n,String key){
        return n.hasKey(key)?Math.max(5,Math.min(500,n.getInteger(key))):100;
    }
    private static int loadMHz(NBTTagCompound n,BiosSetup.Field field,String key,String legacy,int stock){
        int mhz=n.hasKey(key)?n.getInteger(key):Math.round(stock*loadPercent(n,legacy)/100f);
        return clamp(field,mhz);
    }
    private static int loadMemoryMHz(NBTTagCompound n,BiosSetup.Field field,String key,String legacy,int stock,int previousStock){
        if(n.hasKey(key) && n.getInteger("MemoryClockModel")<2){
            int rebased=(int)Math.round((double)clamp(field,n.getInteger(key))*stock/previousStock);
            return clamp(field,rebased);
        }
        return loadMHz(n,field,key,legacy,stock);
    }
    void load(NBTTagCompound n){
        loadRails(n,0,"ZRails");loadRails(n,1,"S2Rails");
        gpuCoreMHz=loadMHz(n,BiosSetup.Field.GPU,"GpuCoreMHz","GpuClock",GPU_CORE_STOCK);
        gpuMemoryMHz=loadMemoryMHz(n,BiosSetup.Field.GPU_MEMORY,"GpuMemoryMHz","GpuClock",GPU_MEMORY_STOCK,500);
        dramMHz=loadMemoryMHz(n,BiosSetup.Field.DRAM,"DramTargetMHz","DramClock",DRAM_STOCK,133);
        failed=n.getBoolean("FailedPOST");
    }
    int peripheralRf(ItemStackHandler slots){
        double load=0;
        for(int i=5;i<=8;i++)if(slots.getStackInSlot(i).getItem() instanceof GraphicsCard)load+=16*Math.pow(gpuPowerScale(),2);
        for(int i:new int[]{3,4,17,18})if(!slots.getStackInSlot(i).isEmpty())load+=4*Math.pow(dramScale(1,1),2);
        return (int)Math.ceil(load);
    }
    boolean passes(ItemStack board,boolean server,long demand){
        return demand<=(server?320L:160L)*SiliconPart.bin(board)/1000;
    }
    static String[] failure(){return new String[]{"OpenAssembly POST halted","Clock settings exceed available power or board stability.","Open the case and press Clear CMOS."};}
}
