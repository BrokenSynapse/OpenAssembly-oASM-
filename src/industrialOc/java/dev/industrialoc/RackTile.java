package dev.industrialoc;

import java.util.*;
import net.minecraft.item.*;
import net.minecraft.nbt.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraftforge.energy.*;
import net.minecraftforge.common.capabilities.Capability;

public final class RackTile extends TileEntity implements ITickable, WideRfInput {
    final RackBlade[] blades=new RackBlade[ServerRack.CAPACITY];
    final List<PatchLinks.Link> visible=new ArrayList<>();
    final List<NBTTagCompound> overflow=new ArrayList<>();
    int stored;
    boolean powered;
    int demand(){long total=0;for(RackBlade b:blades)if(b!=null)total+=b.loadRF();return (int)Math.min(Integer.MAX_VALUE,total);}
    static boolean canSupply(int buffer,int demand){return demand>0 && buffer>=demand;}
    @Override public int acceptRf(EnumFacing side,int amount,boolean simulate){
        int accepted=Math.max(0,Math.min(amount,400000-stored));
        if(!simulate && accepted>0){stored+=accepted;markDirty();}
        return accepted;
    }
    @Override public boolean hasCapability(Capability<?> c,EnumFacing f){return c==CapabilityEnergy.ENERGY || super.hasCapability(c,f);}
    @Override public <T>T getCapability(Capability<T> c,EnumFacing f){
        if(c==CapabilityEnergy.ENERGY)return CapabilityEnergy.ENERGY.cast(new IEnergyStorage(){
            public boolean canReceive(){return true;}public boolean canExtract(){return false;}
            public int extractEnergy(int n,boolean sim){return 0;}
            public int getEnergyStored(){return stored;}public int getMaxEnergyStored(){return 400000;}
            public int receiveEnergy(int n,boolean sim){return acceptRf(f,n,sim);}
        });return super.getCapability(c,f);
    }
    RackBlade at(int u){if(u<0||u>=blades.length)return null;for(int i=u;i>=0;i--)if(blades[i]!=null)return i+blades[i].height()>u?blades[i]:null;return null;}
    void changed(){markDirty();if(world!=null)world.notifyBlockUpdate(pos,world.getBlockState(pos),world.getBlockState(pos),2);}
    void frontClick(EntityPlayer p,int unit){
        if(!world.isBlockModifiable(p,pos))return;
        if(!overflow.isEmpty() && p.isSneaking() && p.getHeldItemMainhand().isEmpty()){
            NBTTagCompound saved=overflow.remove(0);releaseOverflow(saved,p);changed();return;
        }
        RackBlade b=at(unit);ItemStack held=p.getHeldItemMainhand();
        if(b==null){
            int h=ServerRack.units(held.getItem());if(h==0){status(p);return;}
            if(h+unit>blades.length){ServerRack.say(p,"Chassis extends above the rack");return;}
            for(int n=unit;n<unit+h;n++)if(at(n)!=null){ServerRack.say(p,"Adjacent rack units are occupied");return;}
            ItemStack module=held.splitStack(1);blades[unit]=new RackBlade(this,unit,module);changed();return;
        }
        if(p.isSneaking() && held.isEmpty()){
            if(b.vm.active()||b.bios.open){ServerRack.say(p,"Power down the chassis first");return;}
            removeWires(b,p);ServerRack.give(p,b.pack());blades[b.bay]=null;changed();return;
        }
        if(b.isSwitch()){status(p);return;}
        p.getEntityData().setUniqueId("OpenAssemblyRackConsole",b.id);
        p.openGui(IndustrialOC.instance,100+b.bay,world,pos.getX(),pos.getY(),pos.getZ());
    }
    static RackTile linked(net.minecraft.world.World world,BlockPos panel){
        RackTile explicit=VgaCable.connected(world,panel);
        if(explicit!=null)return explicit;
        RackTile lower=BusCable.connected(world,panel,RackTile.class);
        if(lower!=null)return lower;
        RackPowerTap upper=BusCable.connected(world,panel,RackPowerTap.class);
        if(upper==null)return null;
        TileEntity base=world.getTileEntity(upper.getPos().down());return base instanceof RackTile?(RackTile)base:null;
    }
    static boolean openMonitor(net.minecraft.world.World world,BlockPos panel,EntityPlayer player){
        if(VgaCable.link(world,panel)==null)return false;
        if(world.isRemote)RackDisplayScreen.open(panel);
        return true;
    }
    private void status(EntityPlayer player){
        ServerRack.say(player,"Rack: "+stored+" / 400000 RF, "+demand()+" RF/t");
    }
    PatchLinks.End port(RackBlade b,int port){
        EnumFacing f=world.getBlockState(pos).getValue(FacingHardwareBlock.FACING).getOpposite();
        double u=port==FireWire.FIRST?.23:port==FireWire.SECOND?.37:port==-1?.60:b.isSwitch()?.15+port*.10:.78;
        return new PatchLinks.End(pos,b.bay,port,b.id,new Vec3d(pos.getX()+.5+f.getFrontOffsetX()*.516+f.getFrontOffsetZ()*(u-.5),
              pos.getY()+(b.bay+b.height()*.5)*ServerRack.UNIT_HEIGHT,pos.getZ()+.5+f.getFrontOffsetZ()*.516-f.getFrontOffsetX()*(u-.5)));
    }
    boolean portClick(EntityPlayer p,int u,double x,double y){
        if(!world.isBlockModifiable(p,pos))return false;
        RackBlade b=at(u);if(b==null)return false;
        int n=b.isSwitch()?(int)Math.round((x-.15)/.10):0;
        if(n<0 || n>7 || (!b.isSwitch() && p.getHeldItemMainhand().getItem()!=ServerRack.PATCH && Math.abs(x-.78)>.15))return false;
        PatchLinks.get(world).click(p,port(b,n));return true;
    }
    void removeWires(RackBlade b,EntityPlayer p){
        PatchLinks data=PatchLinks.get(world);
        for(PatchLinks.Link l:new ArrayList<>(data.wires))if(l.a.id.equals(b.id)||l.b.id.equals(b.id)){
            data.remove(world,l);ItemStack cable=new ItemStack(l.cable());if(p!=null)ServerRack.give(p,cable);else drop(cable);
        }
    }
    void drop(ItemStack s){InventoryHelper.spawnItemStack(world,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,s);}
    private void releaseOverflow(NBTTagCompound saved,EntityPlayer player){
        PatchLinks data=PatchLinks.get(world);UUID id=saved.getUniqueId("ID");
        for(PatchLinks.Link link:new ArrayList<>(data.wires))if(link.a.id.equals(id)||link.b.id.equals(id)){
            data.remove(world,link);ItemStack cable=new ItemStack(link.cable());if(player==null)drop(cable);else ServerRack.give(player,cable);
        }
        ItemStack item=new ItemStack(saved.getCompoundTag("Module"));
        if(player==null)drop(item);else ServerRack.give(player,item);
    }
    void dropAll(){for(NBTTagCompound saved:overflow)releaseOverflow(saved,null);overflow.clear();VgaCable.broken(world,pos);for(RackBlade b:blades)if(b!=null){removeWires(b,null);drop(b.pack());}Arrays.fill(blades,null);}
    public void update(){
        if(world.isRemote)return;
        int demand=demand();powered=canSupply(stored,demand);
        if(powered){stored-=demand;markDirty();}
        for(RackBlade b:blades)if(b!=null)b.tick();
    }
    public void onChunkUnload(){for(RackBlade b:blades)if(b!=null)b.detach();super.onChunkUnload();}
    public void invalidate(){for(RackBlade b:blades)if(b!=null)b.detach();super.invalidate();}
    NBTTagCompound modules(NBTTagCompound n,boolean full){
        NBTTagList list=new NBTTagList();for(RackBlade b:blades)if(b!=null){
            NBTTagCompound t=new NBTTagCompound();t.setInteger("Bay",b.bay);t.setUniqueId("ID",b.id);
            t.setTag("Module",(full?b.snapshot():new ItemStack(b.module.getItem())).serializeNBT());list.appendTag(t);}
        if(full)for(NBTTagCompound saved:overflow)list.appendTag(saved.copy());
        n.setTag("Modules",list);return n;
    }
    void loadModules(NBTTagCompound n){overflow.clear();Arrays.fill(blades,null);NBTTagList list=n.getTagList("Modules",10);
        for(int i=0;i<list.tagCount();i++){NBTTagCompound t=list.getCompoundTagAt(i);int u=t.getInteger("Bay");ItemStack item=new ItemStack(t.getCompoundTag("Module"));int h=ServerRack.units(item.getItem());
            if(h>0 && u>=0 && u+h<=blades.length){RackBlade b=new RackBlade(this,u,item);b.id=t.getUniqueId("ID");blades[u]=b;}else if(h>0)overflow.add(t.copy());}
    }
    public NBTTagCompound writeToNBT(NBTTagCompound n){super.writeToNBT(n);n.setInteger("RF",stored);return modules(n,true);}
    public void readFromNBT(NBTTagCompound n){super.readFromNBT(n);stored=n.getInteger("RF");loadModules(n);}
    public NBTTagCompound getUpdateTag(){NBTTagCompound n=modules(new NBTTagCompound(),false);n.setInteger("x",pos.getX());n.setInteger("y",pos.getY());n.setInteger("z",pos.getZ());NBTTagList ls=new NBTTagList();
        if(world!=null&&!world.isRemote)for(PatchLinks.Link l:PatchLinks.get(world).wires)if(l.a.pos.equals(pos)||l.b.pos.equals(pos))ls.appendTag(l.save());
        n.setTag("Links",ls);return n;}
    public void handleUpdateTag(NBTTagCompound n){loadModules(n);visible.clear();NBTTagList ls=n.getTagList("Links",10);for(int i=0;i<ls.tagCount();i++)visible.add(new PatchLinks.Link(ls.getCompoundTagAt(i)));}
    public SPacketUpdateTileEntity getUpdatePacket(){return new SPacketUpdateTileEntity(pos,0,getUpdateTag());}
    public void onDataPacket(NetworkManager m,SPacketUpdateTileEntity p){handleUpdateTag(p.getNbtCompound());}
    public AxisAlignedBB getRenderBoundingBox(){return new AxisAlignedBB(pos,pos.add(1,2,1)).grow(17);}
}
