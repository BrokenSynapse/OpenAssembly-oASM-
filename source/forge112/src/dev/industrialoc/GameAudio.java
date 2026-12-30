package dev.industrialoc;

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
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketCustomSound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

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
            World var4 = var2.rack.func_145831_w();
            if (var4 != null && !var4.field_72995_K && var2.rack.powered) {
               List var5 = outputs(var4, var2);

               GameAudio.Effect var6;
               while ((var6 = var20.pending.poll()) != null) {
                  if (!var5.isEmpty()) {
                     double[] var7 = mix(var6.mix, var5);

                     for (int var8 = 0; var8 < var7.length; var8++) {
                        if (var7[var8] > 0.015) {
                           BlockPos var9 = ((GameAudio.Output)var5.get(var8)).pos;
                           double var10 = var9.func_177958_n() + 0.5;
                           double var12 = var9.func_177956_o() + (var4.func_180495_p(var9).func_177230_c() instanceof DeskAudio ? 0.2 : 0.5);
                           double var14 = var9.func_177952_p() + 0.5;
                           IBlockState var16 = var4.func_180495_p(var9);
                           if (var16.func_177230_c() == IndustrialOC.CRT) {
                              Vec3d var17 = CrtDesk.point(
                                 var9,
                                 ((EnumFacing)var16.func_177229_b(FacingHardwareBlock.FACING)).func_176734_d(),
                                 ((GameAudio.Output)var5.get(var8)).speaker,
                                 false
                              );
                              var10 = var17.field_72450_a;
                              var12 = var17.field_72448_b;
                              var14 = var17.field_72449_c;
                           }

                           SPacketCustomSound var21 = new SPacketCustomSound(
                              "industrialoc:games/" + Integer.toHexString(var6.id), SoundCategory.RECORDS, var10, var12, var14, (float)var7[var8], 1.0F
                           );

                           for (EntityPlayerMP var19 : var4.func_73046_m().func_184103_al().func_181057_v()) {
                              if (var19.field_70170_p == var4 && var19.func_70092_e(var10, var12, var14) < 324.0) {
                                 var19.field_71135_a.func_147359_a(var21);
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

   static List<GameAudio.Output> outputs(World var0, RackBlade var1) {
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
                        PatchLinks.End var12 = sink(var0, var3, var8 ? Wiring.fixed(var7.pos, -9, var11, EnumFacing.NORTH) : var9.rack.port(var9, var11));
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

   static PatchLinks.End sink(World var0, PatchLinks var1, PatchLinks.End var2) {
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
      channel = new String[]{"", "Front left", "Front right", "Rear left", "Rear right", "Center", "Side left", "Side right"};
   }

   record Effect(int id, int mix) {
   }

   record Output(BlockPos pos, int port, int speaker) {
      Output(BlockPos var1, int var2) {
         this(var1, var2, 0);
      }
   }
}
