package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.item.ItemStack;

import java.util.TreeMap;
import java.util.Map.Entry;

final class RaidMenu {
   private final TreeMap<Integer, ItemStack> selected = new TreeMap<>();
   private int row;
   private boolean confirm;
   private final TreeMap<Integer, ItemStack> caches = new TreeMap<>();
   private String status = "";

   void reset() {
      this.selected.clear();
      this.caches.clear();
      this.row = 0;
      this.confirm = false;
      this.status = "";
   }

   private int count(BiosSetup.Hardware var1) {
      return Bounds.clamp((long)(var1.choices(BiosSetup.Field.RAID) - 1), 0, 32);
   }

   private int offset() {
      return Math.max(0, this.row - 16);
   }

   int row() {
      return this.row;
   }

   boolean array(BiosSetup.Hardware var1) {
      return this.caches.isEmpty() && this.row < this.count(var1) && StripedDrive.member(var1.physical(this.row)) != null;
   }

   boolean arrayClick(int var1, BiosSetup.Hardware var2) {
      int var3 = var1 - 5 + this.offset();
      if (var1 >= 5 && var1 <= 21 && var3 < this.count(var2) && this.caches.isEmpty() && StripedDrive.member(var2.physical(var3)) != null) {
         this.confirm = false;
         this.row = var3;
         return true;
      } else {
         return false;
      }
   }

   void click(int var1, BiosSetup.Hardware var2) {
      if (var1 == 24) {
         this.reset();
      } else if (var1 >= 5 && var1 <= 21 && var1 + this.offset() <= 5 + this.count(var2)) {
         if (this.row != var1 - 5 + this.offset()) {
            this.confirm = false;
         }

         this.row = var1 - 5 + this.offset();
         this.key(28, var2);
      }
   }

   private boolean caching(BiosSetup.Hardware var1) {
      return !(var1 instanceof RackBios var2 && !Ports.caching(var2.blade));
   }

   boolean key(int var1, BiosSetup.Hardware var2) {
      if (!this.caching(var2)) {
         this.caches.clear();
         if (var1 == 46) {
            this.status = "Read cache requires a Vault R16i.";
            return true;
         }
      }

      int var3 = this.count(var2);
      if (var1 != 203 && var1 != 205 && var1 != 15) {
         if (var1 == 14 || var1 == 1) {
            this.reset();
         } else if (var1 == 46 && this.row < var3) {
            this.confirm = false;
            ItemStack var14 = var2.physical(this.row);
            if (StripedDrive.cacheDisk(var14)) {
               var14.func_77978_p().func_82580_o("OasmReadCache");
               this.status = "Cache released. Array contents unchanged.";
            } else if (this.caches.remove(this.row) != null) {
               this.status = "Cache selection cleared.";
            } else if (StripedDrive.blank(var14)) {
               if (this.caches.size() >= 2) {
                  this.status = "Two cache drives maximum.";
                  return true;
               }

               this.selected.remove(this.row);
               this.caches.put(this.row, var14);
               this.status = "Enter on array head to attach, or create a new array.";
            } else {
               this.status = "C requires a blank drive or an assigned cache.";
            }
         } else if (var1 != 200 && var1 != 208) {
            if (var1 == 28 || var1 == 156) {
               for (Entry var5 : this.caches.entrySet()) {
                  if ((Integer)var5.getKey() >= var3
                     || var2.physical((Integer)var5.getKey()) != var5.getValue()
                     || !StripedDrive.blank((ItemStack)var5.getValue())) {
                     this.reset();
                     this.status = "Cache changed. Select drives again.";
                     return true;
                  }
               }

               if (this.row < var3) {
                  ItemStack var13 = var2.physical(this.row);
                  this.status = "";
                  if (this.caches.containsKey(this.row)) {
                     this.status = "C clears the cache selection.";
                     return true;
                  }

                  if (!this.caches.isEmpty() && StripedDrive.member(var13) != null) {
                     int var17 = this.caches.size();
                     NBTTagCompound var18 = StripedDrive.member(var13);

                     for (int var7 = 0; var7 < var3; var7++) {
                        ItemStack var8 = var2.physical(var7);
                        if (StripedDrive.cacheDisk(var8) && var18.func_186857_a("Array").equals(var8.func_77978_p().func_186857_a("OasmReadCache"))) {
                           if (++var17 > 2) {
                              this.status = "Two caches maximum. Release a cache first.";
                              return true;
                           }
                        }
                     }

                     try {
                        for (ItemStack var20 : this.caches.values()) {
                           StripedDrive.attach(var13, var20);
                        }

                        this.reset();
                        this.status = "Read cache attached.";
                     } catch (IllegalArgumentException var9) {
                        this.status = var9.getMessage();
                     }

                     return true;
                  }

                  if (this.selected.remove(this.row) == null) {
                     if (!StripedDrive.blank(var13)) {
                        this.status = "Requires a blank drive.";
                     } else if (this.selected.size() >= 16) {
                        this.status = "Up to 16 members per array.";
                     } else if (!this.selected.isEmpty() && this.selected.firstEntry().getValue().func_77973_b() != var13.func_77973_b()) {
                        this.status = "Select the same model as the first drive.";
                     } else {
                        this.selected.put(this.row, var13);
                     }
                  }
               } else if (this.selected.size() < 2) {
                  this.status = "Choose at least two blank drives.";
               } else if (!this.confirm) {
                  this.confirm = true;
                  this.status = "No redundancy. Enter again to create and select as boot disk.";
               } else {
                  this.confirm = false;

                  for (Entry var15 : this.selected.entrySet()) {
                     if ((Integer)var15.getKey() >= var3 || var2.physical((Integer)var15.getKey()) != var15.getValue()) {
                        this.reset();
                        this.status = "Drives changed. Select members again.";
                        return true;
                     }
                  }

                  try {
                     StripedDrive.create(this.selected.values().toArray(ItemStack[]::new));
                     int var12 = this.selected.firstKey();

                     for (ItemStack var6 : this.caches.values()) {
                        StripedDrive.attach(var2.physical(var12), var6);
                     }

                     var2.apply(BiosSetup.Field.DRIVE, var12);
                     this.reset();
                     this.row = var12;
                     this.status = "RAID 0 created. Boot drive " + (var12 + 1) + ".";
                  } catch (IllegalArgumentException var10) {
                     this.status = var10.getMessage();
                  }
               }
            }
         } else {
            this.row = Math.floorMod(this.row + (var1 == 200 ? -1 : 1), var3 + 1);
            this.confirm = false;
            this.status = "";
         }

         return true;
      } else {
         return false;
      }
   }

