package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.IntFunction;

final class StripedDrive {
   static final int STRIPE = 4096;
   private static final String TAG = "OpenAssemblyRaid0";
   private static final Map<ItemStack, StripedDrive> volumes = new WeakHashMap<>();
   final ItemStack first;
   private final ItemStack[] disks;
   private final UUID id;
   private byte[] image;
   static final String CACHE = "OasmReadCache";
   volatile StripedDrive.ReadCache readCache;

   static boolean cacheDisk(ItemStack var0) {
      return !var0.isEmpty() && var0.getTag() != null && var0.getTag().hasUUID("OasmReadCache");
   }

   static void attach(ItemStack var0, ItemStack var1) {
      CompoundTag var2 = member(var0);
      if (var2 != null && var2.getInt("Index") == 0 && blank(var1)) {
         var1.getOrCreateTagElement("Controller");
         var1.getTag().putUUID("OasmReadCache", var2.getUUID("Array"));
      } else {
         throw new IllegalArgumentException("Choose a blank cache and the first array member.");
      }
   }

   static StripedDrive.ReadCache accelerator(ItemStack var0) {
      StripedDrive var1 = get(var0);
      return var1 == null ? null : var1.readCache;
   }

   private StripedDrive(ItemStack[] var1, UUID var2) {
      this.disks = var1;
      this.first = var1[0];
      this.id = var2;
   }

   static synchronized StripedDrive get(ItemStack var0) {
      return volumes.get(var0);
   }

   static int lanes(ItemStack var0) {
      StripedDrive var1 = get(var0);
      return var1 == null ? 1 : var1.disks.length;
   }

   static ItemStack spindle(ItemStack var0, int var1) {
      StripedDrive var2 = get(var0);
      return var2 == null ? var0 : var2.disks[var1];
   }

   int width() {
      return this.disks.length;
   }

   static CompoundTag member(ItemStack var0) {
      return var0.getTagElement("OpenAssemblyRaid0");
   }

   static int width(CompoundTag var0) {
      return var0.contains("Width") ? var0.getInt("Width") : 2;
   }

   static boolean blank(ItemStack var0) {
      if (NetBoot.partitionCount(var0) == 0 && !cacheDisk(var0) && var0.getItem() instanceof BootDrive && !BootDrive.occupied(var0)) {
         CompoundTag var1 = var0.getTag();
         if (var1 == null) {
            return true;
         } else {
            for (int var2 = 0; var2 < 4; var2++) {
               if (var1.contains("IndustrialSystemPartition" + var2)) {
                  return false;
               }
            }

            return true;
         }
      } else {
         return false;
      }
   }

   static void create(ItemStack var0, ItemStack var1) {
      create(new ItemStack[]{var0, var1});
   }

   static void create(ItemStack[] var0) {
      if (var0.length >= 2 && var0.length <= 16) {
         Set var1 = Collections.newSetFromMap(new IdentityHashMap());

         for (ItemStack var5 : var0) {
            if (!var1.add(var5) || !blank(var5) || var5.getItem() != var0[0].getItem()) {
               throw new IllegalArgumentException("Choose distinct blank drives of one model.");
            }
         }

         if ((long)BootDrive.capacity(var0[0]) * var0.length > 2147483647L) {
            throw new IllegalArgumentException("Array exceeds the 2 GiB address limit.");
         } else {
            UUID var6 = UUID.randomUUID();

            for (int var7 = 0; var7 < var0.length; var7++) {
               CompoundTag var8 = new CompoundTag();
               var8.putUUID("Array", var6);
               var8.putInt("Width", var0.length);
               var8.putInt("Index", var7);
               var0[var7].addTagElement("OpenAssemblyRaid0", var8);
            }
         }
      } else {
         throw new IllegalArgumentException("Select 2 to 16 drives.");
      }
   }

