package dev.industrialoc;
import li.cil.oc.api.network.Node;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
final class RackFloppy {
    final FloppyVolume volume=new FloppyVolume();
    Node media(RackBlade blade){
        for(BlockPos p:FireWire.devices(blade)){
            TileEntity tile=blade.rack.getWorld().getTileEntity(p);
            if(tile instanceof OcFloppyTray){
                scala.Option<Node> medium=((OcFloppyTray)tile).filesystemNode();
                if(medium.isDefined())return medium.get();
            }
        }
        return null;
    }
    byte[] refresh(RackBlade b){return volume.snapshot(media(b));}
    int commit(RackBlade b,int cmd,byte[] data){
        Node expected=volume.identity(),now=media(b);
        if(cmd==1 && now!=null && now==expected && volume.writable())try{
            FloppyVolume.writeFile(((li.cil.oc.server.component.FileSystem)now.host()).fileSystem(),data);
        }catch(Exception e){return -2;}
        else if(cmd!=6)return -1;
        volume.invalidate();b.vm.floppy=refresh(b);return 1;
    }
}
