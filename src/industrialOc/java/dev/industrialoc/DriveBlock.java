package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.block.state.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;

class DriveBlock extends FacingHardwareBlock {
    // Two adjacent half-blocks can meet at the shared block boundary.
    static final net.minecraft.block.properties.PropertyBool HIGH=net.minecraft.block.properties.PropertyBool.create("raised");
    DriveBlock(){setDefaultState(getDefaultState().withProperty(HIGH,false));}
    protected BlockStateContainer createBlockState(){return new BlockStateContainer(this,FACING,HIGH);}
    public int getMetaFromState(IBlockState s){return super.getMetaFromState(s)|(s.getValue(HIGH)?4:0);}
    public IBlockState getStateFromMeta(int m){return super.getStateFromMeta(m&3).withProperty(HIGH,(m&4)!=0);}
    public IBlockState getStateForPlacement(World w,BlockPos p,EnumFacing side,float x,float y,float z,int meta,net.minecraft.entity.EntityLivingBase actor){
        return super.getStateForPlacement(w,p,side,x,y,z,meta,actor).withProperty(HIGH,side==EnumFacing.DOWN||side.getAxis().isHorizontal()&&y>.5);
    }
    public AxisAlignedBB getBoundingBox(IBlockState s,IBlockAccess w,BlockPos p){
        double inset=this==IndustrialOC.FLOPPY?.125:.0625;
        return new AxisAlignedBB(inset,0,inset,1-inset,this==IndustrialOC.STACK?.5:.25,1-inset);
    }
    public boolean isFullCube(IBlockState s){return false;}
    public boolean isOpaqueCube(IBlockState s){return false;}
    public EnumBlockRenderType getRenderType(IBlockState s){return EnumBlockRenderType.MODEL;}
    public TileEntity createNewTileEntity(World w,int m){return this==IndustrialOC.STACK?OcPlatform.stack():this==IndustrialOC.FLOPPY?OcPlatform.floppy():IndustrialOC.HAS_OC?OcPlatform.optical():new NativeTray();}
    public boolean onBlockActivated(World w,BlockPos p,IBlockState s,EntityPlayer player,EnumHand hand,EnumFacing side,float x,float y,float z){
        Block held=Block.getBlockFromItem(player.getHeldItem(hand).getItem());
        if(held instanceof DriveBlock){
            if(this==IndustrialOC.STACK || IndustrialOC.STACK==null || held==this || side!=EnumFacing.UP)return false;
            if(!w.isRemote && player.canPlayerEdit(p,side,player.getHeldItem(hand))){
                TileEntity old=w.getTileEntity(p);if(!(old instanceof DiscMenu.Tray))return false;
                net.minecraft.nbt.NBTTagCompound data=old.writeToNBT(new net.minecraft.nbt.NBTTagCompound());
                if(!w.setBlockState(p,IndustrialOC.STACK.getDefaultState().withProperty(FACING,s.getValue(FACING)).withProperty(HIGH,this==IndustrialOC.FLOPPY),3))return false;
                PairedDrive pair=(PairedDrive)w.getTileEntity(p);
                if(this==IndustrialOC.FLOPPY)pair.readFromNBT(data);else pair.restoreOptical(data);
                pair.markDirty();if(!player.capabilities.isCreativeMode)player.getHeldItem(hand).shrink(1);
            }
            return true;
        }
        if(this==IndustrialOC.STACK && ((y<.25)==s.getValue(HIGH))){
            if(!w.isRemote)player.openGui(IndustrialOC.instance,22,w,p.getX(),p.getY(),p.getZ());return true;
        }
        if(!w.isRemote)player.openGui(IndustrialOC.instance,DiscMenu.GUI,w,p.getX(),p.getY(),p.getZ());return true;
    }
    public void getDrops(net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> drops,IBlockAccess world,BlockPos pos,IBlockState state,int fortune){
        if(this==IndustrialOC.STACK){
            drops.add(new net.minecraft.item.ItemStack(IndustrialOC.CDROM));drops.add(new net.minecraft.item.ItemStack(IndustrialOC.FLOPPY));
        }else super.getDrops(drops,world,pos,state,fortune);
    }
    public void breakBlock(World w,BlockPos p,IBlockState s){
        TileEntity t=w.getTileEntity(p);if(!w.isRemote && w.getBlockState(p).getBlock()!=IndustrialOC.STACK && t instanceof DiscMenu.Tray){
            DiscMenu.Tray tray=(DiscMenu.Tray)t;net.minecraft.item.ItemStack media=tray.medium();
            if(!media.isEmpty()){tray.medium(net.minecraft.item.ItemStack.EMPTY);net.minecraft.inventory.InventoryHelper.spawnItemStack(w,p.getX(),p.getY(),p.getZ(),media);}
        }
        if(!w.isRemote && this==IndustrialOC.STACK && t instanceof PairedDrive){
            PairedDrive pair=(PairedDrive)t;net.minecraft.item.ItemStack disk=pair.floppy.medium();
            if(!disk.isEmpty()){pair.floppy.medium(net.minecraft.item.ItemStack.EMPTY);net.minecraft.inventory.InventoryHelper.spawnItemStack(w,p.getX(),p.getY(),p.getZ(),disk);}
        }
        super.breakBlock(w,p,s);
    }
}
