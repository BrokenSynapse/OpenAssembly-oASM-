package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class GameAudio {
   final ArrayBlockingQueue<GameAudio.Effect> pending = new ArrayBlockingQueue<>(24);
   Set<Integer> localEffects = Set.of();
   static final Map<CaseWasm, GameAudio> channels = new WeakHashMap<>();
   static final Set<Integer> known = new HashSet<>();
   static final int[] angle;
   static final String[] channel;

   static int post(GuestBus var0, int var1, int var2) {
      return var0.audio != null
            && (known.contains(var1) || var0.audio.localEffects.contains(var1))
            && var0.audio.pending.offer(new GameAudio.Effect(var1, var2))
         ? 1
         : 0;
   }

   static synchronized void pump(CaseWasm var0, IocClock var1) {
      if (var0.hardware instanceof RackBlade var2) {
         GameAudio var20 = channels.computeIfAbsent(var0, var0x -> new GameAudio());
         var1.audio = var20;
         if (!var20.pending.isEmpty()) {
            Level var4 = var2.rack.getLevel();
            if (var4 != null && !var4.isClientSide && var2.rack.powered) {
               List var5 = outputs(var4, var2);

               GameAudio.Effect var6;
               while ((var6 = var20.pending.poll()) != null) {
                  if (!var5.isEmpty()) {
                     double[] var7 = mix(var6.mix, var5);

                     for (int var8 = 0; var8 < var7.length; var8++) {
                        if (var7[var8] > 0.015) {
                           BlockPos var9 = ((GameAudio.Output)var5.get(var8)).pos;
                           double var10 = var9.getX() + 0.5;
                           double var12 = var9.getY() + (var4.getBlockState(var9).getBlock() instanceof DeskAudio ? 0.2 : 0.5);
                           double var14 = var9.getZ() + 0.5;
                           BlockState var16 = var4.getBlockState(var9);
                           if (var16.getBlock() == IndustrialOC.CRT) {
                              Vec3 var17 = CrtDesk.point(
                                 var9,
                                 ((Direction)var16.getValue(FacingHardwareBlock.FACING)).getOpposite(),
                                 ((GameAudio.Output)var5.get(var8)).speaker,
                                 false
                              );
                              var10 = var17.x;
                              var12 = var17.y;
                              var14 = var17.z;
                           }

                           ClientboundSoundPacket var21 = new ClientboundSoundPacket(net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(new net.minecraft.resources.ResourceLocation("industrialoc:games/" + Integer.toHexString(var6.id)))), SoundSource.RECORDS, var10, var12, var14, (float)var7[var8], 1.0F, java.util.concurrent.ThreadLocalRandom.current().nextLong());

                           for (ServerPlayer var19 : var4.getServer().getPlayerList().getPlayers()) {
                              if (var19.level() == var4 && var19.distanceToSqr(var10, var12, var14) < 324.0) {
                                 var19.connection.send(var21);
                              }
                           }
                        }
                     }
                  }
               }
            } else {
               var20.pending.clear();
            }
         }
      }
   }

   static List<GameAudio.Output> outputs(Level var0, RackBlade var1) {
      ArrayList var2 = new ArrayList();
      PatchLinks var3 = PatchLinks.get(var0);

      for (Backplane.Jack var5 : Backplane.of(var1).jacks) {
         if (var5.port() >= 40) {
            PatchLinks.End var6 = var1.rack.port(var1, var5.port());
            PatchLinks.End var7 = sink(var0, var3, var6);
            if (var7 != null) {
               if (var7.bay == -8) {
                  var2.add(new GameAudio.Output(var7.pos, var2.size() + 1, var7.port));
               } else {
                  boolean var8 = var7.bay == -9;
                  RackBlade var9 = var8 ? null : var7.blade(var0);
                  if (var8 || var9 != null && var9.rack.powered) {
                     ArrayList var10 = new ArrayList();

                     for (int var11 = 1; var11 <= 7; var11++) {
                        PatchLinks.End var12 = sink(var0, var3, var8 ? Wiring.fixed(var7.pos, -9, var11, Direction.NORTH) : var9.rack.port(var9, var11));
                        if (var12 != null && var12.bay == -8) {
                           var10.add(new GameAudio.Output(var12.pos, var11, var12.port));
                        }
                     }

                     if (!var10.isEmpty()) {
                        return var10;
                     }
                  }
               }
            }
         }
      }

      return var2.subList(0, Math.min(7, var2.size()));
   }

   static PatchLinks.End sink(Level var0, PatchLinks var1, PatchLinks.End var2) {
      PatchLinks.Link var3 = var1.occupied(var2);
      if (var3 != null && var3.lead != null && Wiring.pair(var0, var3, Media.find(var3.lead))) {
         return var3.a.same(var2) ? var3.b : var3.a;
      } else {
         return null;
      }
   }

   static double[] mix(int var0, List<GameAudio.Output> var1) {
      int var2 = var1.size();
      double[] var3 = new double[var2];
      double var4 = (var0 >>> 16 & 0xFF) / 255.0;
      if (var2 == 1) {
         var3[0] = var4;
         return var3;
      } else {
         double var6 = Math.atan2((byte)var0, (byte)(var0 >> 8));
         if (var2 == 2 && ((GameAudio.Output)var1.get(0)).port == 1 && ((GameAudio.Output)var1.get(1)).port == 2) {
            double var19 = Math.sin(var6);
            var3[0] = var4 * Math.sqrt((1.0 - var19) * 0.5);
            var3[1] = var4 * Math.sqrt((1.0 + var19) * 0.5);
            return var3;
         } else {
            double var8 = 7.0;
            double var10 = 7.0;
            double var12 = Math.PI * 2;
            int var14 = 0;
            int var15 = 0;

            for (int var16 = 0; var16 < var2; var16++) {
               double var17 = (Math.toRadians(angle[((GameAudio.Output)var1.get(var16)).port]) - var6 + var12) % var12;
               if (var17 < var8) {
                  var8 = var17;
                  var15 = var16;
               }

               if (var12 - var17 < var10) {
                  var10 = var12 - var17;
                  var14 = var16;
               }
            }

            double var20 = var10 / (var8 + var10) * Math.PI * 0.5;
            var3[var14] = var4 * Math.cos(var20);
            var3[var15] = var4 * Math.sin(var20);
            return var3;
         }
      }
   }

   static {
      try (InputStream var0 = GameAudio.class.getResourceAsStream("/assets/industrialoc/sounds.json")) {
         if (var0 != null) {
            Matcher var1 = Pattern.compile("games/([0-9a-f]+)").matcher(new String(var0.readAllBytes(), StandardCharsets.UTF_8));

            while (var1.find()) {
               known.add(Integer.parseUnsignedInt(var1.group(1), 16));
            }
         }
      } catch (IOException var5) {
      }

      angle = new int[]{0, -35, 35, -140, 140, 0, -90, 90};
      channel = new String[]{"", "Front left", "Front right", "Rear left", "Rear right", "Center", "Dist left", "Dist right"};
   }

   record Effect(int id, int mix) {
   }

   record Output(BlockPos pos, int port, int speaker) {
      Output(BlockPos var1, int var2) {
         this(var1, var2, 0);
      }
   }
}
