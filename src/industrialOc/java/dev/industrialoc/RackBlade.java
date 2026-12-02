package dev.industrialoc;

import java.util.*;
import net.minecraft.item.*;
import net.minecraft.nbt.*;
import net.minecraftforge.items.ItemStackHandler;

/** Bay layout: motherboard, sockets, DIMMs, expansion slots and drive bays. */
final class RackBlade implements WasmHost {
    final RackTile rack; final int bay;final ItemStack module;
    UUID id=UUID.randomUUID();
    final CaseWasm vm=new CaseWasm();
    final ArrayDeque<byte[]> inbox=new ArrayDeque<>();
    static final int CPU=1,RAM=3,GPU=11,DISK=17,EXTRA_RAM=31,CARD=39,COUNT=41;
    final RackBios bios=new RackBios(this);
    int boot;
    final ItemStackHandler parts=new ItemStackHandler(COUNT){
        public int getSlotLimit(int i){return 1;}
        public boolean isItemValid(int i,ItemStack s){return accepts(i,s);}
        protected void onContentsChanged(int i){bios.invalidateLayout();rack.markDirty();}
    };
    RackBlade(RackTile r,int u,ItemStack m){rack=r;bay=u;module=m;vm.hardware=this;
        NBTTagCompound t=m.getSubCompound("Chassis");if(t!=null){
            if(t.hasKey("Parts")){NBTTagCompound saved=t.getCompoundTag("Parts").copy();saved.setInteger("Size",COUNT);parts.deserializeNBT(saved);}boot=Math.floorMod(t.getInteger("Boot"),14);vm.load(t);bios.load(t);
            NBTTagList q=t.getTagList("Packets",7);for(int i=0;i<q.tagCount()&&i<32;i++)inbox.add(((NBTTagByteArray)q.get(i)).getByteArray());
        }}
    int loadRF(){
        if(isSwitch())return 4;
        if(!vm.active()&&!bios.open)return 0;
        return runningRF();
    }
    private int runningRF(){
        int rf=16+8*threads();
        for(int i=RAM;i<COUNT;i++)if(!parts.getStackInSlot(i).isEmpty())rf+=group(i)==RAM||group(i)==EXTRA_RAM?2:group(i)==GPU?16:4;
        return (int)Math.min(Integer.MAX_VALUE,(long)rf+Math.max(0,bios.tuning.total(!z(),bios.rails())-bios.stockRailLoad));
    }
    int height(){return ServerRack.units(module.getItem());}
    boolean isSwitch(){return module.getItem()==ServerRack.SWITCH;}
    boolean z(){return parts.getStackInSlot(0).getItem()==IndustrialOC.S370;}
    boolean z11(){return parts.getStackInSlot(0).getItem()==IndustrialOC.Z11;}
    boolean hasBoard(){return z11()||z()||parts.getStackInSlot(0).getItem()==IndustrialOC.BOARD || wide();}
    boolean wide(){return parts.getStackInSlot(0).getItem()==IndustrialOC.RACK_BOARD;}
    // Socket Z: 1/3/3/4; S2: 2/4/4/14. Chassis limits apply independently.
    int slots(int group){
        if(!hasBoard())return 0;
        switch(group){
            case CPU:return z()?1:2;
            case EXTRA_RAM:return z11()&&height()==4?8:0;
            case CARD:return z11()?2:0;
            case RAM:return Math.min(z()?3:z11()||wide()?8:4,height()==1?4:8);
            case GPU:return Math.min(z()||z11()?3:wide()?6:4,height()==4?6:1);
            case DISK:return Math.min(z()?4:z11()?8:14,height()==1?4:height()==2?12:2);
            default:return 0;
        }
    }
    int group(int i){return i>=CARD?CARD:i>=EXTRA_RAM?EXTRA_RAM:i>=DISK?DISK:i>=GPU?GPU:i>=RAM?RAM:CPU;}
    boolean accepts(int i,ItemStack s){
        Item item=s.getItem();
        if(i==0)return (item==IndustrialOC.Z11||item==IndustrialOC.BOARD||item==IndustrialOC.RACK_BOARD||item==IndustrialOC.S370) && s.getSubCompound("IndustrialComponents")==null;
        int g=group(i);if(i-g>=slots(g))return false;
        if(g==DISK)return item instanceof BootDrive;
        if(g==GPU||g==CARD){
            if(item instanceof GraphicsCard)return g==GPU;
            if(!net.minecraftforge.fml.common.Loader.isModLoaded("opencomputers"))return false;
            return OcRackCard.accepts(s,g==GPU);
        }
        if(g==RAM||g==EXTRA_RAM)return item==IndustrialOC.RAM || item==IndustrialOC.RAM_PLUS || !z()&&item==IndustrialOC.BUFFERED;
        if(z11())return item==IndustrialOC.PSY;
        return (z()?item==IndustrialOC.BITMAX:item==IndustrialOC.TIMAX);
    }
    boolean canRemove(int i){if(vm.active())return false;if(i==0)for(int n=1;n<COUNT;n++)if(!parts.getStackInSlot(n).isEmpty())return false;return true;}
    private final StripedDrive.Controller raid=new StripedDrive.Controller();
    ItemStack drive(){return logicalDrive(boot);}
    ItemStack logicalDrive(int bay){return raid.resolve(bay,slots(DISK),i->parts.getStackInSlot(DISK+i));}
    String power(){return power(false);}
    String power(boolean setup){
        if(vm.active()){closeCards();return vm.power();}
        if(bios.open){bios.cancel();bios.open=false;markChanged();return "Powered down";}
        if(!hasBoard()||parts.getStackInSlot(CPU).isEmpty()||memory()==0)return "Install a CPU and RAM";
        if(rack.stored<(long)rack.demand()+runningRF())return "Rack needs RF";
        bios.show();
        if(!setup)bios.apply(BiosSetup.Field.DISK,0);
        return vm.active()?"Booting selected HDD":bios.status;
    }
    void clearCmos(){
        if(vm.active() || bios.open)power();
        bios.cancel();
        bios.restoreDefaults();
        markChanged();
    }
    int threads(){int n=0;for(int i=CPU;i<RAM;i++){ItemStack s=parts.getStackInSlot(i);if(!s.isEmpty())n+=s.getItem()==IndustrialOC.PSY?32:s.getItem()==IndustrialOC.TIMAX?4:1;}return n;}
    int memory(){int n=0;for(int i=RAM;i<CARD;i++){if(group(i)!=RAM&&group(i)!=EXTRA_RAM)continue;ItemStack s=parts.getStackInSlot(i);if(!s.isEmpty())n+=s.getItem()==IndustrialOC.BUFFERED?8192:s.getItem()==IndustrialOC.RAM_PLUS?4096:2048;}return n;}
    private OcRackCard ocCards;
    private void closeCards(){if(ocCards!=null){ocCards.close();ocCards=null;}}
    void detach(){bios.cancel();closeCards();relayInternet.clear();vm.detach();}
    void tick(){
        if(bios.open){if(!rack.powered){bios.cancel();bios.open=false;markChanged();}else bios.tick();}
        if(vm.active() && rack.powered && net.minecraftforge.fml.common.Loader.isModLoaded("opencomputers")){
            if(ocCards==null){
                for(int i=GPU;i<COUNT;i++){
                    if(group(i)!=GPU && group(i)!=CARD)continue;
                    ItemStack stack=parts.getStackInSlot(i);
                    if(!stack.isEmpty() && !(stack.getItem() instanceof GraphicsCard)){ocCards=new OcRackCard(this);break;}
                }
            }
            if(ocCards!=null)ocCards.tick();
        }else closeCards();
        if(vm.active()){if(!rack.powered)vm.power();else if(vm.bindDrive(drive(),bios.entry))vm.tick();rack.markDirty();}
        if(vm.takeDiskBootRequest()){bios.show();bios.apply(BiosSetup.Field.DISK,0);}}
    ItemStack snapshot(){if(ocCards!=null)ocCards.save();ItemStack out=new ItemStack(module.getItem());NBTTagCompound t=out.getOrCreateSubCompound("Chassis");vm.save(t);bios.save(t);t.setInteger("Boot",boot);t.setTag("Parts",parts.serializeNBT());
        NBTTagList q=new NBTTagList();for(byte[] msg:inbox)q.appendTag(new NBTTagByteArray(msg));t.setTag("Packets",q);return out;}
    ItemStack pack(){ItemStack out=snapshot();detach();return out;}
    public void markChanged(){rack.markDirty();}
    public net.minecraft.server.MinecraftServer simulationServer(){return rack.getWorld().getMinecraftServer();}
    public boolean onSimulationThread(){return simulationServer()!=null && simulationServer().isCallingFromMinecraftThread();}
    public IocClock clock(long tick){IocClock c=new IocClock(rack.getWorld().getTotalWorldTime(),tick,4,4,2,memory());
        if(z())c.socket370(bios.bus(),bios.multiplier());
        else{c.a=(long)Math.min(IocClock.MAX_FUEL,c.a*(bios.bus()/(double)bios.base())*(bios.multiplier()/20.0));c.b=c.a;}
        bios.tuning.applyClocks(c,bios.bus(),bios.base());
        c.setPackages(parts.getStackInSlot(1),parts.getStackInSlot(2));
        c.describeCpu(parts.getStackInSlot(1),parts.getStackInSlot(2),bios.bus()*bios.multiplier());
        // A serial guest can use the whole physical core. SMT lane budgets above
        // still divide that core among four concurrently runnable threads.
        if(z11()){c.a/=10;c.b=c.a;}
        ItemStackHandler layout=new ItemStackHandler(11);
        for(int i=1;i<=2;i++)layout.setStackInSlot(i,parts.getStackInSlot(i));
        for(int i=0;i<slots(GPU);i++)layout.setStackInSlot(5+i,parts.getStackInSlot(GPU+i));
        c.scanGraphics(layout,10);return c;}
    private RackFloppy rackFloppy;
    public boolean floppyWritable(){return rackFloppy!=null && rackFloppy.volume.writable();}
    public int commitMedia(MediaView mounted,int cmd,byte[] data){return rackFloppy==null?-1:rackFloppy.commit(this,cmd,data);}
    private ItemStack cachedDisc;
    private MediaView cachedMedia=MediaView.NONE;
    public MediaView mountMedia(){
        if(IndustrialOC.HAS_OC){if(rackFloppy==null)rackFloppy=new RackFloppy();vm.floppy=rackFloppy.refresh(this);}
        ItemStack item=bios.medium();
        if(item==cachedDisc)return cachedMedia;
        cachedDisc=item;
        try{cachedMedia=item.isEmpty()?MediaView.NONE:new MediaView(true,false,MDisc.inspect(item),InstallationCD.imageBytes(IndustrialOC.media(item)));}
        catch(Exception e){cachedMedia=MediaView.NONE;}
        return cachedMedia;
    }
    private final RelayInternet relayInternet=new RelayInternet();
    public Map<String,PeripheralCalls.Endpoint> discover() throws Exception{
        Map<String,PeripheralCalls.Endpoint> devices=new AudioBus(rack.getPos());
        devices.put(id.toString(),new PeripheralCalls.Endpoint(){
            public String type(){return "ethernet";}
            public Collection<String> methods(){return Arrays.asList("connected","send","receive");}
            public Object[] call(String method,Object[] args){
                if(method.equals("connected"))return new Object[]{PatchLinks.get(rack.getWorld()).occupied(rack.port(RackBlade.this,0))!=null};
                if(method.equals("receive")){byte[] message=inbox.poll();if(message!=null)rack.markDirty();return new Object[]{message};}
                if(!method.equals("send") || args.length!=1 || !(args[0] instanceof byte[]) || ((byte[])args[0]).length>1500)throw new IllegalArgumentException("Expected a frame of at most 1500 bytes");
                return new Object[]{send((byte[])args[0])};
            }});
        for(int n=0;n<slots(DISK);n++){
            ItemStack s=logicalDrive(n);if(s.isEmpty() || n==boot)continue;
            devices.put(BootDrive.identity(s).toString(),new PeripheralCalls.Endpoint(){
                public String type(){return "block_drive";}
                public Collection<String> methods(){return Arrays.asList("capacity","read","write");}
                public Object[] call(String method,Object[] args)throws Exception{
                    int cap=BootDrive.capacity(s);if(method.equals("capacity"))return new Object[]{cap};
                    if(args.length!=2 || !(args[0] instanceof Number))throw new IllegalArgumentException("Expected offset and length or bytes");
                    long off=((Number)args[0]).longValue();boolean write=method.equals("write");
                    long len=write?((byte[])args[1]).length:((Number)args[1]).longValue();
                    if(off<0||len<0||len>4096||off>cap-len)throw new IllegalArgumentException("Drive bounds");
                    byte[] raw=BootDrive.blocks(s);int at=(int)off,n=(int)len;
                    if(write){byte[] next=Arrays.copyOf(raw,Math.max(raw.length,at+n));System.arraycopy(args[1],0,next,at,n);BootDrive.commit(s,next);rack.markDirty();return new Object[]{n};}
                    byte[] data=new byte[n];if(at<raw.length)System.arraycopy(raw,at,data,0,Math.min(n,raw.length-at));return new Object[]{data};
                }});
        }
        NativePeripherals.fireWire(this,devices);
        if(ocCards!=null)ocCards.discover(devices);
        relayInternet.discover(devices,()->PatchLinks.relay(this));
        return devices;
    }
    private int send(byte[] frame){
        Set<UUID> seen=new HashSet<>();ArrayDeque<RackBlade> queue=new ArrayDeque<>();seen.add(id);queue.add(this);int count=0;
        PatchLinks links=PatchLinks.get(rack.getWorld());
        while(!queue.isEmpty()){RackBlade b=queue.remove();
            for(int p=0;p<(b.isSwitch()?8:1);p++){
                PatchLinks.End here=b.rack.port(b,p);PatchLinks.Link l=links.occupied(here);if(l==null)continue;
                RackBlade dest=(l.a.same(here)?l.b:l.a).blade(rack.getWorld());if(dest==null||!seen.add(dest.id))continue;
                if(!dest.rack.powered)continue;
                if(dest.isSwitch())queue.add(dest);else if(dest.vm.active() && dest.inbox.size()<32){dest.inbox.add(frame.clone());dest.rack.markDirty();count++;}
            }}
        return count;
    }
}
