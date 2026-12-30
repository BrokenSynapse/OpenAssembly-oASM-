package dev.industrialoc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

class MachineBlock extends Block implements EntityBlock {
    MachineBlock(){super(Properties.of().strength(2).dynamicShape().noOcclusion().isViewBlocking((s,w,p)->false));}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){
        var type=ForgeContent.types.get(ForgeContent.part(s));
        return type==null?null:type.create(p,s);
    }
    // EntityBlock alone doesn't forward the server's drive events to the block entity.
    @Override public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int event, int data) {
        BlockEntity tile = level.getBlockEntity(pos);
        return tile != null && tile.triggerEvent(event, data);
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState s,BlockEntityType<T> type){
        return (world,p,state,t)->{
            if(t instanceof RackTile v)v.tick();
            else if(t instanceof PoweredHardware v)v.tick();
            else if(t instanceof GaugeDisplay.Port v)v.tick();
            else if(t instanceof PanelIO.Port v)v.tick();
            else if(t instanceof PairedDrive v)v.deck().tick(v);
            else if(t instanceof OpticalTray v)v.tick();
            else if(t instanceof NativeCase v)v.tick();
            else if(t instanceof NativeTray v)v.tick();
            else if(t instanceof NativePanel v)v.tick();
        };
    }
    @Override public java.util.List<net.minecraft.world.item.ItemStack> getDrops(BlockState state,net.minecraft.world.level.storage.loot.LootParams.Builder params){
        var drops=NonNullList.<net.minecraft.world.item.ItemStack>create();
        if(this instanceof DriveBlock drive)drive.getDrops(drops,params.getLevel(),BlockPos.ZERO,state,0);
        else if(this instanceof SizedRack rack){
            if(!state.getValue(ServerRack.TOP))drops.add(rack.getItem(params.getLevel(),BlockPos.ZERO,state));
        }else if(!(this instanceof DesktopCaseBlock) && asItem()!=net.minecraft.world.item.Items.AIR)drops.add(new net.minecraft.world.item.ItemStack(this));
        return drops;
    }
    public boolean canPlaceBlockAt(Level w,BlockPos p){return w.isInWorldBounds(p);}
    public BlockState getStateForPlacement(Level w,BlockPos p,Direction d,float x,float y,float z,int m,LivingEntity e){return defaultBlockState();}
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        var p=ctx.getClickedPos();var v=ctx.getClickLocation().subtract(Vec3.atLowerCornerOf(p));
        if(!canPlaceBlockAt(ctx.getLevel(),p))return null;
        return ctx.getPlayer()==null?defaultBlockState():getStateForPlacement(ctx.getLevel(),p,ctx.getClickedFace(),(float)v.x,(float)v.y,(float)v.z,0,ctx.getPlayer());
    }
    @Override public void onRemove(BlockState s,Level w,BlockPos p,BlockState to,boolean moved){
        if(!s.is(to.getBlock()))breakBlock(w,p,s);
        super.onRemove(s,w,p,to,moved);
    }
    public void breakBlock(Level w,BlockPos p,BlockState s){}
    public AABB getBoundingBox(BlockState s,BlockGetter w,BlockPos p){return new AABB(0,0,0,1,1,1);}
    public AABB getCollisionBoundingBox(BlockState s,BlockGetter w,BlockPos p){return getBoundingBox(s,w,p);}
    @Override public VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx){return Shapes.create(getBoundingBox(s,w,p));}
    @Override public VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx){
        var box=getCollisionBoundingBox(s,w,p);return box==null?Shapes.empty():Shapes.create(box);
    }
    public boolean onBlockActivated(Level w,BlockPos p,BlockState s,Player player,InteractionHand hand,Direction d,float x,float y,float z){return false;}
    @Override public InteractionResult use(BlockState s,Level w,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){
        var v=hit.getLocation().subtract(Vec3.atLowerCornerOf(p));
        return onBlockActivated(w,p,s,player,hand,hit.getDirection(),(float)v.x,(float)v.y,(float)v.z)?InteractionResult.sidedSuccess(w.isClientSide):InteractionResult.PASS;
    }
}
