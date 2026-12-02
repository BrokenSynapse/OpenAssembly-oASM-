package dev.industrialoc;

import li.cil.oc.api.Driver;
import li.cil.oc.api.driver.DriverItem;
import li.cil.oc.api.driver.item.Slot;
import li.cil.oc.api.machine.Machine;
import li.cil.oc.api.machine.MachineHost;
import li.cil.oc.api.network.ManagedEnvironment;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Component;
import li.cil.oc.api.network.Visibility;
import li.cil.oc.api.driver.item.Memory;
import li.cil.oc.api.machine.Context;
import net.minecraft.world.World;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

public final class IndustrialCase extends PoweredHardware implements MachineHost, WasmHost {
    boolean hasDisplayController(){return IocClock.hasDisplayController(inventory,socket370()?7:8);}
    private Node mountedFloppy;
    public java.util.Map<String,PeripheralCalls.Endpoint> discover() throws Exception {return CasePeripherals.discover(this);}
    public net.minecraft.server.MinecraftServer simulationServer(){return world==null?null:world.getMinecraftServer();}
    public boolean onSimulationThread(){return world!=null && !world.isRemote && world.getMinecraftServer()!=null && world.getMinecraftServer().isCallingFromMinecraftThread();}
    public IocClock clock(long uptime){IocClock c=new IocClock(world.getTotalWorldTime(),uptime,cpuTier(1),cpuTier(2),clockHalfSteps,installedKib());
        c.scanGraphics(inventory,socket370()?7:8);
        if(socket370()){c.socket370(fsb,ratio);}else if(s2()){c.a=(long)Math.min(IocClock.MAX_FUEL,IocClock.t4Budget*(s2Fsb/133.0)*(s2Ratio/20.0));c.b=c.a;}
        tuning.applyClocks(c,s2()?s2Fsb:socket370()?fsb:66,s2()?133:66);
        if(s2())c.setPackages(inventory.getStackInSlot(1),inventory.getStackInSlot(2));
        c.describeCpu(inventory.getStackInSlot(1),inventory.getStackInSlot(2),
                socket370()?fsb*ratio:s2()?s2Fsb*s2Ratio:0);
        c.pixelScale=pixelTextScale; if(c.videoBytes>0)c.pixelHeading=bootName();
        return c;}
    public boolean floppyWritable(){return floppy.writable();}
    public MediaView mountMedia(){mountedFloppy=floppy.identity();return optical.view(this);}
    public int commitMedia(MediaView mounted,int command,byte[] data){
        if(command==6)floppy.invalidate();
        int result=command==6?1:command==1?floppy.put(this,mountedFloppy,data):optical.apply(this,(OpticalPort.View)mounted,command,data);
        wasm.floppy=floppy.refresh(this);return result;
    }
    static final String[] SLOTS = {"motherboard", Slot.CPU, Slot.CPU, Slot.Memory, Slot.Memory,
            Slot.Card, Slot.Card, Slot.Card, Slot.Card, Slot.ComponentBus, Slot.HDD, Slot.HDD, "eeprom", "eeprom", Slot.Floppy, Slot.ComponentBus, Slot.ComponentBus, Slot.Memory, Slot.Memory, Slot.HDD, Slot.HDD};
    private static final int BIOS_A = 12;
    private static final int BIOS_B = 13;
    private final ManagedEnvironment[] devices = new ManagedEnvironment[SLOTS.length];
    private final DriverItem[] drivers = new DriverItem[SLOTS.length];
    private final ItemStack[] mounted = new ItemStack[SLOTS.length];
    final CaseWasm wasm = new CaseWasm();
    private final WasmConsole console = new WasmConsole(this);
    // Accessed only by the server thread. Drain each set once at world tick end.
    private static final java.util.Map<World,java.util.Set<IndustrialCase>> interactive =
            new java.util.WeakHashMap<>();
    public void requestInputFlush() {
        if(world!=null && !world.isRemote)
            interactive.computeIfAbsent(world,w->new java.util.HashSet<>()).add(this);
    }
    static void flushInput(World world) {
        java.util.Set<IndustrialCase> machines=interactive.remove(world);
        if(machines==null) return;
        for(IndustrialCase machine:machines) {
            if(machine.isInvalid() || !world.isBlockLoaded(machine.pos) || world.getTileEntity(machine.pos)!=machine) continue;
            if(machine.wasm.active() && !machine.setupOpen() && machine.wasm.collectInput()) {
                machine.markDirty();
                machine.console.update();
            }
        }
    }
    private Machine machine;
    private NBTTagCompound savedMachine;
    private final Worker worker = new Worker();
    private SharedRam sharedRam;
    private NBTTagCompound savedMailbox = new NBTTagCompound();
    private byte[] savedRam = new byte[0];
    private ManagedEnvironment copiedBios;
    private NBTTagCompound copiedBiosState;
    private boolean primaryWasRunning;
    final RelayInternet relayInternet=new RelayInternet();
    private boolean rebuilding = true;
    private boolean loadingBoard;

