package dev.industrialoc;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class MonitorBlock extends FacingHardwareBlock {
    static final net.minecraft.block.properties.PropertyBool INPUT=net.minecraft.block.properties.PropertyBool.create("input");
    @Override protected net.minecraft.block.state.BlockStateContainer createBlockState(){return new net.minecraft.block.state.BlockStateContainer(this,FACING,INPUT);}
    @Override public IBlockState getActualState(IBlockState s,net.minecraft.world.IBlockAccess w,BlockPos p){
        TileEntity tile=w.getTileEntity(p);return s.withProperty(INPUT,!(tile instanceof IndustrialMonitor)||((IndustrialMonitor)tile).isOrigin());
    }
    @Override public void breakBlock(World w,BlockPos p,IBlockState s){VgaCable.broken(w,p);super.breakBlock(w,p,s);}
    @Override public TileEntity createNewTileEntity(World world, int meta) { return new IndustrialMonitor(); }
    @Override public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }
    @Override public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                             EnumHand hand, EnumFacing side, float x, float y, float z) {
        if (hand==EnumHand.MAIN_HAND && VgaCable.click(world,pos,player,side,x,y,z))return true;
        if (side != state.getValue(FACING)) return false;
        TileEntity tile = world.getTileEntity(pos);
        if (!(tile instanceof IndustrialMonitor)) return false;
        if (!player.isSneaking() && RackTile.openMonitor(world,pos,player))return true;
        if (player.isSneaking()) {
            if (!world.isRemote) player.openGui(IndustrialOC.instance, MonitorMenu.GUI, world, pos.getX(), pos.getY(), pos.getZ());
        } else if (world.isRemote) {
            IndustrialMonitor origin = ((IndustrialMonitor) tile).originMonitor();
            if (origin != null) IndustrialClient.openMonitor(origin);
        }
        return true;
    }
}
