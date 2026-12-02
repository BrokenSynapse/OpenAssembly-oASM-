package dev.industrialoc;

import java.util.*;
import java.lang.reflect.Field;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.*;
import net.minecraftforge.fml.common.Loader;

public final class RackFixture {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static final class TestWorld extends net.minecraft.world.World {
        final Map<BlockPos,net.minecraft.block.Block> blocks=new HashMap<>();
        final Map<BlockPos,net.minecraft.tileentity.TileEntity> tiles=new HashMap<>();
        final net.minecraft.world.storage.MapStorage storage=new net.minecraft.world.storage.MapStorage(null);
        TestWorld(){super(null,new net.minecraft.world.storage.WorldInfo(new NBTTagCompound()),new net.minecraft.world.WorldProviderSurface(),new net.minecraft.profiler.Profiler(),false);}
        protected net.minecraft.world.chunk.IChunkProvider createChunkProvider(){return null;}
        protected boolean isChunkLoaded(int x,int z,boolean allowEmpty){return true;}
        public net.minecraft.block.state.IBlockState getBlockState(BlockPos p){return blocks.getOrDefault(p,IndustrialOC.RACK).getDefaultState();}
        public net.minecraft.tileentity.TileEntity getTileEntity(BlockPos p){return tiles.get(p);}
        public net.minecraft.world.storage.MapStorage getPerWorldStorage(){return storage;}
        public void markChunkDirty(BlockPos p,net.minecraft.tileentity.TileEntity t){}
        void put(BlockPos p,net.minecraft.tileentity.TileEntity t){t.setWorld(this);t.setPos(p);tiles.put(p,t);}
    }
    public static void main(String[] args)throws Exception {
        Bootstrap.register();
        Field mods=Loader.class.getDeclaredField("namedMods");mods.setAccessible(true);mods.set(Loader.instance(),Collections.emptyMap());
        RackTile rack=new RackTile();
        RackBlade storage=new RackBlade(rack,0,new ItemStack(ServerRack.TWO));
        RackBlade compute=new RackBlade(rack,2,new ItemStack(ServerRack.FOUR));
        RackBlade sw=new RackBlade(rack,6,new ItemStack(ServerRack.SWITCH));
        rack.blades[0]=storage;rack.blades[2]=compute;rack.blades[6]=sw;
        check(rack.at(1)==storage && rack.at(5)==compute && rack.at(7)==null);
        compute.parts.setStackInSlot(0,new ItemStack(IndustrialOC.RACK_BOARD));
        storage.parts.setStackInSlot(0,new ItemStack(IndustrialOC.BOARD));
        check(storage.slots(RackBlade.DISK)==12 && storage.slots(RackBlade.GPU)==1);
        check(compute.slots(RackBlade.DISK)==2 && compute.slots(RackBlade.GPU)==6 && compute.slots(RackBlade.RAM)==8);
        compute.parts.setStackInSlot(0,new ItemStack(IndustrialOC.Z11));
        check(compute.slots(RackBlade.GPU)==3 && compute.slots(RackBlade.CARD)==2);
        check(compute.slots(RackBlade.RAM)+compute.slots(RackBlade.EXTRA_RAM)==16);
        check(compute.accepts(RackBlade.GPU+2,new ItemStack(IndustrialOC.TITAN)));
        check(!compute.accepts(RackBlade.CARD,new ItemStack(IndustrialOC.TITAN)));
        for(int i=1;i<=2;i++)compute.parts.setStackInSlot(i,new ItemStack(IndustrialOC.PSY));
        check(compute.threads()==64);
        for(int i=1;i<=2;i++)compute.parts.setStackInSlot(i,ItemStack.EMPTY);
        compute.parts.setStackInSlot(0,new ItemStack(IndustrialOC.S370));
        check(compute.slots(RackBlade.GPU)==3 && compute.slots(RackBlade.CPU)==1);
        check(rack.demand()==4 && !RackTile.canSupply(3,4) && RackTile.canSupply(4,4));
        compute.vm.power();storage.vm.power();check(rack.demand()==36);
        PatchLinks data=new PatchLinks();
        PatchLinks.End a=new PatchLinks.End(BlockPos.ORIGIN,0,0,storage.id,new Vec3d(0,1,0)),b=new PatchLinks.End(BlockPos.ORIGIN,6,3,sw.id,new Vec3d(2,1,0));
        PatchLinks.Link wire=new PatchLinks.Link(a,b);data.wires.add(wire);check(wire.point(.5).y<1 && data.occupied(b)==wire);
        PatchLinks saved=new PatchLinks();saved.readFromNBT(data.writeToNBT(new NBTTagCompound()));check(saved.occupied(a).b.same(b));
        TestWorld world=new TestWorld();
        world.put(BlockPos.ORIGIN,rack);RackPowerTap tap=new RackPowerTap();world.put(BlockPos.ORIGIN.up(),tap);
        // Forge injects the capability token during normal startup. Access both physical faces here.
        java.lang.reflect.Constructor<?> token=net.minecraftforge.common.capabilities.Capability.class.getDeclaredConstructors()[0];token.setAccessible(true);
        net.minecraftforge.energy.CapabilityEnergy.ENERGY=(net.minecraftforge.common.capabilities.Capability)token.newInstance("energy",null,null);
        net.minecraftforge.energy.IEnergyStorage upper=tap.getCapability(net.minecraftforge.energy.CapabilityEnergy.ENERGY,net.minecraft.util.EnumFacing.UP);
        net.minecraftforge.energy.IEnergyStorage lower=rack.getCapability(net.minecraftforge.energy.CapabilityEnergy.ENERGY,net.minecraft.util.EnumFacing.DOWN);
        check(upper.receiveEnergy(100,true)==100 && rack.stored==0);
        check(upper.receiveEnergy(100,false)==100 && lower.getEnergyStored()==100);
        RackTile other=new RackTile();world.put(new BlockPos(3,0,0),other);
        RackBlade peer=new RackBlade(other,0,new ItemStack(ServerRack.ONE));other.blades[0]=peer;peer.vm.power();
        RackBlade middle=sw;PatchLinks network=PatchLinks.get(world);
        network.wires.add(new PatchLinks.Link(rack.port(compute,0),rack.port(middle,0)));
        network.wires.add(new PatchLinks.Link(rack.port(middle,1),other.port(peer,0)));
        BlockPos display=new BlockPos(6,1,2);
        java.util.UUID portId=new java.util.UUID(0,0);
        PatchLinks.End output=new PatchLinks.End(BlockPos.ORIGIN,-1,0,portId,new Vec3d(.03,.5,1.015));
        PatchLinks.End input=new PatchLinks.End(display,-2,0,portId,new Vec3d(6.5,1.5,3.015));
        PatchLinks.Link video=new PatchLinks.Link(new PatchLinks.Link(output,input).save());
        network.wires.add(video);
        check(video.cable()==ServerRack.VGA && video.b.point.y==1.5 && VgaCable.connected(world,display)==rack);
        network.wires.remove(video);
        check(VgaCable.connected(world,display)==null);
        BlockPos trayPos=new BlockPos(4,1,6),adapterPos=new BlockPos(9,1,6);
        world.blocks.put(trayPos,IndustrialOC.CDROM);world.blocks.put(adapterPos,IndustrialOC.ADAPTER);
        UUID fixed=new UUID(0,0);
        PatchLinks.End trayA=new PatchLinks.End(trayPos,-3,16,fixed,new Vec3d(trayPos));
        PatchLinks.End trayB=new PatchLinks.End(trayPos,-3,17,fixed,new Vec3d(trayPos));
        PatchLinks.End adapterA=new PatchLinks.End(adapterPos,-3,16,fixed,new Vec3d(adapterPos));
        PatchLinks.End upperTray=new PatchLinks.End(trayPos,-3,18,fixed,new Vec3d(trayPos));
        check(!FireWire.sameDevice(trayA,upperTray,true) && FireWire.sameDevice(trayA,trayB,true));
        check(FireWire.sameDevice(trayA,upperTray,false));
        PatchLinks.Link upstream=new PatchLinks.Link(rack.port(compute,16),trayA);
        PatchLinks.Link downstream=new PatchLinks.Link(trayB,adapterA);
        network.wires.add(upstream);network.wires.add(downstream);
        check(FireWire.devices(compute).equals(Arrays.asList(trayPos,adapterPos)) && FireWire.devices(storage).isEmpty());
        check(new PatchLinks.Link(downstream.save()).cable()==ServerRack.PERIPHERAL);
        network.wires.remove(upstream);check(FireWire.devices(compute).isEmpty());BlockPos desktop=new BlockPos(3,1,6);
        world.blocks.put(desktop,IndustrialOC.CASE);
        PatchLinks.Link desktopCable=new PatchLinks.Link(new PatchLinks.End(desktop,-3,17,fixed,new Vec3d(desktop)),trayA);
        network.wires.add(desktopCable);
        check(FireWire.devices(world,desktop).equals(Arrays.asList(trayPos,adapterPos)));
        network.wires.remove(downstream);
        check(FireWire.devices(world,desktop).equals(Collections.singletonList(trayPos)));
        network.wires.remove(desktopCable);
        System.out.println("PASS chained drive and adapter discovery, chassis isolation and upstream disconnect.");
        System.out.println("PASS VGA saved endpoints, remote rack lookup and disconnect.");
        rack.powered=other.powered=true;
        PeripheralCalls.Endpoint nic=compute.discover().get(compute.id.toString());
        byte[] packet={3,1,4};
        check(nic.call("send",new Object[]{packet})[0].equals(1));
        check(Arrays.equals(packet,peer.inbox.remove()));
        network.wires.remove(1);check(nic.call("send",new Object[]{packet})[0].equals(0));
        rack.stored=3;rack.update();check(!rack.powered && !compute.vm.active() && !storage.vm.active());
        check(ServerRack.hitUnit(false,1)==15 && ServerRack.hitUnit(true,0)==16 && ServerRack.hitUnit(true,1)==31);
        RackTile full=new RackTile();world.put(new BlockPos(8,0,0),full);
        for(int bay=0;bay<32;bay+=4)full.blades[bay]=new RackBlade(full,bay,new ItemStack(ServerRack.FOUR));
        for(int u=0;u<32;u++)check(full.at(u)==full.blades[u/4*4]);
        check(full.at(32)==null);
        compute.parts.setStackInSlot(1,new ItemStack(IndustrialOC.BITMAX));
        compute.parts.setStackInSlot(3,new ItemStack(IndustrialOC.RAM));
        rack.stored=10000;compute.power();check(compute.bios.open && compute.bios.lines()[0].contains("BIOS Setup"));
        compute.bios.apply(BiosSetup.Field.DISK,0);check(compute.bios.open && compute.bios.status.contains("No boot volume"));
        NativePanel receiver=new NativePanel();world.put(display,receiver);
        PatchLinks.Link chassisVideo=new PatchLinks.Link(rack.port(compute,-1),input);
        network.wires.add(chassisVideo);
        receiver.update();
        check(VgaCable.source(world,display)==compute && receiver.video().pixels.guiText.getString("RackRows").contains("BIOS Setup"));
        check(chassisVideo.cable()==ServerRack.VGA && !rack.port(compute,0).same(chassisVideo.a));
        compute.bios.optical=true;compute.bios.line="drives";receiver.update();
        check("Media".equals(receiver.video().pixels.guiText.getString("RackMode")));
        check(receiver.video().pixels.guiText.getString("RackRows").contains("> drives_"));
        compute.bios.optical=false;receiver.update();
        check("BIOS".equals(receiver.video().pixels.guiText.getString("RackMode")));
        network.wires.remove(chassisVideo);receiver.update();
        check(!receiver.video().pixels.guiText.hasKey("RackMode"));
        System.out.println("PASS chassis VGA delivers firmware to the external panel with all menus closed and clears on unplug.");
        compute.bios.apply(BiosSetup.Field.OFF,0);
        check(!compute.bios.open && !compute.vm.active());
        net.minecraft.item.Item[] models={IndustrialOC.PSY,IndustrialOC.TIMAX,IndustrialOC.BITMAX};
        int[] limits={245,150,115};
        for(int i=0;i<models.length;i++){
            boolean server=i<2;
            net.minecraftforge.items.ItemStackHandler rails=new net.minecraftforge.items.ItemStackHandler(19);
            ItemStack board=new ItemStack(server?IndustrialOC.BOARD:IndustrialOC.S370);
            SiliconPart.bin(board);board.getTagCompound().setInteger(SiliconPart.BIN,1000);
            rails.setStackInSlot(0,board);rails.setStackInSlot(1,new ItemStack(models[i]));
            ClockTuning tuning=new ClockTuning();
            int fsb=server?133:66,ratio=server?20:45;
            tuning.setSupply(server,1,limits[i]);
            check(tuning.stable(server,rails,fsb,fsb,ratio));
            tuning.setSupply(server,1,limits[i]+1);
            check(!tuning.stable(server,rails,fsb,fsb,ratio));
        }
        compute.bios.ratio=10000;
        String failedPost=compute.power();
        check(failedPost.contains("unstable clocks") && !compute.bios.open && !compute.vm.active());
        compute.clearCmos();
        check(compute.bios.ratio==0 && compute.bios.fsb==0 && !compute.bios.open);
        check(compute.power().contains("No boot volume") && compute.bios.open);
        compute.power();
        RackBlade z11=new RackBlade(rack,0,new ItemStack(ServerRack.FOUR));
        z11.parts.setStackInSlot(0,new ItemStack(IndustrialOC.Z11));
        for(int slot=1;slot<=2;slot++){
            ItemStack cpu=new ItemStack(IndustrialOC.PSY);
            SiliconPart.bin(cpu);cpu.getTagCompound().setInteger(SiliconPart.BIN,slot==1?762:858);
            z11.parts.setStackInSlot(slot,cpu);
            z11.bios.tuning.setSupply(true,slot,slot==1?48:39);
        }
        z11.parts.setStackInSlot(3,new ItemStack(IndustrialOC.BUFFERED));
        z11.bios.fsb=1;z11.bios.ratio=3762;
        check(z11.power().contains("unstable clocks"));
        z11.bios.fsb=100;z11.bios.ratio=28;
        check(z11.power().contains("No boot volume"));
        ItemStack left=new ItemStack(IndustrialOC.DRIVE),right=new ItemStack(IndustrialOC.DRIVE);
        compute.parts.setStackInSlot(RackBlade.DISK,left);
        compute.parts.setStackInSlot(RackBlade.DISK+1,right);
        compute.boot=0;compute.bios.apply(BiosSetup.Field.RAID,2);
        ItemStack array=compute.drive();
        check(BootDrive.capacity(array)==32<<20 && compute.logicalDrive(1).isEmpty());
        byte[] pattern=new byte[19343];new Random(7915).nextBytes(pattern);BootDrive.commit(array,pattern);
        check(StripedDrive.member(left).getByteArray("Stripes")[4096]==pattern[8192]);
        check(StripedDrive.member(right).getByteArray("Stripes")[0]==pattern[4096]);
        compute.parts.setStackInSlot(RackBlade.DISK+1,ItemStack.EMPTY);
        check(compute.drive().isEmpty());
        compute.parts.setStackInSlot(RackBlade.DISK+1,right.copy());
        check(Arrays.equals(BootDrive.blocks(compute.drive()),pattern));
        check(BootDrive.identity(array).equals(BootDrive.identity(compute.drive())));
        System.out.println("PASS RAID 0 BIOS creation, capacity, member hiding, stripes, missing member and remount.");
        System.out.println("PASS firmware power off.");
        System.out.println("PASS 8 four-unit chassis and blank-drive BIOS setup.");
        System.out.println("PASS upper/lower RF input, simulated receive, shared brownout, switched Ethernet send and disconnect.");
        System.out.println("PASS rack occupancy, capacity intersections, shared power demand and persisted cable endpoints.");
    }
}