   private int size(int var1, int var2) {
      int var3 = 4096 * this.disks.length;
      return var1 / var3 * 4096 + Bounds.clamp((long)(var1 % var3 - var2 * 4096), 0, 4096);
   }

   private void transfer(byte[] var1, byte[][] var2, boolean var3) {
      int var4 = 0;

      while (var4 < var1.length) {
         int var5 = var4 / 4096;
         int var6 = var5 / this.disks.length * 4096;
         int var7 = Math.min(4096, var1.length - var4);
         byte[] var8 = var2[var5 % this.disks.length];
         if (var3) {
            System.arraycopy(var1, var4, var8, var6, var7);
         } else {
            System.arraycopy(var8, var6, var1, var4, var7);
         }

         var4 += var7;
      }
   }

   int usedBytes() {
      if (this.image != null) {
         return this.image.length;
      } else {
         int var1 = 0;

         for (ItemStack var5 : this.disks) {
            var1 = Math.addExact(var1, member(var5).getByteArray("Stripes").length);
         }

         return var1;
      }
   }

   byte[] read() {
      if (this.image != null) {
         return this.image;
      } else {
         byte[][] var1 = new byte[this.disks.length][];
         int var2 = 0;

         for (int var3 = 0; var3 < this.disks.length; var3++) {
            var1[var3] = member(this.disks[var3]).getByteArray("Stripes");
            var2 = Math.addExact(var2, var1[var3].length);
         }

         for (int var4 = 0; var4 < this.disks.length; var4++) {
            if (var1[var4].length != this.size(var2, var4)) {
               throw new IllegalStateException("Incomplete RAID stripes");
            }
         }

         byte[] var5 = new byte[var2];
         this.transfer(var5, var1, false);
         return this.image = var5;
      }
   }

   void write(byte[] var1) {
      byte[][] var2 = new byte[this.disks.length][];

      for (int var3 = 0; var3 < this.disks.length; var3++) {
         var2[var3] = new byte[this.size(var1.length, var3)];
      }

      this.transfer(var1, var2, true);

      for (int var4 = 0; var4 < this.disks.length; var4++) {
         member(this.disks[var4]).putByteArray("Stripes", var2[var4]);
      }

      this.image = var1;
   }

   static final class Controller {
      private final Map<Integer, ItemStack> cache = new HashMap<>();

      ItemStack resolve(int var1, int var2, IntFunction<ItemStack> var3) {
         return this.resolve(var1, var2, var3, false);
      }

      ItemStack resolve(int var1, int var2, IntFunction<ItemStack> var3, boolean var4) {
         if (var1 >= 0 && var1 < var2) {
            ItemStack var5 = (ItemStack)var3.apply(var1);
            CompoundTag var6 = StripedDrive.member(var5);
            if (var6 == null) {
               return StripedDrive.cacheDisk(var5) ? ItemStack.EMPTY : var5;
            } else {
               int var7 = StripedDrive.width(var6);
               if (var7 >= 2 && var7 <= var2 && var6.getInt("Index") == 0 && var6.hasUUID("Array")) {
                  UUID var8 = var6.getUUID("Array");
                  ItemStack[] var9 = new ItemStack[var7];

                  for (int var10 = 0; var10 < var2; var10++) {
                     ItemStack var11 = (ItemStack)var3.apply(var10);
                     CompoundTag var12 = StripedDrive.member(var11);
                     if (var12 != null && var12.hasUUID("Array") && var8.equals(var12.getUUID("Array"))) {
                        int var13 = var12.getInt("Index");
                        if (var13 < 0
                           || var13 >= var7
                           || var9[var13] != null
                           || StripedDrive.width(var12) != var7
                           || var11.getItem() != var5.getItem()) {
                           return ItemStack.EMPTY;
                        }

                        var9[var13] = var11;
                     }
                  }

                  for (ItemStack var25 : var9) {
                     if (var25 == null) {
                        return ItemStack.EMPTY;
                     }
                  }

                  StripedDrive var18 = StripedDrive.get(this.cache.get(var1));
                  if (var18 == null || !var18.id.equals(var8) || !Arrays.equals((Object[])var18.disks, (Object[])var9)) {
                     ItemStack var20 = new ItemStack(var5.getItem());
                     var20.getOrCreateTagElement("ArrayVolume");
                     var20.getTag().putUUID("IocBootId", var8);
                     synchronized (StripedDrive.class) {
                        StripedDrive.volumes.put(var20, new StripedDrive(var9, var8));
                     }

                     this.cache.put(var1, var20);
                  }

                  ItemStack var21 = this.cache.get(var1);
                  ItemStack var24 = null;
                  ItemStack var26 = null;

                  for (int var14 = 0; var4 && var14 < var2; var14++) {
                     ItemStack var15 = (ItemStack)var3.apply(var14);
                     if (StripedDrive.cacheDisk(var15) && var8.equals(var15.getTag().getUUID("OasmReadCache"))) {
                        if (var24 == null) {
                           var24 = var15;
                        } else if (var26 == null) {
                           var26 = var15;
                        }
                     }
                  }

                  StripedDrive var27 = StripedDrive.get(var21);
                  if (var24 == null) {
                     var27.readCache = null;
                  } else if (var27.readCache == null || var27.readCache.disk != var24 || var27.readCache.second != var26) {
                     var27.readCache = new StripedDrive.ReadCache(var24, var26);
                  }

                  return var21;
               } else {
                  return ItemStack.EMPTY;
               }
            }
         } else {
            return ItemStack.EMPTY;
         }
      }
   }

