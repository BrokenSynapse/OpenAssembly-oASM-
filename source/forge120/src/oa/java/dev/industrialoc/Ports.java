package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

final class Ports {
   static final int NIC = 4;
   static final int FIRE = 8;
   static final int RAID = 16;
   private static final int[] CARD_SLOTS = new int[]{11, 12, 13, 14, 15, 16, 17, 18, 43, 44};

   private static int packDirection(int var0, int var1) {
      return (var0 & 15) << 1 + 4 * var1 | (var0 >>> 4 & 3) << 16 + 2 * var1;
   }

   static int unpackDirection(int var0, int var1) {
      return var0 >>> 1 + 4 * var1 & 15 | (var0 >>> 16 + 2 * var1 & 3) << 4;
   }

   static void orient(double[] var0, List<PatchLinks.Link> var1, Level var2) {
      int var3 = 0;

      for (PatchLinks.Link var5 : var1) {
         align(var5, var2);

         for (PatchLinks.End var9 : new PatchLinks.End[]{var5.a, var5.b}) {
            var0[var3++] = var9.point.x;
            var0[var3++] = var9.point.y;
            var0[var3++] = var9.point.z;
         }

         Media var12 = var5.lead == null ? null : Media.find(var5.lead);
         var0[var3] = (var12 == Media.IEC && var5.a.bay == -6 ? '耀' : 0)
            | (var12 == null ? 0 : var12.ordinal() + 1 << 9)
            | (int)var0[var3] & 1
            | packDirection(orientation(var5.a, var2), 0)
            | packDirection(orientation(var5.b, var2), 1);
         var3++;
      }
   }

   static int orientation(PatchLinks.End var0, Level var1) {
      int var2 = Wiring.speakerOrientation(var0, var1);
      if (var2 != 0) {
         return var2;
      } else {
         double var3 = var0.point.x - var0.pos.getX() - 0.5;
         double var5 = var0.point.z - var0.pos.getZ() - 0.5;
         if (Math.abs(Math.max(Math.abs(var3), Math.abs(var5)) - 0.303) < 1.0E-4) {
            var3 = -var3;
            var5 = -var5;
         }

         int var7 = Math.abs(var3) > Math.abs(var5) ? (var3 > 0.0 ? 1 : 2) : (var5 > 0.0 ? 3 : 4);
         RackBlade var8 = var0.bay < 0 ? null : var0.blade(var1);
         return var8 != null && !var8.isSwitch() && var0.port < 60 && Backplane.of(var8).vertical ? var7 | 8 : var7;
      }
   }

   static boolean adapter(Item var0) {
      return !HardwareItems.spec(var0, "Functions").isEmpty();
   }

   static boolean accepts(RackBlade var0, int var1, ItemStack var2) {
      return (var1 >= 11 && var1 < 19 || var1 == 43 || var1 == 44) && var0.slotEnabled(var1) && !var2.isEmpty() && adapter(var2.getItem());
   }

   static int mask(RackBlade var0) {
      if (var0.panelMask != 0) {
         return var0.panelMask;
      } else {
         return var0.isSwitch() ? 4 : Backplane.of(var0).mask;
      }
   }

   static boolean has(RackBlade var0, int var1) {
      return (mask(var0) & var1) != 0;
   }

   static boolean raid(RackBlade var0) {
      return has(var0, 16);
   }