    private final ItemStackHandler inventory = new ItemStackHandler(SLOTS.length) {
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return accepts(slot, stack); }
        @Override public void setStackInSlot(int slot, ItemStack stack) {
            if (!loadingBoard && world != null && !world.isRemote) prepareChange(slot);
            super.setStackInSlot(slot, stack);
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!simulate && world != null && !world.isRemote && amount > 0 && !getStackInSlot(slot).isEmpty()) prepareChange(slot);
            return super.extractItem(slot, amount, simulate);
        }
        @Override protected void onContentsChanged(int slot) {
            if (loadingBoard || world == null || world.isRemote) return;
            if (slot == 0) installBoard();
            else populateBoard();
            rebuilding = true;
            markDirty();
        }
    };

    @Override ItemStackHandler inventory() { return inventory; }

    @Override
    boolean accepts(int slot, ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() == IndustrialOC.VM_MEMORY || running()) return false;
        return slot == 0 ? boardTier(stack) > 0 : supports(slot, stack);
    }

    // OC server item inventory order, mapped to the case's stable container indices.
    private static final int[][] SERVER_SLOTS = {
        {5,6,1,9,3,4,10,11,12},
        {5,6,1,9,15,3,4,17,10,11,19,7,12},
        {5,6,1,9,15,16,3,4,17,18,10,11,19,20,7,8,12}
    };

    int boardTier(ItemStack board) {
        if (board.isEmpty()) return 0;
        if (board.getItem() == IndustrialOC.S370 || board.getItem() == IndustrialOC.BOARD) return 4;
        li.cil.oc.api.detail.ItemInfo info = li.cil.oc.api.Items.get(board);
        if (info == null) return 0;
        switch (info.name()) {
            case "server1": return 1;
            case "server2": return 2;
            case "server3": return 3;
            default: return 0;
        }
    }

    int tier() { return boardTier(inventory.getStackInSlot(0)); }

    private int limit(int slot) {
        int tier = tier();
        if (tier == 4) {
            if(socket370() && (slot==2 || slot==18 || slot==8))return -1;
            if (slot == 2) return Integer.MAX_VALUE;
            if (slot == 9) return -1;
            for (int position : SERVER_SLOTS[2])
                if (position == slot) return Integer.MAX_VALUE;
            return -1;
        }
        if (tier == 0) return -1;
        for (int position : SERVER_SLOTS[tier - 1]) {
            if (position != slot) continue;
            if (slot == BIOS_A) return Integer.MAX_VALUE;
            if (tier == 1 || slot == 7 || slot == 8 || tier == 2 && slot == 6) return 1;
            return 2;
        }
        return -1;
    }

    boolean enabled(int slot) { return slot == 0 || limit(slot) >= 0; }

    private boolean supports(int slot, ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() == IndustrialOC.VM_MEMORY) return false;
        if(socket370() && slot==1 && stack.getItem()!=IndustrialOC.BITMAX)return false;
        if(stack.getItem()==IndustrialOC.BITMAX && !socket370())return false;
        if((stack.getItem()==IndustrialOC.BUFFERED || stack.getItem()==IndustrialOC.TIMAX) && inventory.getStackInSlot(0).getItem()!=IndustrialOC.BOARD)return false;
        if (OcRackCard.isInternetCard(stack)) return false;
        DriverItem driver = Driver.driverFor(stack);
        return driver != null && enabled(slot) && SLOTS[slot].equals(driver.slot(stack))
                && driver.tier(stack) <= limit(slot);
    }

    void recoverLegacyParts(net.minecraft.entity.player.EntityPlayer player) {
        if (player.world.isRemote || tier() != 4) return;
        for (int index : new int[]{9, BIOS_B, 14}) {
            if (inventory.getStackInSlot(index).isEmpty()) continue;
            ItemStack part = inventory.extractItem(index, 1, false);
            if (index == 9 && inventory.getStackInSlot(15).isEmpty())
                inventory.setStackInSlot(15, part);
            else if (!player.inventory.addItemStackToInventory(part))
                player.dropItem(part, false);
        }
    }

    private void prepareChange(int slot) {
        if (machine != null && machine.isRunning()) machine.stop();
        if (worker.vm != null && worker.vm.isRunning()) worker.vm.stop();
        if (slot == 0) populateBoard();
        else saveDevice(slot);
    }

    void populateBoard() {
        ItemStack board = inventory.getStackInSlot(0);
        if (board.isEmpty()) return;
        NBTTagCompound contents = new NBTTagCompound();
        for (int i = 1; i < SLOTS.length; i++) {
            saveDevice(i);
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty()) contents.setTag(Integer.toString(i), stack.writeToNBT(new NBTTagCompound()));
        }
        int tier = boardTier(board);
        if (tier >= 1 && tier <= 3) {
            net.minecraft.nbt.NBTTagList list = new net.minecraft.nbt.NBTTagList();
            int[] map = SERVER_SLOTS[tier - 1];
            for (int index = 0; index < map.length; index++) {
                String key = Integer.toString(map[index]);
                if (!contents.hasKey(key)) continue;
                NBTTagCompound entry = new NBTTagCompound();
                entry.setByte("slot", (byte) index);
                entry.setTag("item", contents.getCompoundTag(key));
                list.appendTag(entry);
            }
            board.setTagInfo("oc:items", list);
            return;
        }
        board.setTagInfo("IndustrialComponents", contents);
        saveCopiedBios();
        if (copiedBiosState != null) board.setTagInfo("WorkerBios", copiedBiosState.copy());
    }

    private void installBoard() {
        loadingBoard = true;
        try {
            ItemStack board = inventory.getStackInSlot(0);
            NBTTagCompound contents = board.hasTagCompound() ? board.getTagCompound().getCompoundTag("IndustrialComponents") : new NBTTagCompound();
            int tier = boardTier(board);
            if (tier >= 1 && tier <= 3 && board.hasTagCompound()) {
                contents = new NBTTagCompound();
                int[] map = SERVER_SLOTS[tier - 1];
                net.minecraft.nbt.NBTTagList list = board.getTagCompound().getTagList("oc:items", 10);
                for (int i = 0; i < list.tagCount(); i++) {
                    NBTTagCompound entry = list.getCompoundTagAt(i);
                    int index = entry.hasKey("slot") ? entry.getByte("slot") : i;
                    if (index >= 0 && index < map.length) contents.setTag(Integer.toString(map[index]),
                            entry.hasKey("slot") ? entry.getCompoundTag("item") : entry);
                }
            }
            worker.saved = null;
            for (int i = 1; i < SLOTS.length; i++) inventory.setStackInSlot(i, new ItemStack(contents.getCompoundTag(Integer.toString(i))));
            if (copiedBios != null) {
                copiedBios.node().remove();
                copiedBios = null;
            }
            copiedBiosState = board.hasTagCompound() && board.getTagCompound().hasKey("WorkerBios", 10)
                    ? board.getTagCompound().getCompoundTag("WorkerBios").copy() : null;
            savedMailbox = new NBTTagCompound();
            if (sharedRam != null) { sharedRam.resize(0); sharedRam.loadMailbox(savedMailbox); }
            savedRam = new byte[0];
        } finally {
            loadingBoard = false;
        }
    }

    private void saveDevice(int i) {
        if (devices[i] != null && drivers[i] != null && mounted[i] != null && !mounted[i].isEmpty()) {
            devices[i].save(drivers[i].dataTag(mounted[i]));
        }
    }

    private void connectDevices() {
        clearDevices();
        boolean dual = dual();
        if (dual) {
            node().connect(worker.machine().node());
            if (sharedRam == null) {
                sharedRam = new SharedRam(this);
                sharedRam.load(savedRam);
                sharedRam.loadMailbox(savedMailbox);
                savedMailbox = new NBTTagCompound();
                savedRam = new byte[0];
            }
            sharedRam.resize(sharedKib() * 1024);
            node().connect(sharedRam.node());
            worker.machine().node().connect(sharedRam.node());
        } else {
            if (sharedRam != null) {
                sharedRam.node().remove();
                sharedRam = null;
            }
            worker.detach();
        }
        for (int i = 1; i < SLOTS.length; i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            DriverItem driver = Driver.driverFor(stack);
            if (!supports(i, stack)) continue;
            if (i == BIOS_B && !dual) continue;
            MachineHost host = i == BIOS_B ? worker : this;
            ManagedEnvironment component = driver.createEnvironment(stack, host);
            if (component == null || component.node() == null) continue;
            component.load(driver.dataTag(stack));
            devices[i] = component;
            drivers[i] = driver;
            mounted[i] = stack;
            if ((i == BIOS_A || i == BIOS_B) && component.node() instanceof Component) {
                ((Component) component.node()).setVisibility(Visibility.Neighbors);
            }
            host.machine().node().connect(component.node());
            if (dual && i != BIOS_A && i != BIOS_B) worker.machine().node().connect(component.node());
        }
        if (dual && devices[BIOS_B] == null) connectCopiedBios();
        machine.onHostChanged();
        if (dual) worker.machine().onHostChanged();
        rebuilding = false;
    }

    private void connectCopiedBios() {
        ItemStack original = inventory.getStackInSlot(BIOS_A);
        if (original.isEmpty()) return;
        DriverItem driver = Driver.driverFor(original);
        if (driver == null) return;
        ItemStack clone = original.copy();
        ManagedEnvironment bios = driver.createEnvironment(clone, worker);
        if (bios == null || !(bios.node() instanceof Component)) return;
        NBTTagCompound data = copiedBiosState;
        if (data == null) {
            data = driver.dataTag(original).copy();
            data.removeTag("node");
            data.removeTag("address");
        }
        data = data.copy();
        data.setByteArray("oc:eeprom", WorkerFirmware.CODE);
        bios.load(data);
        ((Component) bios.node()).setVisibility(Visibility.Neighbors);
        copiedBios = bios;
        worker.machine().node().connect(bios.node());
    }

    private void saveCopiedBios() {
        if (copiedBios != null) {
            copiedBiosState = new NBTTagCompound();
            copiedBios.save(copiedBiosState);
        }
    }

    private void clearDevices() {
        relayInternet.clear();
        if (copiedBios != null) {
            saveCopiedBios();
            copiedBios.node().remove();
            copiedBios = null;
        }
        for (int i = 1; i < SLOTS.length; i++) {
            if (devices[i] == null) continue;
            saveDevice(i);
            devices[i].node().remove();
            devices[i] = null;
            drivers[i] = null;
            mounted[i] = null;
        }
    }

    java.util.List<li.cil.oc.api.component.RackBusConnectable> rackPorts() {
        java.util.List<li.cil.oc.api.component.RackBusConnectable> ports = new ArrayList<>();
        for (ManagedEnvironment device : devices)
            if (device instanceof li.cil.oc.api.component.RackBusConnectable)
                ports.add((li.cil.oc.api.component.RackBusConnectable) device);
        return ports;
    }

    private final StripedDrive.Controller raid=new StripedDrive.Controller();
    private ItemStack logicalDrive(int bay){return raid.resolve(bay,BOOT_SLOTS.length,i->inventory.getStackInSlot(BOOT_SLOTS[i]));}
    private static final int[] BOOT_SLOTS = {10, 11, 19, 20};
    private int bootDrive, bootEntry;
    private boolean biosSetup, controller;
    private int postTicks;
    final OpticalPort optical=new OpticalPort();
    final FloppyVolume floppy = new FloppyVolume();
    private boolean opticalBoot;
    private int installBay = -1;
    private ItemStack selectedDisk = ItemStack.EMPTY;
    private java.util.concurrent.Future<InstallationCD.Reply> cdTask;
    private ItemStack[] listedDisks;
    private byte[] opticalDiskSnapshot;
    private String cdMessage = "";
    boolean opticalBoot() { return opticalBoot; }
    private ItemStack bootDisc = ItemStack.EMPTY;
    private ItemStack currentDisc() {
        for(net.minecraft.util.math.BlockPos p:FireWire.devices(world,pos)){net.minecraft.tileentity.TileEntity t=world.getTileEntity(p);if(t instanceof RecordDeck.Port){RecordDeck.Port port=(RecordDeck.Port)t;if(!port.doorOpen()&&MDisc.readable(port.medium()))return port.medium();}}
        OpticalTray first = null;
        Node host = node();
        if (host != null && host.network() != null) {
            for (Node peer : host.network().nodes(host)) {
                if (!(peer.host() instanceof OpticalTray)) continue;
                OpticalTray tray = (OpticalTray)peer.host();
                if (!tray.trayOpen && MDisc.readable(tray.disc) && (first == null || peer.address().compareTo(first.node().address()) < 0))
                    first = tray;
            }
        }
        if (first != null) return first.disc;
        return ItemStack.EMPTY;
    }
    private boolean cdLoaded() { return !currentDisc().isEmpty(); }
    private int diskMask() {
        int mask = 0;
        for (int i = 0; i < BOOT_SLOTS.length; i++)
            if (logicalDrive(i).getItem() instanceof BootDrive) mask |= 1 << i;
        return mask;
    }
    private String mediaID() {
        return IndustrialOC.media(bootDisc);
    }
    String[] cdRows(String input) {
        String[] output=cdMessage.split("\\n",-1);
        String[] lines=new String[output.length+3];
        lines[0]="M-Disc / "+(mediaID().isEmpty()?"OpenAssembly":mediaID());
        System.arraycopy(output,0,lines,1,output.length);
        lines[lines.length-2]="> "+input+"_";
        lines[lines.length-1]="Ctrl+1: system BIOS";
        return lines;
    }
    private void leaveCD() {
        if (cdTask != null) cdTask.cancel(false);
        cdTask = null;
        listedDisks = null; opticalDiskSnapshot=null;
        opticalBoot = false;
        bootDisc = ItemStack.EMPTY;
        installBay = -1;
        selectedDisk = ItemStack.EMPTY;
    }
    void cdCommand(String cmd) {
        if (!opticalBoot || cdTask != null) return;
        listedDisks = new ItemStack[4];
        for (int i=0; i<4; i++) listedDisks[i] = logicalDrive(i);
        try {
            opticalDiskSnapshot=BootDrive.blocks(selectedDisk).clone();
            cdTask = CaseWasm.runCD(mediaID(),MDisc.savedUsage(bootDisc),cmd, diskMask(), installBay,opticalDiskSnapshot,BootDrive.occupied(selectedDisk),BootDrive.capacity(selectedDisk));
            cdMessage = "Reading disc...";
        } catch (java.util.concurrent.RejectedExecutionException busy) { opticalDiskSnapshot=null; cdMessage = "Drive busy. Retry."; }
    }
    private void updateCD() {
        if (currentDisc() != bootDisc) { setup(); biosMessage = "M-Disc removed."; return; }
        if (cdTask == null || !cdTask.isDone()) return;
        try {
            InstallationCD.Reply r = cdTask.get();
            if (r.code != 0) throw new java.io.IOException("Guest exited with status " + r.code);
            if (r.target >= 0 && r.target < 4) {
                if (listedDisks[r.target] != logicalDrive(r.target))
                    throw new java.io.IOException("Drive changed.");
                if (r.writes != null) {
                    if (selectedDisk != listedDisks[r.target]) throw new java.io.IOException("Drive changed.");
                    if(!java.util.Arrays.equals(opticalDiskSnapshot,BootDrive.blocks(selectedDisk)))
                        throw new java.io.IOException("HDD contents changed. Retry the command.");
                    BootDrive.commit(selectedDisk,r.writes);
                    populateBoard();
                    markDirty();
                }
                installBay = r.target;
                selectedDisk = listedDisks[r.target];
            }
            cdMessage=r.output;
        } catch (Exception e) {
            cdMessage = String.valueOf(e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
        } finally { cdTask = null; listedDisks = null; opticalDiskSnapshot=null; }
    }
    int clockHalfSteps=2;
    int cpuTier(int slot) {
        ItemStack cpu=inventory.getStackInSlot(slot);
        DriverItem driver=cpu.isEmpty()?null:Driver.driverFor(cpu);
        return driver==null?1:driver.tier(cpu)+1;
    }
    private final BiosSetup bios=new BiosSetup(true,true);
    int biosScale=3,consoleScale=3,pixelTextScale=2;
    void changeConsoleScale(int delta) {
        if(setupOpen() || posting())biosScale=Math.max(1,Math.min(4,biosScale+delta));
        else{
            pixelTextScale=Math.max(-1,Math.min(4,pixelTextScale+delta));
            consoleScale=Math.max(1,Math.min(4,consoleScale+delta));
        }
        markDirty();
    }
    private boolean socket370() {return inventory.getStackInSlot(0).getItem()==IndustrialOC.S370;}
    private int fsb=66, ratio=45,s2Fsb=133,s2Ratio=20;
    private boolean s2(){return inventory.getStackInSlot(0).getItem()==IndustrialOC.BOARD;}
    private int threads(){int n=0;for(int i=1;i<=2;i++){ItemStack s=inventory.getStackInSlot(i);if(!s.isEmpty())n+=s.getItem()==IndustrialOC.TIMAX?4:1;}return Math.max(1,n);}
    private String boardSummary() {
        if (!socket370()) return "Board: " + (inventory.getStackInSlot(0).isEmpty() ? "empty" : s2()?"Socket S2   "+s2Fsb+" MHz FSB x "+(s2Ratio/10.0):"server motherboard");
        String clock = "Socket Z   " + (fsb * (ratio / 10.0)) + " MHz";
        return inventory.getStackInSlot(1).isEmpty() ? clock : clock + "   " + boardDemand() + " RF/t";
    }
    private final ClockTuning tuning=new ClockTuning();
    private boolean clockedPower(){return socket370() || s2();}
    private int boardDemand() {return tuning.total(s2(),inventory);}
    private boolean stableRails(){return tuning.stable(s2(),inventory,s2()?s2Fsb:fsb,s2()?133:66,s2()?s2Ratio:ratio);}
    private boolean post(){
        if(tuning.failed)return false;
        if(!clockedPower() || inventory.getStackInSlot(0).isEmpty() || inventory.getStackInSlot(1).isEmpty())return true;
        int demand=boardDemand();
        if(stableRails() && hasRF(boardDemand()))return true;
        tuning.failed=true;markDirty();return false;
    }
    private final BiosSetup.Hardware biosHardware=new BiosSetup.Hardware(){
        public int choices(BiosSetup.Field f){if(f.rail>=0)return clockedPower() && ClockTuning.installed(inventory,f.rail)?Integer.MAX_VALUE:-1;
            if(ClockTuning.handles(f))return ClockTuning.choices(f);
            if(f==BiosSetup.Field.FSB)return socket370() || s2()?Integer.MAX_VALUE:1;
            if(f==BiosSetup.Field.CLOCK && (socket370() || s2()))return Integer.MAX_VALUE;
            switch(f){case DEFAULTS:return 2;case RAID:return BOOT_SLOTS.length+1;case DRIVE:return BOOT_SLOTS.length;case ENTRY:case CLOCK:return 4;default:return 0;}
        }
        public int value(BiosSetup.Field f){if(f.rail>=0)return tuning.supply(s2(),inventory,f.rail)-1;if(ClockTuning.handles(f))return tuning.value(f);if(f==BiosSetup.Field.FSB)return socket370()?fsb-1:s2()?s2Fsb-1:0; if(f==BiosSetup.Field.CLOCK && (socket370() || s2()))return (socket370()?ratio:s2Ratio)-1;
            switch(f){case DEFAULTS:return 2;case DRIVE:return bootDrive;case ENTRY:return bootEntry;case CLOCK:return clockHalfSteps-1;default:return 0;}
        }
        public String describe(BiosSetup.Field f,int n){if(f.rail>=0)return (n+1)+" RF/t";
            if(ClockTuning.handles(f))return ClockTuning.describe(f,n,s2()?s2Fsb:socket370()?fsb:66,s2()?133:66);
            if(f==BiosSetup.Field.FSB)return socket370() || s2()?(n+1)+" MHz":"Fixed";
            if(f==BiosSetup.Field.DEFAULTS)return n==0?"Cancel":"Restore";
            if(f==BiosSetup.Field.CLOCK)return ((n+1)/(clockedPower()?10.0:2.0))+"x";
            if(f==BiosSetup.Field.RAID)return n==0?"Cancel":"Drive "+n+" (blank pair)";
            if(f==BiosSetup.Field.DRIVE && StripedDrive.get(logicalDrive(n))!=null)return "Drive "+(n+1)+" - RAID 0";
            if(f==BiosSetup.Field.DRIVE)return "Drive "+(n+1)+(logicalDrive(n).isEmpty()?" - empty":"");
            return BootDrive.label(logicalDrive(bootDrive),n);
        }
        public void apply(BiosSetup.Field f,int n){
            if(f.rail>=0){tuning.setSupply(s2(),f.rail,n+1);markDirty();return;}
            switch(f){
            case RAID:if(n==0)return;
                try{StripedDrive.create(inventory.getStackInSlot(BOOT_SLOTS[bootDrive]),inventory.getStackInSlot(BOOT_SLOTS[n-1]));biosMessage="RAID 0 created.";markDirty();}
                catch(IllegalArgumentException invalid){biosMessage=invalid.getMessage();}return;
            case DRIVE:bootDrive=n;break;
            case ENTRY:bootEntry=n;break;
            
            case GPU:case GPU_MEMORY:case DRAM:tuning.apply(f,n);break;
            case FSB:if(socket370())fsb=n+1;else if(s2())s2Fsb=n+1;break;
            case CLOCK:if(socket370())ratio=n+1;else if(s2())s2Ratio=n+1;else clockHalfSteps=n+1;break;
            case OFF:toggle();return;
            case DEFAULTS:resetSetup();return;
            default:bootAction(f);return;
            }
            biosMessage="Setting saved.";markDirty();
        }
    };
    String[] biosRows(){
        if(tuning.failed)return ClockTuning.failure();
        return bios.lines(biosHardware,new String[]{boardSummary(),"Populated CPU sockets: "+(supports(1,inventory.getStackInSlot(1))?(dual()?2:1):0),
            "Installed RAM: "+installedKib()+" KiB","Assembly EEPROM: "+(assemblyInstalled()?"external":"onboard"),
            "Optical media: "+(cdLoaded()?"ready":"empty"),"Selected boot entry: "+(mediumPresent()?"present":"missing")},biosMessage);
    }
    void biosKey(int key){if(!tuning.failed)bios.key(key,biosHardware);}
    private void bootAction(BiosSetup.Field action){
        if(!post()){powerFault();return;}
        if (tier() != 4 || !supports(1, inventory.getStackInSlot(1))) { biosMessage = "POST: T4 board and CPU A required"; return; }
        if (action == BiosSetup.Field.OPTICAL) {
            if (!cdLoaded()) { biosMessage = "Insert an M-Disc into a connected optical drive."; return; }
            leaveCD();
            biosSetup = false;
            bootDisc = currentDisc();
            try {
                byte[] program=new InstallationCD(mediaID()).system();
                if(program!=null){
                    wasm.coldBootOptical(program,threads());
                    wasm.bindDrive(logicalDrive(bootDrive),bootEntry);
                    wasm.power();markDirty();return;
                }
            }catch(java.io.IOException e){setup();biosMessage=e.getMessage();return;}
            opticalBoot = true;
            cdCommand("boot");
            markDirty();
            return;
        }
        if (action == BiosSetup.Field.EEPROM) {
            if (!assemblyInstalled() && !inventory.getStackInSlot(BIOS_A).isEmpty()) { biosMessage = "Remove the external ROM to use onboard firmware."; return; }
            biosSetup = false;
            biosMessage = startSelected();
        } else {
            try {
                if (installedKib() < 1024) throw new java.io.IOException("POST: at least 1024 KiB RAM required");
                wasm.coldBootDisk(BootDrive.read(logicalDrive(bootDrive), bootEntry), threads());
                wasm.bindDrive(logicalDrive(bootDrive),bootEntry);
                biosSetup = false;
                wasm.power();
            } catch (java.io.IOException e) { biosMessage = e.getMessage(); }
        }
        markDirty();
    }
    void resetSetup() {
        bootDrive = bootEntry = 0;
        tuning.clear();fsb=66;ratio=45;s2Fsb=133;s2Ratio=20;clockHalfSteps=2;
        setup();
        biosMessage = "Setup defaults restored.";
    }
    private String biosMessage = "";
    private final BootAssembly.State controllerState = new BootAssembly.State();
    private final byte[] outputs = new byte[6];
    private final BootAssembly.Pins pins = new BootAssembly.Pins() {
        public int read(int side) {
            net.minecraft.util.EnumFacing face = net.minecraft.util.EnumFacing.VALUES[side];
            return world.getRedstonePower(pos.offset(face), face);
        }
        public void write(int side, int level) {
            if (outputs[side] == level) return;
            outputs[side] = (byte)level;
            markDirty();
            world.notifyNeighborsOfStateChange(pos, getBlockType(), false);
        }
    };
    int signal(net.minecraft.util.EnumFacing toward) { return outputs[toward.getIndex()]; }
    private void stopController() {
        controller = false;
        for (int side = 0; side < 6; side++) pins.write(side, 0);
        markDirty();
    }
    boolean assemblyInstalled() { return inventory.getStackInSlot(BIOS_A).getItem() == IndustrialOC.EEPROM; }
    boolean setupOpen() { return biosSetup; }
    boolean posting() { return postTicks > 0; }
    boolean controllerRunning() { return controller; }
    String bootDevice() { return "Drive " + (bootDrive+1); }
    String bootName() { return BootDrive.label(logicalDrive(bootDrive),bootEntry); }
    String biosMessage() { return biosMessage; }
    boolean mediumPresent() { return BootDrive.present(logicalDrive(bootDrive), bootEntry); }
    private void powerFault(){
        tuning.failed=false;
        setup();
        tuning.failed=true;
        biosSetup=false;
        console.powerOff();
        markDirty();
    }
    void setup() {
        if(tuning.failed && !biosSetup && !running())return;
        bios.open();
        relayInternet.clear();
        leaveCD();
        postTicks = 0;
        if (controller) stopController();
        if (machine != null && machine.isRunning()) machine.stop();
        if (worker.vm != null && worker.vm.isRunning()) worker.vm.stop();
        if (wasm.active()) wasm.power();
        biosSetup = true;
        biosMessage = "";
        markDirty();
    }
    void choose(boolean drive) {
        if (!biosSetup) return;
        if (drive) bootDrive = (bootDrive + 1) % BOOT_SLOTS.length;
        else bootEntry = (bootEntry + 1) % 4;
        markDirty();
    }

    boolean running() { return statusBits() != 0; }
    int statusBits() { if (biosSetup || opticalBoot || controller || postTicks > 0) return 1; if (wasm.selected()) return wasm.active() ? (wasm.smp() && (!wasm.diskBoot() || wasm.diskCores() >= 2) ? 3 : 1) : 0; return (machine != null && machine.isRunning() ? 1 : 0) | (worker.vm != null && worker.vm.isRunning() ? 2 : 0); }

    String toggle() {
        if (biosSetup || opticalBoot || postTicks>0 || controller || wasm.active()) {
            leaveCD();
            postTicks=0;
            biosSetup=false;
            if(controller)stopController();
            if(wasm.active())wasm.power();
            console.powerOff();
            markDirty();
            return "Powered down";
        }
        if(!post()){powerFault();return "POST halted. Clear CMOS.";}
        if (tier() == 4 && inventory.getStackInSlot(BIOS_A).isEmpty() && !running() && !wasm.selected()) {
            setup();
            if(BootDrive.present(logicalDrive(bootDrive),bootEntry))bootAction(BiosSetup.Field.DISK);
            else biosMessage = "No boot volume. Select a boot device.";
            return biosMessage;
        }
        if (assemblyInstalled() && !running() && !biosSetup && postTicks == 0) {
            postTicks = 20;
            markDirty();
            return "OpenAssembly POST";
        }

        return startSelected();
    }

    private String startSelected() {
        if(!post()){powerFault();return "POST halted. Clear CMOS.";}
        if (inventory.getStackInSlot(0).isEmpty()) return "Insert a server motherboard.";
        if (controller) { stopController(); return "Controller powered down"; }
        ItemStack rom = inventory.getStackInSlot(BIOS_A);
        if (!running() && (rom.getItem() == IndustrialOC.EEPROM || tier()==4 && rom.isEmpty())) {
            try {
                if (tier() != 4 || !supports(1, inventory.getStackInSlot(1))) return "Install a T4 board and CPU A.";
                controllerState.pc = controllerState.value = 0;
                int cores = threads();
                int target = BootAssembly.run(AssemblyEeprom.image(rom), cores, controllerState, pins);
                biosSetup = false;
                if (target == BootAssembly.YIELD) {
                    controller = true;
                    markDirty();
                    return "EEPROM controller running";
                }
                if (target == BootAssembly.DISK) {
                    if(!BootDrive.occupied(logicalDrive(bootDrive)) && !BootDrive.present(logicalDrive(bootDrive),bootEntry)){setup();return "Onboard BIOS ready. Boot optical media to install an OS."; }
                    if (installedKib() < 1024) throw new IllegalArgumentException("Install at least 1024 KiB RAM.");
                    wasm.coldBootDisk(BootDrive.read(logicalDrive(bootDrive), bootEntry), cores);
                    wasm.bindDrive(logicalDrive(bootDrive),bootEntry);
                } else wasm.selectBoot(target);
                markDirty();
            } catch (java.io.IOException | IllegalArgumentException fault) {
                stopController();
                setup();
                biosMessage = fault.getMessage();
                return biosMessage;
            }
        }
        if (wasm.selected()) {
            if (!wasm.active() && (tier() != 4 || !supports(1, inventory.getStackInSlot(1)) || installedKib() < 1024))
                return "Install a T4 board, CPU A and at least 1024 KiB of RAM.";
            if (!wasm.active() && wasm.smp() && !wasm.diskBoot() && !dual())
                return "Install a processor in socket B to run the two-core firmware.";
            String result = wasm.power();
            markDirty();
            return result;
        }
        Machine primary = machine();
        if (primary == null || primary.node().network() == null) return "The case is joining the network.";
        if (rebuilding) connectDevices();
        if (running()) {
            if (worker.vm != null) worker.vm.stop();
            primary.stop();
            return "Stopping computer";
        }
        selectInternalBootDrive(0, primary);
        if (!primary.start()) return String.valueOf(primary.lastError());
        return "Starting computer";
    }

    private void selectInternalBootDrive(int index, Machine vm) {
        ManagedEnvironment disk = devices[10 + index];
        ManagedEnvironment bios = index == 0 ? devices[BIOS_A] : devices[BIOS_B] == null ? copiedBios : devices[BIOS_B];
        if (disk == null || bios == null || !(disk.node() instanceof Component) || !(bios.node() instanceof Component)) return;
        try {
            Object[] exists = ((Component) disk.node()).invoke("exists", vm, "/init.lua");
            if (exists != null && exists.length > 0 && Boolean.TRUE.equals(exists[0])) {
                ((Component) bios.node()).invoke("setData", vm, disk.node().address());
            }
        } catch (Exception e) {
            org.apache.logging.log4j.LogManager.getLogger(IndustrialOC.ID).debug("Could not select the internal boot drive", e);
        }
    }

    @Override
    public Machine machine() {
        if (machine == null && world != null && !world.isRemote) {
            machine = li.cil.oc.api.Machine.create(this);
            if (savedMachine != null) {
                machine.load(savedMachine);
                savedMachine = null;
            }
        }
        return machine;
    }

    @Override public Node node() { Machine host = machine(); return host == null ? null : host.node(); }
    @Override public void onMachineConnect(Node node) {}
    @Override public void onMachineDisconnect(Node node) {}

    @Override
    public Iterable<ItemStack> internalComponents() {
        return internalComponents(false);
    }

    private boolean dual() { return tier() == 4 && supports(2, inventory.getStackInSlot(2)); }

    int installedKib() {
        int amount = 0;
        for (int slot : new int[]{3, 4, 17, 18}) {
            ItemStack stack = inventory.getStackInSlot(slot);
            DriverItem driver = Driver.driverFor(stack);
            if (driver instanceof Memory) amount += (int) ((Memory) driver).amount(stack);
        }
        return socket370()?Math.min(12288,amount):Math.max(0,amount);
    }

    private int sharedKib() { return installedKib() / 8; }

    private Iterable<ItemStack> internalComponents(boolean forWorker) {
        List<ItemStack> result = new ArrayList<>();
        boolean dual = dual();
        for (int i = 1; i < SLOTS.length; i++) {
            if (i == 1 && forWorker || i == 2 && !forWorker || i == BIOS_A && forWorker
                    || i == BIOS_B && !forWorker || dual && Slot.Memory.equals(SLOTS[i])) continue;
            ItemStack stack = inventory.getStackInSlot(i);
            if (supports(i, stack)) result.add(stack);
        }
        if (dual) {
            int heap = (installedKib() - sharedKib()) / 2;
            if (heap > 0) {
                ItemStack memory = new ItemStack(IndustrialOC.VM_MEMORY);
                NBTTagCompound tag = new NBTTagCompound();
                tag.setInteger("Kib", heap);
                memory.setTagCompound(tag);
                result.add(memory);
            }
        }
        return result;
    }

    int vmIndex(Context context) { return context == machine ? 0 : context == worker.vm ? 1 : -1; }

    @Override
    public int componentSlot(String address) {
        for (int i = 1; i < devices.length; i++) {
            if (devices[i] != null && address.equals(devices[i].node().address())) return i;
        }
        return -1;
    }

    @Override
    void updateHardware() {
        if (clockedPower() && !biosSetup && (opticalBoot || controller || wasm.active() || machine != null && machine.isRunning())
                && !inventory.getStackInSlot(1).isEmpty() && (!stableRails() || !drawRF(boardDemand()))) {
            powerFault();
            biosMessage = "Regulator power fault. Clear CMOS.";
            markDirty();
            return;
        }
        if (opticalBoot) { updateCD(); console.update(); return; }
        if (postTicks > 0) {
            console.update();
            if (--postTicks == 0) {
                String status = startSelected();
                if (!tuning.failed && !running() && !biosSetup) { setup(); biosMessage = status; }
            }
            return;
        }
        if (controller) {
            console.update();
            int oldPC = controllerState.pc, oldValue = controllerState.value;
            try {
                if (!assemblyInstalled() || BootAssembly.run(AssemblyEeprom.image(inventory.getStackInSlot(BIOS_A)),
                        threads(), controllerState, pins) != BootAssembly.YIELD) stopController();
                else if (oldPC != controllerState.pc || oldValue != controllerState.value) markDirty();
            } catch (IllegalArgumentException e) { stopController(); setup(); biosMessage = e.getMessage(); }
            return;
        }
        if (biosSetup) { console.update(); return; }
        if (wasm.selected()) {
            if (!wasm.active()){relayInternet.clear();return;}
            if (wasm.smp() && !wasm.diskBoot() && wasm.active() && !dual()) { wasm.power(); markDirty(); }
            wasm.hardware=this;
            if(!wasm.bindDrive(logicalDrive(bootDrive),bootEntry)) {
                setup(); biosMessage="Boot drive changed. Select a bootable entry."; return;
            }
            if (wasm.diskBoot() && world.getTotalWorldTime()%20==0) wasm.floppy=floppy.refresh(this);
            if (wasm.tick()) markDirty();
            if(wasm.takeDiskBootRequest()){setup();bootAction(BiosSetup.Field.DISK);markDirty();}
            console.update();
            return;
        }
        if (rebuilding) connectDevices();
        if (console.node() != null) console.detach();
        machine.update();
        boolean active = machine.isRunning();
        if (worker.vm != null) {
            if (!active && worker.vm.isRunning()) worker.vm.stop();
            if (active && !primaryWasRunning && !worker.vm.isRunning()) {
                selectInternalBootDrive(1, worker.vm);
                worker.vm.start();
            }
            worker.vm.update();
        }
        primaryWasRunning = active;
        for (ManagedEnvironment device : devices) if (device != null && device.canUpdate()) device.update();
    }

    @Override
    void disconnectHardware() {
        if (opticalBoot) { leaveCD(); biosSetup = true; }
        console.detach();
        wasm.detach();
        if (machine != null) {
            savedMachine = new NBTTagCompound();
            machine.save(savedMachine);
            clearDevices();
            machine.node().remove();
            machine = null;
        }
        worker.detach();
        if (sharedRam != null) {
            savedMailbox = sharedRam.saveMailbox();
            savedRam = sharedRam.save();
            sharedRam.node().remove();
            sharedRam = null;
        }
        rebuilding = true;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        wasm.save(tag);
        tag.setInteger("BiosTextScale",biosScale);
        tag.setInteger("PixelTextScale",pixelTextScale);
        tag.setInteger("ConsoleTextScale",consoleScale);
        NBTTagCompound nvram = new NBTTagCompound();
        nvram.setInteger("Drive", bootDrive); nvram.setInteger("Entry", bootEntry);
        tuning.save(nvram);nvram.setInteger("S2FSB",s2Fsb);nvram.setInteger("S2RatioTenths",s2Ratio);nvram.setInteger("FSB",fsb);nvram.setInteger("RatioTenths",ratio);
        nvram.setInteger("ClockHalfSteps",clockHalfSteps);
        tag.setTag("IndustrialCMOS", nvram); tag.setInteger("BiosPOST", postTicks);
        tag.setBoolean("BiosSetup", biosSetup || opticalBoot); tag.setBoolean("RomController", controller);
        tag.setInteger("RomPC", controllerState.pc); tag.setInteger("RomValue", controllerState.value);
        tag.setByteArray("RomOutputs", outputs.clone());
        for (int i = 1; i < SLOTS.length; i++) saveDevice(i);
        tag.setTag("Hardware", inventory.serializeNBT());
        saveMachines(tag);
        return tag;
    }

    void saveMachines(NBTTagCompound tag) {
        if (machine != null) {
            NBTTagCompound state = new NBTTagCompound();
            machine.save(state);
            tag.setTag("Machine", state);
        } else if (savedMachine != null) tag.setTag("Machine", savedMachine);
        saveCopiedBios();
        if (copiedBiosState != null) tag.setTag("CopiedBios", copiedBiosState);
        tag.setTag("SharedMailbox", sharedRam == null ? savedMailbox.copy() : sharedRam.saveMailbox());
        tag.setByteArray("SharedRam", sharedRam == null ? savedRam : sharedRam.save());
        NBTTagCompound workerState = worker.snapshot();
        if (workerState != null) tag.setTag("Worker", workerState);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        wasm.load(tag);
        biosScale=tag.hasKey("BiosTextScale")?Math.max(1,Math.min(4,tag.getInteger("BiosTextScale"))):3;
        pixelTextScale=tag.hasKey("PixelTextScale")?Math.max(-1,Math.min(4,tag.getInteger("PixelTextScale"))):2;
        consoleScale=tag.hasKey("ConsoleTextScale")?Math.max(1,Math.min(4,tag.getInteger("ConsoleTextScale"))):3;
        NBTTagCompound nvram = tag.getCompoundTag("IndustrialCMOS");
        postTicks = Math.max(0, Math.min(20, tag.getInteger("BiosPOST")));
        tuning.load(nvram);s2Fsb=nvram.hasKey("S2FSB")?Math.max(1,nvram.getInteger("S2FSB")):133;s2Ratio=ClockTuning.ratioTenths(nvram,"S2Ratio",20);fsb=nvram.hasKey("FSB")?Math.max(1,nvram.getInteger("FSB")):66;ratio=ClockTuning.ratioTenths(nvram,"Ratio",45);
        clockHalfSteps=nvram.hasKey("ClockHalfSteps")?Math.max(1,Math.min(4,nvram.getInteger("ClockHalfSteps"))):2;
        bootDrive = Math.floorMod(nvram.getInteger("Drive"), BOOT_SLOTS.length);
        bootEntry = Math.floorMod(nvram.getInteger("Entry"), 4);
        biosSetup = tag.getBoolean("BiosSetup"); controller = tag.getBoolean("RomController");
        controllerState.pc = tag.getInteger("RomPC"); controllerState.value = tag.getInteger("RomValue");
        byte[] storedOutputs = tag.getByteArray("RomOutputs");
        if (controller && storedOutputs.length == 6) System.arraycopy(storedOutputs, 0, outputs, 0, 6);
        if (tag.hasKey("Hardware", 10)) {
            NBTTagCompound hardware = tag.getCompoundTag("Hardware").copy();
            hardware.setInteger("Size", SLOTS.length);
            inventory.deserializeNBT(hardware);
            // Older saves predate disk IDs. Pair the checkpoint with its co-saved slot.
            if(wasm.diskBoot() && !tag.hasUniqueId("CheckpointDrive"))
                wasm.bindDrive(logicalDrive(bootDrive),bootEntry);
        }
        loadMachines(tag);
    }

    void loadMachines(NBTTagCompound tag) {
        savedMachine = tag.hasKey("Machine", 10) ? tag.getCompoundTag("Machine") : null;
        copiedBiosState = tag.hasKey("CopiedBios", 10) ? tag.getCompoundTag("CopiedBios") : null;
        savedMailbox = tag.getCompoundTag("SharedMailbox").copy();
        savedRam = tag.getByteArray("SharedRam");
        worker.saved = tag.hasKey("Worker", 10) ? tag.getCompoundTag("Worker") : null;
        rebuilding = true;
    }

    private final class Worker implements MachineHost {
        private Machine vm;
        private NBTTagCompound saved;

        @Override
        public Machine machine() {
            if (vm == null) {
                vm = li.cil.oc.api.Machine.create(this);
                if (saved != null) {
                    vm.load(saved);
                    saved = null;
                }
            }
            return vm;
        }

        NBTTagCompound snapshot() {
            if (vm == null) return saved;
            NBTTagCompound data = new NBTTagCompound();
            vm.save(data);
            return data;
        }

        void detach() {
            if (vm != null) {
                saved = snapshot();
                vm.node().remove();
                vm = null;
            }
        }

        @Override public Iterable<ItemStack> internalComponents() { return IndustrialCase.this.internalComponents(true); }
        @Override public int componentSlot(String address) { return IndustrialCase.this.componentSlot(address); }
        @Override public void onMachineConnect(Node node) {}
        @Override public void onMachineDisconnect(Node node) {}
        @Override public World world() { return IndustrialCase.this.world(); }
        @Override public double xPosition() { return IndustrialCase.this.xPosition(); }
        @Override public double yPosition() { return IndustrialCase.this.yPosition(); }
        @Override public double zPosition() { return IndustrialCase.this.zPosition(); }
        @Override public void markChanged() { IndustrialCase.this.markChanged(); }
    }
}


