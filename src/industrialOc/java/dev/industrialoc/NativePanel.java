package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;

public final class NativePanel extends TileEntity implements ITickable,RackVideo.Receiver {
    final RackVideo signal=new RackVideo();
    public RackVideo video(){return signal;}
    public void update(){if(!world.isRemote)signal.tick(this);}
    public NBTTagCompound getUpdateTag(){NBTTagCompound n=super.getUpdateTag();n.setTag("Video",signal.pixels.packet());return n;}
    public void handleUpdateTag(NBTTagCompound n){super.handleUpdateTag(n);signal.pixels.receive(n.getCompoundTag("Video"));}
    public void onDataPacket(NetworkManager m,SPacketUpdateTileEntity p){signal.pixels.receive(p.getNbtCompound());}
}
