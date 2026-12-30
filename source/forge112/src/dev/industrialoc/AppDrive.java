package dev.industrialoc;

import java.io.IOException;
import java.io.PrintWriter;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Maps logical drives and media for guest applications. Keep byte counts wide enough for large saves. */
final class AppDrive {
   static final String BAY = "ApcBay";
   static final String ID = "ApcVolume";
   static final String REQUEST = "ApcSelect";

   static boolean request(int var0, int var1, int var2, int var3, NBTTagCompound var4, CheckpointWire var5, PrintWriter var6) throws IOException {
      if (var0 == 9 && var1 == 26) {
         byte[] var7 = new byte[var3 >= 7 && var3 <= 1048684 ? var3 : 0];

         // A 1 MiB save spans up to 65 requests. A signed short wraps after two.
         for (int var8 = 0; var8 < var7.length; var8 += 16384) {
            if (!FastIo.pull(var5, var6, var2 + var8, Math.min(16384, var3 - var8), var7, var8)) {
               var7 = new byte[0];
               break;
            }
         }

         var4.func_74773_a("RmOp", var7);
         return true;
      } else {
         return request(var0, var1, var2, var3, var4);
      }
   }

   static boolean request(int var0, int var1, int var2, int var3, NBTTagCompound var4) {
      if (var0 == 9 && var1 == 22) {
         var4.func_74768_a("ApcSelect", var2);
         var4.func_74757_a("ApcCreate", var3 == 1);
         var4.func_74757_a("ApcProbe", var3 == 2);
         return true;
      } else {
         return false;
      }
   }

   static ItemStack resolve(CaseWasm var0, int var1) {
      if (var0.hardware instanceof RackBlade var2 && var1 >= 1 && var1 <= var2.slots(19) && (NetBoot.selected(var2) || var1 != var2.boot + 1)) {
         ItemStack var4 = var2.logicalDrive(var1 - 1);
         return !var4.func_190926_b() && var4.func_77973_b() instanceof BootDrive && !StripedDrive.cacheDisk(var4) ? var4 : ItemStack.field_190927_a;
      } else {
         return ItemStack.field_190927_a;
      }
   }

   static ItemStack storage(CaseWasm var0) {
      NBTTagCompound var1 = var0.diskCommitted;
      if (!var1.func_74764_b("ApcBay")) {
         return var0.bootMedium;
      } else {
         ItemStack var2 = resolve(var0, var1.func_74762_e("ApcBay"));
         return !var2.func_190926_b() && var1.func_186857_a("ApcVolume").equals(BootDrive.identity(var2)) ? var2 : ItemStack.field_190927_a;
      }
   }

   static byte[] emptyPartition() {
      byte[] var0 = new byte[2048];
      var0[510] = 85;
      var0[511] = -86;
      var0[466] = -37;
      var0[470] = 2;
      var0[474] = 2;
      return var0;
   }

