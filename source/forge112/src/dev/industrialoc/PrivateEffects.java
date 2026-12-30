package dev.industrialoc;

import java.util.List;
import java.util.Objects;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.audio.Sound;
import net.minecraft.client.audio.Sound.Type;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

final class PrivateEffects extends PositionedSound {
   private final Sound effect;

   private PrivateEffects(final String var1, float var2, double var3, double var5, double var7) {
      super(new ResourceLocation("industrialoc", "drives/brown_idle"), SoundCategory.RECORDS);
      this.field_147662_b = var2;
      this.field_147660_d = (float)var3;
      this.field_147661_e = (float)var5;
      this.field_147658_f = (float)var7;
      this.effect = new Sound("industrialoc:private/" + var1, 1.0F, 1.0F, 1, Type.FILE, false) {
         {
            Objects.requireNonNull(PrivateEffects.this);
         }

         public ResourceLocation func_188721_b() {
            return new ResourceLocation("industrialoc", "private/" + var1 + ".oasmfx");
         }
      };
   }

   public Sound func_184364_b() {
      return this.effect;
   }

   static void play(Minecraft var0, ClientWorker var1, List<GameAudio.Output> var2) {
      WorldClient var3 = var0.field_71441_e;
      if (!var2.isEmpty() && PrivateEffectCodec.open(var1.clips)) {
         GameAudio.Effect var4;
         while ((var4 = var1.audio.pending.poll()) != null) {
            if (var1.clips.containsKey(var4.id())) {
               double[] var5 = GameAudio.mix(var4.mix(), var2);

               for (int var6 = 0; var6 < var5.length; var6++) {
                  GameAudio.Output var7 = (GameAudio.Output)var2.get(var6);
                  BlockPos var8 = var7.pos();
                  if (!(var5[var6] <= 0.015) && !(var0.field_71439_g.func_174831_c(var8) > 324.0) && var3.func_175667_e(var8)) {
                     IBlockState var9 = var3.func_180495_p(var8);
                     double var10 = var8.func_177958_n() + 0.5;
                     double var12 = var8.func_177956_o() + (var9.func_177230_c() instanceof DeskAudio ? 0.2 : 0.5);
                     double var14 = var8.func_177952_p() + 0.5;
                     if (var9.func_177230_c() == IndustrialOC.CRT) {
                        Vec3d var16 = CrtDesk.point(var8, ((EnumFacing)var9.func_177229_b(FacingHardwareBlock.FACING)).func_176734_d(), var7.speaker(), false);
                        var10 = var16.field_72450_a;
                        var12 = var16.field_72448_b;
                        var14 = var16.field_72449_c;
                     }

                     var0.func_147118_V().func_147682_a(new PrivateEffects(Integer.toHexString(var4.id()), (float)var5[var6], var10, var12, var14));
                  }
               }
            }
         }
      } else {
         var1.audio.pending.clear();
      }
   }
}
