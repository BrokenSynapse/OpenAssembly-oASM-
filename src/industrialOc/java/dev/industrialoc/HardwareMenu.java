package dev.industrialoc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;
import net.minecraftforge.items.SlotItemHandler;

final class HardwareMenu extends Container {
    private final PoweredHardware hardware;
    private IndustrialRackServer mounted;
    private int status = -1;
    private static final int[][] CASE_SLOTS = {
            {7,34}, {100,7}, {100,25}, {124,7}, {124,25}, {76,7}, {76,25}, {76,43}, {76,61}, {100,25},
            {148,7}, {148,25}, {26,34}, {-30,-30}, {-30,-30}, {100,43}, {100,61}, {124,43}, {124,61}, {148,43}, {148,61}};

    HardwareMenu(EntityPlayer player, PoweredHardware hardware) {
        this.hardware = hardware;
        if (computer()) ((IndustrialCase) hardware).recoverLegacyParts(player);
        for (int i = 0; i < hardware.inventory().getSlots(); i++) {
            final int slot = i;
            addSlotToContainer(new SlotItemHandler(hardware.inventory(), slot, x(slot), y(slot)) {
                @Override public int getItemStackLimit(ItemStack stack) { return 1; }
                @Override public boolean isEnabled() { return enabled(slot); }
                @Override public boolean isItemValid(ItemStack stack) { return !(mounted != null && slot == 0) && hardware.accepts(slot, stack); }
                @Override public boolean canTakeStack(EntityPlayer player) {
                    if (mounted != null && slot == 0) return false;
                    return !(hardware instanceof IndustrialCase) || status == 0 || status == -1 && !((IndustrialCase) hardware).running();
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlotToContainer(new Slot(player.inventory, column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int i = 0; i < 9; i++) addSlotToContainer(new Slot(player.inventory, i, 8 + i * 18, 142));
    }

    boolean computer() { return hardware instanceof IndustrialCase; }
    boolean enabled(int slot) { return !computer() || ((IndustrialCase) hardware).enabled(slot); }
    int tier() { return computer() ? ((IndustrialCase) hardware).tier() : 0; }
    int slots() { return hardware.inventory().getSlots(); }
    int status() { return status; }
    int x(int slot) { return computer() ? CASE_SLOTS[slot][0] : 16 + slot % 8 * 18; }
    int y(int slot) { return computer() ? CASE_SLOTS[slot][1] : 34 + slot / 8 * 18; }

    @Override
    public boolean enchantItem(EntityPlayer player, int button) {
        if (!computer() || !canInteractWith(player)) return false;
        if(button==1){
            IndustrialCase computer=(IndustrialCase)hardware;
            if(!computer.machine().canInteract(player.getName()))return false;
            computer.resetSetup();
            player.sendStatusMessage(new TextComponentString("CMOS cleared. BIOS defaults restored."),true);
            return true;
        }
        if(button!=0)return false;
        player.sendStatusMessage(new TextComponentString(((IndustrialCase) hardware).toggle()), true);
        return true;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        int now = computer() ? ((IndustrialCase) hardware).statusBits() : 0;
        if (now != status) {
            status = now;
            for (IContainerListener listener : listeners) listener.sendWindowProperty(this, 0, status);
        }
    }

    @Override public void updateProgressBar(int id, int value) { if (id == 0) status = value; }
    @Override public ItemStack transferStackInSlot(EntityPlayer player, int index) { return ItemStack.EMPTY; }

    @Override public boolean canInteractWith(EntityPlayer player) {
        if (mounted != null) return mounted.accessible(player);
        BlockPos pos = hardware.getPos();
        return player.world.isBlockLoaded(pos) && player.world.getTileEntity(pos) == hardware
                && player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
    }

    static final class Handler implements IGuiHandler {
        @Override
        public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
            if(id>=200 && id<200+ServerRack.CAPACITY){
                BlockPos panel=new BlockPos(x,y,z);
                if(world.getBlockState(panel).getBlock()!=IndustrialOC.MONITOR)return null;
                RackTile rack=RackTile.linked(world,panel);
                RackBlade blade=rack==null?null:rack.at(id-200);
                return blade==null||blade.isSwitch()?null:new RackMenu(player,blade,panel);
            }
            if(id>=100 && id<100+ServerRack.CAPACITY){
                net.minecraft.tileentity.TileEntity rack=world.getTileEntity(new BlockPos(x,y,z));
                if(!(rack instanceof RackTile))return null;
                RackBlade b=((RackTile)rack).at(id-100);
                return b==null||b.isSwitch()?null:new RackMenu(player,b);
            }

            TileEntity tile = world.getTileEntity(new BlockPos(x, y, z));
            if(id==22 && tile instanceof PairedDrive)return new DiscMenu(player,tile,((PairedDrive)tile).floppy);
            if (id == DiscMenu.GUI && tile instanceof DiscMenu.Tray) return new DiscMenu(player,tile);
            if (id == MonitorMenu.GUI && tile instanceof IndustrialMonitor) return new MonitorMenu((IndustrialMonitor) tile, player);
            if (id >= 1 && id <= 4 && tile instanceof li.cil.oc.api.internal.Rack) {
                li.cil.oc.api.internal.Rack rack = (li.cil.oc.api.internal.Rack) tile;
                int slot = id - 1;
                li.cil.oc.api.component.RackMountable part = rack.getMountable(slot);
                IndustrialRackServer server;
                if (part instanceof IndustrialRackServer) server = (IndustrialRackServer) part;
                else if (world.isRemote) server = new IndustrialRackServer(rack, slot, new ItemStack(IndustrialOC.BOARD));
                else return null;
                HardwareMenu menu = new HardwareMenu(player, server.computer);
                menu.mounted = server;
                return menu;
            }
            return id == 0 && tile instanceof PoweredHardware ? new HardwareMenu(player, (PoweredHardware) tile) : null;
        }

        @Override
        public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
            Object menu = getServerGuiElement(id, player, world, x, y, z);
            if(menu instanceof RackMenu)return new RackScreen((RackMenu)menu);
            if (menu instanceof DiscMenu) return new DiscScreen((DiscMenu)menu);
            if (menu instanceof MonitorMenu) return new MonitorDiagnostics((MonitorMenu) menu);
            return menu instanceof HardwareMenu ? new HardwareScreen((HardwareMenu) menu) : null;
        }
    }
}
