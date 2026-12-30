package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Monitor timings, including the horizontal and vertical retrace intervals.
 * These are the simulated tube's factory timings. Refresh is a signal limit,
 * independent of the number of frames an application manages to draw. */
final class MonitorModes {
    static final int INTERLACE=256;
    static final int[] HZ = {60,75,85,100,120,INTERLACE+50,INTERLACE+60,INTERLACE+75,INTERLACE+85,INTERLACE+100,INTERLACE+120};
    static final int MAX_LINE = 70_000, MAX_CLOCK = 135_000_000;
    // Total pixels and lines per scan, in Resolution.WIDTHS order.
    private static final int[] TOTAL_X = {0,640,800,1056,1232,1344,1456,1520,1800,1880,2160,2640,3040};
    private static final int[] TOTAL_Y = {0,500,525,628,750,806,875,895,1000,1125,1250,1500,1500};
    private static final String KEY = "OpenAssemblyDisplay";

    static int geometry(int index, boolean tube) {
        if(index<=0 || index>=Resolution.WIDTHS.length)return 0;
        int width=Resolution.WIDTHS[index];
        return Resolution.pack(width,Resolution.height(width,tube?2:0));
    }

    static int index(int geometry, boolean tube) {
        for(int i=1;i<Resolution.WIDTHS.length;i++)if(geometry(i,tube)==geometry)return i;
        return 0;
    }

    // Field rate is per half frame. Buffer capacity is always full frame.
    static int lineHz(int index,int hz){
        return TOTAL_Y[index]*(hz&255)/((hz&INTERLACE)!=0?2:1);
    }
    static int clockHz(int index,int hz){return TOTAL_X[index]*lineHz(index,hz);}

    static boolean supports(boolean tube,int index,int hz,int vram,int compute,int depth) {
        if(index<=0||index>=Resolution.WIDTHS.length)return false;
        boolean listed=false;
        for(int rate:HZ)if(rate==hz)listed=true;
        if(!listed)return false;
        int mode=geometry(index,tube);
        if(Resolution.bytes(Resolution.width(mode),Resolution.height(mode),depth)+4L*compute>vram)return false;
        if(!tube)return hz==60 && Resolution.width(mode)<=1280;
        int line=lineHz(index,hz);
        return line>=30_000 && line<=MAX_LINE && clockHz(index,hz)<=MAX_CLOCK;
    }

    static int gameMode(int osMode) {
        if (osMode <= 0) return osMode;
        int index=(osMode-1)%Resolution.WIDTHS.length;
        int max=index(Resolution.pack(1280,960),true);
        return osMode - Math.max(0,index-max);
    }

    static int defaultIndex(boolean tube){return index(tube?Resolution.pack(800,600):Resolution.pack(1280,720),tube);}
    static void configure(IocClock clock,BlockEntity panel,boolean tube) {
        clock.tube=tube;
        CompoundTag saved=panel==null?new CompoundTag():panel.getPersistentData().getCompound(KEY);
        int depth=Resolution.depth(tube?2*Resolution.WIDTHS.length:0,clock.videoBytes,0,clock.osDepth);
        int i=index(saved.getInt("Mode"),tube), hz=saved.getInt("Hz");
        if(!supports(tube,i,hz,clock.videoBytes,0,depth)){
            i=defaultIndex(tube);
            hz=60;
        }
        if (!supports(tube,i,hz,clock.videoBytes,0,depth)){
            // Small adapters step down within the monitor's valid timings.
            while(i>1&&!supports(tube,i,hz,clock.videoBytes,0,depth))i--;
        }
        clock.osMode=1+i+(tube?2*Resolution.WIDTHS.length:0);
        clock.refresh=hz;
    }

    static int query(IocClock clock,GuestBus bus,int op,int index,int hz) {
        if(op==61)return geometry(index,clock.tube);
        if(op==64)return (clock.tube?65536:0) | clock.refresh;
        if(op==65)return index>0&&index<TOTAL_X.length?TOTAL_X[index]<<16|TOTAL_Y[index]:0;
        int compute=bus.gpu==null?0:bus.gpu.compute.length;
        if(op==62){
            int mask=0;
            for(int i=0;i<HZ.length;i++)
                if(supports(clock.tube,index,HZ[i],clock.videoBytes,compute,bus.osDepth))mask|=1<<i;
            return mask;
        }
        if(index==0&&hz==0)return 1;
        return supports(clock.tube,index,hz,clock.videoBytes,compute,bus.osDepth)?1:0;
    }

    static boolean apply(CaseWasm vm,int geometry,int hz){
        if(vm.owner!=null || vm.suspendedShell!=null&&!vm.desktop() || !(vm.hardware instanceof RackBlade blade))return false;
        BlockEntity panel=Screens.output(vm);
        if(panel==null)return false;
        boolean tube=panel.getBlockState().getBlock()==IndustrialOC.CRT;
        CompoundTag data=panel.getPersistentData();
        if(geometry==0&&hz==0)data.remove(KEY);
        else{
            IocClock clock=blade.clock(vm.poweredTicks);
            int depth=Resolution.depth((tube?2:0)*Resolution.WIDTHS.length,clock.videoBytes,0,clock.osDepth);
            if(!supports(tube,index(geometry,tube),hz,clock.videoBytes,0,depth))return false;
            CompoundTag mode=new CompoundTag();
            mode.putInt("Mode",geometry);
            mode.putInt("Hz",hz);
            data.put(KEY,mode);
        }
        panel.setChanged();
        return true;
    }
}
