package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map.Entry;

final class MonitorDesk {
   final TreeMap<Integer, Integer> location = new TreeMap<>();
   final Map<Integer, Integer> front = new HashMap<>();
   int connected;
   int lastFocus = -1;
   int input = 1;

   static int chord(int var0, int var1) {
      return var1 == 200 ? 134 : (var1 == 208 ? 135 : var0);
   }

   static int first(int var0) {
      return Integer.numberOfTrailingZeros(var0);
   }

   int selected(int var1) {
      return this.front.getOrDefault(var1, -1);
   }

   void update(int var1, Set<Integer> var2, int var3) {
      if (var1 != 0) {
         int var4 = first(var1);
         boolean var5 = this.location.isEmpty();
         if ((var1 & 1 << this.input) == 0) {
            this.input = var4;
         }

         this.location.keySet().removeIf(var1x -> var1x != 0 && !var2.contains(var1x));
         this.location.replaceAll((var2x, var3x) -> (var1 & 1 << var3x) == 0 ? var4 : var3x);
         this.location.putIfAbsent(0, var4);

         for (int var7 : var2) {
            this.location.putIfAbsent(var7, this.input);
         }

         this.front.entrySet().removeIf(var1x -> !var1x.getKey().equals(this.location.get(var1x.getValue())));
         if (var3 != this.lastFocus && this.location.containsKey(var3)) {
            this.input = this.location.get(var3);
            this.front.put(this.input, var3);
         }

         boolean var12 = (var1 & ~this.connected) != 0;

         for (int var8 : this.location.values()) {
            if (!this.front.containsKey(var8)) {
               this.reveal(var8);
            }
         }

         if (var12 || var5) {
            for (int var14 = var1; var14 != 0; var14 &= var14 - 1) {
               int var15 = first(var14);
               if (this.selected(var15) < 0) {
                  for (Entry var10 : this.location.entrySet()) {
                     int var11 = (Integer)var10.getKey();
                     if (this.selected((Integer)var10.getValue()) != var11) {
                        var10.setValue(var15);
                        this.front.put(var15, var11);
                        break;
                     }
                  }
               }
            }
         }

         this.connected = var1;
         this.lastFocus = var3;
      }
   }

   void reveal(int var1) {
      this.front.remove(var1);

      for (Entry var3 : this.location.entrySet()) {
         if ((Integer)var3.getValue() == var1) {
            this.front.put(var1, (Integer)var3.getKey());
            return;
         }
      }
   }

   int cycle(int var1, int var2) {
      ArrayList var3 = new ArrayList();

      for (Entry var5 : this.location.entrySet()) {
         if ((Integer)var5.getValue() == var1) {
            var3.add((Integer)var5.getKey());
         }
      }

      if (var3.isEmpty()) {
         return -1;
      } else {
         int var6 = (Integer)var3.get(Math.floorMod(var3.indexOf(this.selected(var1)) + var2, var3.size()));
         this.front.put(var1, var6);
         return var6;
      }
   }

   int move(int var1, int var2) {
      int var3 = this.selected(var1);
      if (var3 >= 0 && Integer.bitCount(this.connected) >= 2) {
         int var4 = var1;

         do {
            var4 = Math.floorMod(var4 + var2, 32);
         } while ((this.connected & 1 << var4) == 0);

         int var5 = this.selected(var4);
         this.location.put(var3, var4);
         this.front.put(var4, var3);
         this.reveal(var1);
         if (this.selected(var1) < 0 && var5 >= 0) {
            this.location.put(var5, var1);
            this.front.put(var1, var5);
         }

         return this.selected(var1);
      } else {
         return var3;
      }
   }

   void save(CompoundTag var1) {
      int[] var2 = new int[this.location.size() * 3];
      int var3 = 0;

      for (Entry var5 : this.location.entrySet()) {
         var2[var3++] = (Integer)var5.getKey();
         var2[var3++] = (Integer)var5.getValue();
         var2[var3++] = this.selected((Integer)var5.getValue()) == (Integer)var5.getKey() ? 1 : 0;
      }

      var1.putIntArray("MonitorTasks", var2);
      var1.putInt("MonitorMask", this.connected);
   }

   static MonitorDesk load(CompoundTag var0) {
      MonitorDesk var1 = new MonitorDesk();
      int[] var2 = var0.getIntArray("MonitorTasks");

      for (int var3 = 0; var3 + 2 < var2.length; var3 += 3) {
         if (var2[var3] >= 0 && var2[var3 + 1] > 0 && var2[var3 + 1] <= 20) {
            var1.location.put(var2[var3], var2[var3 + 1]);
            if (var2[var3 + 2] == 1) {
               var1.front.put(var2[var3 + 1], var2[var3]);
            }
         }
      }

      var1.connected = var0.getInt("MonitorMask");
      return var1;
   }
}
