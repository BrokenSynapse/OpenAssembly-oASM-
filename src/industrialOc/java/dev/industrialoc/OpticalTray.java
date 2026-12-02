package dev.industrialoc;

import li.cil.oc.api.Network;
import li.cil.oc.api.network.Visibility;
import li.cil.oc.api.prefab.TileEntityEnvironment;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** The physical tray owns the disc, including its label and external image ID. */
public final class OpticalTray extends TileEntityEnvironment implements RecordDeck.Port,net.minecraft.util.ITickable {
    private final RecordDeck audio=new RecordDeck();
    public RecordDeck deck(){return audio;}
    public void setDoorOpen(boolean value){trayOpen=value;markDirty();}
    public boolean doorOpen(){return trayOpen;}
    public void update(){audio.tick(this);}
    @Override public void onChunkUnload(){if(world!=null && !world.isRemote)AudioWire.silence(this,audio);super.onChunkUnload();}
    @Override public void invalidate(){if(world!=null && !world.isRemote)AudioWire.silence(this,audio);super.invalidate();}
    @Override public net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket(){return new net.minecraft.network.play.server.SPacketUpdateTileEntity(pos,0,audio.save());}
    @Override public void onDataPacket(net.minecraft.network.NetworkManager manager,net.minecraft.network.play.server.SPacketUpdateTileEntity pkt){audio.load(pkt.getNbtCompound());}
    public ItemStack medium() { return disc; }
    public void medium(ItemStack stack) { audio.reset();disc=stack; trayOpen=false; audio.sync(this); }
    boolean trayOpen;
    ItemStack disc = ItemStack.EMPTY;
    public OpticalTray() {
        node = Network.newNode(this, Visibility.Network).withComponent("cdrom").create();
    }
    @li.cil.oc.api.machine.Callback(doc="function():number,number,number -- Logical free bytes, remaining recordable bytes, total bytes.")
    public Object[] space(li.cil.oc.api.machine.Context context, li.cil.oc.api.machine.Arguments args) {
        try {
            MDisc state=MDisc.inspect(disc);
            return new Object[]{state.logicalFree(),state.recordable(),state.capacity};
        } catch (java.io.IOException error) { return new Object[]{null,error.getMessage()}; }
    }
    @Override public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);audio.load(tag.getCompoundTag("Audio"));
        trayOpen=tag.getBoolean("TrayOpen");
        disc = new ItemStack(tag.getCompoundTag("Disc"));
    }
    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);tag.setTag("Audio",audio.save());
        tag.setBoolean("TrayOpen",trayOpen);
        tag.setTag("Disc", disc.writeToNBT(new NBTTagCompound()));
        return tag;
    }
}
