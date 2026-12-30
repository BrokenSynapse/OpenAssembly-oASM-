package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.network.NetworkRegistry;

import io.netty.buffer.ByteBuf;

public final class AudioWire implements IMessage {
   static final Packets NET = new Packets("ioc_audio");
   BlockPos origin;
   long now;
   int dimension;
   CompoundTag data;

   static void init() {
      NET.registerMessage(new AudioWire.Receiver(), AudioWire.class, AudioWire::new, 0, Dist.CLIENT);
   }

   static void silence(BlockEntity t, RecordDeck d) {
      broadcast(t, d, true);
   }

   static void send(BlockEntity t, RecordDeck d) {
      broadcast(t, d, false);
   }

   private static void broadcast(BlockEntity t, RecordDeck d, boolean silence) {
      if (t.getLevel() instanceof ServerLevel && !d.output.isEmpty()) {
         AudioWire m = new AudioWire();
         m.origin = t.getBlockPos();
         m.now = t.getLevel().getGameTime();
         m.dimension = t.getLevel().dimension().location().toString().hashCode();
         m.data = d.save();
         if (silence) {
            m.data.putString("state", "stopped");
         }

         NET.sendToAllAround(m, new net.minecraftforge.network.PacketDistributor.TargetPoint( d.sink.getX() + 0.5, d.sink.getY() + 0.5, d.sink.getZ() + 0.5, 80.0,t.getLevel().dimension()));
      }
   }

   public void toBytes(ByteBuf b) {
      WorldPosition.write(b, this.origin);
      b.writeLong(this.now).writeInt(this.dimension);
      new net.minecraft.network.FriendlyByteBuf(b).writeNbt(this.data);
   }

   public void fromBytes(ByteBuf b) {
      this.origin = WorldPosition.read(b);
      this.now = b.readLong();
      this.dimension = b.readInt();
      this.data = new net.minecraft.network.FriendlyByteBuf(b).readNbt();
   }

   public static final class Receiver implements IMessageHandler<AudioWire, IMessage> {
      public IMessage onMessage(AudioWire msg, net.minecraftforge.network.NetworkEvent.Context ctx) {
         ClientRecordDeck.receive(msg);
         return null;
      }
   }
}