   static NBTTagCompound advance(CaseWasm var0, NBTTagCompound var1) throws IOException {
      NBTTagCompound var2 = var0.diskCommitted;
      if (var2.func_74764_b("ApcBay")) {
         var1.func_74768_a("ApcBay", var2.func_74762_e("ApcBay"));
         var1.func_186854_a("ApcVolume", var2.func_186857_a("ApcVolume"));
      }

      if (var1.func_74764_b("RmOp")) {
         Removable.commit(var0, var1);
      }

      if (!var1.func_74764_b("ApcSelect")) {
         return var1;
      } else {
         int var3 = var1.func_74762_e("ApcSelect");
         boolean var4 = var1.func_74767_n("ApcProbe");
         var1.func_82580_o("ApcProbe");
         boolean var5 = var1.func_74767_n("ApcCreate");
         var1.func_82580_o("ApcSelect");
         var1.func_82580_o("ApcCreate");
         var1.func_74768_a("Reply", 0);
         if (var0.suspendedShell != null) {
            return var1;
         } else if (var4 && var3 == 0) {
            var1.func_74768_a("Reply", 1398032177);
            return var1;
         } else {
            int var6 = var0.hardware instanceof RackBlade var7
               ? 1 + Ports.logicalBay(var3, NetBoot.selected(var7) ? -1 : var7.boot, var7.slots(19), var7::logicalDrive)
               : 0;
            if (var3 >= 0 && var3 <= 32 && (var3 <= 1 || var6 != 0)) {
               if (var4) {
                  ItemStack var10 = var3 == 1 ? var0.bootMedium : resolve(var0, var6);
                  if (var10 != null && !var10.func_190926_b()) {
                     int var12 = BootDrive.capacity(var10) >>> 20;
                     var1.func_74768_a("Reply", var12 | (StripedDrive.get(var10) != null ? 65536 : 0));
                  }

                  return var1;
               } else {
                  if (var3 <= 1) {
                     var1.func_82580_o("ApcBay");
                     var1.func_82580_o("ApcVolume");
                  } else {
                     ItemStack var9 = resolve(var0, var6);
                     if (var9.func_190926_b()) {
                        return var1;
                     }

                     if (var5 && StripedDrive.blank(var9)) {
                        BootDrive.commit(var9, emptyPartition());
                        var0.hardware.markChanged();
                     }

                     byte[] var11 = BootDrive.blocks(var9);
                     if (var11.length < 512 || var11[510] != 85 || var11[511] != -86 || var11[466] != -37) {
                        return var1;
                     }

                     var1.func_74768_a("ApcBay", var6);
                     var1.func_186854_a("ApcVolume", BootDrive.identity(var9));
                  }

                  var1.func_74768_a("Reply", 1095779122);
                  var1.func_74768_a("DiskHead", -1);
                  return var1;
               }
            } else {
               return var1;
            }
         }
      }
   }

   static int configure(IocClock var0, ItemStack var1, CaseWasm var2) {
      if (var2.hardware instanceof RackBlade var3) {
         ComputeBoard.configure(var0, var3);
      }

      HybridTasks.shareGpu(var2.owner == null ? var2 : var2.owner, var0);
      Screens.configure(var2, var0);
      GameAudio.pump(var2, var0);
      DriveSounds.attach(var2, var1, var0);
      return NetBoot.configure(var0, var1);
   }
   static void shellActivity(CaseWasm vm, RackBlade blade, net.minecraft.nbt.NBTTagCompound state) {
      int volume = promptVolume(state);
      if (volume == 0) return;
      int bay = volume == 1 ? 0 : 1 + Ports.logicalBay(volume, NetBoot.selected(blade) ? -1 : blade.boot,
         blade.slots(19), blade::logicalDrive);
      if (volume > 1 && bay == 0) {
         int index = volume - Removable.fixed(vm) - 1;
         if (index >= 0) {
            var bays = Removable.bays(vm);
            if (index < bays.size() && bays.get(index).tile() instanceof RecordDeck.Port cd
                  && bays.get(index).format() < 0 && !cd.medium().func_190926_b() && !cd.doorOpen()) {
               DriveSounds.opticalActive(bays.get(index).tile());
            }
         }
         return;
      }
      ItemStack selected = volume == 1 ? vm.bootMedium : resolve(vm, bay);
      if (selected != null && NetBoot.soundDisk(selected).func_77973_b() instanceof BootDrive drive && DriveSounds.kind(drive.driveModel) >= 0)
         DriveSounds.arrayReady(NetBoot.soundSource(selected, blade.rack), NetBoot.soundDisk(selected));
   }
   static int promptVolume(net.minecraft.nbt.NBTTagCompound state) {
      String cells = state.func_74779_i("TextCells");
      int caret = state.func_74762_e("ScreenCaret") - 1;
      if (caret < 0 || caret >= cells.length()) return 0;
      int width = state.func_74762_e("TextColumns") == 120 ? 120 : 80;
      int row = caret / width * width;
      String line = cells.substring(row, Math.min(row + width, cells.length())).stripLeading();
      if (line.startsWith("stitch:")) line = line.substring(7);
      int end = line.indexOf(" #");
      if (end < 2 || !line.startsWith("/")) return 0;
      int n = 0;
      for (int i = 1; i < end && line.charAt(i) != '/'; ++i) {
         int digit = line.charAt(i) - '0';
         if (digit < 0 || digit > 9 || (n = n * 10 + digit) > 96) return 0;
      }
      return n;
   }
}
