package dev.industrialoc;

import java.util.*;
import java.util.concurrent.Future;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.ItemStackHandler;

public final class NativeCase extends TileEntity implements ITickable,WasmHost,WideRfInput {
    @Override public void markChanged(){markDirty();}
    final CaseWasm vm=new CaseWasm();
    final ItemStackHandler parts=new ItemStackHandler(21){
        @Override public int getSlotLimit(int slot){return 1;}
        @Override public boolean isItemValid(int slot,ItemStack stack){
            Item item=stack.getItem();
            if((slot==2 || slot==18 || slot==8) && socket370())return false;
            switch(slot){
            case 0:
                if(item!=IndustrialOC.BOARD && item!=IndustrialOC.S370)return false;
                if(item==IndustrialOC.BOARD && getStackInSlot(1).getItem()==IndustrialOC.BITMAX)return false;
                if(item==IndustrialOC.S370 && (!getStackInSlot(2).isEmpty() || !getStackInSlot(18).isEmpty() || !getStackInSlot(8).isEmpty() || getStackInSlot(1).getItem()==IndustrialOC.TIMAX || hasBuffered()))return false;
                if(stack.hasTagCompound() && stack.getTagCompound().hasKey("IndustrialComponents"))
                    for(int i=1;i<getSlots();i++) if(!getStackInSlot(i).isEmpty())return false;
                return true;
            case 1:case 2:return (socket370()?item==IndustrialOC.BITMAX:getStackInSlot(0).getItem()==IndustrialOC.BOARD && item==IndustrialOC.TIMAX);
            case 3:case 4:case 17:case 18:return item==IndustrialOC.RAM || item==IndustrialOC.RAM_PLUS || getStackInSlot(0).getItem()==IndustrialOC.BOARD && item==IndustrialOC.BUFFERED;
            case 5:case 6:case 7:case 8:return item instanceof GraphicsCard;
            case 10:return item instanceof BootDrive;
            case 12:return item==IndustrialOC.EEPROM;
            default:return false;
            }
        }
        @Override protected void onContentsChanged(int slot){
            if(slot==0)unpackBoard();
            markDirty();
        }
    };
    private void unpackBoard(){
        ItemStack b=parts.getStackInSlot(0);
        if(!b.hasTagCompound() || !b.getTagCompound().hasKey("IndustrialComponents"))return;
        NBTTagCompound items=b.getTagCompound().getCompoundTag("IndustrialComponents");
        b.getTagCompound().removeTag("IndustrialComponents");
        for(int i=1;i<parts.getSlots();i++)if(parts.getStackInSlot(i).isEmpty() && items.hasKey(Integer.toString(i)))
            parts.setStackInSlot(i,new ItemStack(items.getCompoundTag(Integer.toString(i))));
    }
    private int rf;
    @Override public int acceptRf(EnumFacing side,int amount,boolean simulate){return supply.receiveEnergy(amount,simulate);}
    private final net.minecraftforge.energy.IEnergyStorage supply=new net.minecraftforge.energy.IEnergyStorage(){
        public int receiveEnergy(int amount,boolean simulate){int accepted=Math.max(0,Math.min(amount,200000-rf));if(!simulate && accepted>0){rf+=accepted;markDirty();}return accepted;}
        public int extractEnergy(int amount,boolean simulate){return 0;}
        public int getEnergyStored(){return rf;}
        public int getMaxEnergyStored(){return 200000;}
        public boolean canReceive(){return true;}
        public boolean canExtract(){return false;}
    };
    @Override public boolean hasCapability(net.minecraftforge.common.capabilities.Capability<?> cap,EnumFacing face){
        return cap==net.minecraftforge.energy.CapabilityEnergy.ENERGY || super.hasCapability(cap,face);
    }
    @Override public <T>T getCapability(net.minecraftforge.common.capabilities.Capability<T> cap,EnumFacing face){
        return cap==net.minecraftforge.energy.CapabilityEnergy.ENERGY?net.minecraftforge.energy.CapabilityEnergy.ENERGY.cast(supply):super.getCapability(cap,face);
    }
    private boolean drawRF(){int selected=boardDemand();if(!stableRails() || rf<selected)return false;rf-=selected;markDirty();return true;}
    final PixelDisplay pixels=new PixelDisplay();
    int[] screenFg=new int[0],screenBg=new int[0];
    String display="",line="",message="",mode="bios";
    private Future<InstallationCD.Reply> task;
    private ItemStack destination,medium;
    private byte[] snapshot;
    private int bay=-1;
    private final RelayInternet relayInternet=new RelayInternet();
    public Map<String,PeripheralCalls.Endpoint> discover() throws Exception {
        Map<String,PeripheralCalls.Endpoint> devices=NativePeripherals.discover(world,pos,IndustrialOC.ADAPTER);
        relayInternet.discover(devices,()->PatchLinks.relay(this));
        return devices;
    }
    public net.minecraft.server.MinecraftServer simulationServer(){return world==null?null:world.getMinecraftServer();}
    public boolean onSimulationThread(){return world!=null && !world.isRemote && world.getMinecraftServer()!=null && world.getMinecraftServer().isCallingFromMinecraftThread();}
    int guiBiosScale;
    int biosScale=2,pixelTextScale=2;
    public IocClock clock(long up){
        int kib=0;
        for(int slot:new int[]{3,4,17,18}){ItemStack ram=parts.getStackInSlot(slot);if(!ram.isEmpty())kib+=ram.getItem()==IndustrialOC.BUFFERED?8192:ram.getItem()==IndustrialOC.RAM_PLUS?4096:2048;}
        IocClock c=new IocClock(world.getTotalWorldTime(),up,4,4,clockHalfSteps,kib);c.scanGraphics(parts,socket370()?7:8);
        if(socket370()){c.socket370(fsb,ratio);}else if(s2()){c.a=(long)Math.min(IocClock.MAX_FUEL,IocClock.t4Budget*(s2Fsb/133.0)*(s2Ratio/20.0));c.b=c.a;}
        tuning.applyClocks(c,s2()?s2Fsb:socket370()?fsb:66,s2()?133:66);
        if(s2())c.setPackages(parts.getStackInSlot(1),parts.getStackInSlot(2));
        c.describeCpu(parts.getStackInSlot(1),parts.getStackInSlot(2),
                socket370()?fsb*ratio:s2()?s2Fsb*s2Ratio:0);
        c.pixelScale=pixelTextScale;if(c.videoBytes>0)c.pixelHeading=BootDrive.label(parts.getStackInSlot(10),bootEntry);return c;
    }
    private NativeTray tray(){
        for(net.minecraft.util.math.BlockPos p:FireWire.devices(world,pos))if(world.getTileEntity(p) instanceof NativeTray)return (NativeTray)world.getTileEntity(p);
        return BusCable.connected(world,pos,NativeTray.class);
    }
    private NativeTray mounted;
    private ItemStack mountedItem;
    private MediaView media=MediaView.NONE;
    public MediaView mountMedia(){
        NativeTray t=tray();
        if(t==null){mounted=null;return media=MediaView.NONE;}
        if(t==mounted && t.disc==mountedItem && t.open==media.open)return media;
        mounted=t;mountedItem=t.disc;
        try {
            boolean readable=!t.open && MDisc.readable(t.disc);
            return media=new MediaView(true,t.open,t.disc.isEmpty() || t.disc.getItem() instanceof net.minecraft.item.ItemRecord?null:MDisc.inspect(t.disc),readable?InstallationCD.imageBytes(IndustrialOC.media(t.disc)):new byte[0]);
        } catch(Exception e){return media=MediaView.NONE;}
    }
    public int commitMedia(MediaView prior,int op,byte[] data){
        if(prior!=mountMedia() || mounted==null)return -1;
        try{
            if(op==4 || op==5)mounted.open=op==4;
            else if(!prior.present || mounted.disc.getItem()==IndustrialOC.DEVKIT_CD || mounted.disc.getItem()==IndustrialOC.STITCH_CD)return -1;
            else if(op==3)mounted.disc=MDisc.stack(prior.usage.clear(),"");
            else if(op==2)mounted.disc=MDisc.stack(prior.usage.append(data.length),MDisc.archive(data,InstallationCD.mediaFolder().resolve("recordings")));
            else return -1;
            mounted.markDirty();return 1;
        }catch(Exception e){return -1;}
    }
    private final BiosSetup bios=new BiosSetup(true);
    private int clockHalfSteps=2,bootEntry;
    private boolean hasBuffered(){for(int i:new int[]{3,4,17,18})if(parts.getStackInSlot(i).getItem()==IndustrialOC.BUFFERED)return true;return false;}
    private boolean socket370() {return parts.getStackInSlot(0).getItem()==IndustrialOC.S370;}
    private int fsb=66, ratio=45,s2Fsb=133,s2Ratio=20;
    private boolean s2(){return parts.getStackInSlot(0).getItem()==IndustrialOC.BOARD;}
    private int threads(){int n=0;for(int i=1;i<=2;i++){ItemStack s=parts.getStackInSlot(i);if(!s.isEmpty())n+=s.getItem()==IndustrialOC.TIMAX?4:1;}return Math.max(1,n);}
    private String boardSummary() {
        if (!socket370()) return "Board: " + (parts.getStackInSlot(0).isEmpty() ? "empty" : s2()?"Socket S2   "+s2Fsb+" MHz FSB x "+(s2Ratio/10.0):"server motherboard");
        String clock = "Socket Z   " + (fsb * (ratio / 10.0)) + " MHz";
        return parts.getStackInSlot(1).isEmpty() ? clock : clock + "   " + boardDemand() + " RF/t";
    }
    private final ClockTuning tuning=new ClockTuning();
    private boolean clockedPower(){return socket370() || s2();}
    private int boardDemand() {return tuning.total(s2(),parts);}
    private boolean stableRails(){return tuning.stable(s2(),parts,s2()?s2Fsb:fsb,s2()?133:66,s2()?s2Ratio:ratio);}
    private boolean post(){
        if(tuning.failed)return false;
        if(!clockedPower() || parts.getStackInSlot(0).isEmpty() || parts.getStackInSlot(1).isEmpty())return true;
        int demand=boardDemand();
        if(stableRails() && rf>=boardDemand())return true;
        tuning.failed=true;markDirty();return false;
    }
    private final BiosSetup.Hardware biosHardware=new BiosSetup.Hardware(){
        public int choices(BiosSetup.Field f){if(f.rail>=0)return clockedPower() && ClockTuning.installed(parts,f.rail)?Integer.MAX_VALUE:-1;
            if(ClockTuning.handles(f))return ClockTuning.choices(f);
            if(f==BiosSetup.Field.FSB)return socket370() || s2()?Integer.MAX_VALUE:1;
            if(f==BiosSetup.Field.CLOCK && (socket370() || s2()))return Integer.MAX_VALUE;
            switch(f){case DEFAULTS:return 2;case DRIVE:return 1;case ENTRY:case CLOCK:return 4;default:return 0;}
        }
        public int value(BiosSetup.Field f){if(f.rail>=0)return tuning.supply(s2(),parts,f.rail)-1;if(ClockTuning.handles(f))return tuning.value(f);if(f==BiosSetup.Field.FSB)return socket370()?fsb-1:s2()?s2Fsb-1:0; if(f==BiosSetup.Field.CLOCK && (socket370() || s2()))return (socket370()?ratio:s2Ratio)-1;return f==BiosSetup.Field.CLOCK?clockHalfSteps-1:f==BiosSetup.Field.ENTRY?bootEntry:0;}
        public String describe(BiosSetup.Field f,int n){if(f.rail>=0)return (n+1)+" RF/t";
            if(ClockTuning.handles(f))return ClockTuning.describe(f,n,s2()?s2Fsb:socket370()?fsb:66,s2()?133:66);
            if(f==BiosSetup.Field.FSB)return socket370() || s2()?(n+1)+" MHz":"Fixed";
            if(f==BiosSetup.Field.DEFAULTS)return n==0?"Cancel":"Restore";
            if(f==BiosSetup.Field.CLOCK)return ((n+1)/(clockedPower()?10.0:2.0))+"x";
            if(f==BiosSetup.Field.DRIVE)return parts.getStackInSlot(10).isEmpty()?"Drive 1 - empty":"Drive 1";
            return BootDrive.label(parts.getStackInSlot(10),n);
        }
        public void apply(BiosSetup.Field f,int n){
            if(f.rail>=0){tuning.setSupply(s2(),f.rail,n+1);markDirty();return;}
            switch(f){
            
            case GPU:case GPU_MEMORY:case DRAM:tuning.apply(f,n);break;
            case FSB:if(socket370())fsb=n+1;else if(s2())s2Fsb=n+1;break;
            case CLOCK:if(socket370())ratio=n+1;else if(s2())s2Ratio=n+1;else clockHalfSteps=n+1;break;
            case ENTRY:bootEntry=n;break;
            case DRIVE:break;
            case EEPROM:
                try{
                    int target=BootAssembly.boot(AssemblyEeprom.image(parts.getStackInSlot(12)),threads());
                    if(target==BootAssembly.DISK){if(BootDrive.present(parts.getStackInSlot(10),bootEntry))submit("disk");else message="No boot volume. Boot optical media to install an OS.";}
                    else if(post() && !parts.getStackInSlot(1).isEmpty() && clock(0).memoryKiB>=1024){vm.selectBoot(target);vm.power();mode="disk";}
                }catch(IllegalArgumentException e){message=e.getMessage();}
                markDirty();return;
            case OFF:if(vm.active())vm.power();cancel();mode="off";markDirty();return;
            case DEFAULTS:tuning.clear();fsb=66;ratio=45;s2Fsb=133;s2Ratio=20;bootEntry=0;clockHalfSteps=2;bios.open();message="Setup defaults restored.";markDirty();return;
            default:submit(f==BiosSetup.Field.DISK?"disk":"disc");return;
            }
            message="Setting saved.";markDirty();
        }
    };
    private void powerFault(){if(vm.active())vm.power();cancel();mode="off";tuning.failed=true;markDirty();}
    void clearCMOS(){if(vm.active())vm.power();cancel();mode="bios";biosHardware.apply(BiosSetup.Field.DEFAULTS,1);}
    void input(int code){
        if(tuning.failed)return;
        if(code==1){if(vm.active())vm.power();cancel();bios.open();mode="bios";line="";message="";markDirty();return;}
        if(mode.equals("disk")){
            if(code==4){vm.key((char)0,29,true);vm.key((char)4,32,true);vm.key((char)4,32,false);vm.key((char)0,29,false);}
            else vm.input((char)code);
            return;
        }
        if(mode.equals("bios")){
            int key=code==2?203:code==6?205:code==16?200:code==14?208:code==10?28:code==8?14:code==9?15:0;
            bios.key(key,biosHardware);return;
        }
        if(task!=null)return;
        if(code==8 && !line.isEmpty())line=line.substring(0,line.length()-1);
        else if(code==10){String cmd=line.trim().toLowerCase(Locale.ROOT);line="";submit(cmd);}
        else if(code>=32 && code<127 && line.length()<32)line+=(char)code;
    }
    private void submit(String cmd){
            try{
                ItemStack drive=parts.getStackInSlot(10);
                if(mode.equals("bios")){
                    if(!post()){powerFault();return;}
                    if(parts.getStackInSlot(0).isEmpty() || parts.getStackInSlot(1).isEmpty() || clock(0).memoryKiB<1024)
                        throw new IllegalStateException("Install a board, CPU A and RAM.");
                    if(cmd.equals("disk")){
                        vm.coldBootDisk(BootDrive.read(drive,bootEntry),threads());
                        vm.bindDrive(drive,bootEntry);if(!vm.active())vm.power();mode="disk";markDirty();return;
                    }
                    if(!cmd.equals("disc"))throw new IllegalArgumentException("Enter disk or disc.");
                    NativeTray t=tray();if(t==null || t.open || !MDisc.readable(t.disc))throw new IllegalStateException("Insert disc in adjacent tray.");
                    medium=t.disc;
                    byte[] program=new InstallationCD(IndustrialOC.media(medium)).system();
                    if(program!=null){vm.coldBootOptical(program,threads());vm.bindDrive(drive,bootEntry);vm.power();mode="disk";markDirty();return;}
                    mode="disc";bay=-1;cmd="boot";
                }
                if(tray()==null || tray().disc!=medium || tray().open)throw new IllegalStateException("Disc changed.");
                destination=drive;snapshot=BootDrive.blocks(drive).clone();
                task=CaseWasm.runCD(IndustrialOC.media(medium),MDisc.savedUsage(medium),cmd,drive.isEmpty()?0:1,bay,snapshot,BootDrive.occupied(drive),BootDrive.capacity(drive));
            }catch(Exception e){message=e.getMessage();}

    }
    private void cancel(){if(task!=null)task.cancel(false);task=null;medium=null;snapshot=null;destination=null;}
    public void update(){
        if(world.isRemote)return;
        vm.hardware=this;
        if(clockedPower() && (mode.equals("disc") || mode.equals("disk") && vm.active()) && !drawRF())powerFault();
        if(task!=null && task.isDone()){
            try{
                InstallationCD.Reply r=task.get();
                if(r.code!=0 || destination!=parts.getStackInSlot(10) || tray()==null || tray().open || tray().disc!=medium)
                    throw new IllegalStateException("Installation interrupted.");
                if(r.writes!=null){
                    if(!Arrays.equals(snapshot,BootDrive.blocks(destination)))throw new IllegalStateException("Drive changed.");
                    BootDrive.commit(destination,r.writes);markDirty();
                }
                bay=r.target;message=r.output;
            }catch(Exception e){message=String.valueOf(e.getMessage());}
            task=null;destination=null;snapshot=null;
        }
        if(mode.equals("disk")){
            if(!vm.bindDrive(parts.getStackInSlot(10),bootEntry)){mode="bios";message="Drive changed.";}
            else if(vm.tick())markDirty();
            if(vm.takeDiskBootRequest()){mode="bios";submit("disk");markDirty();}
        }
        boolean signal=IocClock.hasDisplayController(parts,socket370()?7:8);
        pixels.publish(this,signal && mode.equals("disk")?vm.scanout():null);
        if(!signal){
            if(!display.isEmpty() || screenFg.length!=0 || screenBg.length!=0){
                display="";screenFg=screenBg=NO_COLORS;
                world.notifyBlockUpdate(pos,world.getBlockState(pos),world.getBlockState(pos),2);
            }
            return;
        }
        String current=tuning.failed?"":mode.equals("disk")?vm.displayTerminal()+(vm.active()?"":"\n"+vm.status()):message+"\n> "+line+"_";
        int[] fg=mode.equals("disk")?vm.cellColors(true):NO_COLORS,bg=mode.equals("disk")?vm.cellColors(false):NO_COLORS;
        if(mode.equals("bios")){
            String[] lines=tuning.failed?ClockTuning.failure():bios.lines(biosHardware,new String[]{boardSummary(),"Populated CPU sockets: "+((parts.getStackInSlot(1).isEmpty()?0:1)+(parts.getStackInSlot(2).isEmpty()?0:1)),
                "Installed RAM: "+clock(0).memoryKiB+" KiB","Assembly EEPROM: "+(parts.getStackInSlot(12).isEmpty()?"onboard":"external")},message);
            current=String.join("\n",lines);
            if(current.equals(display))return;
            fg=new int[80*lines.length];bg=new int[fg.length];
            for(int y=0;y<lines.length;y++)for(int x=0;x<Math.min(80,lines[y].length());x++){
                long color=BiosSetup.color(lines[y],y,x);fg[y*80+x]=(int)(color>>>24);bg[y*80+x]=(int)color&0xffffff;
            }
        }
        if(!current.equals(display) || !Arrays.equals(fg,screenFg) || !Arrays.equals(bg,screenBg)){display=current;screenFg=fg;screenBg=bg;world.notifyBlockUpdate(pos,world.getBlockState(pos),world.getBlockState(pos),2);}
    }
    private static final int[] NO_COLORS=new int[0];
    @Override public NBTTagCompound getUpdateTag(){NBTTagCompound n=new NBTTagCompound();n.setTag("Scanout",pixels.packet());n.setInteger("GuiBiosScale","bios".equals(mode)?biosScale:0);n.setString("Display",display);n.setIntArray("FG",screenFg);n.setIntArray("BG",screenBg);n.setInteger("x",pos.getX());n.setInteger("y",pos.getY());n.setInteger("z",pos.getZ());return n;}
    @Override public void handleUpdateTag(NBTTagCompound n){pixels.receive(n.getCompoundTag("Scanout"));guiBiosScale=n.getInteger("GuiBiosScale");display=n.getString("Display");screenFg=n.getIntArray("FG");screenBg=n.getIntArray("BG");}
    @Override public SPacketUpdateTileEntity getUpdatePacket(){return new SPacketUpdateTileEntity(pos,0,getUpdateTag());}
    @Override public void onDataPacket(NetworkManager m,SPacketUpdateTileEntity p){if(p.getNbtCompound().getBoolean("PixelPatch"))pixels.receive(p.getNbtCompound());else handleUpdateTag(p.getNbtCompound());}
    @Override public NBTTagCompound writeToNBT(NBTTagCompound n){super.writeToNBT(n);vm.save(n);n.setInteger("RF",rf);tuning.save(n);n.setInteger("S2FSB",s2Fsb);n.setInteger("S2RatioTenths",s2Ratio);n.setInteger("FSB",fsb);n.setInteger("RatioTenths",ratio);n.setInteger("BootEntry",bootEntry);n.setInteger("ClockHalfSteps",clockHalfSteps);n.setInteger("BiosTextScale",biosScale);n.setInteger("PixelTextScale",pixelTextScale);n.setTag("Hardware",parts.serializeNBT());n.setString("NativeMode",mode);return n;}
    @Override public void readFromNBT(NBTTagCompound n){super.readFromNBT(n);rf=Math.max(0,Math.min(200000,n.getInteger("RF")));tuning.load(n);s2Fsb=n.hasKey("S2FSB")?Math.max(1,n.getInteger("S2FSB")):133;s2Ratio=ClockTuning.ratioTenths(n,"S2Ratio",20);fsb=n.hasKey("FSB")?Math.max(1,n.getInteger("FSB")):66;ratio=ClockTuning.ratioTenths(n,"Ratio",45);bootEntry=Math.floorMod(n.getInteger("BootEntry"),4);clockHalfSteps=n.hasKey("ClockHalfSteps")?Math.max(1,Math.min(4,n.getInteger("ClockHalfSteps"))):2;biosScale=n.hasKey("BiosTextScale")?Math.max(1,Math.min(4,n.getInteger("BiosTextScale"))):2;pixelTextScale=n.hasKey("PixelTextScale")?Math.max(-1,Math.min(4,n.getInteger("PixelTextScale"))):2;if(n.hasKey("Hardware")){parts.deserializeNBT(n.getCompoundTag("Hardware"));unpackBoard();}vm.load(n);mode=tuning.failed?"off":"disk".equals(n.getString("NativeMode"))?"disk":"bios";}
    @Override public void onChunkUnload(){cancel();relayInternet.clear();vm.detach();super.onChunkUnload();}
    @Override public void invalidate(){cancel();relayInternet.clear();vm.detach();super.invalidate();}
    void drop(){for(int i=0;i<parts.getSlots();i++)InventoryHelper.spawnItemStack(world,pos.getX(),pos.getY(),pos.getZ(),parts.getStackInSlot(i));}
}
