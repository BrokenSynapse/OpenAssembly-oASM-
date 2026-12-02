package dev.industrialoc;

import li.cil.oc.api.Network;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.Component;
import li.cil.oc.api.network.ManagedEnvironment;
import li.cil.oc.api.network.ManagedPeripheral;
import li.cil.oc.api.network.Message;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Visibility;
import net.minecraft.nbt.NBTTagCompound;

public final class RemoteGpu implements ManagedEnvironment, ManagedPeripheral {
    private final ManagedEnvironment card;
    private final Component original;
    private final Component proxy;

    RemoteGpu(ManagedEnvironment card) {
        this.card = card;
        original = (Component) card.node();
        proxy = Network.newNode(this, Visibility.Network).withComponent("gpu", Visibility.Network).create();
    }

    void connectCard() { proxy.connect(original); }
    @Override public Node node() { return proxy; }
    @Override public void onConnect(Node node) {}
    @Override public void onDisconnect(Node node) { if (node == proxy) original.remove(); }
    @Override public void onMessage(Message message) {}
    @Override public boolean canUpdate() { return card.canUpdate(); }
    @Override public void update() { card.update(); }
    @Override public String[] methods() { return original.methods().toArray(new String[0]); }

    @Override
    public Object[] invoke(String method, Context context, Arguments args) throws Exception {
        return original.invoke(method, context, args.toArray());
    }

    @Override
    public void load(NBTTagCompound tag) {
        card.load(tag);
        if (tag.hasKey("IndustrialProxy", 10)) proxy.load(tag.getCompoundTag("IndustrialProxy"));
    }

    @Override
    public void save(NBTTagCompound tag) {
        card.save(tag);
        NBTTagCompound address = new NBTTagCompound();
        proxy.save(address);
        tag.setTag("IndustrialProxy", address);
    }
}
