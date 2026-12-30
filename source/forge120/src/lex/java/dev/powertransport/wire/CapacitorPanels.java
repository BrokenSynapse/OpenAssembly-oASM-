package dev.powertransport.wire;
import net.minecraft.core.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;

final class CapacitorPanels {
    static int edges(BlockGetter world,BlockPos pos,Block block,Direction face,Direction right,Direction down){
        int mask=0;
        Direction[] borders={right.getOpposite(),right,down.getOpposite(),down};
        for(int i=0;i<4;i++){
            BlockPos q=pos.relative(borders[i]);
            if(!world.getBlockState(q).is(block)||world.getBlockState(q.relative(face)).is(block))mask|=1<<i;
        }
        return mask;
    }
}
