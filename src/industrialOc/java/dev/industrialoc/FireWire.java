package dev.industrialoc;

import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.world.World;

final class FireWire {
    static final int FIRST=16, SECOND=17;
    static final String KEY="OpenAssemblyPeripheralPort";
    private static boolean controlDevice(Block b) {
        return b instanceof RedstoneIO || b instanceof PanelIO || b instanceof PanelIO.Wing || b instanceof GaugeDisplay;
    }
    static boolean device(Block b){return controlDevice(b)||b==IndustrialOC.ADAPTER||b==IndustrialOC.CDROM||b==IndustrialOC.CASE||b==IndustrialOC.STACK||b==IndustrialOC.SPEAKER||b==IndustrialOC.FLOPPY;}
    static boolean valid(World w,PatchLinks.End e){
        if(!w.isBlockLoaded(e.pos))return false;
        if(e.bay>=0)return e.blade(w)!=null&&!e.blade(w).isSwitch();
        Block block=w.getBlockState(e.pos).getBlock();
        return controlDevice(block)?e.port==FIRST||e.port==SECOND:device(block);
    }

    static PatchLinks.End controlPort(IBlockState state, BlockPos pos, EnumFacing side, Vec3d hit) {
        Block block = state.getBlock();
        boolean flat = block instanceof PanelIO panel && !panel.console
                || block instanceof PanelIO.Wing wing && !wing.console;
        boolean console = block instanceof PanelIO panel && panel.console
                || block instanceof PanelIO.Wing wing && wing.console;
        EnumFacing front = block instanceof PanelIO.Wing wing ? wing.front(state)
                : block instanceof RedstoneIO ? EnumFacing.NORTH : state.getValue(FacingHardwareBlock.FACING);
        EnumFacing face = flat ? front : front.getOpposite();
        if (side != face) return null;
        double dx = hit.x - pos.getX() - .5, dz = hit.z - pos.getZ() - .5;
        double u = .5 + dx * face.getFrontOffsetZ() - dz * face.getFrontOffsetX();
        int port = u < .5 ? FIRST : SECOND;
        double center = port == FIRST ? .35 : .65;
        double height = flat ? .05 : console ? .375 : .50;
        double tolerance = flat ? .047 : .078;
        if (block instanceof GaugeDisplay) {
            GaugeDisplay.Sockets sockets = GaugeDisplay.sockets(state);
            if (!sockets.first && !sockets.second) return null;
            if (!sockets.second) port = FIRST;
            if (!sockets.first) port = SECOND;
            center = sockets.offset(port == FIRST);
            height = sockets.height();
            if (sockets.high) tolerance = .065;
        }
        if (Math.abs(u - center) > .085 || Math.abs(hit.y - pos.getY() - height) > tolerance) return null;
        double depth = flat ? -.303 : .51;
        return new PatchLinks.End(pos, -3, port, new UUID(0,0), new Vec3d(pos).addVector(
                .5 + face.getFrontOffsetX() * depth + face.getFrontOffsetZ() * (center - .5), height,
                .5 + face.getFrontOffsetZ() * depth - face.getFrontOffsetX() * (center - .5)));
    }

