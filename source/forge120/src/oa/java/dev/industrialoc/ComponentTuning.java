package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;

final class ComponentTuning {
   int dram;
   int cas;
   final int[] rails = new int[16];

   void clear() {
      this.dram = this.cas = 0;
      Arrays.fill(this.rails, 0);
   }

   void save(CompoundTag var1) {
      var1.putInt("DimmMV", this.dram);
      var1.putInt("DimmCL", this.cas);
      var1.putIntArray("VideoMV", (int[])this.rails.clone());
   }

   void load(CompoundTag var1) {
      this.clear();
      this.dram = Bounds.clamp((long)var1.getInt("DimmMV"), 0, 4000);
      this.cas = Bounds.clamp((long)var1.getInt("DimmCL"), 0, 16);
      int[] var2 = var1.getIntArray("VideoMV");

      for (int var3 = 0; var3 < Math.min(var2.length, this.rails.length); var3++) {
         this.rails[var3] = Bounds.clamp((long)var2[var3], 0, 2500);
      }
   }

   static int nominal(Item var0) {
      String var1 = HardwareItems.spec(var0, "Memory Type");

      return switch (var1) {
         case "TBRAM", "SDR1" -> 3300;
         case "SDR3", "VDDR5", "VDDR5S" -> 1500;
         case "LBM2" -> 1200;
         case "VDDR6" -> 1350;
         default -> 1800;
      };
   }

   static double quality(ItemStack var0) {
      return (SiliconPart.bin(var0) - 750) / 500.0;
   }

   static int dimmSlot(int var0) {
      return var0 < 8 ? 3 + var0 : 35 + var0 - 8;
   }

   static int speed(RackBlade var0, int var1) {
      ItemStack var2 = var0.parts.getStackInSlot(var1);
      return !var2.isEmpty() && var0.slotEnabled(var1) ? (int)HardwareItems.number(var2.getItem(), "Speed (MT/s)", 0.0) : 0;
   }

   static ComponentTuning.Memory memory(RackBios var0, int var1, int var2) {
      RackBlade var3 = var0.blade;
      int var4 = Integer.MAX_VALUE;
      int var5 = 0;
      int var6 = 0;

      for (int var7 = 0; var7 < 16; var7++) {
         int var8 = dimmSlot(var7);
         int var9 = speed(var3, var8);
         if (var9 > 0) {
            Item var10 = var3.parts.getStackInSlot(var8).getItem();
            var4 = Math.min(var4, var9);
            var5 = nominal(var10);
            var6 = Math.max(var6, (int)HardwareItems.number(var10, "CAS (Cycles)", 3.0));
         }
      }

      if (var5 == 0) {
         return new ComponentTuning.Memory(0, 0, 0, 0, 0, 0, 0, 0);
      } else {
         Processor.Board var32 = Processor.Board.of(var0);
         int var33 = var1 == 0 ? var5 : var1;
         int var34 = var2 == 0 ? var6 : var2;
         int var35 = var5 + var5 * (var32.ceiling - 1200) / 2000;
         int var11 = Integer.MAX_VALUE;
         int var12 = 0;

         for (int var13 = 0; var13 < 16; var13++) {
            int var14 = dimmSlot(var13);
            int var15 = speed(var3, var14);
            if (var15 > 0) {
               ItemStack var16 = var3.parts.getStackInSlot(var14);
               double var17 = HardwareItems.number(var16.getItem(), "CAS (Cycles)", 3.0);
               double var19 = quality(var16);
               double var21 = (double)var33 / var5 - 1.0;
               double var23 = 0.015 + 0.07 * var19 + var21 * 1.35;
               double var25 = var34 / var17 * (1.0 + var23);
               double var27 = 1.0 + var23 + Math.min(0.13, 0.055 * Math.max(0.0, var34 - var17));
               double var29 = var32.fixed() ? 1.0 : 1.14 + (var32.ceiling - 1200) / 1200.0 + 0.08 * var19;
               int var31 = (int)Math.floor(var15 * Math.min(var29, Math.min(var27, var25)) + 1.0E-6);
               if (var31 < var11) {
                  var11 = var31;
                  var12 = var13 + 1;
               }
            }
         }

         return new ComponentTuning.Memory(var4, var5, var6, var33, var34, var11, var12, var35);
      }
   }

