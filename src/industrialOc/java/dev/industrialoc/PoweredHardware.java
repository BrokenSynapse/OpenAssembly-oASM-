package dev.industrialoc;

import cofh.redstoneflux.api.IEnergyReceiver;
import dev.powertransport.api.WideEnergyPort;
import li.cil.oc.api.Network;
import li.cil.oc.api.network.Connector;
import li.cil.oc.api.network.Environment;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.Message;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.SidedEnvironment;
import li.cil.oc.api.network.Visibility;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.common.Optional;
import net.minecraftforge.items.ItemStackHandler;

import java.math.BigInteger;

@Optional.Interface(iface = "cofh.redstoneflux.api.IEnergyReceiver", modid = "redstoneflux")
abstract class PoweredHardware extends TileEntity implements Environment, SidedEnvironment, EnvironmentHost,
        ITickable, WideEnergyPort, IEnergyReceiver {
    private static final long RF_CAPACITY = 200_000;
    private static final double RF_PER_OC = 10;
    private long rf;
    private Connector power;
    private NBTTagCompound savedPower;
    private boolean joined;
    private final IEnergyStorage forge = new IEnergyStorage() {
        @Override public int receiveEnergy(int amount, boolean simulate) { return (int) receiveLong(null, amount, simulate); }
        @Override public int extractEnergy(int amount, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return (int) rf; }
        @Override public int getMaxEnergyStored() { return (int) RF_CAPACITY; }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    };

    abstract ItemStackHandler inventory();
    abstract boolean accepts(int slot, net.minecraft.item.ItemStack stack);
    abstract void updateHardware();
    void updateClient() {}
    void onNetworkJoined() {}
    abstract void disconnectHardware();

    @Override
    public final void update() {
        if (world.isRemote) { updateClient(); return; }
        if (!joined) {
            Node node = node();
            if (node == null) return;
            Network.joinOrCreateNetwork(this);
            if (node.network() == null) Network.joinNewNetwork(node);
            power = Network.newNode(this, Visibility.None).withConnector(RF_CAPACITY / RF_PER_OC).create();
            if (savedPower != null) {
                power.load(savedPower);
                savedPower = null;
            }
            node.connect(power);
            joined = true;
            onNetworkJoined();
            // Allow adjacent OC tile entities to join before ticking any devices.
            return;
        }
        if (rf > 0) {
            long room = (long) Math.floor(Math.max(0, power.localBufferSize() - power.localBuffer()) * RF_PER_OC);
            long moved = Math.min(room, rf);
            if (moved > 0 && power.tryChangeBuffer(moved / RF_PER_OC)) {
                rf -= moved;
                markDirty();
            }
        }
        updateHardware();
    }

    final boolean hasRF(int demand){return power!=null && power.globalBuffer()*RF_PER_OC+rf>=demand;}
    final boolean drawRF(int cost){return power!=null && power.tryChangeBuffer(-cost / RF_PER_OC);}

    private void leave() {
        disconnectHardware();
        if (power != null) {
            savedPower = new NBTTagCompound();
            power.save(savedPower);
            power.remove();
            power = null;
        }
        joined = false;
    }

    @Override public void invalidate() { if (world != null && !world.isRemote) leave(); super.invalidate(); }
    @Override public void onChunkUnload() { if (world != null && !world.isRemote) leave(); super.onChunkUnload(); }
    @Override public World world() { return world; }
    @Override public double xPosition() { return pos.getX() + 0.5; }
    @Override public double yPosition() { return pos.getY() + 0.5; }
    @Override public double zPosition() { return pos.getZ() + 0.5; }
    @Override public void markChanged() { markDirty(); }
    @Override public Node sidedNode(EnumFacing side) { return node(); }
    @Override public boolean canConnect(EnumFacing side) { return true; }
    @Override public void onConnect(Node node) {}
    @Override public void onDisconnect(Node node) {}
    @Override public void onMessage(Message message) {}

    @Override
    public long receiveLong(EnumFacing face, long amount, boolean simulate) {
        if (world == null || world.isRemote) return 0;
        long accepted = Math.max(0, Math.min(amount, RF_CAPACITY - rf));
        if (!simulate && accepted > 0) {
            rf += accepted;
            markDirty();
        }
        return accepted;
    }

    @Override public long extractLong(EnumFacing face, long amount, boolean simulate) { return 0; }
    @Override public BigInteger receiveWide(EnumFacing face, BigInteger amount, boolean simulate) {
        return BigInteger.valueOf(receiveLong(face, amount.max(BigInteger.ZERO).min(BigInteger.valueOf(RF_CAPACITY)).longValueExact(), simulate));
    }
    @Override public BigInteger extractWide(EnumFacing face, BigInteger amount, boolean simulate) { return BigInteger.ZERO; }
    @Override public boolean canConnectEnergy(EnumFacing side) { return true; }
    @Override public int receiveEnergy(EnumFacing side, int amount, boolean simulate) { return (int) receiveLong(side, amount, simulate); }
    @Override public int getEnergyStored(EnumFacing side) { return (int) rf; }
    @Override public int getMaxEnergyStored(EnumFacing side) { return (int) RF_CAPACITY; }

    @Override public boolean hasCapability(Capability<?> capability, EnumFacing side) {
        return capability == CapabilityEnergy.ENERGY || super.hasCapability(capability, side);
    }
    @Override public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        return capability == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(forge) : super.getCapability(capability, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setLong("BufferedRF", rf);
        if (power != null) {
            NBTTagCompound buffer = new NBTTagCompound();
            power.save(buffer);
            tag.setTag("Power", buffer);
        } else if (savedPower != null) {
            tag.setTag("Power", savedPower);
        }
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        rf = Math.max(0, Math.min(RF_CAPACITY, tag.getLong("BufferedRF")));
        savedPower = tag.hasKey("Power", 10) ? tag.getCompoundTag("Power") : null;
    }
}
