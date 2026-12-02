package dev.industrialoc;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.*;
import net.minecraftforge.fml.common.registry.GameRegistry;

/** Forge-only case, optical tray and adjacent terminal for installations without OC. */
final class NativeHardwareBlock extends FacingHardwareBlock {
    final int kind;
    NativeHardwareBlock(int kind){this.kind=kind;setHardness(2);}
    static void init(IndustrialOC mod){
        GameRegistry.registerTileEntity(NativePanel.class,new ResourceLocation(IndustrialOC.ID,"native_panel"));
        GameRegistry.registerTileEntity(NativeCase.class,new ResourceLocation(IndustrialOC.ID,"case"));
        GameRegistry.registerTileEntity(NativeTray.class,new ResourceLocation(IndustrialOC.ID,"cdrom"));
        NetworkRegistry.INSTANCE.registerGuiHandler(mod,new NativeMenu.Handler());
    }
    @Override protected net.minecraft.block.state.BlockStateContainer createBlockState(){
        return new net.minecraft.block.state.BlockStateContainer(this,FACING);
    }
    @Override public TileEntity createNewTileEntity(World world,int meta){return kind==0?new NativeCase():kind==2?new NativeTray():kind==3?new NativePanel():null;}
    @Override public boolean hasTileEntity(IBlockState state){return kind==0||kind==2||kind==3;}
    @Override public EnumBlockRenderType getRenderType(IBlockState state){return EnumBlockRenderType.MODEL;}
    static NativeCase computer(World world,BlockPos pos){
        if(world.getTileEntity(pos) instanceof NativeCase)return (NativeCase)world.getTileEntity(pos);
        if(world.getBlockState(pos).getBlock()!=IndustrialOC.MONITOR)return null;
        return BusCable.connected(world,pos,NativeCase.class);
    }
    @Override public boolean onBlockActivated(World world,BlockPos pos,IBlockState state,EntityPlayer player,EnumHand hand,EnumFacing side,float x,float y,float z){
        if(kind==0 && PatchLinks.clickExternal(world,pos,state,player,hand,side,x,y,z))return true;
        if(kind==2){
            if(!world.isRemote)player.openGui(IndustrialOC.instance,DiscMenu.GUI,world,pos.getX(),pos.getY(),pos.getZ());
            return true;
        }
        if (kind==3 && hand==EnumHand.MAIN_HAND && VgaCable.click(world,pos,player,side,x,y,z))return true;
        if(kind==3 && RackTile.openMonitor(world,pos,player))return true;
        if(computer(world,pos)==null)return false;
        if(!world.isRemote)player.openGui(IndustrialOC.instance,kind,world,pos.getX(),pos.getY(),pos.getZ());
        return true;
    }
    @Override public void breakBlock(World world,BlockPos pos,IBlockState state){
        if(kind==0)PatchLinks.breakExternal(world,pos);
        if(kind==3)VgaCable.broken(world,pos);
        TileEntity tile=world.getTileEntity(pos);
        if(!world.isRemote && tile instanceof NativeCase)((NativeCase)tile).drop();
        if(!world.isRemote && tile instanceof NativeTray)InventoryHelper.spawnItemStack(world,pos.getX(),pos.getY(),pos.getZ(),((NativeTray)tile).disc);
        super.breakBlock(world,pos,state);
    }
}
