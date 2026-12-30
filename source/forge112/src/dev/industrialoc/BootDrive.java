package dev.industrialoc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;

final class BootDrive extends Item {
   static final int CAPACITY = 16777216;
   final int capacity;
   final BootDrive.Model driveModel;
   private static final String RAW = "IndustrialBlockData";
   private static final String LEGACY = "IndustrialSystemPartition";

   BootDrive() {
      this(16, BootDrive.Model.BROWN);
   }

   BootDrive(int mib, BootDrive.Model driveModel) {
      this.capacity = mib << 20;
      this.driveModel = driveModel;
   }

   static int capacity(ItemStack drive) {
      StripedDrive raid = StripedDrive.get(drive);
      return raid != null
         ? NetBoot.capacity(raid.width() * capacity(raid.first), drive)
         : NetBoot.capacity(drive.func_77973_b() instanceof BootDrive ? ((BootDrive)drive.func_77973_b()).capacity : 0, drive);
   }

   static UUID identity(ItemStack drive) {
      if (!(drive.func_77973_b() instanceof BootDrive)) {
         return null;
      } else {
         if (!drive.func_77942_o()) {
            drive.func_77982_d(new NBTTagCompound());
         }

         NBTTagCompound tag = drive.func_77978_p();
         if (!tag.func_186855_b("IocBootId")) {
            tag.func_186854_a("IocBootId", UUID.randomUUID());
         }

         return tag.func_186857_a("IocBootId");
      }
   }

   static byte[] blocks(ItemStack drive) {
      StripedDrive raid = StripedDrive.get(drive);
      if (raid != null) {
         return raid.read();
      } else {
         return drive.func_77942_o() ? drive.func_77978_p().func_74770_j("IndustrialBlockData") : new byte[0];
      }
   }

   static boolean occupied(ItemStack drive) {
      return StripedDrive.member(drive) != null
         || blocks(drive).length > 0
         || drive.func_77942_o() && drive.func_77978_p().func_74764_b("IndustrialSystemPartition0");
   }

   static void commit(ItemStack drive, byte[] data) throws IOException {
      if (!NetBoot.commit(drive, data)) {
         if (!(drive.func_77973_b() instanceof BootDrive) || data.length > capacity(drive)) {
            throw new IOException("Invalid HDD write");
         } else if (StripedDrive.member(drive) != null) {
            throw new IOException("RAID member requires its partner");
         } else {
            StripedDrive raid = StripedDrive.get(drive);
            if (raid != null) {
               raid.write(data);
            } else {
               drive.func_77983_a("IndustrialBlockData", new NBTTagByteArray(data));
            }
         }
      }
   }

   static int word(byte[] b, int at) {
      return b[at] & 0xFF | (b[at + 1] & 0xFF) << 8 | (b[at + 2] & 0xFF) << 16 | b[at + 3] << 24;
   }

   private static String ascii(byte[] b, int at, int size) {
      int n = 0;

      while (n < size && b[at + n] != 0) {
         n++;
      }

      return new String(b, at, n, StandardCharsets.US_ASCII);
   }

   private static long octal(byte[] b, int at, int length) throws IOException {
      try {
         return Long.parseLong(ascii(b, at, length).trim(), 8);
      } catch (NumberFormatException var4) {
         throw new IOException("Invalid archive number");
      }
   }

   private static int header(byte[] raw, int entry, int capacity) throws IOException {
      if (entry >= 0 && entry < 4 && raw.length >= 512 && raw[510] == 85 && raw[511] == -86) {
         int record = 446 + 16 * entry;
         long start = Integer.toUnsignedLong(word(raw, record + 8)) * 512L;
         long end = start + Integer.toUnsignedLong(word(raw, record + 12)) * 512L;
         if (raw[record + 4] == -38 && start >= 512L && end <= capacity && end > start) {
            long pos = start;

            while (pos + 512L <= Math.min((long)raw.length, end)) {
               int p = (int)pos;
               if (ascii(raw, p + 257, 6).equals("ustar")) {
                  int sum = 0;

                  for (int i = 0; i < 512; i++) {
                     sum += i >= 148 && i < 156 ? 32 : raw[p + i] & 255;
                  }

                  if (sum != octal(raw, p + 148, 8)) {
                     throw new IOException("Invalid boot archive checksum");
                  }

                  long size = octal(raw, p + 124, 12);
                  if (size >= 0L && pos + 512L + size <= end) {
                     if (ascii(raw, p, 100).equals("boot.wasm") && (raw[p + 156] == 48 || raw[p + 156] == 0)) {
                        if (size >= 8L && size <= 8388608L && pos + 512L + size <= raw.length) {
                           return p;
                        }

                        throw new IOException("Invalid boot file");
                     }

                     pos += 512L + (size + 511L) / 512L * 512L;
                     continue;
                  }

                  throw new IOException("Invalid boot archive extent");
               }
               break;
            }

            throw new IOException("boot.wasm missing");
         } else {
            throw new IOException("No boot volume");
         }
      } else {
         throw new IOException("No MBR on selected drive");
      }
   }

   static boolean present(ItemStack drive, int entry) {
      if (!(drive.func_77973_b() instanceof BootDrive)) {
         return false;
      } else if (drive.func_77942_o() && drive.func_77978_p().func_150297_b("IndustrialSystemPartition" + entry, 7)) {
         return true;
      } else {
         try {
            header(blocks(drive), entry, capacity(drive));
            return true;
         } catch (IOException var3) {
            return false;
         }
      }
   }

   static String label(ItemStack drive, int entry) {
      byte[] raw = blocks(drive);

      try {
         String label = ascii(raw, header(raw, entry, capacity(drive)) + 265, 32);
         if (!label.isEmpty()) {
            return label;
         }
      } catch (IOException var4) {
      }

      return "Partition " + (entry + 1);
   }

   static byte[] read(ItemStack drive, int entry) throws IOException {
      if (!(drive.func_77973_b() instanceof BootDrive)) {
         throw new IOException("No HDD installed");
      } else {
         byte[] raw = blocks(drive);
         return raw.length == 0 && drive.func_77942_o() && drive.func_77978_p().func_150297_b("IndustrialSystemPartition" + entry, 7)
            ? (byte[])drive.func_77978_p().func_74770_j("IndustrialSystemPartition" + entry).clone()
            : readImage(raw, entry, capacity(drive));
      }
   }

   static byte[] readImage(byte[] raw, int entry, int capacity) throws IOException {
      int p = header(raw, entry, capacity);
      int length = (int)octal(raw, p + 124, 12);
      return Arrays.copyOfRange(raw, p + 512, p + 512 + length);
   }

   public NBTTagCompound getNBTShareTag(ItemStack var1) {
      return StorageTags.view(var1);
   }

   static enum Model {
      BROWN,
      VELOCIREX,
      SSD, X30K;
   }
}
