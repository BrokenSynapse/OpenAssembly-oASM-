package dev.industrialoc;

import java.util.EnumSet;
import li.cil.oc.api.component.RackBusConnectable;
import li.cil.oc.api.component.RackMountable;
import li.cil.oc.api.driver.item.Slot;
import li.cil.oc.api.internal.Rack;
import li.cil.oc.api.network.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

final class IndustrialRackServer implements RackMountable {
    static final class BoardDriver extends HardwareDrivers.PartDriver {
        BoardDriver() { super(IndustrialOC.BOARD, Slot.RackMountable); }

        @Override public ManagedEnvironment createEnvironment(ItemStack stack, EnvironmentHost host) {
            if (!(host instanceof Rack)) return null;
            Rack rack = (Rack) host;
            for (int i = 0; i < rack.getSizeInventory(); i++)
                if (rack.getStackInSlot(i) == stack) return new IndustrialRackServer(rack, i, stack);
            return null;
        }
    }

    final IndustrialCase computer = new IndustrialCase();
    private final Rack rack;
    private final int slot;
    private int status = -1;

    IndustrialRackServer(Rack rack, int slot, ItemStack board) {
        this.rack = rack;
        this.slot = slot;
        computer.setWorld(rack.world());
        computer.setPos(((TileEntity) rack).getPos());
        computer.inventory().setStackInSlot(0, board);
    }

    boolean accessible(EntityPlayer player) {
        return rack.isUsableByPlayer(player) && rack.getMountable(slot) == this;
    }

    @Override public boolean onActivate(EntityPlayer player, net.minecraft.util.EnumHand hand, ItemStack held, float x, float y) {
        if (!rack.world().isRemote && accessible(player)) {
            BlockPos pos = computer.getPos();
            player.openGui(IndustrialOC.instance, slot + 1, rack.world(), pos.getX(), pos.getY(), pos.getZ());
        }
        return true;
    }

    @Override public Node node() { return computer.node(); }
    @Override public boolean canUpdate() { return true; }
    @Override public void update() {
        if (rack.world().isRemote || node().network() == null) return;
        computer.updateHardware();
        int now = computer.statusBits();
        if (now != status) {
            status = now;
            rack.markChanged(slot);
        }
    }
    @Override public void load(NBTTagCompound tag) { computer.loadMachines(tag); }
    @Override public void save(NBTTagCompound tag) {
        computer.populateBoard();
        computer.saveMachines(tag);
    }
    @Override public void onConnect(Node node) {}
    @Override public void onDisconnect(Node node) {}
    @Override public void onMessage(Message message) {}
    @Override public int getConnectableCount() { return computer.rackPorts().size(); }
    @Override public RackBusConnectable getConnectableAt(int index) { return computer.rackPorts().get(index); }
    @Override public EnumSet<State> getCurrentState() {
        return EnumSet.of(computer.running() ? State.IsWorking : State.CanWork);
    }
    @Override public NBTTagCompound getData() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("isRunning", computer.running());
        return tag;
    }
}
