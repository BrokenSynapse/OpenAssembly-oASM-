package dev.industrialoc;

import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.world.World;

final class VgaCable {
    interface Panel { BlockPos displayOrigin(); }
    private static final String KEY="OpenAssemblyVgaPort";
    static BlockPos origin(World w,BlockPos p){
        TileEntity t=w.getTileEntity(p);
        return t instanceof Panel?((Panel)t).displayOrigin():p;
    }
    static PatchLinks.Link link(World w,BlockPos p){
        BlockPos panel=origin(w,p);
        if(w.isRemote){
            for(TileEntity t:w.loadedTileEntityList)if(t instanceof RackTile)
                for(PatchLinks.Link l:((RackTile)t).visible)
                    if(l.b.bay==-2 && origin(w,l.b.pos).equals(panel))return l;
        }else for(PatchLinks.Link l:PatchLinks.get(w).wires)
            if(l.b.bay==-2 && w.isBlockLoaded(l.b.pos) && origin(w,l.b.pos).equals(panel) && w.isBlockLoaded(l.a.pos)){
                TileEntity t=w.getTileEntity(l.a.pos);
                if(t instanceof RackTile)return l;
            }
        return null;
    }
    static RackTile connected(World w,BlockPos p){
        PatchLinks.Link l=link(w,p);return l==null?null:(RackTile)w.getTileEntity(l.a.pos);
    }
    static RackBlade source(World w,BlockPos p){
        PatchLinks.Link l=link(w,p);
        if(l==null)return null;
        if(l.a.bay>=0)return l.a.blade(w);
        RackTile rack=(RackTile)w.getTileEntity(l.a.pos);
        for(RackBlade b:rack.blades)if(b!=null&&!b.isSwitch())return b;
        return null;
    }
    static boolean click(World w,BlockPos p,EntityPlayer player,EnumFacing side,float x,float y,float z){
        IBlockState s=w.getBlockState(p);
        if(!player.isSneaking() || side!=s.getValue(FacingHardwareBlock.FACING).getOpposite())return false;
        boolean rack=s.getBlock()==IndustrialOC.RACK;
        if(!rack && !origin(w,p).equals(p))return false;
        double u=side==EnumFacing.NORTH?1-x:side==EnumFacing.SOUTH?x:side==EnumFacing.EAST?1-z:z;
        double center=rack?.60:.5;
        if(player.getHeldItemMainhand().getItem()==ServerRack.PATCH)return false;
        if(!rack && Math.abs(y-.5)>.09 || Math.abs(u-center)>(rack?.0725:.14))return false;
        if(w.isRemote)return true;
        if(!w.isBlockModifiable(player,p))return true;
        PatchLinks data=PatchLinks.get(w);
        PatchLinks.End end=new PatchLinks.End(p,rack?-1:-2,0,new UUID(0,0),new Vec3d(p).addVector(.5+side.getFrontOffsetX()*.515+side.getFrontOffsetZ()*(center-.5),.5,.5+side.getFrontOffsetZ()*.515-side.getFrontOffsetX()*(center-.5)));
        if(rack){
            boolean top=s.getValue(ServerRack.TOP);
            RackTile base=(RackTile)w.getTileEntity(top?p.down():p);
            RackBlade blade=base==null?null:base.at(ServerRack.hitUnit(top,y));
            if(blade==null||blade.isSwitch())return false;
            end=base.port(blade,-1);
        }
        PatchLinks.Link used=data.occupied(end);
        if(used!=null){
            if(w.isBlockModifiable(player,used.a.pos)&&w.isBlockModifiable(player,used.b.pos)){
                data.remove(w,used);ServerRack.give(player,new ItemStack(ServerRack.VGA));player.getEntityData().removeTag(KEY);
            }
            return true;
        }
        if(player.getHeldItemMainhand().getItem()!=ServerRack.VGA)return false;
        NBTTagCompound state=player.getEntityData();
        if(!state.hasKey(KEY)||state.getInteger(KEY+"Dim")!=w.provider.getDimension()){
            state.setTag(KEY,end.save());state.setInteger(KEY+"Dim",w.provider.getDimension());ServerRack.say(player,"VGA port selected");return true;
        }
        PatchLinks.End first=new PatchLinks.End(state.getCompoundTag(KEY));state.removeTag(KEY);
        PatchLinks.End out=rack?end:first,in=rack?first:end;
        if(out.port!=-1 || out.blade(w)==null || in.bay!=-2 || !w.isBlockLoaded(first.pos) || !w.isBlockModifiable(player,first.pos)
            || !(w.getTileEntity(out.pos) instanceof RackTile) || w.getBlockState(in.pos).getBlock()!=IndustrialOC.MONITOR
            || data.occupied(first)!=null || connected(w,in.pos)!=null || first.point.distanceTo(end.point)>16){
            ServerRack.say(player,"VGA link unavailable");return true;
        }
        PatchLinks.Link link=new PatchLinks.Link(out,in);data.wires.add(link);data.markDirty();link.sync(w);
        player.getHeldItemMainhand().shrink(1);ServerRack.say(player,"VGA connected");return true;
    }
    static void broken(World w,BlockPos p){
        if(w.isRemote)return;
        PatchLinks data=PatchLinks.get(w);
        for(PatchLinks.Link l:new ArrayList<>(data.wires))if(l.b.bay==-2 && (l.a.pos.equals(p)||l.b.pos.equals(p))){
            data.remove(w,l);InventoryHelper.spawnItemStack(w,p.getX()+.5,p.getY()+.5,p.getZ()+.5,new ItemStack(ServerRack.VGA));
        }
    }
}
