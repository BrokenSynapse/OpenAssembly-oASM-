package dev.industrialoc;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

public final class NativeTray extends TileEntity implements RecordDeck.Port,net.minecraft.util.ITickable {
    private final RecordDeck audio=new RecordDeck();
    public RecordDeck deck(){return audio;}
    public void setDoorOpen(boolean value){open=value;markDirty();}
    public boolean doorOpen(){return open;}
    public void update(){audio.tick(this);}
    @Override public void onChunkUnload(){if(world!=null && !world.isRemote)AudioWire.silence(this,audio);super.onChunkUnload();}
    @Override public void invalidate(){if(world!=null && !world.isRemote)AudioWire.silence(this,audio);super.invalidate();}
    @Override public net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket(){return new net.minecraft.network.play.server.SPacketUpdateTileEntity(pos,0,audio.save());}
    @Override public void onDataPacket(net.minecraft.network.NetworkManager manager,net.minecraft.network.play.server.SPacketUpdateTileEntity pkt){audio.load(pkt.getNbtCompound());}
    public ItemStack medium() { return disc; }
    public void medium(ItemStack stack) { audio.reset();disc=stack; open=false; audio.sync(this); }
    ItemStack disc=ItemStack.EMPTY;
    boolean open;
    @Override public NBTTagCompound writeToNBT(NBTTagCompound n){super.writeToNBT(n);n.setTag("Audio",audio.save());n.setTag("Disc",disc.writeToNBT(new NBTTagCompound()));n.setBoolean("TrayOpen",open);return n;}
    @Override public void readFromNBT(NBTTagCompound n){super.readFromNBT(n);audio.load(n.getCompoundTag("Audio"));disc=new ItemStack(n.getCompoundTag("Disc"));open=n.getBoolean("TrayOpen");}
}
