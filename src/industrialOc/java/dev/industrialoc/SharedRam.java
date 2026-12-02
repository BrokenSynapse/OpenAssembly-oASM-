package dev.industrialoc;

import li.cil.oc.api.Network;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.Environment;
import li.cil.oc.api.network.Message;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Visibility;

import java.util.Arrays;

public final class SharedRam implements Environment {
    private final IndustrialCase parent;
    private final Node node;
    private byte[] memory = new byte[0];
    private byte[] job;
    private byte[] result;
    private boolean claimed;
    private int ticket;

    SharedRam(IndustrialCase parent) {
        this.parent = parent;
        node = Network.newNode(this, Visibility.Network).withComponent("shared_ram", Visibility.Neighbors).create();
    }

    void resize(int bytes) {
        if (bytes != memory.length) memory = Arrays.copyOf(memory, bytes);
    }

    net.minecraft.nbt.NBTTagCompound saveMailbox() {
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        if (job != null) tag.setByteArray("Job", job.clone());
        if (result != null) tag.setByteArray("Result", result.clone());
        tag.setBoolean("Claimed", claimed);
        tag.setInteger("Ticket", ticket);
        return tag;
    }
    void loadMailbox(net.minecraft.nbt.NBTTagCompound tag) {
        job = tag.hasKey("Job", 7) ? tag.getByteArray("Job") : null;
        result = tag.hasKey("Result", 7) ? tag.getByteArray("Result") : null;
        claimed = job != null && tag.getBoolean("Claimed");
        ticket = tag.getInteger("Ticket");
    }
    byte[] save() { return memory.clone(); }
    void load(byte[] data) { memory = Arrays.copyOf(data, Math.min(data.length, 2 * 1024 * 1024)); }
    @Override public Node node() { return node; }
    @Override public void onConnect(Node neighbor) {}
    @Override public void onDisconnect(Node neighbor) {}
    @Override public void onMessage(Message message) {}

    private void checkOwner(Context context) {
        if (parent.vmIndex(context) < 0) throw new IllegalArgumentException("This VM does not own the memory pool.");
    }

    @Callback(doc = "function():number -- Size of the shared byte region.")
    public Object[] size(Context context, Arguments args) {
        checkOwner(context);
        return new Object[]{memory.length};
    }

    @Callback(doc = "function(offset:number, length:number):string")
    public Object[] read(Context context, Arguments args) {
        checkOwner(context);
        int offset = args.checkInteger(0), length = args.checkInteger(1);
        checkRange(offset, length);
        return new Object[]{Arrays.copyOfRange(memory, offset, offset + length)};
    }

    @Callback(doc = "function(offset:number, bytes:string):boolean")
    public Object[] write(Context context, Arguments args) {
        checkOwner(context);
        int offset = args.checkInteger(0);
        byte[] data = args.checkByteArray(1);
        checkRange(offset, data.length);
        System.arraycopy(data, 0, memory, offset, data.length);
        parent.markDirty();
        return new Object[]{true};
    }

    private void checkRange(int offset, int length) {
        if (offset < 0 || length < 0 || length > 65536 || offset > memory.length - length) {
            throw new IllegalArgumentException("Shared RAM access out of range.");
        }
    }

    @Callback(doc = "function(payload:string):boolean -- VM A posts one job.")
    public Object[] submit(Context context, Arguments args) {
        if (parent.vmIndex(context) != 0 || memory.length == 0 || job != null || claimed || result != null) return new Object[]{false};
        byte[] data = args.checkByteArray(0);
        checkRange(0, data.length);
        job = data.clone();
        ticket = ticket == Integer.MAX_VALUE ? 1 : ticket + 1;
        return new Object[]{true};
    }

    @Callback(doc = "function():string,number -- VM B claims the next job.")
    public Object[] take(Context context, Arguments args) {
        if (parent.vmIndex(context) != 1 || job == null || claimed) return new Object[]{null};
        claimed = true;
        return new Object[]{job.clone(), ticket};
    }

    @Callback(doc = "function(ticket:number, result:string):boolean -- VM B posts a job result.")
    public Object[] complete(Context context, Arguments args) {
        if (parent.vmIndex(context) != 1 || !claimed || args.checkInteger(0) != ticket) return new Object[]{false};
        byte[] data = args.checkByteArray(1);
        checkRange(0, data.length);
        result = data.clone();
        claimed = false;
        job = null;
        return new Object[]{true};
    }

    @Callback(doc = "function():string -- VM A collects a completed job.")
    public Object[] poll(Context context, Arguments args) {
        if (parent.vmIndex(context) != 0 || result == null) return new Object[]{null};
        byte[] data = result;
        result = null;
        return new Object[]{data};
    }

    @Callback(doc = "function():boolean -- VM A clears the job and any unread result.")
    public Object[] cancel(Context context, Arguments args) {
        if (parent.vmIndex(context) != 0) return new Object[]{false};
        job = null;
        result = null;
        claimed = false;
        return new Object[]{true};
    }
}
