package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.*;
import net.minecraft.util.*;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.*;
import net.minecraftforge.fml.common.network.simpleimpl.*;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.relauncher.Side;

public final class RackInteractions {
    static final SimpleNetworkWrapper NET=NetworkRegistry.INSTANCE.newSimpleChannel("oasm_patch");
    @SubscribeEvent public static void flushGuestPeripherals(net.minecraftforge.fml.common.gameevent.TickEvent.ServerTickEvent e){
        CaseWasm.flushPeripherals(net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance(),
            e.phase==net.minecraftforge.fml.common.gameevent.TickEvent.Phase.START);
    }
    @SubscribeEvent public static void flushRackInput(net.minecraftforge.fml.common.gameevent.TickEvent.WorldTickEvent e){
        if(e.phase==net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END && !e.world.isRemote)
            RackVideo.flushInput(e.world);
    }
    public static final class Aim implements IMessage {
        public void toBytes(ByteBuf b){} public void fromBytes(ByteBuf b){}
    }
    public static final class Handler implements IMessageHandler<Aim,IMessage>{
        public IMessage onMessage(Aim ignored,MessageContext ctx){EntityPlayerMP p=ctx.getServerHandler().player;
            p.getServerWorld().addScheduledTask(()->PatchLinks.get(p.world).unplugAimed(p));return null;}
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void broken(net.minecraftforge.event.world.BlockEvent.BreakEvent e){
        if(FireWire.device(e.getState().getBlock()))FireWire.broken(e.getWorld(),e.getPos());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void explosion(net.minecraftforge.event.world.ExplosionEvent.Detonate e){
        for(net.minecraft.util.math.BlockPos p:e.getAffectedBlocks())if(FireWire.device(e.getWorld().getBlockState(p).getBlock()))FireWire.broken(e.getWorld(),p);
    }
    @SubscribeEvent public static void empty(PlayerInteractEvent.RightClickEmpty e){
        if(e.getHand()==EnumHand.MAIN_HAND && e.getEntityPlayer().isSneaking())NET.sendToServer(new Aim());
    }
    @SubscribeEvent public static void item(PlayerInteractEvent.RightClickItem e){
        if(e.getHand()==EnumHand.MAIN_HAND && e.getWorld().isRemote && e.getEntityPlayer().isSneaking()
             && (e.getItemStack().getItem()==ServerRack.PATCH||e.getItemStack().getItem()==ServerRack.PERIPHERAL))NET.sendToServer(new Aim());
    }
    @SubscribeEvent public static void block(PlayerInteractEvent.RightClickBlock e){
        if(e.getHand()!=EnumHand.MAIN_HAND)return;
        boolean sneaking=e.getEntityPlayer().isSneaking();
        if(!sneaking && e.getItemStack().getItem()!=ServerRack.PERIPHERAL)return;
        if(e.getHitVec()!=null && e.getUseBlock()!=Event.Result.DENY && FireWire.click(e.getWorld(),e.getPos(),e.getFace(),e.getHitVec(),e.getEntityPlayer())){
            e.setCanceled(true);e.setCancellationResult(EnumActionResult.SUCCESS);return;
        }
        if(!sneaking)return;
        net.minecraft.block.Block block=e.getWorld().getBlockState(e.getPos()).getBlock();
        if(block==IndustrialOC.RACK || block==IndustrialOC.MONITOR || block==IndustrialOC.CASE || block==IndustrialOC.SIR
                || block==SatelliteRelay.MAST_PART){
            if(e.getUseBlock()!=Event.Result.DENY)e.setUseBlock(Event.Result.ALLOW);
        }else if(!e.getWorld().isRemote && e.getUseBlock()!=Event.Result.DENY && PatchLinks.get(e.getWorld()).unplugAimed(e.getEntityPlayer())){
            e.setCanceled(true);e.setCancellationResult(EnumActionResult.SUCCESS);}
    }
}
