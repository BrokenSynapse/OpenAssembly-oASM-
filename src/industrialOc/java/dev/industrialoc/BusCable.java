package dev.industrialoc;

import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.world.*;

/** Six-way IOC peripheral bus. Traversal visits loaded chunks only. */
final class BusCable extends Block {
    static final PropertyBool[] LINKS=Arrays.stream(EnumFacing.values()).map(s->PropertyBool.create(s.getName())).toArray(PropertyBool[]::new);
    BusCable(){super(Material.CIRCUITS);setHardness(.5f);}
    @Override protected BlockStateContainer createBlockState(){return new BlockStateContainer(this,LINKS);}
    @Override public int getMetaFromState(IBlockState s){return 0;}
    @Override public boolean isOpaqueCube(IBlockState s){return false;}
    @Override public boolean isFullCube(IBlockState s){return false;}
    @Override public AxisAlignedBB getBoundingBox(IBlockState s,IBlockAccess world,BlockPos pos){return new AxisAlignedBB(.3125,.3125,.3125,.6875,.6875,.6875);}
    @Override public IBlockState getActualState(IBlockState s,IBlockAccess w,BlockPos p){
        for(EnumFacing f:EnumFacing.values()){
            BlockPos q=p.offset(f);Block b=w.getBlockState(q).getBlock();
            s=s.withProperty(LINKS[f.getIndex()],b instanceof BusCable || b==IndustrialOC.ADAPTER || b==IndustrialOC.SPEAKER || b==IndustrialOC.MONITOR || w.getTileEntity(q)!=null);
        }
        return s;
    }
    @Override public boolean hasTileEntity(IBlockState s){return IndustrialOC.HAS_OC;}
    @Override public TileEntity createTileEntity(World w,IBlockState s){return IndustrialOC.HAS_OC?OcPlatform.cable():null;}
    static List<BlockPos> ports(World world,BlockPos start,Block adapter){
        List<BlockPos> ports=new ArrayList<>();Set<BlockPos> visited=new HashSet<>();ports.add(start);visited.add(start);
        for(int i=0;i<ports.size();i++)for(EnumFacing side:EnumFacing.values()){
            BlockPos at=ports.get(i).offset(side);if(!visited.add(at)||!world.isBlockLoaded(at))continue;
            Block b=world.getBlockState(at).getBlock();
            if(b==adapter || b instanceof BusCable){
                if(ports.size() >= 129) return ports;
                ports.add(at);
            }
        }
        return ports;
    }
    static <T extends TileEntity> T connected(World w,BlockPos start,Class<T> type){
        for(BlockPos p:ports(w,start,IndustrialOC.ADAPTER))for(EnumFacing f:EnumFacing.values()){
            BlockPos q=p.offset(f);if(w.isBlockLoaded(q) && type.isInstance(w.getTileEntity(q)))return type.cast(w.getTileEntity(q));
        }
        return null;
    }
}
