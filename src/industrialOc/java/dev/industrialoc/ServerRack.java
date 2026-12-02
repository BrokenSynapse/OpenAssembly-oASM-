package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.*;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import net.minecraft.creativetab.CreativeTabs;

public final class ServerRack extends FacingHardwareBlock {
    static final PropertyBool TOP=PropertyBool.create("top");
    static final Item ONE=module("chassis_1u"), TWO=module("chassis_2u"), FOUR=module("chassis_4u"), SWITCH=module("ethernet_switch"), PERIPHERAL=module("peripheral_cable").setMaxStackSize(64), VGA=module("vga_cable").setMaxStackSize(64), PATCH=module("patch_cable").setMaxStackSize(64);
    static final class ChassisItem extends Item {
        // Guest disks and checkpoints are server-owned; a packed chassis can exceed a network packet.
        @Override public net.minecraft.nbt.NBTTagCompound getNBTShareTag(ItemStack stack){
            net.minecraft.nbt.NBTTagCompound src=stack.getTagCompound();
            if(src==null)return null;
            net.minecraft.nbt.NBTTagCompound view=new net.minecraft.nbt.NBTTagCompound();
            if(src.hasKey("display"))view.setTag("display",src.getTag("display").copy());
            if(src.hasKey("Chassis"))view.setBoolean("Populated",true);
            return view;
        }
    }
    static Item module(String id){Item hardware=id.startsWith("chassis_")?new ChassisItem():new Item();return hardware.setRegistryName(IndustrialOC.ID,id).setUnlocalizedName(IndustrialOC.ID+"."+id).setMaxStackSize(1).setCreativeTab(CreativeTabs.REDSTONE);}
    static final int UNITS_PER_BLOCK=16, CAPACITY=2*UNITS_PER_BLOCK;
    static final double UNIT_HEIGHT=1.0/UNITS_PER_BLOCK;
    static double portY(int bay){return (bay+0.5)*UNIT_HEIGHT;}
    static int hitUnit(boolean top,float y){return (top?UNITS_PER_BLOCK:0)+Math.min(UNITS_PER_BLOCK-1,Math.max(0,(int)(y*UNITS_PER_BLOCK)));}
    static int units(Item i){return i==FOUR?4:i==TWO?2:i==ONE||i==SWITCH?1:0;}
    ServerRack(){setDefaultState(getDefaultState().withProperty(TOP,false));setHardness(3);setRegistryName(IndustrialOC.ID,"server_rack");setUnlocalizedName("industrialoc.server_rack");setCreativeTab(CreativeTabs.REDSTONE);}
    @Override protected BlockStateContainer createBlockState(){return new BlockStateContainer(this,FACING,TOP);}
    @Override public int getMetaFromState(IBlockState s){return super.getMetaFromState(s)|(s.getValue(TOP)?4:0);}
    @Override public IBlockState getStateFromMeta(int m){return super.getStateFromMeta(m&3).withProperty(TOP,(m&4)!=0);}
    @Override public boolean canPlaceBlockAt(World w,BlockPos p){return p.getY()<w.getHeight()-1 && super.canPlaceBlockAt(w,p) && w.getBlockState(p.up()).getBlock().isReplaceable(w,p.up());}
    @Override public void onBlockPlacedBy(World w,BlockPos p,IBlockState s,EntityLivingBase e,ItemStack i){w.setBlockState(p.up(),s.withProperty(TOP,true),3);}
    @Override public boolean hasTileEntity(IBlockState s){return true;}
    @Override public TileEntity createNewTileEntity(World w,int m){return (m&4)==0?new RackTile():new RackPowerTap();}
    @Override public EnumBlockRenderType getRenderType(IBlockState s){return EnumBlockRenderType.MODEL;}
    @Override public boolean isOpaqueCube(IBlockState s){return false;}
    @Override public boolean isFullCube(IBlockState s){return false;}
    @Override public Item getItemDropped(IBlockState s,java.util.Random r,int f){return s.getValue(TOP)?net.minecraft.init.Items.AIR:Item.getItemFromBlock(this);}
    @Override public void breakBlock(World w,BlockPos p,IBlockState s){
        TileEntity te=w.getTileEntity(p);
        if(!w.isRemote && te instanceof RackTile)((RackTile)te).dropAll();
        super.breakBlock(w,p,s);
        BlockPos other=s.getValue(TOP)?p.down():p.up();
        if(!w.isRemote && w.getBlockState(other).getBlock()==this && w.getBlockState(other).getValue(TOP)!=s.getValue(TOP))
            w.destroyBlock(other,s.getValue(TOP));
    }
    @Override public boolean onBlockActivated(World w,BlockPos p,IBlockState s,EntityPlayer player,EnumHand hand,EnumFacing side,float x,float y,float z){
        if(hand!=EnumHand.MAIN_HAND)return false;
        if(w.isRemote)return true;
        boolean top=s.getValue(TOP);
        TileEntity te=w.getTileEntity(top?p.down():p);
        if(!(te instanceof RackTile))return false;
        RackTile rack=(RackTile)te;EnumFacing front=s.getValue(FACING);
        int unit=hitUnit(top,y);
        double u=side==EnumFacing.NORTH?1-x:side==EnumFacing.SOUTH?x:side==EnumFacing.EAST?1-z:z;
        if(side==front.getOpposite() && player.isSneaking()){if(VgaCable.click(w,p,player,side,x,y,z))return true;if(!rack.portClick(player,unit,u,(top?1:0)+y))PatchLinks.get(w).unplugAimed(player);}
        else if(!player.isSneaking() || !PatchLinks.get(w).unplugAimed(player)){if(side==front)rack.frontClick(player,unit);}
        return true;
    }
    static void give(EntityPlayer p,ItemStack s){if(!p.inventory.addItemStackToInventory(s))p.dropItem(s,false);}
    static void say(EntityPlayer p,String s){p.sendStatusMessage(new net.minecraft.util.text.TextComponentString(s),true);}
}
