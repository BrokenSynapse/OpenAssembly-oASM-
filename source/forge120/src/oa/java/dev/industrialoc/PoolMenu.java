package dev.industrialoc;

import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class PoolMenu {
   boolean open;
   boolean saved;
   private boolean host;
   private int row;
   private int count;
   private String status;
   private PoolMenu.Choice confirm;
   private int confirmingMode;

   private String layout(int var1) {
      return var1 == 1 ? "whole volume" : var1 + " boot disks";
   }

   private List<PoolMenu.Choice> rows(RackBlade var1) {
      ArrayList var2 = new ArrayList();
      if (this.host) {
         for (int var3 = 0; var3 < var1.slots(19); var3++) {
            ItemStack var4 = NetBoot.local(var1, var3);
            if (var4.getItem() instanceof BootDrive) {
               int var5 = NetBoot.partitionCount(StorageLayout.disk(var1, var3));
               String var6 = var5 < 0 ? "Offline   " + this.layout(-var5) : (var5 > 0 ? "Shared   " + this.layout(var5) : "Local");
               var2.add(
                  new PoolMenu.Choice(String.format("%-25s %6d MiB     %s", NetBoot.volume(var1, var3), BootDrive.capacity(var4) >> 20, var6), var3, var4, null)
               );
            }
         }
      } else {
         var2.add(new PoolMenu.Choice("Local HDD   /   use Boot page selection", -1, null, null));

         for (NetBoot.Target var8 : NetBoot.targets(var1)) {
            var2.add(new PoolMenu.Choice(var8.name() + (NetBoot.busy(var1, var8) ? "   busy" : ""), -1, null, var8));
         }
      }

      return var2;
   }

   private void reset() {
      this.row = 0;
      this.count = 1;
      this.status = "";
      this.confirm = null;
   }

   void show(RackBios var1, boolean var2, int var3) {
      RackBlade var4 = var1.blade;
      this.open = true;
      this.saved = false;
      this.host = var2 && NetBoot.provider(var4);
      this.reset();
      List var5 = this.rows(var4);
      int var6 = this.host ? NetBoot.head(var4, var3) : -1;

      for (int var7 = 0; var7 < var5.size(); var7++) {
         PoolMenu.Choice var8 = (PoolMenu.Choice)var5.get(var7);
         if (this.host ? var8.bay == var6 : NetBoot.chosen(var4, var8.remote)) {
            this.row = var7;
            return;
         }
      }

      if (this.host && var3 >= 0) {
         this.status = "Volume unavailable. Check array members and RAID controller.";
      }

      if (!this.host && NetBoot.selected(var4)) {
         this.status = "Saved target is offline. Use Back to keep the selection.";
      }
   }

   void click(RackBios var1, int var2, int var3) {
      if (var3 == 1) {
         if (var2 >= 68) {
            this.key(var1, 14);
         } else if (var2 < 22 && this.host || var2 >= 22 && var2 < 47 && !this.host && NetBoot.provider(var1.blade)) {
            this.key(var1, 15);
         }
      } else if (var3 >= 5 && var3 < 20) {
         int var4 = Math.max(0, this.row - 14) + var3 - 5;
         if (var4 < this.rows(var1.blade).size() && this.row != var4) {
            this.row = var4;
            this.status = "";
            this.confirm = null;
            this.count = 1;
         }
      } else if (var3 == 24) {
         if (var2 >= 66) {
            this.key(var1, 14);
         } else if (var2 < 10) {
            this.key(var1, 200);
         } else if (var2 < 20) {
            this.key(var1, 208);
         } else if (var2 < 41 && this.host) {
            this.key(var1, var2 < 30 ? 203 : 205);
         } else if (var2 >= 41) {
            this.key(var1, 28);
         }
      }
   }

   void key(RackBios var1, int var2) {
      RackBlade var3 = var1.blade;
      if (!this.open) {
         this.show(var1, false, -1);
      } else if (var2 == 1 || var2 == 14 || var2 == 49) {
         this.open = false;
      } else if (var2 == 15 && NetBoot.provider(var3)) {
         this.show(var1, !this.host, -1);
      } else {
         List var4 = this.rows(var3);
         if (!var4.isEmpty()) {
            this.row = Math.min(this.row, var4.size() - 1);
            if (var2 != 200 && var2 != 208) {
               if (!this.host || var2 != 203 && var2 != 205) {
                  if (var2 == 28 || var2 == 156) {
                     PoolMenu.Choice var9 = (PoolMenu.Choice)var4.get(this.row);
                     if (!var3.hasBoard()) {
                        this.status = "Install a motherboard first.";
                        return;
                     }

                     if (this.host) {
                        int var6 = NetBoot.partitionCount(StorageLayout.disk(var3, var9.bay));
                        if (!var9.equals(this.confirm) || this.confirmingMode != var6) {
                           this.confirmingMode = var6;
                           this.confirm = var9;
                           this.status = "Confirm to "
                              + (
                                 var6 > 0
                                    ? "stop sharing this volume"
                                    : (
                                       var6 < 0
                                          ? "restore shares"
                                          : (this.count == 1 ? "share this whole volume" : "split this blank volume into " + this.count + " boot disks")
                                    )
                              );
                           return;
                        }

                        this.confirm = null;

                        try {
                           NetBoot.share(var3, var9.bay, this.count);
                           this.count = 1;
                           this.status = var6 > 0 ? "Sharing stopped. Data retained." : "Shared on QSFP. Keep this server running or in BIOS.";
                        } catch (IOException var8) {
                           this.status = var8.getMessage();
                        }
                     } else if (var9.remote != null && NetBoot.busy(var3, var9.remote)) {
                        this.status = "Already mounted by another client.";
                     } else {
                        NetBoot.select(var3, var9.remote);
                        var1.status = "Saved " + NetBoot.label(var3) + ". Boot it or install from M-Disc.";
                        this.saved = true;
                        this.open = false;
                     }
                  }
               } else {
                  PoolMenu.Choice var5 = (PoolMenu.Choice)var4.get(this.row);
                  if (NetBoot.partitionCount(StorageLayout.disk(var3, var5.bay)) != 0 || BootDrive.occupied(var5.disk)) {
                     this.status = "Existing data is preserved. Only a blank volume can be split.";
                     this.confirm = null;
                     return;
                  }

                  this.count = var2 == 203 ? (this.count == 1 ? 8 : this.count / 2) : (this.count == 8 ? 1 : this.count * 2);
                  this.status = "";
                  this.confirm = null;
               }
            } else {
               this.row = Math.floorMod(this.row + (var2 == 200 ? -1 : 1), var4.size());
               this.status = "";
               this.confirm = null;
               this.count = 1;
            }
         }
      }
   }

   void draw(RackBios var1, char[][] var2) {
      RackBlade var3 = var1.blade;
      BiosSetup.put(var2, 0, 1, 80, "QSFP   /   Network boot                                     " + var3.id.toString().substring(0, 6));
      BiosSetup.put(
         var2,
         1,
         1,
         68,
         (this.host ? "  Boot target        " : "[ Boot target ]      ")
            + (NetBoot.provider(var3) ? (this.host ? "[ Share volumes ]" : "  Share volumes") : "")
      );
      BiosSetup.put(var2, 1, 68, 80, "[ Back ]");
      BiosSetup.put(var2, 2, 1, 80, "Boot device    " + NetBoot.label(var3));
      BiosSetup.put(
         var2,
         3,
         1,
         80,
         this.host
            ? "VOLUME                      CAPACITY        NETWORK ACCESS"
            : "AVAILABLE BOOT DISKS     /     * saved target     /     one writer per disk"
      );
      List var4 = this.rows(var3);
      this.row = Math.max(0, Math.min(this.row, var4.size() - 1));
      int var5 = Math.max(0, this.row - 14);

      for (int var6 = var5; var6 < Math.min(var5 + 15, var4.size()); var6++) {
         BiosSetup.put(
            var2,
            5 + var6 - var5,
            0,
            80,
            (var6 == this.row ? "> " : "  ")
               + (!this.host && NetBoot.chosen(var3, ((PoolMenu.Choice)var4.get(var6)).remote) ? "* " : "  ")
               + ((PoolMenu.Choice)var4.get(var6)).title
         );
      }

      if (this.host && var4.isEmpty()) {
         BiosSetup.put(var2, 5, 1, 80, "No local volumes. Install disks or complete a RAID set.");
      }

      if (!this.host && var4.size() == 1) {
         String var9 = NetBoot.linkHint(var3);
         BiosSetup.put(var2, 7, 1, 80, var9.isEmpty() ? "No shares found. Check the server power and QSFP path." : var9);
         BiosSetup.put(var2, 9, 1, 80, "On the 2U or 4U storage server, open Boot > Share volumes.");
         BiosSetup.put(var2, 10, 1, 80, "Share a disk or RAID array and leave the server running or in BIOS.");
      }

      int var10 = this.host && !var4.isEmpty() ? NetBoot.partitionCount(StorageLayout.disk(var3, ((PoolMenu.Choice)var4.get(this.row)).bay)) : 0;
      String var7 = var10 > 0 ? "Stop sharing" : (var10 < 0 ? "Restore shares" : "Share volume");
      if (!var4.isEmpty()) {
         BiosSetup.put(
            var2,
            20,
            1,
            80,
            this.row
               + 1
               + " / "
               + var4.size()
               + "    "
               + (
                  this.host
                     ? (
                        var10 == 0
                           ? "Enter shares " + this.layout(this.count) + "    Left / right splits blank volumes"
                           : "Enter to " + var7.toLowerCase(Locale.ROOT) + "    " + this.layout(Math.abs(var10))
                     )
                     : "Enter saves the highlighted target"
               )
         );
      }

      BiosSetup.put(var2, 21, 1, 80, this.status);
      String var8 = this.host ? NetBoot.linkHint(var3) : "";
      BiosSetup.put(
         var2,
         23,
         1,
         80,
         !var8.isEmpty()
            ? var8
            : (
               this.host
                  ? "Sharing reserves the volume for network clients. Tab switches pages."
                  : "Boot the saved disk or use M-Disc to install an OS on a blank target."
            )
      );
      BiosSetup.put(var2, 24, 1, 20, "[ Up ]   [ Down ]");
      if (this.host && var10 == 0 && !var4.isEmpty()) {
         BiosSetup.put(var2, 24, 20, 41, "[ Fewer ] [ More ]");
      }

      if (!var4.isEmpty()) {
         BiosSetup.put(var2, 24, 41, 66, this.confirm != null ? "[ Confirm ]" : (this.host ? "[ " + var7 + " ]" : "[ Save boot target ]"));
      }

      BiosSetup.put(var2, 24, 66, 80, "[ Back ]");
   }

   private record Choice(String title, int bay, ItemStack disk, NetBoot.Target remote) {
   }
}
