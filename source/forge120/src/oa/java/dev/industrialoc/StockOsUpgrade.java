package dev.industrialoc;



import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class StockOsUpgrade {
   private static final int SECTOR = 512;
   private static final int BOOT_ENTRY = 446;
   private static final int DATA_ENTRY = 462;
   private static final List<String> BURMESE_FILES = List.of(
      "boot/init.py", "lib/download.py", "lib/line_editor.py", "lib/package_repo.py", "lib/shell_tools.py"
   );

   private StockOsUpgrade() {
   }

   static boolean supported(String media) {
      return "ioc-cerberus".equals(media) || "ioc-selene".equals(media) || "ioc-burmese".equals(media);
   }

   static byte[] apply(String media, byte[] existing, byte[] fresh, int capacity) throws IOException {
      StockOsUpgrade.Layout old = layout(existing, capacity);
      StockOsUpgrade.Layout release = layout(fresh, Math.max(capacity, 16777216));
      if (matches(media, old.owner) && matches(media, release.owner)) {
         boolean selene = media.equals("ioc-selene");
         byte[] data;
         if (selene) {
            if (old.dataEnd != capacity) {
               throw invalid();
            }

            data = existing.length <= old.dataStart ? new byte[0] : Arrays.copyOfRange(existing, old.dataStart, existing.length);
         } else {
            if (existing.length > old.dataEnd) {
               throw invalid();
            }

            data = media.equals("ioc-burmese") ? burmeseArchive(existing, old, fresh, release) : Arrays.copyOfRange(existing, old.dataStart, existing.length);
         }

         int partitionBytes = selene ? capacity - release.dataStart : (media.equals("ioc-cerberus") ? old.dataEnd - old.dataStart : data.length);
         if (partitionBytes >= 512 && partitionBytes <= capacity - release.dataStart && data.length <= partitionBytes) {
            byte[] next = Arrays.copyOf(existing, release.dataStart + data.length);
            System.arraycopy(fresh, 512, next, 512, Math.min(fresh.length, release.dataStart) - 512);
            if (fresh.length < release.dataStart) {
               Arrays.fill(next, fresh.length, release.dataStart, (byte)0);
            }

            System.arraycopy(data, 0, next, release.dataStart, data.length);
            putInt(next, 458, release.dataStart / 512 - 1);
            putInt(next, 470, release.dataStart / 512);
            putInt(next, 474, partitionBytes / 512);
            return next;
         } else {
            throw new IOException("Not enough free space for the OS upgrade. Drive unchanged.");
         }
      } else {
         throw new IOException("This disc does not match the installed OS. Drive unchanged.");
      }
   }

   private static boolean matches(String media, String owner) {
      return switch (media) {
         case "ioc-cerberus" -> owner.equals("Cerberus");
         case "ioc-selene" -> owner.startsWith("Selene ");
         case "ioc-burmese" -> owner.equals("Burmese") || owner.equals("Python 3.15.2");
         default -> false;
      };
   }

   private static StockOsUpgrade.Layout layout(byte[] disk, int capacity) throws IOException {
      if (disk.length >= 1536
         && disk.length <= capacity
         && disk[510] == 85
         && disk[511] == -86
         && disk[450] == -38
         && disk[466] == -37
         && BootDrive.word(disk, 454) == 1) {
         for (int i = 478; i < 510; i++) {
            if (disk[i] != 0) {
               throw invalid();
            }
         }

         long start = Integer.toUnsignedLong(BootDrive.word(disk, 470)) * 512L;
         long size = Integer.toUnsignedLong(BootDrive.word(disk, 474)) * 512L;
         if (start >= 1536L && start + size <= capacity && size != 0L && start / 512L == Integer.toUnsignedLong(BootDrive.word(disk, 458)) + 1L) {
            StockOsUpgrade.Member boot = member(disk, 512, (int)Math.min(start, (long)disk.length));
            if (!boot.name.equals("boot.wasm") || boot.deleted || BootDrive.word(disk, 1024) != 1836278016 || BootDrive.word(disk, 1028) != 1) {
               throw invalid();
            } else if (boot.end > start - 1024L) {
               throw invalid();
            } else {
               for (int ix = boot.end; ix < Math.min(start, (long)disk.length); ix++) {
                  if (disk[ix] != 0) {
                     throw invalid();
                  }
               }

               return new StockOsUpgrade.Layout((int)start, (int)(start + size), text(disk, 777, 32));
            }
         } else {
            throw invalid();
         }
      } else {
         throw invalid();
      }
   }

   private static byte[] burmeseArchive(byte[] existing, StockOsUpgrade.Layout old, byte[] fresh, StockOsUpgrade.Layout release) throws IOException {
      Map<String, StockOsUpgrade.Member> stock = new HashMap<>();
      int at = release.dataStart;

      while (at < fresh.length && fresh[at] != 0) {
         StockOsUpgrade.Member entry = member(fresh, at, Math.min(fresh.length, release.dataEnd));
         if (BURMESE_FILES.contains(entry.name) && !entry.deleted) {
            stock.put(entry.name, entry);
         }

         at = entry.end;
      }

      if (stock.size() != BURMESE_FILES.size()) {
         throw new IOException("Upgrade disc is missing package-manager files.");
      } else {
         ByteArrayOutputStream result = new ByteArrayOutputStream();
         boolean hasInit = false;
         int members = 0;
         int boundary = Math.min(existing.length, old.dataEnd);
         int atx = old.dataStart;

         while (atx < boundary && existing[atx] != 0) {
            StockOsUpgrade.Member entry = member(existing, atx, boundary);
            if (entry.name.equals("boot/init.py") && !entry.deleted) {
               hasInit = true;
            }

            if (!BURMESE_FILES.contains(entry.name) || entry.deleted) {
               result.write(existing, atx, entry.end - atx);
               members++;
            }

            atx = entry.end;
         }

         if (hasInit && boundary - atx >= 1024 && members + BURMESE_FILES.size() <= 1024) {
            for (int i = atx; i < existing.length; i++) {
               if (existing[i] != 0) {
                  throw invalid();
               }
            }

            for (String name : BURMESE_FILES) {
               StockOsUpgrade.Member entryx = stock.get(name);
               result.write(fresh, entryx.start, entryx.end - entryx.start);
            }

            result.writeBytes(new byte[1024]);
            return result.toByteArray();
         } else {
            throw invalid();
         }
      }
   }

   static StockOsUpgrade.Member member(byte[] disk, int at, int boundary) throws IOException {
      if (at <= boundary - 512 && text(disk, at + 257, 6).equals("ustar")) {
         int sum = 0;

         for (int i = 0; i < 512; i++) {
            sum += i >= 148 && i < 156 ? 32 : disk[at + i] & 255;
         }

         if (sum != octal(disk, at + 148, 8)) {
            throw invalid();
         } else {
            long size = octal(disk, at + 124, 12);
            long end = at + 512 + (size + 512L - 1L) / 512L * 512L;
            if (size >= 0L && end <= boundary) {
               return new StockOsUpgrade.Member(text(disk, at, 100), at, (int)end, disk[at + 156] == 68);
            } else {
               throw invalid();
            }
         }
      } else {
         throw invalid();
      }
   }

   static long octal(byte[] bytes, int offset, int length) throws IOException {
      try {
         return Long.parseLong(text(bytes, offset, length).trim(), 8);
      } catch (NumberFormatException var4) {
         throw invalid();
      }
   }

   private static String text(byte[] bytes, int offset, int length) {
      int end = offset;

      while (end < offset + length && bytes[end] != 0) {
         end++;
      }

      return new String(bytes, offset, end - offset, StandardCharsets.US_ASCII);
   }

   private static void putInt(byte[] disk, int offset, int value) {
      for (int i = 0; i < 4; i++) {
         disk[offset + i] = (byte)(value >>> 8 * i);
      }
   }

   private static IOException invalid() {
      return new IOException("Unrecognized OS disk layout. Drive unchanged.");
   }

   private record Layout(int dataStart, int dataEnd, String owner) {
   }

   record Member(String name, int start, int end, boolean deleted) {
   }
}
