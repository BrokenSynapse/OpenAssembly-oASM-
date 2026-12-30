package dev.industrialoc;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class SpindleLoop extends PositionedSound implements ITickableSound {
   private static final WeakHashMap<TileEntity, SpindleLoop[]> sources = new WeakHashMap<>();
   private final WeakReference<TileEntity> source;
   private static final float level = 0.38F;
   private long heard;
   private boolean stopping;
   private boolean done;

   private SpindleLoop(TileEntity var1, boolean var2, long var3) {
      super(new ResourceLocation("industrialoc", (var2 ? "drives/rex" : "drives/brown") + "_transfer"), SoundCategory.BLOCKS);
      this.source = new WeakReference<>(var1);
      BlockPos var5 = var1.func_174877_v();
      this.field_147660_d = var5.func_177958_n() + 0.5F;
      this.field_147661_e = var5.func_177956_o() + 0.5F;
      this.field_147658_f = var5.func_177952_p() + 0.5F;
      this.field_147659_g = true;
      this.field_147665_h = 0;
      this.field_147662_b = 0.001F;
      this.heard = var3;
   }

   static SpindleLoop privateWrite(Minecraft var0, SpindleLoop var1, ClientGrant.Import var2) {
      WorldClient var3 = var0.field_71441_e;
      BlockPos var4 = BlockPos.func_177969_a(var2.position());
      if (!(var0.field_71439_g.func_174831_c(var4) >= 256.0) && var3.func_175667_e(var4)) {
         TileEntity var5 = var3.func_175625_s(var4);
         if (var5 == null) {
            return null;
         } else {
            long var6 = var3.func_82737_E();
            if (var1 == null || var1.done || var1.source.get() != var5) {
               var1 = new SpindleLoop(var5, var2.model() == BootDrive.Model.VELOCIREX, var6);
               var0.func_147118_V().func_147682_a(var1);
            }

            var1.heard = var6;
            var1.stopping = false;
            return var1;
         }
      } else {
         return null;
      }
   }

   static void receive(TileEntity var0, int var1) {
      Minecraft var2 = Minecraft.func_71410_x();
      World var3 = var0.func_145831_w();
      if (var2.field_71441_e == var3 && var2.field_71439_g != null) {
         SpindleLoop[] var4 = sources.get(var0);
         if (var4 != null || var1 != 0) {
            BlockPos var5 = var0.func_174877_v();
            if (!(var2.field_71439_g.func_174831_c(var5) >= 256.0)) {
               if (var4 == null) {
                  sources.put(var0, var4 = new SpindleLoop[2]);
               }

               SoundHandler var6 = var2.func_147118_V();
               long var7 = var3.func_82737_E();

               for (int var9 = 0; var9 < 2; var9++) {
                  int var10 = 1 << var9;
                  SpindleLoop var11 = var4[var9];
                  if ((var1 & var10) == 0) {
                     if (var11 != null) {
                        var11.stopping = true;
                     }
                  } else if (var11 != null && !var11.done && var6.func_147692_c(var11)) {
                     var11.heard = var7;
                     var11.stopping = false;
                  } else {
                     var4[var9] = new SpindleLoop(var0, var9 == 1, var7);
                     var6.func_147682_a(var4[var9]);
                  }
               }
            }
         }
      }
   }

   public boolean func_147667_k() {
      return this.done;
   }

   public void func_73660_a() {
      TileEntity var1 = this.source.get();
      Minecraft var2 = Minecraft.func_71410_x();
      WorldClient var3 = var2.field_71441_e;
      if (var1 != null && var3 != null && var1.func_145831_w() == var3 && var2.field_71439_g != null) {
         BlockPos var4 = var1.func_174877_v();
         long var5 = var3.func_82737_E();
         if (!var3.func_175667_e(var4) || var3.func_175625_s(var4) != var1 || var2.field_71439_g.func_174831_c(var4) > 289.0 || var5 - this.heard > 12L) {
            this.stopping = true;
         }

         if (this.stopping) {
            this.field_147662_b = Math.max(0.0F, this.field_147662_b - 0.12666667F);
            this.done = this.field_147662_b <= 1.0E-4F;
         } else {
            this.field_147662_b = Math.min(0.38F, this.field_147662_b + 0.19F);
         }
      } else {
         this.done = true;
      }
   }
}
