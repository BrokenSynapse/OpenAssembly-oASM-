package dev.industrialoc;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.audio.Sound;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.Sound.Type;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class MotorSound extends PositionedSound implements ITickableSound {
   private static MotorSound current;
   private static final Sound STREAM = new Sound("industrialoc:drives/motors", 1.0F, 1.0F, 1, Type.FILE, true) {
      public ResourceLocation func_188721_b() {
         return new ResourceLocation("industrialoc", "room.oasmmotor");
      }
   };
   private final MotorMixer mix = new MotorMixer();
   private final WeakReference<Object> world;
   private final HashMap<MotorSound.Key, MotorSound.Channel> channels = new HashMap<>();
   private final long created;
   private boolean done;
   private int drained;

   private MotorSound(Minecraft var1, long var2) {
      super(new ResourceLocation("industrialoc", "drives/brown_idle"), SoundCategory.BLOCKS);
      this.world = new WeakReference<>(var1.field_71441_e);
      this.created = var2;
      this.field_147662_b = 1.0F;
      this.follow(var1);
   }

   public Sound func_184364_b() {
      return STREAM;
   }

   static void receive(TileEntity var0, int var1, int var2) {
      Minecraft var3 = Minecraft.func_71410_x();
      World var4 = var0.func_145831_w();
      if (var3.field_71441_e == var4 && var3.field_71439_g != null) {
         BlockPos var5 = var0.func_174877_v();
         if (!(var3.field_71439_g.func_174831_c(var5) >= 256.0)) {
            long var6 = var4.func_82737_E();
            SoundHandler var8 = var3.func_147118_V();
            boolean var9 = current == null || current.done || current.world.get() != var4 || var6 - current.created > 5L && !var8.func_147692_c(current);
            if (var9) {
               if (var1 == 221) {
                  return;
               }

               current = new MotorSound(var3, var6);
               if (!MotorCodec.open(current.mix)) {
                  current.done = true;
                  return;
               }
            }

            MotorSound.Key var10 = new MotorSound.Key(var5.func_177958_n(), var5.func_177956_o(), var5.func_177952_p(), var2);
            current.command(var3, var0, var10, var1, var6);
            if (var9) {
               var8.func_147682_a(current);
            }
         }
      }
   }

   private void command(Minecraft var1, TileEntity var2, MotorSound.Key var3, int var4, long var5) {
      MotorSound.Channel var7 = this.channels.get(var3);
      boolean var8 = (var4 - 217 & 1) != 0;
      if (var7 != null && (var4 == 221 || var7.rex != var8 || var7.tile.get() != var2)) {
         this.mix.stop(var7.voice, var4 == 221);
         this.channels.remove(var3);
         var7 = null;
      }

      if (var4 != 221) {
         if (var7 == null) {
            MotorMixer.Voice var9 = this.mix.add(var8, var3.hashCode(), var4 >= 219);
            this.channels.put(var3, var7 = new MotorSound.Channel(var2, var9, var8));
            this.drained = 0;
         }

         var7.heard = var5;
         this.position(var1, var3, var7.voice);
      }
   }

   private void follow(Minecraft var1) {
      this.field_147660_d = (float)var1.field_71439_g.field_70165_t;
      this.field_147661_e = (float)(var1.field_71439_g.field_70163_u + 1.6);
      this.field_147658_f = (float)var1.field_71439_g.field_70161_v;
   }

   private double position(Minecraft var1, MotorSound.Key var2, MotorMixer.Voice var3) {
      double var4 = var2.x + 0.5 - this.field_147660_d;
      double var6 = var2.y + 0.5 - this.field_147661_e;
      double var8 = var2.z + 0.5 - this.field_147658_f;
      double var10 = Math.sqrt(var4 * var4 + var6 * var6 + var8 * var8);
      double var12 = Math.toRadians(var1.field_71439_g.field_70177_z);
      double var14 = -(var4 * Math.cos(var12) + var8 * Math.sin(var12)) / Math.max(1.0, var10);
      double var16 = Math.max(0.0, 1.0 - var10 / 16.0);
      var3.left = (float)(var16 * Math.sqrt(Math.max(0.0, 1.0 - var14)));
      var3.right = (float)(var16 * Math.sqrt(Math.max(0.0, 1.0 + var14)));
      return var10;
   }

   public boolean func_147667_k() {
      return this.done;
   }

   public void func_73660_a() {
      Minecraft var1 = Minecraft.func_71410_x();
      WorldClient var2 = var1.field_71441_e;
      if (current == this && var2 != null && this.world.get() == var2 && var1.field_71439_g != null) {
         this.follow(var1);
         Iterator var3 = this.channels.entrySet().iterator();

         while (var3.hasNext()) {
            Entry var4 = (Entry)var3.next();
            MotorSound.Channel var5 = (MotorSound.Channel)var4.getValue();
            TileEntity var6 = var5.tile.get();
            if (var6 == null
               || var2.func_82737_E() - var5.heard > 100L
               || !var2.func_175667_e(var6.func_174877_v())
               || var2.func_175625_s(var6.func_174877_v()) != var6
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
      final WeakReference<TileEntity> tile;
      final MotorMixer.Voice voice;
      final boolean rex;
      long heard;

      Channel(TileEntity var1, MotorMixer.Voice var2, boolean var3) {
         this.tile = new WeakReference<>(var1);
         this.voice = var2;
         this.rex = var3;
      }
   }

   private record Key(int x, int y, int z, int slot) {
   }
}