   static boolean caching(RackBlade var0) {
      if (!raid(var0)) {
         return false;
      } else {
         for (int var4 : CARD_SLOTS) {
            if (var0.slotEnabled(var4)) {
               ItemStack var5 = var0.parts.getStackInSlot(var4);
               if (!var5.isEmpty() && HardwareItems.number(var5.getItem(), "Cache drives", 0.0) > 0.0) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   static boolean fire(RackBlade var0) {
      return has(var0, 8);
   }

   static boolean twin(RackBlade var0) {
      return Processor.Board.of(var0.bios) == Processor.Board.TWIN;
   }

   static boolean connected(RackBlade var0, int var1) {
      return !var0.isSwitch() ? Backplane.of(var0).jack(var1) != null : var1 >= 0 && var1 < 8;
   }

   static RackBlade active(RackBlade var0, int var1) {
      return var0 != null && connected(var0, var1) ? var0 : null;
   }

   static int ethernet(int var0, RackBlade var1, double var2, double var4) {
      if (var1.isSwitch()) {
         return var0;
      } else {
         int var6 = Desk.hit(var1, var2, var4);
         return var6 >= 0 && var6 < 16 ? var6 : -1;
      }
   }

   static int nics(RackBlade var0) {
      return var0.isSwitch() ? 8 : Backplane.of(var0).ethernet;
   }

   static int peripheral(RackBlade var0, double var1, double var3, boolean var5) {
      int var6 = var0.isSwitch() ? Integer.MIN_VALUE : Desk.hit(var0, var1, var3 + (var5 ? 1 : 0));
      return var6 >= 16 && var6 < 40 ? var6 : Integer.MIN_VALUE;
   }

   static double tolerance(boolean var0) {
      return var0 ? 1.0 : 0.065;
   }

   static int display(RackBlade var0, double var1, float var3, boolean var4) {
      int var5 = var0.isSwitch() ? Integer.MIN_VALUE : Desk.hit(var0, var1, var3 + (var4 ? 1 : 0));
      return var5 < 0 ? var5 : Integer.MIN_VALUE;
   }

   static boolean missing(int var0) {
      return var0 == Integer.MIN_VALUE;
   }

   static boolean noVideo(RackBlade var0) {
      return var0.isSwitch() || !connected(var0, -1);
   }

   static int videoType(int var0) {
      return var0 < 0 ? -1 : var0;
   }

   static double jack(double var0, RackBlade var2, int var3) {
      Backplane.Jack var4 = var2.isSwitch() ? null : Backplane.of(var2).jack(var3);
      return var4 == null ? var0 : Desk.width(var2, var4.x());
   }

   static double level(double var0, RackBlade var2, int var3) {
      Backplane.Jack var4 = var2.isSwitch() ? null : Backplane.of(var2).jack(var3);
      return var4 == null ? var0 : Desk.height(var2, var4.y());
   }

   static void align(PatchLinks.Link var0, Level var1) {
      align(var0.a, var1);
      align(var0.b, var1);
   }

   private static void align(PatchLinks.End var0, Level var1) {
      if (var0.bay < 0) {
         Wiring.realign(var0, var1);
      } else {
         RackBlade var2 = var0.blade(var1);
         if (var2 != null && !var2.isSwitch()) {
            var0.point = var2.rack.port(var2, var0.port).point;
         }
      }
   }

   static void peripherals(ArrayDeque<PatchLinks.End> var0, PatchLinks.End var1, Level var2) {
      if (var1.bay >= 0) {
         RackBlade var3 = var1.blade(var2);
         if (var3 != null) {
            int var4 = Backplane.of(var3).fire;

            for (int var5 = 2; var5 < var4; var5++) {
               var0.add(var3.rack.port(var3, 16 + var5));
            }
         }
      }
   }

   static PatchLinks.End relay(PatchLinks var0, Level var1, PatchLinks.End var2, RackBlade var3) {
      int var4 = nics(var3);

      for (int var5 = 0; var5 < var4; var5++) {
         PatchLinks.End var6 = var0.relay(var1, var5 == 0 ? var2 : var3.rack.port(var3, var5));
         if (var6 != null) {
            return var6;
         }
      }

      return null;
   }

   static PatchLinks.Link occupied(PatchLinks var0, PatchLinks.End var1, RackBlade var2) {
      int var3 = nics(var2);

      for (int var4 = 0; var4 < var3; var4++) {
         PatchLinks.Link var5 = Wiring.through(var0, var4 == 0 ? var1 : var2.rack.port(var2, var4), var2.rack.getLevel(), 0);
         if (var5 != null) {
            return var5;
         }
      }

      return null;
   }

   static void sync(CompoundTag var0, RackBlade var1, boolean var2) {
      if (!var2) {
         int var3 = 256 | mask(var1);
         if (!var1.isSwitch()) {
            var0.putIntArray("SlotCards", Backplane.of(var1).cards);
            int var4 = var1.slots(19);
            var3 |= var4 << 9;
            int var5 = 0;

            for (int var6 = 0; var6 < var4; var6++) {
               if (!var1.parts.getStackInSlot(StorageLayout.slot(var6)).isEmpty()) {
                  var5 |= 1 << var6;
               }
            }

            var0.putInt("DriveMask", var5);
         }

         var0.putInt("PortMask", var3);
      }
   }

   static void load(CompoundTag var0, RackBlade var1) {
      var1.driveMask = var0.getInt("DriveMask");
      var1.panelMask = var0.getInt("PortMask");
      if (var1.panelMask != 0 && !var1.isSwitch()) {
         var1.backplane = Backplane.build(var1, var0.getIntArray("SlotCards"));
      }
   }

   static void changed(RackBlade var0, int var1) {
      if (var1 == 0 || var1 >= 11 && var1 < 35 || var1 == 43 || var1 == 44 || var1 >= 47) {
         var0.rack.changed();
      }
   }

   static Map<?, ?> network(Map<?, ?> var0, RackBlade var1) {
      if (!has(var1, 4)) {
         var0.remove(var1.id.toString());
      }

      return var0;
   }

   static int logicalBay(int var0, int var1, int var2, IntFunction<ItemStack> var3) {
      if (var0 == 1) {
         return var1;
      } else if (var0 >= 2 && var0 <= var2 + (var1 < 0 ? 1 : 0)) {
         int var4 = 1;

         for (int var5 = 0; var5 < var2; var5++) {
            if (var5 != var1) {
               ItemStack var6 = (ItemStack)var3.apply(var5);
               if (!var6.isEmpty() && var6.getItem() instanceof BootDrive && !StripedDrive.cacheDisk(var6)) {
                  if (++var4 == var0) {
                     return var5;
                  }
               }
            }
         }

         return -1;
      } else {
         return -1;
      }
   }

   static ItemStack volume(StripedDrive.Controller var0, int var1, RackBlade var2) {
      return NetBoot.partitionCount(StorageLayout.disk(var2, var1)) == 0 ? local(var0, var1, var2) : ItemStack.EMPTY;
   }

   static ItemStack local(StripedDrive.Controller var0, int var1, RackBlade var2) {
      int var3 = var2.slots(19);
      if (var1 >= 0 && var1 < var3) {
         ItemStack var4 = var2.parts.getStackInSlot(StorageLayout.slot(var1));
         if (StripedDrive.cacheDisk(var4)) {
            return ItemStack.EMPTY;
         } else if (StripedDrive.member(var4) == null) {
            return var4;
         } else {
            return raid(var2)
               ? var0.resolve(var1, var3, var1x -> var2.parts.getStackInSlot(StorageLayout.slot(var1x)), caching(var2))
               : ItemStack.EMPTY;
         }
      } else {
         return ItemStack.EMPTY;
      }
   }

   static String bootError(RackBlade var0) {
      return var0.boot >= 0
            && var0.boot < var0.slots(19)
            && StripedDrive.member(var0.parts.getStackInSlot(StorageLayout.slot(var0.boot))) != null
            && !raid(var0)
         ? "POST: RAID member offline. Install a Vault controller."
         : null;
   }
}
