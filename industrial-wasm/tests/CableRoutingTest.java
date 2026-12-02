package dev.industrialoc;

import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.math.BlockPos;

public final class CableRoutingTest {
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        java.lang.reflect.Field mods=net.minecraftforge.fml.common.Loader.class.getDeclaredField("namedMods");
        mods.setAccessible(true);
        mods.set(net.minecraftforge.fml.common.Loader.instance(), Collections.emptyMap());
        Map<BlockPos,Block> blocks=new HashMap<>();
        NativeGateTest.FixtureWorld world=new NativeGateTest.FixtureWorld(null){
            public IBlockState getBlockState(BlockPos p){return blocks.getOrDefault(p,Blocks.AIR).getDefaultState();}
        };
        Block cable=new BusCable();
        for(int n=1;n<=8;n++) blocks.put(world.host.east(n),cable);
        blocks.put(world.host.east(8).north(),cable);
        BlockPos output=world.host.east(8).north(2);
        blocks.put(output,Blocks.NOTEBLOCK);
        AudioBus bus=(AudioBus)NativePeripherals.discover(world,world.host,Blocks.IRON_BLOCK);
        if(!bus.sinks.containsValue(output)||bus.notes.size()!=1) throw new AssertionError(bus.sinks);
        for(String name:Arrays.asList("industrialoc:speaker","computronics:speaker")){
            blocks.put(output,new Block(net.minecraft.block.material.Material.WOOD).setRegistryName(name));
            bus=(AudioBus)NativePeripherals.discover(world,world.host,Blocks.IRON_BLOCK);
            if(!bus.sinks.containsValue(output)||!bus.notes.isEmpty())throw new AssertionError(name+" "+bus.sinks);
            NativeTray drive=new NativeTray();
            drive.setWorld(world);
            drive.deck().output="removed-speaker";
            Object[] response=bus.drive(drive,"play",new Object[0]);
            if(!output.equals(drive.deck().sink) || !String.valueOf(response[1]).contains("music record"))
                throw new AssertionError(name+" failed to select the replacement speaker");
        }
        blocks.remove(world.host.east(3));
        bus=(AudioBus)NativePeripherals.discover(world,world.host,Blocks.IRON_BLOCK);
        if(!bus.sinks.isEmpty()) throw new AssertionError(bus.sinks);
        System.out.println("Remote note speaker discovered across a cable bend and removed after disconnect.");
    }
}
