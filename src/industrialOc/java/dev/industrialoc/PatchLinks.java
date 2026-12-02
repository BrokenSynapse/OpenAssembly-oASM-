package dev.industrialoc;

import java.util.*;
import net.minecraft.world.*;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraft.util.math.*;
import net.minecraft.nbt.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;

/** One authoritative cable record per connection, including across unloaded rack chunks. */
public final class PatchLinks extends WorldSavedData {
    static final String KEY="oasm_patch_links";
    private static final String PORT_ID="oasm_ethernet_port";
    private static final int DESKTOP=-4, RELAY=-5;
    final List<Link> wires=new ArrayList<>();
    public PatchLinks(){super(KEY);}
    public PatchLinks(String name){super(name);}
    static PatchLinks get(World w){
        PatchLinks data=(PatchLinks)w.getPerWorldStorage().getOrLoadData(PatchLinks.class,KEY);
        if(data==null){data=new PatchLinks();w.getPerWorldStorage().setData(KEY,data);}return data;
    }
    static class End {
        final BlockPos pos;final int bay,port;final UUID id;final Vec3d point;
        End(BlockPos p,int b,int n,UUID id,Vec3d point){pos=p;bay=b;port=n;this.id=id;this.point=point;}
        boolean same(End e){return id.equals(e.id)&&port==e.port&&pos.equals(e.pos)&&bay==e.bay;}
        NBTTagCompound save(){NBTTagCompound n=new NBTTagCompound();n.setBoolean("Centered",true);WorldPosition.save(n,"p",pos);n.setInteger("b",bay);n.setInteger("n",port);n.setUniqueId("id",id);n.setDouble("x",point.x);n.setDouble("y",point.y);n.setDouble("z",point.z);return n;}
        End(NBTTagCompound n){this(WorldPosition.load(n,"p"),n.getInteger("b"),n.getInteger("n"),n.getUniqueId("id"),new Vec3d(n.getDouble("x"),n.getBoolean("Centered")||n.getInteger("b")<0?n.getDouble("y"):WorldPosition.load(n,"p").getY()+ServerRack.portY(n.getInteger("b")),n.getDouble("z")));}
        RackBlade blade(World w){if(!w.isBlockLoaded(pos)||!(w.getTileEntity(pos) instanceof RackTile))return null;
            RackBlade b=((RackTile)w.getTileEntity(pos)).at(bay);return b!=null && b.id.equals(id)?b:null;}
    }
    static class Link{
        final End a,b;
        net.minecraft.item.Item cable(){return a.port>=FireWire.FIRST?ServerRack.PERIPHERAL:b.bay==-2?ServerRack.VGA:ServerRack.PATCH;}
        Link(End a,End b){this.a=a;this.b=b;}
        boolean externalEthernet(){return a.bay<=DESKTOP || b.bay<=DESKTOP;}
        Link(NBTTagCompound n){this(new End(n.getCompoundTag("a")),new End(n.getCompoundTag("b")));}
        NBTTagCompound save(){NBTTagCompound n=new NBTTagCompound();n.setTag("a",a.save());n.setTag("b",b.save());return n;}
        Vec3d point(double t){Vec3d d=b.point.subtract(a.point);Vec3d line=a.point.add(d.scale(t));
            if(a.port>=FireWire.FIRST && a.pos.equals(b.pos) && a.bay==-3 && b.bay==-3){
                double x=a.point.x-a.pos.getX()-.5,z=a.point.z-a.pos.getZ()-.5;
                double bow=.18*4*t*(1-t);
                return line.addVector(Math.abs(x)>Math.abs(z)?Math.signum(x)*bow:0,-bow*.25,Math.abs(z)>=Math.abs(x)?Math.signum(z)*bow:0);
            }
            return line.addVector(0,-4*t*(1-t)*Math.min(1.8,0.12+d.lengthVector()*.12),0);}
        void sync(World w){for(End e:new End[]{a,b})if(w.isBlockLoaded(e.pos) && w.getTileEntity(e.pos) instanceof RackTile)((RackTile)w.getTileEntity(e.pos)).changed();}
    }
    Link occupied(End e){for(Link l:wires)if(l.a.same(e)||l.b.same(e))return l;return null;}
    void remove(World w,Link l){if(wires.remove(l)){markDirty();l.sync(w);}}
    private static End external(TileEntity tile, int bay, boolean create){
        NBTTagCompound tag=tile.getTileData();
        if(!tag.hasUniqueId(PORT_ID)){
            if(!create)return null;
            tag.setUniqueId(PORT_ID,UUID.randomUUID());
            tile.markDirty();
        }
        BlockPos pos=tile.getPos();
        IBlockState state=tile.getWorld().getBlockState(pos);
        EnumFacing rear=state.getValue(FacingHardwareBlock.FACING).getOpposite();
        int portHeight=bay==RELAY && SatelliteRelay.hasMast(state)?SatelliteRelay.DISH_HEIGHT:0;
        return new End(pos,bay,0,tag.getUniqueId(PORT_ID),
            new Vec3d(pos.getX()+.5+rear.getFrontOffsetX()*.505,pos.getY()+portHeight+.5,pos.getZ()+.5+rear.getFrontOffsetZ()*.505));
    }
    private static End liveExternal(World world, End endpoint){
        if(endpoint.port!=0 || !world.isBlockLoaded(endpoint.pos))return null;
        TileEntity tile=world.getTileEntity(endpoint.pos);
        if(tile==null || tile.isInvalid())return null;
        if(endpoint.bay==RELAY && tile instanceof SatelliteRelay.Port && SatelliteRelay.formed(world,endpoint.pos))
            return external(tile,RELAY,false);
        if(endpoint.bay==DESKTOP && world.getBlockState(endpoint.pos).getBlock()==IndustrialOC.CASE)
            return external(tile,DESKTOP,false);
        return null;
    }
    private static boolean valid(World world, End endpoint){
        if(endpoint.bay<0){
            End active=liveExternal(world,endpoint);
            return active!=null && active.same(endpoint);
        }
        RackBlade blade=endpoint.blade(world);
        return blade!=null && endpoint.port>=0 && endpoint.port<(blade.isSwitch()?8:1);
    }
    static boolean clickExternal(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z){
        if(Math.abs(y-.5)>.16 || (side!=null && Math.abs((side.getAxis()==EnumFacing.Axis.X?z:x)-.5)>.15))return false;
        if(hand!=EnumHand.MAIN_HAND || side!=state.getValue(FacingHardwareBlock.FACING).getOpposite() ||
            (!player.isSneaking() && player.getHeldItemMainhand().getItem()!=ServerRack.PATCH) ||
            !world.isBlockModifiable(player,pos))return false;
        if(!world.isRemote){
            TileEntity tile=world.getTileEntity(pos);
            if(tile==null)return false;
            int bay=tile instanceof SatelliteRelay.Port?RELAY:DESKTOP;
            if(bay==RELAY && !SatelliteRelay.formed(world,pos))return false;
            PatchLinks links=get(world);
            End port=external(tile,bay,false);
            if(port==null && player.getHeldItemMainhand().getItem()!=ServerRack.PATCH)return false;
            links.click(player,port==null?external(tile,bay,true):port);
        }
        return true;
    }
    static void breakExternal(World world, BlockPos pos){
        if(world.isRemote)return;
        PatchLinks links=get(world);
        for(Link wire:new ArrayList<>(links.wires)){
            if(wire.externalEthernet() && (wire.a.pos.equals(pos) || wire.b.pos.equals(pos))){
                links.remove(world,wire);
                net.minecraft.block.Block.spawnAsEntity(world,pos,new ItemStack(ServerRack.PATCH));
            }
        }
    }
    static End relay(TileEntity desktop){
        if(desktop.isInvalid() || !desktop.getWorld().isBlockLoaded(desktop.getPos()) || desktop.getWorld().getTileEntity(desktop.getPos())!=desktop)return null;
        End start=external(desktop,DESKTOP,false);
        return start==null?null:get(desktop.getWorld()).relay(desktop.getWorld(),start);
    }
    static End relay(RackBlade blade){
        World world=blade.rack.getWorld();
        if(!blade.rack.powered || blade.rack.isInvalid() || !world.isBlockLoaded(blade.rack.getPos()))return null;
        return get(world).relay(world,blade.rack.port(blade,0));
    }
    private End relay(World world, End start){
        if(!valid(world,start))return null;
        Set<UUID> seen=new HashSet<>();
        Queue<End> ports=new ArrayDeque<>();
        seen.add(start.id);
        ports.add(start);
        while(!ports.isEmpty()){
            End here=ports.remove();
            Link link=occupied(here);
            if(link==null || link.cable()!=ServerRack.PATCH)continue;
            End next=link.a.same(here)?link.b:link.a;
            if(!seen.add(next.id) || !valid(world,next))continue;
            if(next.bay==RELAY)return next;
            RackBlade blade=next.blade(world);
            if(blade!=null && blade.isSwitch() && blade.rack.powered){
                for(int port=0;port<8;port++)if(port!=next.port)ports.add(blade.rack.port(blade,port));
            }
        }
        return null;
    }
    void click(EntityPlayer p,End target){
        World w=p.world;Link found=occupied(target);
        if(found!=null){
            if(!w.isBlockModifiable(p,found.a.pos)||!w.isBlockModifiable(p,found.b.pos))return;
            remove(w,found);ServerRack.give(p,new ItemStack(ServerRack.PATCH));p.getEntityData().removeTag(KEY);return;
        }
        if(p.getHeldItemMainhand().getItem()!=ServerRack.PATCH)return;
        NBTTagCompound player=p.getEntityData();
        if(player.hasKey(KEY) && player.getInteger(KEY+"Dim")==w.provider.getDimension()){
            End first=new End(player.getCompoundTag(KEY));player.removeTag(KEY);
            if(!valid(w,first)||!valid(w,target)||occupied(first)!=null||first.id.equals(target.id)||first.point.distanceTo(target.point)>16 ||
               !w.isBlockModifiable(p,first.pos)){ServerRack.say(p,"Connection cancelled");return;}
            Link link=new Link(first,target);wires.add(link);p.getHeldItemMainhand().shrink(1);markDirty();link.sync(w);return;
        }
        player.setTag(KEY,target.save());player.setInteger(KEY+"Dim",w.provider.getDimension());ServerRack.say(p,"First port selected");
    }
    boolean unplugAimed(EntityPlayer p){
        if(!p.isSneaking())return false;
        Vec3d eye=p.getPositionEyes(1),dir=p.getLookVec();double reach=p.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue();
        RayTraceResult hit=p.world.rayTraceBlocks(eye,eye.add(dir.scale(reach)),false,true,false);
        double nearest=hit==null?reach:eye.distanceTo(hit.hitVec);Link best=null;
        for(Link wire:wires){
            if(wire.a.point.distanceTo(eye)>reach+18)continue;
            // Sample the same curve used for drawing. A nearer solid block occludes the cable.
            for(int i=1;i<192;i++){
                Vec3d delta=wire.point(i/192.0).subtract(eye);double t=delta.dotProduct(dir);
                if(t>=0 && t<nearest && delta.subtract(dir.scale(t)).lengthSquared()<.055*.055){nearest=t;best=wire;}
            }
        }
        if(best==null || !p.world.isBlockModifiable(p,best.a.pos)||!p.world.isBlockModifiable(p,best.b.pos))return false;
        remove(p.world,best);ServerRack.give(p,new ItemStack(best.cable()));return true;
    }
    @Override public NBTTagCompound writeToNBT(NBTTagCompound n){NBTTagList list=new NBTTagList();for(Link l:wires)list.appendTag(l.save());n.setTag("w",list);return n;}
    @Override public void readFromNBT(NBTTagCompound n){wires.clear();NBTTagList list=n.getTagList("w",10);for(int i=0;i<list.tagCount();i++)wires.add(new Link(list.getCompoundTagAt(i)));}
}
