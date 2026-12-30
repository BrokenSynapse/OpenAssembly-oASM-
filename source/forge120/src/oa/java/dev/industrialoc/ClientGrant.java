package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ArrayBlockingQueue;

public final class ClientGrant implements IMessage {
   static final int START = 1;
   static final int RENEW = 2;
   static final int STOP = 3;
   static final int PARK = 4;
   static final int FAILED = 5;
   String reason = "";

   static void failed(net.minecraft.server.level.ServerPlayer player, UUID machine, long panel, HybridTasks.App app, String reason) {
      failed(player, machine, panel, app, reason, UUID.randomUUID());
   }
   static void failed(net.minecraft.server.level.ServerPlayer player, UUID machine, long panel, HybridTasks.App app, String reason, UUID token) {
      ClientGrant message = new ClientGrant(token, machine, panel, app.id(), FAILED, 0, 0L, 0, 0);
      message.reason = app.name() + "   " + reason;
      RackInteractions.NET.sendTo(message, player);
   }
   static final int TEN = 1;
   static final int MAX_LOCAL = 4;
   static final ArrayBlockingQueue<ClientGrant> inbox = new ArrayBlockingQueue<>(32);
   static final long EXPIRY = 5000000000L;
   UUID token;
   UUID machine;
   int op;
   int app;
   int ports;
   boolean diskReady;
   int bandwidth;
   int raster;
   long fuel;
   long panel;
   ClientGrant.Import media;
   int video = 8388608;
   int mode = 1 + Resolution.tubeMode(MonitorModes.defaultIndex(true));
   int cards = 1;
   int limit = 1;
   int extraGpu = 0;
   List<GameAudio.Output> speakers = List.of();
   private static final Map<Object, Map<UUID, ClientGrant.Ack>> sessions = new WeakHashMap<>();

   public ClientGrant() {
   }

   ClientGrant(UUID var1, UUID var2, long var3, int var5, int var6, int var7, long var8, int var10, int var11) {
      this.token = var1;
      this.machine = var2;
      this.panel = var3;
      this.app = var5;
      this.op = var6;
      this.ports = var7;
      this.fuel = var8;
      this.bandwidth = var10;
      this.raster = var11;
   }

   static void register() {
      GameMedia.register();
      RackInteractions.NET.registerMessage(new ClientGrant.Receive(), ClientGrant.class, ClientGrant::new, 5, Dist.CLIENT);
      RackInteractions.NET.registerMessage(new ClientGrant.Confirm(), ClientGrant.Reply.class, ClientGrant.Reply::new, 6, Dist.DEDICATED_SERVER);
   }

   static UUID uuid(ByteBuf var0) {
      return new UUID(var0.readLong(), var0.readLong());
   }

   static void put(ByteBuf var0, UUID var1) {
      var0.writeLong(var1.getMostSignificantBits()).writeLong(var1.getLeastSignificantBits());
   }

   public void fromBytes(ByteBuf var1) {
      int var2 = var1.readableBytes() - 59;
      if (var2 >= 0 && var2 <= 1114) {
         this.token = uuid(var1);
         this.machine = uuid(var1);
         this.panel = var1.readLong();
         this.app = var1.readUnsignedByte();
         this.op = var1.readUnsignedByte();
         this.ports = var1.readUnsignedByte();
         this.diskReady = (this.ports & 64) != 0;
         this.ports &= ~64;
         this.fuel = var1.readLong();
         this.bandwidth = var1.readInt();
         this.raster = var1.readInt();
         if (this.op == FAILED) {
            if (var2 < 1 || var2 > 512 || (this.ports & 128) != 0) throw new IllegalArgumentException("Invalid launch error");
            this.reason = var1.readCharSequence(var2, java.nio.charset.StandardCharsets.UTF_8).toString();
            return;
         }
         if (this.app == HybridTasks.QUAKE.id() && (this.op == 1 || this.op == 2)) {
            if (var2 < 8) {
               throw new IllegalArgumentException("Missing video grant");
            }

            this.video = var1.readInt();
            this.mode = var1.readUnsignedByte();
            this.cards = var1.readUnsignedByte();
            this.limit = var1.readUnsignedByte();
            this.extraGpu = var1.readUnsignedByte();
            var2 -= 8;
            if (this.video <= 0 || this.video > 134217728 || this.mode > Resolution.WIDTHS.length * Resolution.RATIOS.length || this.cards > 32 || this.limit > 32 || this.extraGpu > 100) {
               throw new IllegalArgumentException("Invalid video grant");
            }
         }

         if (var2 != 0 && this.app != HybridTasks.DOOM.id() && this.app != HybridTasks.QUAKE.id()) {
            throw new IllegalArgumentException("Unexpected outputs");
         } else {
            if ((this.ports & 128) != 0) {
               this.ports &= 127;
               if (this.app != HybridTasks.DOOM.id() && this.app != HybridTasks.QUAKE.id() || this.op != 1 || var2 < 12) {
                  throw new IllegalArgumentException("Unexpected launch");
               }

               short var3 = var1.readUnsignedByte();
               short var4 = var1.readUnsignedByte();
               long var5 = var1.readLong();
               int var7 = var1.readUnsignedShort();
               if (var3 >= BootDrive.Model.values().length || var4 < 1 || var4 > 32 || var7 > 1024 || var7 > var2 - 12) {
                  throw new IllegalArgumentException("Invalid media grant");
               }

               byte[] var8 = new byte[var7];
               var1.readBytes(var8);
               this.media = new ClientGrant.Import(GameLaunch.parse(HybridTasks.app(this.app), var8), BootDrive.Model.values()[var3], var4, var5);
            }

            if (var1.readableBytes() <= 70 && var1.readableBytes() % 10 == 0) {
               ArrayList var9 = new ArrayList();

               while (var1.isReadable()) {
                  BlockPos var10 = BlockPos.of(var1.readLong());
                  short var11 = var1.readUnsignedByte();
                  short var6 = var1.readUnsignedByte();
                  if (var11 < 1 || var11 > 7 || var6 > 1) {
                     throw new IllegalArgumentException("Invalid speaker");
                  }

                  var9.add(new GameAudio.Output(var10, var11, var6));
               }

               this.speakers = List.copyOf(var9);
            } else {
               throw new IllegalArgumentException("Invalid speaker list");
            }
         }
      } else {
         throw new IllegalArgumentException("Invalid task grant");
      }
   }