   void draw(char[][] var1, BiosSetup.Hardware var2) {
      int var3 = this.count(var2);
      BiosSetup.put(var1, 3, 1, 80, (this.caching(var2) ? "R16i / read cache" : "R16 / no cache") + "   RAID 0   /   4 KiB stripes   /   blank matching drives");
      int var4 = this.offset();

      for (int var5 = var4; var5 < Math.min(var4 + 17, var3); var5++) {
         ItemStack var6 = var2.physical(var5);
         NBTTagCompound var7 = StripedDrive.member(var6);
         String var8 = var7 != null
            ? "RAID " + var7.func_186857_a("Array").toString().substring(0, 6) + "  " + (var7.func_74762_e("Index") + 1) + "/" + StripedDrive.width(var7)
            : (
               StripedDrive.cacheDisk(var6)
                  ? "Cache " + var6.func_77978_p().func_186857_a("OasmReadCache").toString().substring(0, 6)
                  : (StripedDrive.blank(var6) ? "Blank" : "In use")
            );
         String name = var6.func_190926_b() ? "Empty" : HardwareItems.displayName(var6);
         if (var7 != null && var2 instanceof RackBios var10 && NetBoot.provider(var10.blade)) {
            int var11 = NetBoot.head(var10.blade, var5);
            int var12 = var11 < 0 ? 0 : NetBoot.partitionCount(var2.physical(var11));
            var8 += "   " + (var11 < 0 ? "Missing head" : (var12 > 0 ? "QSFP x" + var12 : (var12 < 0 ? "Offline" : "Local")));
         }

         String marker = this.caches.containsKey(var5) ? "[C]" : this.selected.containsKey(var5) ? "[x]" : "[ ]";
         drawRow(var1, 5 + var5 - var4, (this.row == var5 ? "> " : "  ") + marker + " " + (var5 + 1),
            name, var6.func_190926_b() ? "" : var8);
      }

      long var13 = this.selected.values().stream().mapToLong(BootDrive::capacity).sum() >> 20;
      if (var3 - var4 < 17) {
         BiosSetup.put(
            var1,
            5 + var3 - var4,
            0,
            80,
            (this.row == var3 ? "> " : "  ")
               + "Create RAID 0    "
               + this.selected.size()
               + " drives   "
               + var13
               + " MiB"
               + (this.caching(var2) ? "   Cache " + (this.caches.values().stream().mapToLong(BootDrive::capacity).sum() >> 20) + " MiB" : "")
         );
      }

      BiosSetup.put(var1, 22, 1, 80, this.status);
      BiosSetup.put(var1, 24, 1, 80, (this.caching(var2) ? "C: select/release cache   " : "") + "Enter: select/create   Backspace: reset");
   }

   static void drawRow(char[][] screen, int line, String slot, String name, String status) {
      // Keep two-digit slots and long anvil names from shifting the array or QSFP state off screen.
      BiosSetup.put(screen, line, 0, 8, slot);
      BiosSetup.put(screen, line, 10, 40, name.length() > 30 ? name.substring(0, 27) + "..." : name);
      BiosSetup.put(screen, line, 42, 80, status);
   }
}
