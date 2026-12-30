package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.RecordItem;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

final class MDisc {
   static final int RW_CAPACITY = 716800;
   static final int CAPACITY = 4700000;
   static final int BD_CAPACITY = 25000000;
   final int visible;
   final int recorded;
   final int capacity;

   MDisc(int var1, int var2) throws IOException {
      this(var1, var2, 4700000);
   }

   MDisc(int var1, int var2, int var3) throws IOException {
      this.capacity = var3;
      if (var1 >= 0 && var2 >= var1 && var2 <= var3) {
         this.visible = var1;
         this.recorded = var2;
      } else {
         throw new IOException("Invalid M-Disc accounting");
      }
   }

   int logicalFree() {
      return this.capacity - this.visible;
   }

   int recordable() {
      return this.capacity - this.recorded;
   }

   MDisc append(int var1) throws IOException {
      if (this.capacity == 716800 && var1 > 0) {
         return new MDisc(var1, var1, 716800);
      } else if (this.visible != 0) {
         throw new IOException("Clear the current session first");
      } else if (var1 > 0 && var1 <= this.recordable()) {
         return new MDisc(var1, this.recorded + var1, this.capacity);
      } else {
         throw new IOException("Insufficient recordable capacity");
      }
   }

   MDisc clear() throws IOException {
      return new MDisc(0, this.capacity == 716800 ? 0 : this.recorded, this.capacity);
   }

   static boolean blankType(ItemStack var0) {
      return var0.getItem() == IndustrialOC.RW_DISC || var0.getItem() == IndustrialOC.BLANK_DISC || var0.getItem() == IndustrialOC.BD_DISC;
   }

   static boolean readable(ItemStack var0) {
      return !var0.isEmpty()
         && !(var0.getItem() instanceof RecordItem)
         && (!blankType(var0) || var0.hasTag() && var0.getTag().getInt("SessionBytes") > 0);
   }

   static int savedUsage(ItemStack var0) {
      return blankType(var0) && var0.hasTag() ? var0.getTag().getInt("RecordedBytes") : -1;
   }

   static MDisc inspect(ItemStack var0) throws IOException {
      if (var0.isEmpty()) {
         throw new IOException("Tray empty");
      } else {
         int var1 = var0.getItem() == IndustrialOC.RW_DISC
            ? 716800
            : (
               var0.getItem() != IndustrialOC.TEN_CD
                     && var0.getItem() != IndustrialOC.BD_DISC
                     && var0.getItem() != IndustrialOC.PYTHON_CD
                     && var0.getItem() != IndustrialOC.BURMESE_CD
                     && var0.getItem() != IndustrialOC.DEVKIT_CD
                  ? 4700000
                  : 25000000
            );
         if (blankType(var0)) {
            CompoundTag var3 = var0.getTag();
            return var3 == null ? new MDisc(0, 0, var1) : new MDisc(var3.getInt("SessionBytes"), var3.getInt("RecordedBytes"), var1);
         } else {
            int var2 = InstallationCD.mediaSize(IndustrialOC.media(var0));
            return new MDisc(var2, var2, var1);
         }
      }
   }

   static ItemStack stack(MDisc var0, String var1) {
      ItemStack var2 = new ItemStack(
         var0.capacity == 716800 ? IndustrialOC.RW_DISC : (var0.capacity == 25000000 ? IndustrialOC.BD_DISC : IndustrialOC.BLANK_DISC)
      );
      CompoundTag var3 = new CompoundTag();
      var3.putInt("SessionBytes", var0.visible);
      var3.putInt("RecordedBytes", var0.recorded);
      var3.putString("IndustrialMedia", var1);
      var2.setTag(var3);
      return var2;
   }

   static ItemStack burn(ItemStack var0, ItemStack var1) throws IOException {
      if (!readable(var1)) {
         throw new IOException("Source has no recorded session");
      } else {
         byte[] var2 = InstallationCD.imageBytes(IndustrialOC.media(var1));
         MDisc var3 = inspect(var0).append(var2.length);
         String var4 = archive(var2, InstallationCD.mediaFolder().resolve("recordings"));
         return stack(var3, var4);
      }
   }

   static String archive(byte[] var0, Path var1) throws IOException {
      if (var0.length != 0 && var0.length <= 25000000) {
         StringBuilder var2 = new StringBuilder("burn-");

         try {
            for (int var6 : MessageDigest.getInstance("SHA-256").digest(var0)) {
               var2.append(String.format("%02x", var6 & 255));
            }
         } catch (NoSuchAlgorithmException var13) {
            throw new AssertionError(var13);
         }

         Files.createDirectories(var1);
         Path var14 = var1.resolve(var2 + ".iso");
         if (!Files.exists(var14)) {
            Path var15 = Files.createTempFile(var1, "session-", ".tmp");

            try {
               Files.write(var15, var0);

               try {
                  Files.move(var15, var14, StandardCopyOption.ATOMIC_MOVE);
               } catch (FileAlreadyExistsException var11) {
               }
            } finally {
               Files.deleteIfExists(var15);
            }
         }

         return var2.toString();
      } else {
         throw new IOException("Invalid recording size");
      }
   }
}
