package dev.industrialoc;

import java.util.Arrays;
import java.util.concurrent.Future;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.items.ItemStackHandler;

/** Per-chassis firmware state. Setup navigation is shared with desktop machines. */
final class RackBios implements BiosSetup.Hardware {
    final RackBlade blade;
    final BiosSetup menu=new BiosSetup(true,true);
    final ClockTuning tuning=new ClockTuning();
    boolean open, optical;
    int entry, fsb, ratio;
    String status="",line="";
    ItemStack disc=ItemStack.EMPTY, target=ItemStack.EMPTY;
    byte[] snapshot;
    Future<InstallationCD.Reply> task;
    RackBios(RackBlade blade){this.blade=blade;}
    int base(){return blade.z()?66:blade.z11()?100:133;}
    int bus(){return fsb==0?base():fsb;}
    int multiplier(){return ratio==0?(blade.z()?45:20):ratio;}
    private ItemStackHandler layout;
    int stockRailLoad;
    void invalidateLayout(){layout=null;}
    ItemStackHandler rails(){
        if(layout!=null)return layout;
        ItemStackHandler p=new ItemStackHandler(19);
        for(int i=0;i<3;i++)p.setStackInSlot(i,blade.parts.getStackInSlot(i));
        for(int i=0;i<4;i++){
            p.setStackInSlot(i<2?3+i:15+i,blade.parts.getStackInSlot(RackBlade.RAM+i));
            p.setStackInSlot(5+i,blade.parts.getStackInSlot(RackBlade.GPU+i));
        }
        stockRailLoad=new ClockTuning().total(!blade.z(),p);layout=p;return p;
    }
    void show(){cancel();open=true;menu.open();status="Select a boot device on the Boot page.";blade.markChanged();}
    void restoreDefaults(){fsb=ratio=entry=blade.boot=0;tuning.clear();menu.open();}
    void cancel(){selected=-1;if(task!=null)task.cancel(false);task=null;optical=false;line="";snapshot=null;target=disc=ItemStack.EMPTY;}
    void save(NBTTagCompound t){t.setBoolean("Setup",open);t.setInteger("Partition",entry);t.setInteger("FSB",fsb);t.setInteger("Multiplier",ratio);tuning.save(t);}
    void load(NBTTagCompound t){open=t.getBoolean("Setup");entry=Math.floorMod(t.getInteger("Partition"),4);fsb=Math.max(0,t.getInteger("FSB"));ratio=Math.max(0,t.getInteger("Multiplier"));tuning.load(t);}
    public int choices(BiosSetup.Field f){
        if(f.rail>=0)return ClockTuning.installed(rails(),f.rail)?Integer.MAX_VALUE:-1;
        switch(f){case FSB:case CLOCK:return Integer.MAX_VALUE;case DRAM:case GPU:case GPU_MEMORY:return ClockTuning.choices(f);case ENTRY:return 4;
            case RAID:return 1+blade.slots(RackBlade.DISK);case DRIVE:return Math.max(1,blade.slots(RackBlade.DISK));case DEFAULTS:return 2;default:return 0;}
    }
    public int value(BiosSetup.Field f){
        if(f.rail>=0)return tuning.supply(!blade.z(),rails(),f.rail)-1;
        switch(f){case DRIVE:return blade.boot;case ENTRY:return entry;case FSB:return bus()-1;case CLOCK:return multiplier()-1;
            case GPU:case GPU_MEMORY:case DRAM:return tuning.value(f);default:return 0;}
    }
    public String describe(BiosSetup.Field f,int n){
        if(f.rail>=0)return (n+1)+" RF/t";
        switch(f){case FSB:return (n+1)+" MHz";case CLOCK:return ((n+1)/10.0)+"x";case GPU:case GPU_MEMORY:case DRAM:return ClockTuning.describe(f,n,bus(),base());
            case RAID:return n==0?"Cancel":"Drive "+(n)+" (blank pair)";
            case DRIVE:if(StripedDrive.get(blade.logicalDrive(n))!=null)return "Drive "+(n+1)+" - RAID 0";
                if(StripedDrive.member(blade.parts.getStackInSlot(RackBlade.DISK+n))!=null)return "Bay "+(n+1)+" - array member";return "Drive "+(n+1)+(blade.parts.getStackInSlot(RackBlade.DISK+n).isEmpty()?" - empty":"");
            case ENTRY:return BootDrive.label(blade.drive(),n);case DEFAULTS:return n==0?"Cancel":"Restore";default:return "";}
    }
    public void apply(BiosSetup.Field f,int n){
        status="Setting saved.";
        if(f.rail>=0)tuning.setSupply(!blade.z(),f.rail,n+1);
        else switch(f){
            case RAID:if(n==0)return;
                try{StripedDrive.create(blade.parts.getStackInSlot(RackBlade.DISK+blade.boot),blade.parts.getStackInSlot(RackBlade.DISK+n-1));status="RAID 0 created.";}
                catch(IllegalArgumentException invalid){status=invalid.getMessage();}break;
            case DRIVE:blade.boot=n;break;case ENTRY:entry=n;break;case FSB:fsb=n+1;break;case CLOCK:ratio=n+1;break;
            case DRAM:case GPU:case GPU_MEMORY:tuning.apply(f,n);break;
            case OFF:blade.power();return;
            case DEFAULTS:restoreDefaults();break;
            case EEPROM:case DISK:case OPTICAL:
                try{
                    if(!tuning.stable(!blade.z(),rails(),bus(),base(),multiplier()))
                        {blade.power();status="Powered down: unstable clocks.";return;}
                    if(blade.rack.stored<blade.rack.demand())throw new IllegalStateException("Rack needs RF.");
                    if(f==BiosSetup.Field.OPTICAL){disc=medium();if(disc.isEmpty())throw new IllegalStateException("Insert an M-Disc in a connected reader.");
                        byte[] system=new InstallationCD(IndustrialOC.media(disc)).system();
                        if(system==null){optical=true;submit("boot");break;}
                        start(system,true);
                    }else{
                        if(f==BiosSetup.Field.EEPROM)BootAssembly.boot(AssemblyEeprom.image(ItemStack.EMPTY),blade.threads());
                        if(!BootDrive.occupied(blade.drive()) && !BootDrive.present(blade.drive(),entry)){
                            status="No boot volume. Boot optical media to install an OS.";break;
                        }
                        start(BootDrive.read(blade.drive(),entry),false);
                    }
                }catch(Exception error){status=String.valueOf(error.getMessage());}
        }
        blade.markChanged();
    }
    void start(byte[] image,boolean media)throws Exception{
        if(media)blade.vm.coldBootOptical(image,blade.threads());else blade.vm.coldBootDisk(image,blade.threads());blade.vm.bindDrive(blade.drive(),entry);blade.vm.power();open=false;
    }
    ItemStack medium(){
        for(BlockPos p:FireWire.devices(blade)){
            TileEntity t=blade.rack.getWorld().getTileEntity(p);
            if(t instanceof RecordDeck.Port){RecordDeck.Port tray=(RecordDeck.Port)t;if(!tray.doorOpen()&&MDisc.readable(tray.medium()))return tray.medium();}
        }
        for(BlockPos origin:new BlockPos[]{blade.rack.getPos(),blade.rack.getPos().up()}){
            for(BlockPos p:BusCable.ports(blade.rack.getWorld(),origin,IndustrialOC.ADAPTER))for(EnumFacing face:EnumFacing.values()){
                BlockPos at=p.offset(face);if(!blade.rack.getWorld().isBlockLoaded(at))continue;
                TileEntity t=blade.rack.getWorld().getTileEntity(at);if(t instanceof RecordDeck.Port){
                    RecordDeck.Port tray=(RecordDeck.Port)t;if(!tray.doorOpen()&&MDisc.readable(tray.medium()))return tray.medium();
                }
            }
        }
        return ItemStack.EMPTY;
    }
    void submit(String cmd){
        if(task!=null)return;
        if(disc!=medium()){show();status="Optical media changed.";return;}
        int bays=0;for(int i=0;i<blade.slots(RackBlade.DISK);i++)if(!blade.logicalDrive(i).isEmpty())bays|=1<<i;
        target=selected<0?ItemStack.EMPTY:blade.logicalDrive(selected);snapshot=BootDrive.blocks(target).clone();
        try{task=CaseWasm.runCD(IndustrialOC.media(disc),MDisc.savedUsage(disc),cmd,bays,selected,snapshot,BootDrive.occupied(target),BootDrive.capacity(target));status="Reading disc...";}
        catch(RuntimeException e){status=e.getMessage();}
    }
    int selected=-1;
    void tick(){
        if(task==null || !task.isDone())return;
        try{InstallationCD.Reply r=task.get();
            if(disc!=medium())throw new IllegalStateException("Installer disc changed.");
            if(r.code!=0)throw new IllegalStateException(r.output.isEmpty()?"Installer exited with status "+r.code:r.output);
            if(r.writes!=null){
                if(r.target!=selected || selected<0 || target!=blade.logicalDrive(selected) || target.isEmpty() || !Arrays.equals(snapshot,BootDrive.blocks(target)))throw new IllegalStateException("Drive changed.");
                BootDrive.commit(target,r.writes);
            }
            selected=r.target;status=r.output;blade.markChanged();
        }catch(Exception e){status=String.valueOf(e.getMessage());}finally{task=null;snapshot=null;}
    }
    String[] lines(){
        if(optical)return ("M-Disc installer (numbered chassis drives)\n"+status+"\n> "+line+"_").split("\n");
        return menu.lines(this,new String[]{blade.parts.getStackInSlot(0).getDisplayName(),blade.threads()+" logical CPUs",blade.memory()+" KiB installed RAM","Assembly EEPROM: onboard","Rack unit "+(blade.bay+1)},status);
    }
}
