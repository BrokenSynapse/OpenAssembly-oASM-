package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickEmpty;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.minecraftforge.event.world.BlockEvent.BreakEvent;
import net.minecraftforge.event.world.ExplosionEvent.Detonate;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.eventhandler.Event.Result;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.common.gameevent.TickEvent.ServerTickEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.WorldTickEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;

public final class RackInteractions {
   static final SimpleNetworkWrapper NET = NetworkRegistry.INSTANCE.newSimpleChannel("oasm_patch");

   @SubscribeEvent
   public static void flushGuestPeripherals(ServerTickEvent e) {
      CaseWasm.flushPeripherals(FMLCommonHandler.instance().getMinecraftServerInstance(), e.phase == Phase.START);
   }

   @SubscribeEvent
   public static void flushRackInput(WorldTickEvent e) {
      if (e.phase == Phase.END && !e.world.field_72995_K) {
         RackVideo.flushInput(e.world);
         DriveSounds.tickWrites(e.world);
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public static void broken(BreakEvent e) {
      if (FireWire.device(e.getState().func_177230_c())) {
         FireWire.broken(e.getWorld(), e.getPos());
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public static void explosion(Detonate e) {
      for (BlockPos p : e.getAffectedBlocks()) {
         if (FireWire.device(e.getWorld().func_180495_p(p).func_177230_c())) {
            FireWire.broken(e.getWorld(), p);
         }
      }
   }

   @SubscribeEvent
   public static void empty(RightClickEmpty e) {
      if (e.getHand() == EnumHand.MAIN_HAND && e.getEntityPlayer().func_70093_af()) {
         NET.sendToServer(new RackInteractions.Aim());
      }
   }

   @SubscribeEvent
   public static void item(RightClickItem e) {
      if (e.getHand() == EnumHand.MAIN_HAND
         && e.getWorld().field_72995_K
         && e.getEntityPlayer().func_70093_af()
         && (Wiring.equivalent(e.getItemStack().func_77973_b()) == ServerRack.PATCH || e.getItemStack().func_77973_b() == ServerRack.PERIPHERAL)) {
         NET.sendToServer(new RackInteractions.Aim());
      }
   }

   @SubscribeEvent
   public static void block(RightClickBlock e) {
      if (!Wiring.interact(e)) {
         if (e.getHand() == EnumHand.MAIN_HAND) {
            boolean sneaking = e.getEntityPlayer().func_70093_af();
            if (sneaking || e.getItemStack().func_77973_b() == ServerRack.PERIPHERAL) {
               if (e.getHitVec() != null
                  && e.getUseBlock() != Result.DENY
                  && FireWire.click(e.getWorld(), e.getPos(), e.getFace(), e.getHitVec(), e.getEntityPlayer())) {
                  e.setCanceled(true);
                  e.setCancellationResult(EnumActionResult.SUCCESS);
               } else if (sneaking) {
                  Block block = e.getWorld().func_180495_p(e.getPos()).func_177230_c();
                  if (block != IndustrialOC.RACK
                     && !(block instanceof DesktopCaseBlock)
                     && IndustrialOC.panelBlock(block) != IndustrialOC.MONITOR
                     && block != IndustrialOC.CASE
                     && block != IndustrialOC.SIR
                     && block != SatelliteRelay.MAST_PART) {
                     if (!e.getWorld().field_72995_K && e.getUseBlock() != Result.DENY && PatchLinks.get(e.getWorld()).unplugAimed(e.getEntityPlayer())) {
                        e.setCanceled(true);
                        e.setCancellationResult(EnumActionResult.SUCCESS);
                     }
                  } else if (e.getUseBlock() != Result.DENY) {
                     e.setUseBlock(Result.ALLOW);
                  }
               }
            }
         }
      }
   }

   public static final class Aim implements IMessage {
      public void toBytes(ByteBuf b) {
      }

      public void fromBytes(ByteBuf b) {
      }
   }

   public static final class Handler implements IMessageHandler<RackInteractions.Aim, IMessage> {
      public IMessage onMessage(RackInteractions.Aim ignored, MessageContext ctx) {
         EntityPlayerMP p = ctx.getServerHandler().field_147369_b;
         p.func_71121_q().func_152344_a(() -> PatchLinks.get(p.field_70170_p).unplugAimed(p));
         return null;
      }
   }
}