   static final class ReadCache {
      final ItemStack disk;
      final ItemStack second;
      final int[] pages;
      final int firstPages;
      final int offset;

      ReadCache(ItemStack var1, ItemStack var2) {
         this.disk = var1;
         this.second = var2;
         this.offset = 0;
         this.firstPages = BootDrive.capacity(var1) / 4096;
         this.pages = new int[this.firstPages + (var2 == null ? 0 : BootDrive.capacity(var2) / 4096)];
      }

      ReadCache(StripedDrive.ReadCache var1, int var2) {
         this.disk = var1.disk;
         this.second = var1.second;
         this.pages = var1.pages;
         this.firstPages = var1.firstPages;
         this.offset = var2;
      }

      int slot(int var1) {
         var1 += this.offset;
         int var2 = var1 % this.pages.length;
         int var3 = Math.min(this.firstPages, this.pages.length - this.firstPages);
         if (var2 < var3 * 2) {
            return var2 / 2 + (var2 % 2 == 0 ? 0 : this.firstPages);
         } else {
            return this.firstPages > var3 ? var2 - var3 : var2;
         }
      }

      boolean contains(int var1, int var2) {
         if (var1 >= 0 && var2 > 0) {
            synchronized (this.pages) {
               for (int var4 = var1 / 4096; var4 <= (var1 + var2 - 1) / 4096; var4++) {
                  if (this.pages[this.slot(var4)] != var4 + this.offset + 1) {
                     return false;
                  }
               }

               return true;
            }
         } else {
            return false;
         }
      }

      boolean access(int var1, int var2, boolean var3) {
         synchronized (this.pages) {
            return this.accessLocked(var1, var2, var3);
         }
      }

      private boolean accessLocked(int var1, int var2, boolean var3) {
         if (var2 > 0 && var1 >= 0) {
            boolean var4 = true;

            for (int var5 = var1 / 4096; var5 <= (var1 + var2 - 1) / 4096; var5++) {
               int var6 = this.slot(var5);
               if (this.pages[var6] != var5 + this.offset + 1) {
                  var4 = false;
               }

               if (!var3) {
                  this.pages[var6] = var5 + this.offset + 1;
               } else if (this.pages[var6] == var5 + this.offset + 1) {
                  this.pages[var6] = 0;
               }
            }

            return var4 && !var3;
         } else {
            return false;
         }
      }
   }
}
