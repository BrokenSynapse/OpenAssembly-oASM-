package dev.industrialoc;

import net.minecraft.client.Minecraft;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

final class SpindleLoop extends AbstractSoundInstance implements TickableSoundInstance {
   private static final WeakHashMap<BlockEntity, SpindleLoop[]> sources = new WeakHashMap<>();
   private final WeakReference<BlockEntity> source;
   private final boolean optical;
   private float envelope = 0.001F;
   private final long started;
   private long heard;
   private boolean stopping;
   private boolean done;

   private SpindleLoop(BlockEntity var1, int channel, long var3) {
      super(new ResourceLocation("industrialoc", switch (channel) {
         case 0 -> "drives/brown_transfer";
         case 1 -> "drives/rex_transfer";
         case 2 -> "drives/cd_idle";
         case 3 -> "drives/x30k_read_transfer";
         case 4 -> "drives/x30k_write_transfer";
         default -> throw new IllegalArgumentException("Unknown drive sound channel");
      }), SoundSource.BLOCKS, net.minecraft.util.RandomSource.create());
      this.source = new WeakReference<>(var1);
      optical = channel == 2;
      started = var3;
      BlockPos var5 = var1.getBlockPos();
      this.x = var5.getX() + 0.5F;
      this.y = var5.getY() + 0.5F;
      this.z = var5.getZ() + 0.5F;
      this.looping = true;
      this.delay = 0;
      updateVolume();
      this.heard = var3;
   }

   private void updateVolume() {
      volume = optical ? envelope : envelope * DriveSounds.HDD_GAIN;
   }

   static void receive(BlockEntity var0, int var1) {
      Minecraft var2 = Minecraft.getInstance();
      Level var3 = var0.getLevel();
      if (var2.level == var3 && var2.player != null) {
         SpindleLoop[] var4 = sources.get(var0);
         if (var4 != null || var1 != 0) {
            BlockPos var5 = var0.getBlockPos();
            if (!(var2.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(var5)) >= 256.0)) {
               if (var4 == null) {
                  sources.put(var0, var4 = new SpindleLoop[5]);
               }

               net.minecraft.client.sounds.SoundManager var6 = var2.getSoundManager();
               long var7 = var3.getGameTime();

               for (int var9 = 0; var9 < var4.length; var9++) {
                  int var10 = 1 << var9;
                  SpindleLoop var11 = var4[var9];
                  if ((var1 & var10) == 0) {
                     if (var11 != null) {
                        var11.stopping = true;
                     }
                  } else if (var11 != null && !var11.done && var6.isActive(var11)) {
                     var11.heard = var7;
                     var11.stopping = false;
                  } else {
                     var4[var9] = new SpindleLoop(var0, var9, var7);
                     var6.play(var4[var9]);
                  }
               }
            }
         }
      }
   }

   public boolean isStopped() {
      return this.done;
   }

   public void tick() {
      BlockEntity var1 = this.source.get();
      Minecraft var2 = Minecraft.getInstance();
      ClientLevel var3 = var2.level;
      if (var1 != null && var3 != null && var1.getLevel() == var3 && var2.player != null) {
         BlockPos var4 = var1.getBlockPos();
         long var5 = var3.getGameTime();
         if (!var3.hasChunkAt(var4) || var3.getBlockEntity(var4) != var1 || var2.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(var4)) > 289.0 || var5 - this.heard >= (optical ? DriveSounds.OPTICAL_IDLE_TICKS : 13L)) {
            this.stopping = true;
         }

         if (this.stopping) {
            envelope = Math.max(0.0F, envelope - 0.12666667F);
            this.done = envelope <= 1.0E-4F;
         } else if (optical) {
            if (var5 - started >= 44L) envelope = Math.min(0.32F, envelope + 0.035F);
         } else {
            envelope = Math.min(0.38F, envelope + 0.19F);
         }
         updateVolume();
      } else {
         this.done = true;
      }
   }
}