   ComponentTuning.Rail rail(RackBios var1, int var2) {
      ItemStack var3 = var1.blade.parts.getStackInSlot(11 + var2 / 2);
      boolean var4 = var2 % 2 == 0;
      int var5 = var4 ? 250 : 200;
      int var6 = var4 ? ("VDDR2".equals(HardwareItems.spec(var3.getItem(), "Memory Type")) ? 1250 : 1050) : nominal(var3.getItem());
      int var7 = this.rails[var2] == 0 ? var6 : this.rails[var2];
      int var8 = (int)Math.round(var5 * var1.gpuPercent(var2 / 2, var4 ? BiosSetup.Field.GPU : BiosSetup.Field.GPU_MEMORY) / 100.0);
      double var9 = quality(var3);
      double var11 = (double)var7 / var6 - 1.0;
      double var13 = 1.02 + var9 * (var4 ? 0.11 : 0.07) + var11 * (var4 ? 1.45 : 1.1);
      return new ComponentTuning.Rail(var8, var5, var7, var6, (int)Math.floor(var5 * var13 + 1.0E-6));
   }

   static boolean card(RackBlade var0, int var1) {
      return var0.slotEnabled(11 + var1) && var0.parts.getStackInSlot(11 + var1).getItem() instanceof GraphicsCard;
   }

   String failure(RackBios var1) {
      ComponentTuning.Memory var2 = memory(var1, this.dram, this.cas);
      if (var2.rated > 0) {
         if (var2.mv < var2.stockMV * 8 / 10 || var2.mv > var2.maxMV) {
            return "POST: DIMM voltage outside board limits.";
         }

         int var3 = var2.limit;
         String var4 = "DIMM " + var2.dimm + " / board";

         for (int var5 = 1; var5 <= 2; var5++) {
            ComponentTuning.Controller var6 = controller(var1.blade, var5);
            if (var6 != null && var6.limit < var3) {
               var3 = var6.limit;
               var4 = "CPU " + (var5 == 1 ? "A" : "B") + " IMC (" + var6.dpc + "DPC)";
            }
         }

         if (var1.actualMemoryRate() > var3 + 1.0E-6) {
            return "POST: " + var4 + " limit " + var3 + " MT/s. Lower memory rate.";
         }
      }

      for (int var7 = 0; var7 < 16; var7++) {
         if (card(var1.blade, var7 / 2)) {
            ComponentTuning.Rail var8 = this.rail(var1, var7);
            String var9 = "POST: GPU slot " + (var7 / 2 + 1) + (var7 % 2 == 0 ? " core" : " VRAM");
            if (var8.mv < var8.minMV() || var8.mv > var8.maxMV()) {
               return var9 + " voltage outside limits.";
            }

            if (var8.mhz > var8.limit || var8.mhz < 1) {
               return var9 + " limit " + var8.limit + " MHz. Check clock or voltage.";
            }
         }
      }

      return null;
   }

   static int imcBin(ItemStack var0) {
      SiliconPart.bin(var0);
      CompoundTag var1 = var0.getTag();
      if (!var1.contains("OAsmIMC")) {
         var1.putInt("OAsmIMC", ThreadLocalRandom.current().nextInt(750, 1251));
      }

      return Bounds.clamp((long)var1.getInt("OAsmIMC"), 750, 1250);
   }

