package dev.industrialoc;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Backplane {
   static final int CARD = 32;
   static final int DEDICATED = 64;
   static final int MISS = Integer.MIN_VALUE;
   final List<Backplane.Plate> plates = new ArrayList<>();
   final List<Backplane.Jack> jacks = new ArrayList<>();
   final List<Backplane.Plate> artwork;
   final List<Backplane.Jack> sockets;
   final boolean vertical;
   static final double MINI_CENTER = 0.44;
   final int[] cards;
   final Backplane.Jack[] ps2 = new Backplane.Jack[2];
   int video;
   int ethernet;
   int fire;
   int mask;
   final Map<Integer, Integer> styles = new HashMap<>();
   final Map<Integer, Integer> slots = new HashMap<>();

   static Backplane of(RackBlade var0) {
      if (var0.backplane != null) {
         return var0.backplane;
      } else if (StorageLayout.compute(var0)) {
         int[] var10 = new int[16];

         for (int var11 = 0; var11 < 16; var11++) {
            if (var0.parts.getStackInSlot(StorageLayout.gpuSlot(var11)).getItem() instanceof GraphicsCard) {
               var10[var11] = 32;
            }
         }

         return build(var0, var10);
      } else {
         int var1 = var0.slots(11);
         int var2 = var0.slots(43);
         int[] var3 = new int[var1 + var2];

         for (int var4 = 0; var4 < var3.length; var4++) {
            int var5 = var4 < var1 ? 11 + var4 : 43 + var4 - var1;
            if (var4 >= var1) {
               var3[var4] = 64;
            }

            ItemStack var6 = var0.parts.getStackInSlot(var5);
            if (!var6.isEmpty() && var0.slotEnabled(var5)) {
               Item var7 = var6.getItem();
               String var8 = HardwareItems.spec(var7, "Functions");
               var3[var4] |= 32;
               if (var8.equals("Sound")) {
                  var3[var4] |= 128;
               }

               String var9 = HardwareItems.spec(var7, "Jack");
               if (!var9.isEmpty()) {
                  var3[var4] |= 1 + List.of("RJ45", "F", "QSFP", "TRS", "RCA", "DA15", "TOSLINK", "Mini-DIN", "CVBS").indexOf(var9) << 8;
               }

               if (var8.contains("Ethernet")) {
                  var3[var4] |= 4;
               }

               if (var8.contains("FireWire")) {
                  var3[var4] |= 8;
               }

               if (var8.contains("RAID")) {
                  var3[var4] |= 16;
               }

               var3[var4] |= Bounds.clamp((long)((int)HardwareItems.number(var7, "Max Displays", var8.contains("VGA") ? 1.0 : 0.0)), 0, 2);
            }
         }

         return build(var0, var3);
      }
   }

   static Backplane build(RackBlade var0, int[] var1) {
      boolean var2 = var0.height() == 16 && "ABX".equals(HardwareItems.spec(var0.module.getItem(), "Maximum Motherboard Size"));
      return new Backplane(var0.bay, var0.height(), var2, var1);
   }

   Backplane(int var1, int var2, boolean var3, int[] var4) {
      this.cards = var4;
      this.vertical = var3;
      this.artwork = (List<Backplane.Plate>)(var3 ? new ArrayList<>() : this.plates);
      this.sockets = (List<Backplane.Jack>)(var3 ? new ArrayList<>() : this.jacks);
      if (var2 == 4 && var4.length == 16) {
         double var32 = var1 / 16.0 + 0.125;

         for (int var35 = 0; var35 < 16; var35++) {
            this.plates
               .add(new Backplane.Plate(StorageLayout.gpuSlot(var35), var4[var35], 0.15 + 0.186 * (var35 % 4), var32 + (1.5 - var35 / 4) * 0.054, 0.182, 0.049));
         }

         this.plates.add(new Backplane.Plate(0, 36, 0.88, var32, 0.117, 0.056));

         for (int var36 = 0; var36 < 2; var36++) {
            this.ps2[var36] = new Backplane.Jack(60 + var36, 0.852 + 0.056 * var36, var32 - 0.063, 0.023, 0.024);
         }

         this.jacks.add(new Backplane.Jack(0, 0.88, var32, 0.058, 0.028));
         this.styles.put(0, 3);
         this.slots.put(0, 0);
         this.ethernet = 1;
         this.mask = 4;
      } else {
         boolean var5 = var2 == 16;

         for (int var6 = 0; var6 < 2; var6++) {
            double var7 = var5 ? (var3 ? 0.22 : 0.245) + 0.055 * var6 : 0.046 + 0.048 * var6;
            double var9 = var5 ? (var3 ? 0.885 : 0.59) : (var1 + 0.5) / 16.0;
            this.ps2[var6] = new Backplane.Jack(60 + var6, var7, var9, 0.023, 0.024);
         }

         int var33 = !var5 && var4.length > 4 ? 2 : 1;
         int var34 = Math.max(1, (var4.length + var33 - 1) / var33);
         double var8 = 0.05;
         double var10 = var1 / 16.0 + (var5 ? (var3 ? var8 * var34 * 0.5 : 0.522) : var2 / 16.0 - 0.006);
         int var12 = 0;
         int var13 = 0;

         for (int var14 = 0; var14 < var4.length; var14++) {
            int var15 = var4[var14];
            int var16 = (var15 & 64) != 0 ? 43 + var12++ : 11 + var14;
            double var17 = var5 && !var3 ? 0.4 : 0.5 + (var14 % var33 - (var33 - 1) * 0.5) * 0.39;
            double var19 = var10 - (var14 / var33 + 0.5) * var8;
            this.artwork.add(new Backplane.Plate(var16, var15, var17, var19, 0.375, 0.045454545454545456));
            ArrayList<Integer> var21 = new ArrayList<>();

            for (int var22 = 0; var22 < (var15 & 3); var22++) {
               var21.add(-(++this.video));
            }

            if ((var15 & 8) != 0) {
               for (int var41 = 0; var41 < 2; var41++) {
                  var21.add(16 + this.fire++);
               }
            }

            if ((var15 & 4) != 0) {
               var21.add(this.ethernet++);
            }

            if ((var15 & 128) != 0) {
               var21.add(40 + var13++);
            }

            for (int var23 : var21) {
               this.slots.put(var23, var16);
               this.styles.put(var23, var15 >>> 8);
            }

            double var43 = 0.018;
            double var24 = 0.0;

            for (int var27 : var21) {
               var24 += SocketSize.of(var27).w + var43;
            }

            double var44 = var17 - var24 * 0.5;

            for (int var29 : var21) {
               double var30 = SocketSize.of(var29).w + var43;
               this.sockets.add(new Backplane.Jack(var29, var44 + var30 * 0.5, var19, var30 * 0.499, var8 * 0.49));
               var44 += var30;
            }

            this.mask |= var15 & 28;
         }

         if (this.vertical) {
            for (Backplane.Plate var39 : this.artwork) {
               this.plates.add(new Backplane.Plate(var39.slot, var39.flags, 0.5 - var39.y, 0.44 + var39.x - 0.5, var39.height, var39.width));
            }

            for (Backplane.Jack var40 : this.sockets) {
               this.jacks.add(new Backplane.Jack(var40.port, 0.5 - var40.y, 0.44 + var40.x - 0.5, var40.halfHeight, var40.halfWidth));
            }
         }

         this.mask = this.mask | Math.min(2, this.video);
      }
   }

   Backplane.Jack jack(int var1) {
      if (var1 != 60 && var1 != 61) {
         for (Backplane.Jack var3 : this.jacks) {
            if (var3.port == var1) {
               return var3;
            }
         }

         return null;
      } else {
         return this.ps2[var1 - 60];
      }
   }

   int hit(double var1, double var3) {
      for (Backplane.Jack var8 : this.ps2) {
         if (var8 != null && Math.abs(var1 - var8.x) <= var8.halfWidth && Math.abs(var3 - var8.y) <= var8.halfHeight) {
            return var8.port;
         }
      }

      for (Backplane.Jack var10 : this.jacks) {
         if (Math.abs(var1 - var10.x) <= var10.halfWidth && Math.abs(var3 - var10.y) <= var10.halfHeight) {
            return var10.port;
         }
      }

      return Integer.MIN_VALUE;
   }

   record Jack(int port, double x, double y, double halfWidth, double halfHeight) {
   }

   record Plate(int slot, int flags, double x, double y, double width, double height) {
   }
}
