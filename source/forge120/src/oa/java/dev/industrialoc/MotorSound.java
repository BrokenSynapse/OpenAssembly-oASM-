package dev.industrialoc;

import net.minecraft.client.Minecraft;


import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map.Entry;

final class MotorSound extends AbstractSoundInstance implements TickableSoundInstance {
   private static MotorSound current;
   private final MotorMixer mix = new MotorMixer();
   private final WeakReference<Object> world;
   private final HashMap<MotorSound.Key, MotorSound.Channel> channels = new HashMap<>();
   private final long created;
   private boolean done;
   private int drained;

   private MotorSound(Minecraft var1, long var2) {
      super(new ResourceLocation("industrialoc", "drives/pcm"), SoundSource.BLOCKS, net.minecraft.util.RandomSource.create());
      this.world = new WeakReference<>(var1.level);
      this.created = var2;
      this.volume = 1.0F;
      this.follow(var1);
   }

   @Override public java.util.concurrent.CompletableFuture<net.minecraft.client.sounds.AudioStream> getStream(
         net.minecraft.client.sounds.SoundBufferLibrary library, net.minecraft.client.resources.sounds.Sound sound, boolean loop) {
      return java.util.concurrent.CompletableFuture.completedFuture(new MotorCodec(mix));
   }

   static void receive(BlockEntity var0, int var1, int var2) {
      Minecraft var3 = Minecraft.getInstance();
      Level var4 = var0.getLevel();
      if (var3.level == var4 && var3.player != null) {
         BlockPos var5 = var0.getBlockPos();
         if (!(var3.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(var5)) >= 256.0)) {
            long var6 = var4.getGameTime();
            net.minecraft.client.sounds.SoundManager var8 = var3.getSoundManager();
            boolean var9 = current == null || current.done || current.world.get() != var4 || var6 - current.created > 5L && !var8.isActive(current);
            if (var9) {
               if (var1 == 221) {
                  return;
               }

               current = new MotorSound(var3, var6);

            }

            MotorSound.Key var10 = new MotorSound.Key(var5.getX(), var5.getY(), var5.getZ(), var2);
            current.command(var3, var0, var10, var1, var6);
            if (var9) {
               var8.play(current);
            }
         }
      }
   }

   private void command(Minecraft var1, BlockEntity var2, MotorSound.Key var3, int var4, long var5) {
      MotorSound.Channel var7 = this.channels.get(var3);
      int var8 = DriveSounds.motorKind(var4);
      if (var7 != null && (var4 == 221 || var7.kind != var8 || var7.tile.get() != var2)) {
         this.mix.stop(var7.voice, var4 == 221);
         this.channels.remove(var3);
         var7 = null;
      }

      if (var4 != 221) {
         if (var7 == null) {
            MotorMixer.Voice var9 = this.mix.add(var8, var3.slot() == 0 ? 0 : var3.hashCode(), DriveSounds.holding(var4));
            this.channels.put(var3, var7 = new MotorSound.Channel(var2, var9, var8));
            this.drained = 0;
         }

         var7.heard = var5;
         this.position(var1, var3, var7.voice);
      }
   }

   private void follow(Minecraft var1) {
      this.x = (float)var1.player.getX();
      this.y = (float)(var1.player.getY() + 1.6);
      this.z = (float)var1.player.getZ();
   }

   private double position(Minecraft var1, MotorSound.Key var2, MotorMixer.Voice var3) {
      double var4 = var2.x + 0.5 - this.x;
      double var6 = var2.y + 0.5 - this.y;
      double var8 = var2.z + 0.5 - this.z;
      double var10 = Math.sqrt(var4 * var4 + var6 * var6 + var8 * var8);
      double var12 = Math.toRadians(var1.player.getYRot());
      double var14 = -(var4 * Math.cos(var12) + var8 * Math.sin(var12)) / Math.max(1.0, var10);
      double var16 = Math.max(0.0, 1.0 - var10 / 16.0);
      var3.left = (float)(var16 * Math.sqrt(Math.max(0.0, 1.0 - var14)));
      var3.right = (float)(var16 * Math.sqrt(Math.max(0.0, 1.0 + var14)));
      return var10;
   }

   public boolean isStopped() {
      return this.done;
   }

   public void tick() {
      Minecraft var1 = Minecraft.getInstance();
      ClientLevel var2 = var1.level;
      if (current == this && var2 != null && this.world.get() == var2 && var1.player != null) {
         this.follow(var1);
         Iterator var3 = this.channels.entrySet().iterator();

         while (var3.hasNext()) {
            Entry var4 = (Entry)var3.next();
            MotorSound.Channel var5 = (MotorSound.Channel)var4.getValue();
            BlockEntity var6 = var5.tile.get();
            if (var6 == null
               || var2.getGameTime() - var5.heard > 100L
               || !var2.hasChunkAt(var6.getBlockPos())
               || var2.getBlockEntity(var6.getBlockPos()) != var6
               || this.position(var1, (MotorSound.Key)var4.getKey(), var5.voice) > 17.0) {
               this.mix.stop(var5.voice, false);
               var3.remove();
            }
         }

         if (this.channels.isEmpty() && this.mix.empty() && ++this.drained > 6) {
            this.done = true;
         }
      } else {
         this.done = true;
      }
   }

   private static final class Channel {
      final WeakReference<BlockEntity> tile;
      final MotorMixer.Voice voice;
      final int kind;
      long heard;

      Channel(BlockEntity var1, MotorMixer.Voice var2, int var3) {
         this.tile = new WeakReference<>(var1);
         this.voice = var2;
         this.kind = var3;
      }
   }

   private record Key(int x, int y, int z, int slot) {
   }
}
