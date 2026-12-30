package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.TickEvent.LevelTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickEmpty;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.minecraftforge.event.level.BlockEvent.BreakEvent;
import net.minecraftforge.event.level.ExplosionEvent.Detonate;
import net.minecraftforge.eventbus.api.Event.Result;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import net.minecraftforge.network.NetworkRegistry;

import io.netty.buffer.ByteBuf;

public final class RackInteractions {
   static final Packets NET = new Packets("oasm_patch");

   @SubscribeEvent
   public static void flushGuestPeripherals(ServerTickEvent e) {
      CaseWasm.flushPeripherals(e.getServer(), e.phase == Phase.START);
   }

   @SubscribeEvent
   public static void flushRackInput(LevelTickEvent e) {
      if (e.phase == Phase.END && !e.level.isClientSide) {
         RackVideo.flushInput(e.level);
         DriveSounds.tickWrites(e.level);
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public static void broken(BreakEvent e) {
      if (FireWire.device(e.getState().getBlock())) {
         if(e.getLevel() instanceof net.minecraft.world.level.Level w) FireWire.broken(w, e.getPos());
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public static void explosion(Detonate e) {
      for (BlockPos p : e.getAffectedBlocks()) {
         if (FireWire.device(e.getLevel().getBlockState(p).getBlock())) {
            FireWire.broken(e.getLevel(), p);
         }
      }
   }

   @SubscribeEvent
   public static void empty(RightClickEmpty e) {
      if (e.getHand() == InteractionHand.MAIN_HAND && e.getEntity().isShiftKeyDown()) {
         NET.sendToServer(new RackInteractions.Aim());
      }
   }

   @SubscribeEvent
   public static void item(RightClickItem e) {
      if (e.getHand() == InteractionHand.MAIN_HAND
         && e.getLevel().isClientSide
         && e.getEntity().isShiftKeyDown()
         && (Wiring.equivalent(e.getItemStack().getItem()) == ServerRack.PATCH || e.getItemStack().getItem() == ServerRack.PERIPHERAL)) {
         NET.sendToServer(new RackInteractions.Aim());
      }
   }

   @SubscribeEvent
   public static void block(RightClickBlock e) {
      if (!Wiring.interact(e)) {
         if (e.getHand() == InteractionHand.MAIN_HAND) {
            boolean sneaking = e.getEntity().isShiftKeyDown();
            if (sneaking || e.getItemStack().getItem() == ServerRack.PERIPHERAL) {
               if (e.getHitVec().getLocation() != null
                  && e.getUseBlock() != Result.DENY
                  && FireWire.click(e.getLevel(), e.getPos(), e.getFace(), e.getHitVec().getLocation(), e.getEntity())) {
                  e.setCanceled(true);
                  e.setCancellationResult(InteractionResult.SUCCESS);
               } else if (sneaking) {
                  Block block = e.getLevel().getBlockState(e.getPos()).getBlock();
                  if (block != IndustrialOC.RACK
                     && !(block instanceof DesktopCaseBlock)
                     && IndustrialOC.panelBlock(block) != IndustrialOC.MONITOR
                     && block != IndustrialOC.CASE
                     && block != IndustrialOC.SIR
                     && block != SatelliteRelay.MAST_PART) {
                     if (!e.getLevel().isClientSide && e.getUseBlock() != Result.DENY && PatchLinks.get(e.getLevel()).unplugAimed(e.getEntity())) {
                        e.setCanceled(true);
                        e.setCancellationResult(InteractionResult.SUCCESS);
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
      public IMessage onMessage(RackInteractions.Aim ignored, net.minecraftforge.network.NetworkEvent.Context ctx) {
         ServerPlayer p = ctx.getSender();
         p.getServer().execute(() -> PatchLinks.get(p.level()).unplugAimed(p));
         return null;
      }
   }
}
