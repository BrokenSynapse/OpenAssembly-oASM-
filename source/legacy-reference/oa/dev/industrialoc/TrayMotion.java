package dev.industrialoc;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class TrayMotion {
   static final int EVENT = 215;
   private static final Map<TileEntity, TrayMotion.Viewers> watching = new WeakHashMap<>();
   static final Map<TileEntity, TrayMotion.Slide> visible = new WeakHashMap<>();
   static final Map<TileEntity, TrayMotion.Slide> moving = new WeakHashMap<>();
   static final int FLOPPY = 64;
   static final String[] ITEMS = new String[]{
      "",
      "m_disc",
      "bd_m_disc",
      "cerberus_cd",
      "benchmark_cd",
      "burmese_cd",
      "devkit_cd",
      "install_cd",
      "lua_cd",
      "openos_cd",
      "openos_lts_cd",
      "python_cd",
      "stitch_cd",
      "ten_cd",
      "cd_rw_disc"
   };

   static void floppy(TileEntity var0, boolean var1, int var2) {
      if (var0 != null) {
         World var3 = var0.func_145831_w();
         if (var3 != null && !var3.field_72995_K) {
            BlockPos var4 = var0.func_174877_v();
            if (var3.func_175667_e(var4) && var3.func_175625_s(var4) == var0) {
               var3.func_175641_c(var4, var3.func_180495_p(var4).func_177230_c(), 215, 64 | var2 << 1 | (var1 ? 1 : 0));
            }
         }
      }
   }

   static int label(ItemStack var0) {
      if (var0.func_190926_b()) {
         return 0;
      } else {
         ResourceLocation var1 = var0.func_77973_b().getRegistryName();
         if (var1 != null) {
            for (int var2 = 1; var2 < ITEMS.length; var2++) {
               if (ITEMS[var2].equals(var1.func_110623_a())) {
                  return var2;
               }
            }
         }

         return 1;
      }
   }

   static void menu(Object var0, TileEntity var1, boolean var2, ItemStack var3, boolean var4) {
      if (!var2 && var1 != null) {
         World var5 = var1.func_145831_w();
         if (var5 != null && !var5.field_72995_K) {
            BlockPos var6 = var1.func_174877_v();
            if (var5.func_175667_e(var6) && var5.func_175625_s(var6) == var1) {
               TrayMotion.Viewers var7 = watching.get(var1);
               if (var4) {
                  if (var7 == null || !var7.menus.remove(var0) || !var7.menus.isEmpty()) {
                     return;
                  }

                  watching.remove(var1);
               } else {
                  if (var7 == null) {
                     watching.put(var1, var7 = new TrayMotion.Viewers());
                  }

                  var7.menus.add(var0);
               }

               long var8 = var5.func_82737_E();
               int var10 = label(var3) << 1 | (var4 ? 0 : 1);
               if (var7.last != var10 || var8 - var7.sent >= 20L) {
                  if (var7.last < 0 || var4) {
                     DriveSounds.tray(var1, false, var4);
                  }

                  var7.last = var10;
                  var7.sent = var8;
                  var5.func_175641_c(var6, var5.func_180495_p(var6).func_177230_c(), 215, var10);
               }
            } else {
               watching.remove(var1);
            }
         }
      }
   }

   static void receive(World var0, BlockPos var1, int var2) {
      if (var0.field_72995_K && var0.func_175667_e(var1)) {
         TileEntity var3 = var0.func_175625_s(var1);
         if (var3 != null) {
            if ((var2 & 64) != 0) {
               boolean var12 = (var2 & 1) != 0;
               long var5 = var0.func_82737_E();
               TrayMotion.Slide var7 = moving.get(var3);
               int var8 = var2 >> 1 & 3;
               if (var7 != null && var7.label != var8) {
                  var7 = null;
               }

               if (!(var7 instanceof TrayMotion.Floppy var9 && var9.inserting == var12 && !var9.finished(var5))) {
                  double var13 = var7 != null && !var7.finished(var5) ? var7.extension(var5) : (var12 ? 1 : 0);
                  TrayMotion.Floppy var11 = new TrayMotion.Floppy(var12, var5, var13);
                  var11.label = var8;
                  moving.put(var3, var11);
               }
            } else {
               boolean var4 = (var2 & 1) != 0;
               if (var4 || visible.containsKey(var3)) {
                  visible.computeIfAbsent(var3, var0x -> new TrayMotion.Slide()).target(var4, var2 >> 1, var0.func_82737_E());
               }
            }
         }
      }
   }

   static int menuLeft(int var0, int var1, int var2, boolean var3) {
      return var0 >= 2 * (var1 + 44) ? var0 - var1 - 8 : var2;
   }

   static final class Floppy extends TrayMotion.Slide {
      private final boolean inserting;
      private final long start;
      private final double from;

      Floppy(boolean var1, long var2, double var4) {
         this.inserting = var1;
         this.start = var2;
         this.from = var4;
      }

      @Override
      boolean finished(double var1) {
         return var1 - this.start >= (this.inserting ? 13 : 16);
      }

      private static double ease(double var0) {
         double var2 = Math.clamp(var0, 0.0, 1.0);
         return var2 * var2 * (3.0 - 2.0 * var2);
      }

      @Override
      double extension(double var1) {
         double var3 = var1 - this.start;
         return this.inserting
            ? this.from * (1.0 - ease(var3 / 13.0))
            : this.from + (1.0 - this.from) * (0.38 * ease(var3 / 4.0) + 0.62 * ease((var3 - 7.0) / 9.0));
      }
   }

   static class Slide {
      private double from;
      private long change;
      private long heard;
      boolean open;
      int label;

      private double progress(double var1) {
         double var3 = Math.max(0.0, var1 - this.change);
         return this.open ? Math.min(1.0, this.from + var3 / 24.0) : Math.max(0.0, this.from - var3 / 21.0);
      }

      void target(boolean var1, int var2, long var3) {
         if (this.open != var1) {
            this.from = this.progress(var3);
            this.change = var3;
            this.open = var1;
         }

         this.label = var2;
         this.heard = var3;
      }

      double extension(double var1) {
         if (this.open && var1 - this.heard > 65.0) {
            this.target(false, this.label, this.heard + 65L);
         }

         double var3 = this.progress(var1);
         return var3 * var3 * (3.0 - 2.0 * var3);
      }

      boolean finished(double var1) {
         return !this.open && this.extension(var1) <= 0.0;
      }
   }

   private static final class Viewers {
      final Set<Object> menus = Collections.newSetFromMap(new WeakHashMap<>());
      int last = -1;
      long sent;
   }
}