   public void toBytes(ByteBuf var1) {
      put(var1, this.token);
      put(var1, this.machine);
      var1.writeLong(this.panel)
         .writeByte(this.app)
         .writeByte(this.op)
         .writeByte(this.ports | (this.media != null ? 128 : 0) | (this.diskReady ? 64 : 0))
         .writeLong(this.fuel)
         .writeInt(this.bandwidth)
         .writeInt(this.raster);
      if (this.op == FAILED) {
         var1.writeCharSequence(this.reason, java.nio.charset.StandardCharsets.UTF_8);
         return;
      }
      if (this.app == HybridTasks.QUAKE.id() && (this.op == 1 || this.op == 2)) {
         var1.writeInt(this.video).writeByte(this.mode).writeByte(this.cards).writeByte(this.limit).writeByte(this.extraGpu);
      }

      if (this.media != null) {
         byte[] var2 = this.media.launch.arguments();
         var1.writeByte(this.media.model.ordinal()).writeByte(this.media.lanes).writeLong(this.media.position).writeShort(var2.length).writeBytes(var2);
      }

      for (GameAudio.Output var3 : this.speakers) {
         var1.writeLong(var3.pos().asLong()).writeByte(var3.port()).writeByte(var3.speaker());
      }
   }

   static synchronized ClientGrant.Ack reserve(Object var0, UUID var1) {
      Map var2 = sessions.computeIfAbsent(var0, var0x -> new HashMap<>());
      if (var2.size() < 4 && !var2.containsKey(var1)) {
         ClientGrant.Ack var3 = new ClientGrant.Ack();
         var2.put(var1, var3);
         return var3;
      } else {
         return null;
      }
   }

   static synchronized void release(Object var0, UUID var1) {
      Map var2 = sessions.get(var0);
      if (var2 != null) {
         var2.remove(var1);
         if (var2.isEmpty()) {
            sessions.remove(var0);
         }
      }
   }

   static synchronized Ack session(Object player, UUID token) {
      Map<UUID, Ack> byToken = sessions.get(player);
      return byToken == null ? null : byToken.get(token);
   }

   static synchronized void confirm(Object var0, ClientGrant.Reply var1) {
      Map var2 = sessions.get(var0);
      ClientGrant.Ack var3 = var2 == null ? null : (ClientGrant.Ack)var2.get(var1.token);
      if (var3 != null && !var3.ended) {
         if (var1.running) {
            var3.last = System.nanoTime();
            var3.motor = (var1.activity & GameMedia.MOTOR) != 0;
            var3.activity |= var1.activity & 15;
         } else if (var1.activity == 1) {
            var3.advance = true;
         } else {
            var3.ended = true;
         }
      }
   }

   static final class Ack {
      volatile long last = System.nanoTime();
      volatile boolean advance;
      volatile boolean ended;
      boolean motor;
      int activity;
      final GameMedia.Assembly floppy = new GameMedia.Assembly();
   }

   public static final class Confirm implements IMessageHandler<ClientGrant.Reply, IMessage> {
      public IMessage onMessage(ClientGrant.Reply var1, net.minecraftforge.network.NetworkEvent.Context var2) {
         ClientGrant.confirm(var2.getSender(), var1);
         return null;
      }
   }

   record Import(GameLaunch launch, BootDrive.Model model, int lanes, long position) {
   }

   public static final class Receive implements IMessageHandler<ClientGrant, IMessage> {
      public IMessage onMessage(ClientGrant var1, net.minecraftforge.network.NetworkEvent.Context var2) {
         ClientGrant.inbox.offer(var1);
         return null;
      }
   }

   public static final class Reply implements IMessage {
      UUID token;
      boolean running;
      int activity;

      public Reply() {
      }

      Reply(UUID var1, boolean var2) {
         this.token = var1;
         this.running = var2;
      }

      public void fromBytes(ByteBuf var1) {
         if (var1.readableBytes() != 17) {
            throw new IllegalArgumentException("Invalid task response");
         } else {
            this.token = ClientGrant.uuid(var1);
            int flags = var1.readUnsignedByte();
            this.running = (flags & 1) != 0;
            this.activity = (flags >>> 1) & 31;
         }
      }

      public void toBytes(ByteBuf var1) {
         ClientGrant.put(var1, this.token);
         var1.writeByte((this.running ? 1 : 0) | (this.activity << 1));
      }
   }
}
