package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.NetworkRegistry.TargetPoint;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

public final class AudioWire implements IMessage {
   static final SimpleNetworkWrapper NET = NetworkRegistry.INSTANCE.newSimpleChannel("ioc_audio");
   BlockPos origin;
   long now;
   int dimension;
   NBTTagCompound data;

   static void init() {
      NET.registerMessage(AudioWire.Receiver.class, AudioWire.class, 0, Side.CLIENT);
   }

   static void silence(TileEntity t, RecordDeck d) {
      broadcast(t, d, true);
   }

   static void send(TileEntity t, RecordDeck d) {
      broadcast(t, d, false);
   }

   private static void broadcast(TileEntity t, RecordDeck d, boolean silence) {
      if (t.func_145831_w() instanceof WorldServer && !d.output.isEmpty()) {
         AudioWire m = new AudioWire();
         m.origin = t.func_174877_v();
         m.now = t.func_145831_w().func_82737_E();
         m.dimension = t.func_145831_w().field_73011_w.getDimension();
         m.data = d.save();
         if (silence) {
            m.data.func_74778_a("state", "stopped");
         }

         NET.sendToAllAround(m, new TargetPoint(m.dimension, d.sink.func_177958_n() + 0.5, d.sink.func_177956_o() + 0.5, d.sink.func_177952_p() + 0.5, 80.0));
      }
   }

   public void toBytes(ByteBuf b) {
      WorldPosition.write(b, this.origin);
      b.writeLong(this.now).writeInt(this.dimension);
      ByteBufUtils.writeTag(b, this.data);
   }

   public void fromBytes(ByteBuf b) {
      this.origin = WorldPosition.read(b);
      this.now = b.readLong();
      this.dimension = b.readInt();
      this.data = ByteBufUtils.readTag(b);
   }

   public static final class Receiver implements IMessageHandler<AudioWire, IMessage> {
      public IMessage onMessage(AudioWire msg, MessageContext ctx) {
         ClientRecordDeck.receive(msg);
         return null;
      }
   }
}