    static boolean click(World w,BlockPos pos,EnumFacing side,Vec3d hit,EntityPlayer player){
        IBlockState s=w.getBlockState(pos);
        boolean rack=s.getBlock()==IndustrialOC.RACK;
        if(!rack&&!device(s.getBlock()))return false;
        PatchLinks.End end;
        if (controlDevice(s.getBlock())) {
            end = controlPort(s.getBlock().getActualState(s, w, pos), pos, side, hit);
            if (end == null) return false;
        } else {
            EnumFacing rear=s.getPropertyKeys().contains(FacingHardwareBlock.FACING)?s.getValue(FacingHardwareBlock.FACING).getOpposite():EnumFacing.SOUTH;
            boolean adapter=s.getBlock()==IndustrialOC.ADAPTER;
            if(adapter)rear=rear.getOpposite();
            if(side!=rear)return false;
            double dx=hit.x-pos.getX()-.5,dz=hit.z-pos.getZ()-.5,y=hit.y-pos.getY();
            double u=.5+dx*rear.getFrontOffsetZ()-dz*rear.getFrontOffsetX();
            int port=u<.30?FIRST:SECOND;
            double center=port==FIRST?.23:.37;
            boolean drive=s.getBlock() instanceof DriveBlock;
            boolean upper=s.getBlock()==IndustrialOC.STACK && y>=.25;
            double level=drive?(upper?.375:.125):.5;
            boolean floppy=s.getBlock()==IndustrialOC.FLOPPY || (s.getBlock()==IndustrialOC.STACK && upper!=s.getValue(DriveBlock.HIGH));
            double width=floppy?.75:.875;
            if(adapter){
                port=u<.5?FIRST:SECOND;
                center=port==FIRST?.43:.57;
            }
            if(drive){
                port=(u<.5+width*(.30-.5)?FIRST:SECOND)+(upper?2:0);
                center=.5+width*((port%2==0?.23:.37)-.5);
            }
            if(Math.abs(u-center)>.065||(!rack&&Math.abs(y-level)>.09))return false;
            if(rack){
                boolean top=s.getValue(ServerRack.TOP);
                RackTile r=(RackTile)w.getTileEntity(top?pos.down():pos);
                RackBlade b=r==null?null:r.at(ServerRack.hitUnit(top,(float)y));
                if(b==null||b.isSwitch())return false;
                end=r.port(b,port);
            }else{
                double depth=adapter?.135:drive?width/2+.005:.515;
                end=new PatchLinks.End(pos,-3,port,new UUID(0,0),new Vec3d(pos).addVector(
                    .5+rear.getFrontOffsetX()*depth+rear.getFrontOffsetZ()*(center-.5),level,
                    .5+rear.getFrontOffsetZ()*depth-rear.getFrontOffsetX()*(center-.5)));
            }
        }
        boolean cable=player.getHeldItemMainhand().getItem()==ServerRack.PERIPHERAL;
        if(w.isRemote)return cable;
        if(!w.isBlockModifiable(player,pos))return false;
        PatchLinks data=PatchLinks.get(w);PatchLinks.Link old=data.occupied(end);
        if(old!=null && (cable||player.getHeldItemMainhand().isEmpty())){
            if(w.isBlockModifiable(player,old.a.pos)&&w.isBlockModifiable(player,old.b.pos)){
                data.remove(w,old);ServerRack.give(player,new ItemStack(ServerRack.PERIPHERAL));player.getEntityData().removeTag(KEY);
            }
            return true;
        }
        if(!cable)return false;
        NBTTagCompound state=player.getEntityData();
        if(!state.hasKey(KEY)||state.getInteger(KEY+"Dim")!=w.provider.getDimension()){
            state.setTag(KEY,end.save());state.setInteger(KEY+"Dim",w.provider.getDimension());ServerRack.say(player,"First peripheral port selected");return true;
        }
        PatchLinks.End first=new PatchLinks.End(state.getCompoundTag(KEY));state.removeTag(KEY);
        if(!valid(w,first)||!w.isBlockModifiable(player,first.pos)||data.occupied(first)!=null||
            sameDevice(first,end,w.getBlockState(pos).getBlock()==IndustrialOC.STACK)||sameGauge(w,first,end)
            ||first.point.distanceTo(end.point)>16){
            ServerRack.say(player,"Peripheral connection cancelled");return true;
        }
        PatchLinks.Link wire=new PatchLinks.Link(first,end);data.wires.add(wire);data.markDirty();wire.sync(w);
        player.getHeldItemMainhand().shrink(1);return true;
    }
    static boolean sameDevice(PatchLinks.End a,PatchLinks.End b,boolean stack){
        return a.pos.equals(b.pos) && a.bay==b.bay && (!stack || a.port/2==b.port/2);
    }
    private static boolean sameGauge(World world, PatchLinks.End a, PatchLinks.End b) {
        return world.getTileEntity(a.pos) instanceof GaugeDisplay.Port first
                && world.getTileEntity(b.pos) instanceof GaugeDisplay.Port second
                && first.group().anchor().equals(second.group().anchor());
    }
    static List<BlockPos> devices(RackBlade host){
        return walk(host.rack.getWorld(),host.rack.port(host,FIRST),host.rack.port(host,SECOND));
    }
    static List<BlockPos> devices(World w,BlockPos host){return walk(w,new PatchLinks.End(host,-3,FIRST,new UUID(0,0),new Vec3d(host)),new PatchLinks.End(host,-3,SECOND,new UUID(0,0),new Vec3d(host)));}
    private static List<BlockPos> walk(World w,PatchLinks.End a,PatchLinks.End b){PatchLinks links=PatchLinks.get(w);
        Set<BlockPos> seen=new LinkedHashSet<>();ArrayDeque<PatchLinks.End> queue=new ArrayDeque<>();
        Set<BlockPos> expandedGauges=new HashSet<>();
        queue.add(a);queue.add(b);
        while(!queue.isEmpty()){
            PatchLinks.End e=queue.remove();PatchLinks.Link wire=links.occupied(e);if(wire==null)continue;
            PatchLinks.End next=wire.a.same(e)?wire.b:wire.a;
            if(next.bay!=-3||!valid(w,next)||next.pos.equals(a.pos)||w.getBlockState(next.pos).getBlock()==IndustrialOC.CASE||!seen.add(next.pos))continue;
            if (w.getTileEntity(next.pos) instanceof GaugeDisplay.Port gauge) {
                GaugeDisplay.Group group = gauge.group();
                if (!expandedGauges.add(group.anchor())) continue;
                for (int x = 0; x < group.width(); x++) {
                    for (int y = 0; y < group.height(); y++) {
                        BlockPos member = group.anchor().offset(group.right(), x).up(y);
                        enqueuePorts(queue, next, member, SECOND);
                    }
                }
            } else {
                enqueuePorts(queue, next, next.pos, w.getBlockState(next.pos).getBlock()==IndustrialOC.STACK?19:SECOND);
            }
        }
        return new ArrayList<>(seen);
    }
    private static void enqueuePorts(ArrayDeque<PatchLinks.End> queue, PatchLinks.End incoming, BlockPos pos, int last) {
        for (int port = FIRST; port <= last; port++) {
            if (pos.equals(incoming.pos) && port == incoming.port) continue;
            queue.add(new PatchLinks.End(pos, incoming.bay, port, incoming.id, incoming.point));
        }
    }
    static void broken(World w,BlockPos pos){
        if(w.isRemote)return;PatchLinks data=PatchLinks.get(w);
        for(PatchLinks.Link wire:new ArrayList<>(data.wires))if(wire.a.port>=FIRST&&(wire.a.pos.equals(pos)||wire.b.pos.equals(pos))){
            data.remove(w,wire);InventoryHelper.spawnItemStack(w,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,new ItemStack(ServerRack.PERIPHERAL));
        }
    }
}
