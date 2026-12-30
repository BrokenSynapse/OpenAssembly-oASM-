package dev.industrialoc;

import net.minecraft.client.Minecraft;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Objects;

final class PrivateEffects extends AbstractSoundInstance {
   private final PlayerAssets.Clip clip;

   private PrivateEffects(PlayerAssets.Clip var1, float var2, double var3, double var5, double var7) {
      super(new ResourceLocation("industrialoc", "drives/pcm"), SoundSource.RECORDS, net.minecraft.util.RandomSource.create());
      this.volume = var2;
      this.x = (float)var3;
      this.y = (float)var5;
      this.z = (float)var7;
      this.clip=var1;
   }
   @Override public java.util.concurrent.CompletableFuture<net.minecraft.client.sounds.AudioStream> getStream(
         net.minecraft.client.sounds.SoundBufferLibrary library, net.minecraft.client.resources.sounds.Sound sound, boolean loop) {
      return java.util.concurrent.CompletableFuture.completedFuture(new PrivateEffectCodec(clip));
   }

   static void play(Minecraft var0, ClientWorker var1, List<GameAudio.Output> var2) {
      ClientLevel var3 = var0.level;
      if (!var2.isEmpty() && !var1.clips.isEmpty()) {
         GameAudio.Effect var4;
         while ((var4 = var1.audio.pending.poll()) != null) {
            if (var1.clips.containsKey(var4.id())) {
               double[] var5 = GameAudio.mix(var4.mix(), var2);

               for (int var6 = 0; var6 < var5.length; var6++) {
                  GameAudio.Output var7 = (GameAudio.Output)var2.get(var6);
                  BlockPos var8 = var7.pos();
                  if (!(var5[var6] <= 0.015) && !(var0.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(var8)) > 324.0) && var3.hasChunkAt(var8)) {
                     BlockState var9 = var3.getBlockState(var8);
                     double var10 = var8.getX() + 0.5;
                     double var12 = var8.getY() + (var9.getBlock() instanceof DeskAudio ? 0.2 : 0.5);
                     double var14 = var8.getZ() + 0.5;
                     if (var9.getBlock() == IndustrialOC.CRT) {
                        Vec3 var16 = CrtDesk.point(var8, ((Direction)var9.getValue(FacingHardwareBlock.FACING)).getOpposite(), var7.speaker(), false);
                        var10 = var16.x;
                        var12 = var16.y;
                        var14 = var16.z;
                     }

                     var0.getSoundManager().play(new PrivateEffects(var1.clips.get(var4.id()), (float)var5[var6], var10, var12, var14));
                  }
               }
            }
         }
      } else {
         var1.audio.pending.clear();
      }
   }
}
