package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Chassis VGA receiver, synchronized independently of inventory windows. */
final class RackVideo {
    // Only panels that received input need a second publication opportunity
    // after the normal tile ticks. This map is owned by the server thread.
    private static final Map<World, Set<BlockPos>> INTERACTIVE = new WeakHashMap<>();

    static void requestInputFlush(World world, BlockPos panel) {
        INTERACTIVE.computeIfAbsent(world, key -> new LinkedHashSet<>()).add(VgaCable.origin(world, panel));
    }

    static void flushInput(World world) {
        Set<BlockPos> panels = INTERACTIVE.remove(world);
        if (panels == null) return;
        for (BlockPos pos : panels) {
            if (!world.isBlockLoaded(pos) || !(world.getTileEntity(pos) instanceof Receiver receiver)) continue;
            RackBlade blade = VgaCable.source(world, pos);
            if (blade != null && blade.vm.active() && !blade.bios.open && blade.rack.powered &&
                blade.vm.collectInput()) blade.markChanged();
            receiver.video().tick(world.getTileEntity(pos));
        }
    }

    interface Receiver { RackVideo video(); }
    final PixelDisplay pixels=new PixelDisplay();
    RackVideo(){pixels.rackSignal=true;}
    private NBTTagCompound previous;
    private String previousText;
    static RackVideo at(World world,BlockPos pos){
        TileEntity t=world.getTileEntity(VgaCable.origin(world,pos));
        return t instanceof Receiver?((Receiver)t).video():null;
    }
    void tick(TileEntity panel){
        RackBlade b=VgaCable.source(panel.getWorld(),panel.getPos());
        if(b==null){pixels.publish(panel,null);previous=null;previousText=null;return;}
        NBTTagCompound image=!b.bios.open && b.vm.active()?b.vm.scanout():null;
        String mode=b.bios.open?(b.bios.optical?"Media":"BIOS"):b.vm.active()?"Guest":"Off";
        String text=b.bios.open?String.join("\n",b.bios.lines()):image!=null && image.getInteger("W")>0?"":b.vm.active()?b.vm.displayTerminal():"";
        String key=mode+"\n"+text;
        if(image==previous && key.equals(previousText))return;
        previous=image;previousText=key;
        NBTTagCompound state=new NBTTagCompound();
        if(image!=null)for(String k:image.getKeySet())state.setTag(k,image.getTag(k));
        NBTTagCompound info=state.getCompoundTag("GuiText").copy();
        info.setString("RackMode",mode);
        String[] lines=text.split("\n",-1);
        StringBuilder tail=new StringBuilder();
        for(int i=Math.max(0,lines.length-25);i<lines.length;i++){
            if(tail.length()>0)tail.append('\n');
            tail.append(lines[i],0,Math.min(80,lines[i].length()));
        }
        info.setString("RackRows",tail.toString());state.setTag("GuiText",info);
        pixels.publish(panel,state);
    }
}
