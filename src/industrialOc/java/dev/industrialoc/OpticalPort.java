package dev.industrialoc;

import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.item.ItemStack;
import li.cil.oc.api.network.Node;
import net.minecraft.util.EnumFacing;

/** Immutable per-epoch tray view; mutations are revalidated on the server thread. */
final class OpticalPort {
    static final class View extends MediaView {
        static final View EMPTY=new View(null,ItemStack.EMPTY,null,new byte[0]);
        final RecordDeck.Port tray;
        final ItemStack item;
        View(RecordDeck.Port tray,ItemStack item,MDisc usage,byte[] bytes) {
            super(tray!=null,tray!=null && tray.doorOpen(),usage,bytes);this.tray=tray;this.item=item;
        }
    }
    private View cached=View.EMPTY;
    View view(IndustrialCase host) {
        RecordDeck.Port tray=null;
        for(net.minecraft.util.math.BlockPos pos:FireWire.devices(host.getWorld(),host.getPos())) {
            Object tile=host.getWorld().getTileEntity(pos);
            if(tile instanceof RecordDeck.Port){tray=(RecordDeck.Port)tile;break;}
        }
        if(tray==null) for(EnumFacing face:EnumFacing.values()) {
            net.minecraft.tileentity.TileEntity tile=host.getWorld().getTileEntity(host.getPos().offset(face));
            if(tile instanceof OpticalTray){tray=(OpticalTray)tile;break;}
        }
        Node node=host.node();
        if(tray==null && node!=null && node.network()!=null) for(Node n:node.reachableNodes())
            if(n.host() instanceof OpticalTray && (tray==null || n.address().compareTo(((OpticalTray)tray).node().address())<0)) tray=(OpticalTray)n.host();
        if(tray==null) return cached=View.EMPTY;
        if(tray==cached.tray && tray.medium()==cached.item && tray.doorOpen()==cached.open) return cached;
        try { return cached=new View(tray,tray.medium(),tray.medium().isEmpty() || tray.medium().getItem() instanceof net.minecraft.item.ItemRecord?null:MDisc.inspect(tray.medium()),!tray.doorOpen() && MDisc.readable(tray.medium())?InstallationCD.imageBytes(IndustrialOC.media(tray.medium())):new byte[0]); }
        catch(IOException e) {return cached=View.EMPTY;}
    }
    int apply(IndustrialCase host,View previous,int op,byte[] data) {
        View now=view(host);
        if(now.tray==null || now!=previous) return -1;
        if(op==4 || op==5) {
            now.tray.setDoorOpen(op==4);
            ((net.minecraft.tileentity.TileEntity)now.tray).markDirty();
            return 1;
        }
        if(!now.present || now.item.getItem()==IndustrialOC.DEVKIT_CD || now.item.getItem()==IndustrialOC.STITCH_CD) return -1;
        try {
            if(op==3) now.tray.medium(MDisc.stack(now.usage.clear(),""));
            else {
                MDisc next=now.usage.append(data.length);
                Path folder=InstallationCD.mediaFolder().resolve("recordings");
                now.tray.medium(MDisc.stack(next,MDisc.archive(data,folder)));
            }
            ((net.minecraft.tileentity.TileEntity)now.tray).markDirty();
            return 1;
        } catch(IOException e) {return -2;}
    }
}
