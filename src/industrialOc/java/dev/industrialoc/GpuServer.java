package dev.industrialoc;

import li.cil.oc.api.Driver;
import li.cil.oc.api.Network;
import li.cil.oc.api.driver.DriverItem;
import li.cil.oc.api.driver.item.Slot;
import li.cil.oc.api.network.Component;
import li.cil.oc.api.network.ManagedEnvironment;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Visibility;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.ItemStackHandler;
import java.util.Locale;

public final class GpuServer extends PoweredHardware {
    static final int SLOTS = 16;
    private Node bus;
    private NBTTagCompound busData;
    private final ManagedEnvironment[] cards = new ManagedEnvironment[SLOTS];
    private final ItemStack[] mounted = new ItemStack[SLOTS];
    private boolean changed = true;
    private final ItemStackHandler inventory = new ItemStackHandler(SLOTS) {
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return accepts(slot, stack); }
        @Override public void setStackInSlot(int slot, ItemStack stack) {
            saveCard(slot);
            super.setStackInSlot(slot, stack);
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!simulate && amount > 0) saveCard(slot);
            return super.extractItem(slot, amount, simulate);
        }
        @Override protected void onContentsChanged(int slot) { changed = true; markDirty(); }
    };

    @Override ItemStackHandler inventory() { return inventory; }

    @Override
    boolean accepts(int slot, ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() instanceof GraphicsCard) return true;
        DriverItem driver = Driver.driverFor(stack);
        li.cil.oc.api.detail.ItemInfo item = li.cil.oc.api.Items.get(stack);
        return driver != null && Slot.Card.equals(driver.slot(stack)) && item != null
                && item.name().toLowerCase(Locale.ROOT).startsWith("graphicscard");
    }

    @Override
    public Node node() {
        if (bus == null && world != null && !world.isRemote) {
            bus = Network.newNode(this, Visibility.None).create();
            if (busData != null) bus.load(busData);
        }
        return bus;
    }

    private void saveCard(int slot) {
        if (cards[slot] != null && mounted[slot] != null && !mounted[slot].isEmpty()) {
            DriverItem driver = Driver.driverFor(mounted[slot]);
            if (driver != null) cards[slot].save(driver.dataTag(mounted[slot]));
        }
    }

    private void clearCard(int slot) {
        if (cards[slot] != null) {
            saveCard(slot);
            cards[slot].node().remove();
        }
        cards[slot] = null;
        mounted[slot] = null;
    }

    @Override
    void updateHardware() {
        if (changed) {
            for (int i = 0; i < SLOTS; i++) {
                ItemStack stack = inventory.getStackInSlot(i);
                if (mounted[i] == stack) continue;
                clearCard(i);
                if (!accepts(i, stack)) continue;
                DriverItem driver = Driver.driverFor(stack);
                ManagedEnvironment card = driver.createEnvironment(stack, this);
                if (card == null || !(card.node() instanceof Component)
                        || !"gpu".equals(((Component) card.node()).name())) continue;
                RemoteGpu proxy = new RemoteGpu(card);
                proxy.load(driver.dataTag(stack));
                cards[i] = proxy;
                node().connect(proxy.node());
                proxy.connectCard();
                mounted[i] = stack;
            }
            changed = false;
        }
        for (ManagedEnvironment card : cards) if (card != null && card.canUpdate()) card.update();
    }

    @Override
    void disconnectHardware() {
        for (int i = 0; i < SLOTS; i++) clearCard(i);
        if (bus != null) {
            busData = new NBTTagCompound();
            bus.save(busData);
            bus.remove();
            bus = null;
        }
        changed = true;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        for (int i = 0; i < SLOTS; i++) saveCard(i);
        tag.setTag("Cards", inventory.serializeNBT());
        if (bus != null) {
            NBTTagCompound data = new NBTTagCompound();
            bus.save(data);
            tag.setTag("Bus", data);
        } else if (busData != null) tag.setTag("Bus", busData);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag.hasKey("Cards", 10)) inventory.deserializeNBT(tag.getCompoundTag("Cards"));
        busData = tag.hasKey("Bus", 10) ? tag.getCompoundTag("Bus") : null;
        changed = true;
    }
}
