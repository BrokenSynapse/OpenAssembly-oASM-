package dev.industrialoc;
import net.minecraftforge.fml.common.network.simpleimpl.*;

import io.netty.buffer.ByteBuf;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.relauncher.Side;

/** A private game can request spindle time and use its save slots. It
 * never chooses a machine, exports its game disk, or gets a filesystem. */
/** Synchronizes removable save media. Keep player-imported game assets outside this protocol. */
public final class GameMedia {
   static final int MOTOR = 16, STREAM = 8, SEEK = 4, WRITE = 2, READ = 1;
   static final int MAX = 1048684, CHUNK = 16384;
   static int head(int flags) {
      return (flags & 7) | ((flags & STREAM) == 0 ? 0 : (65536 << 10));
   }

   static void register() {
      RackInteractions.NET.registerMessage((IMessageHandler<Part,IMessage>)(part, context) -> {
         ClientGrant.Ack ack = ClientGrant.session(context.getServerHandler().field_147369_b, part.token);
         if (ack != null && !ack.ended) ack.floppy.accept(part);
         return null;
      }, Part.class, 7, Side.SERVER);
      RackInteractions.NET.registerMessage((IMessageHandler<Result,IMessage>)(result, context) -> {
         PrivateDesktop.receiveMedia(result);
         return null;
      }, Result.class, 8, Side.CLIENT);
   }

   public static final class Part implements IMessage {
      UUID token;
      int serial, total, offset;
      byte[] data;

      public void fromBytes(ByteBuf b) {
         token = ClientGrant.uuid(b);
         serial = b.readInt();
         total = b.readInt();
         offset = b.readInt();
         if (serial <= 0 || total < 7 || total > MAX || offset < 0 || offset >= total
               || offset % CHUNK != 0 || b.readableBytes() != Math.min(CHUNK, total - offset)) {
            throw new IllegalArgumentException("Invalid game save fragment");
         }
         data = new byte[b.readableBytes()];
         b.readBytes(data);
      }
      public void toBytes(ByteBuf b) {
         ClientGrant.put(b, token);
         b.writeInt(serial).writeInt(total).writeInt(offset).writeBytes(data);
      }
   }

   public static final class Result implements IMessage {
      UUID token;
      int serial, status;
      byte[] data = new byte[0];

      public void fromBytes(ByteBuf b) {
         token = ClientGrant.uuid(b);
         serial = b.readInt();
         status = b.readInt();
         if (status > CHUNK || b.readableBytes() != Math.max(0, status)) {
            throw new IllegalArgumentException("Invalid game save response");
         }
         data = new byte[b.readableBytes()];
         b.readBytes(data);
      }
      public void toBytes(ByteBuf b) {
         ClientGrant.put(b, token);
         b.writeInt(serial).writeInt(status).writeBytes(data);
      }
   }

   // At most one incomplete or unanswered operation per live grant.
   static final class Assembly {
      int serial, received;
      byte[] request;
      boolean complete() { return request != null && received == request.length; }
      void accept(Part part) {
         if (complete()) return;
         if (part.offset == 0 && part.serial > serial) {
            received = 0;
            serial = part.serial;
            request = new byte[part.total];
         }
         if (part.serial != serial || part.offset != received || request == null || part.total != request.length) return;
         System.arraycopy(part.data, 0, request, received, part.data.length);
         received += part.data.length;
      }
   }

   static Removable.Request validate(byte[] data, HybridTasks.App app) throws IOException {
      if (app != HybridTasks.DOOM && app != HybridTasks.QUAKE) throw new Removable.Error(-4);
      Removable.Request r = Removable.Request.parse(data);
      boolean doom = app == HybridTasks.DOOM;
      String path = r.path();
      if (r.op() == 6 && path.isEmpty() && r.offset() == 0) return r;
      if (r.id() < 2 || r.id() > 96 || path.length() < 38 || path.charAt(36) != '/') throw new Removable.Error(-4);
      // Removable verifies the full UUID against the currently inserted disk.
      String name = path.substring(37);
      if (r.op() == 7 && r.offset() == 0 && name.equals(doom ? "doom" : "quake")) return r;
      if ((r.op() == 8 || r.op() == 9 && r.offset() == 0 && r.bytes().length >= 64)
            && name.matches(doom ? "doomsav[0-5]\\.dsg" : "quake([0-9]|1[0-9]|20)\\.sav")) return r;
      throw new Removable.Error(-4);
   }

   static void answer(Assembly assembly, UUID token, HybridTasks.App app, CaseWasm vm, EntityPlayerMP player) {
      Result reply = new Result();
      reply.token = token;
      reply.serial = assembly.serial;
      try {
         Removable.Request request = validate(assembly.request, app);
         byte[] data = Removable.run(request, Removable.fixed(vm), Removable.bays(vm));
         if (data.length > CHUNK) throw new Removable.Error(-4);
         reply.status = data.length;
         reply.data = data;
      } catch (Removable.Error e) {
         reply.status = e.code;
      } catch (IOException | RuntimeException e) {
         reply.status = -4;
      } finally {
         assembly.request = null;
      }
      RackInteractions.NET.sendTo(reply, player);
   }

   // The worker only publishes a request and consumes its response. Packet
   // sends and timeouts run on client ticks, never blocking either game loop.
   static final class Client {
      private volatile byte[] pending;
      private volatile Result result;
      private int serial;
      private long sentAt;

      void begin(byte[] request, HybridTasks.App app) throws IOException {
         validate(request, app);
         pending = request;
      }

      void tick(UUID token) {
         send(token, RackInteractions.NET::sendToServer);
      }

      synchronized void send(UUID token, java.util.function.Consumer<Part> transport) {
         byte[] request = pending;
         if (request == null || result != null) return;
         if (sentAt != 0) {
            if (System.nanoTime() - sentAt > 10_000_000_000L) {
               Result timeout = new Result();
               timeout.status = -4;
               result = timeout;
            }
            return;
         }
         sentAt = System.nanoTime();
         serial++;
         for (int i = 0; i < request.length; i += CHUNK) {
            Part part = new Part();
            part.token = token;
            part.serial = serial;
            part.offset = i;
            part.total = request.length;
            part.data = Arrays.copyOfRange(request, i, Math.min(i + CHUNK, request.length));
            transport.accept(part);
         }
      }

      void receive(Result reply) {
         if (pending != null && reply.serial == serial && result == null) result = reply;
      }

      synchronized boolean resume(NBTTagCompound state) {
         if (pending == null) return true;
         Result reply = result;
         if (reply == null) return false;
         state.func_74768_a("Reply", reply.status);
         state.func_82580_o("RmReply");
         if (reply.data.length != 0) state.func_74773_a("RmReply", reply.data);
         pending = null;
         sentAt = 0;
         result = null;
         return true;
      }
   }
}