   static ComponentTuning.Controller controller(RackBlade var0, int var1) {
      ItemStack var2 = var0.parts.getStackInSlot(var1);
      if (var2.isEmpty()) {
         return null;
      } else {
         int var3 = var0.dimmBankSize();
         int var4 = (var1 - 1) * var3;
         int var5 = Bounds.clamp((long)((int)HardwareItems.number(var2.getItem(), "Memory Channels Per CPU", 1.0)), 1, 16);
         int[] var6 = new int[var5];
         int var7 = 0;
         int var8 = 0;
         int var9 = 0;
         boolean var10 = true;

         for (int var11 = 0; var11 < var3 && var4 + var11 < 16; var11++) {
            int var12 = dimmSlot(var4 + var11);
            if (speed(var0, var12) > 0) {
               Item var13 = var0.parts.getStackInSlot(var12).getItem();
               var7++;
               var8 = Math.max(var8, ++var6[var11 % var5]);
               boolean var14 = HardwareItems.spec(var13, "Buffered").equals("Yes");
               var10 &= var14;
               String var15 = HardwareItems.spec(var13, "Memory Type");

               var9 = Math.max(var9, switch (var15) {
                  case "TBRAM" -> 63;
                  case "SDR1" -> var14 ? 70 : 115;
                  case "SDR3" -> 338;
                  default -> var14 ? 200 : 233;
               });
            }
         }

         if (var7 == 0) {
            return null;
         } else {
            int var17 = imcBin(var2);
            double var18 = 0.055 + 0.25 * (var17 - 750) / 500.0;
            double var19 = (var7 - 1) * (var10 ? 0.008 : 0.015) + (var8 - 1) * (var10 ? 0.045 : 0.09);
            return new ComponentTuning.Controller(var17, var7, var8, (int)Math.floor(var9 * (1.0 + Math.max(0.0, var18 - var19))));
         }
      }
   }

   static double bandwidth(RackBlade var0) {
      return bandwidth(var0, 0);
   }

   static double bandwidth(RackBlade var0, int var1) {
      RackBios var2 = var0.bios;
      int var3 = var0.dimmBankSize();
      int var4 = 0;

      for (int var5 = 1; var5 <= 2; var5++) {
         if (var1 == 0 || var5 == var1) {
            ItemStack var6 = var0.parts.getStackInSlot(var5);
            if (!var6.isEmpty()) {
               int var7 = (int)HardwareItems.number(var6.getItem(), "Memory Channels Per CPU", 0.0);
               if (var7 > 0) {
                  int var8 = 0;
                  int var9 = 64;

                  for (int var10 = 0; var10 < var3 && (var5 - 1) * var3 + var10 < 16; var10++) {
                     int var11 = dimmSlot((var5 - 1) * var3 + var10);
                     if (speed(var0, var11) > 0) {
                        var9 = Math.min(var9, (int)HardwareItems.number(var0.parts.getStackInSlot(var11).getItem(), "BUS Width (bits)", 64.0));
                        var8 |= 1 << var10 % var7;
                     }
                  }

                  var4 += Integer.bitCount(var8) * var9;
               }
            }
         }
      }

      if (var4 == 0) {
         return 0.0;
      } else {
         ComponentTuning var12 = var2.menu.cpu.components;
         double var13 = var2.actualMemoryRate() * var4 / 8.0;
         if (var12.cas == 0) {
            return var13;
         } else {
            ComponentTuning.Memory var14 = memory(var2, var12.dram, var12.cas);
            return var13 * (12.0 + var14.stockCL) / (12.0 + var14.cl);
         }
      }
   }

   static int draw(ItemStack var0, int var1, double var2, RackBlade var4, int var5) {
      ComponentTuning var6 = var4.bios.menu.cpu.components;
      if (var1 == 16) {
         int var9 = (var5 - 11) * 2;
         return (int)Math.ceil(11.0 * var6.rail(var4.bios, var9).watts() + 5.0 * var6.rail(var4.bios, var9 + 1).watts());
      } else {
         double var7 = var6.dram == 0 ? 1.0 : (double)var6.dram / nominal(var0.getItem());
         return Math.max(1, (int)Math.ceil(var1 * var2 * var7 * var7));
      }
   }

   record Controller(int bin, int sticks, int dpc, int limit) {
      String label(String var1) {
         return var1 + " IMC " + this.bin + "   " + this.sticks + " DIMM   " + this.dpc + "DPC   " + this.limit + " MT/s";
      }
   }

   record Memory(int rated, int stockMV, int stockCL, int mv, int cl, int limit, int dimm, int maxMV) {
   }

   record Rail(int mhz, int stock, int mv, int nominal, int limit) {
      int minMV() {
         return this.nominal * 8 / 10;
      }

      int maxMV() {
         return this.nominal * 12 / 10;
      }

      double watts() {
         return (double)this.mhz / this.stock * this.mv / this.nominal * this.mv / this.nominal;
      }
   }
}
