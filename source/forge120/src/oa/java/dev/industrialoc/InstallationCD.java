package dev.industrialoc;

import net.minecraftforge.fml.ModList;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.ScheduledFuture;

/** Validates media identifiers and reads optical images from the bundled set or the local media directory. */
final class InstallationCD {
   private static final int SECTOR = 2048;
   private final byte[] bytes;
   private final int directory;
   private final int limit;
   private String stockMedia = "";

   InstallationCD() throws IOException {
      this("");
   }

   InstallationCD(String media) throws IOException {
      this(openMedia(media));
      this.stockMedia = media;
   }

   static Path mediaFolder() {
      return ProfilePaths.media(net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get());
   }

   // Only these images ship in the mod. Old disc IDs remain readable with a local ISO.
   private static boolean stockImage(String media) {
      return media.equals("ioc-cerberus") || media.equals("ioc-benchmark") || media.equals("ioc-devkit");
   }

   static int mediaSize(String media) throws IOException {
      if (media.equals("ioc-openos-lts")) {
         media = "ioc-selene";
      }

      if (!media.isEmpty()
         && !stockImage(media)) {
         Path file = mediaPath(media.equals("ioc-openos") ? "openos" : media);
         long size = Files.size(file);
         if (size > 25000000L) {
            throw new IOException("Oversized optical media");
         } else {
            return (int)size;
         }
      } else {
         return imageBytes(media).length;
      }
   }

   static byte[] imageBytes(String media) throws IOException {
      return readImage(openMedia(media));
   }

   private static Path mediaPath(String media) throws IOException {
      if (media.matches("burn-[0-9a-f]{64}")) {
         return mediaFolder().resolve("recordings").resolve(media + ".iso");
      } else if (!media.matches("[a-zA-Z0-9_-]{1,48}")) {
         throw new IOException("Invalid media identifier");
      } else {
         return mediaFolder().resolve(media + ".iso");
      }
   }

   private static InputStream openMedia(String media) throws IOException {
      if (media.equals("ioc-openos-lts")) {
         media = "ioc-selene";
      }

      if (media.equals("ioc-stitch")) {
         throw new IOException("This installation disc has been retired");
      } else {
         if (media.equals("ioc-openos")) {
            media = "openos";
         }

         InputStream source;
         if (media.isEmpty()) {
            source = InstallationCD.class.getResourceAsStream("/assets/industrialoc/wasm/install.iso");
         } else if (!stockImage(media)) {
            Path iso = mediaPath(media);
            if (!Files.isRegularFile(iso) || Files.size(iso) > 25000000L) {
               throw new IOException("Unknown or oversized optical media");
            }

            source = Files.newInputStream(iso);
         } else {
            source = InstallationCD.class.getResourceAsStream("/assets/industrialoc/wasm/" + media.substring(4) + ".iso");
         }

         return source;
      }
   }

   private static byte[] readImage(InputStream source) throws IOException {
      byte[] var5;
      try (InputStream in = source) {
         if (in == null) {
            throw new IOException("Installation CD image missing");
         }

         ByteArrayOutputStream data = new ByteArrayOutputStream();
         byte[] buffer = new byte[4096];

         int n;
         while ((n = in.read(buffer)) != -1) {
            if (n > 25000000 - data.size()) {
               throw new IOException("Oversized optical media");
            }

            data.write(buffer, 0, n);
         }

         var5 = data.toByteArray();
      }

      return var5;
   }

   InstallationCD(InputStream source) throws IOException {
      this.bytes = readImage(source);
      int pvd = 32768;
      if (this.bytes.length >= pvd + 2048 && this.bytes[pvd] == 1 && "CD001".equals(new String(this.bytes, pvd + 1, 5, StandardCharsets.US_ASCII))) {
         int root = pvd + 156;
         this.directory = this.extent(root);
         this.limit = this.directory + this.size(root);
      } else {
         throw new IOException("Invalid CD volume");
      }
   }

   private int u32(int i) {
      return this.bytes[i] & 0xFF | (this.bytes[i + 1] & 0xFF) << 8 | (this.bytes[i + 2] & 0xFF) << 16 | this.bytes[i + 3] << 24;
   }

   private int extent(int record) throws IOException {
      long offset = Integer.toUnsignedLong(this.u32(record + 2)) * 2048L;
      if (offset > this.bytes.length) {
         throw new IOException("Invalid CD sector");
      } else {
         return (int)offset;
      }
   }

   private int size(int record) throws IOException {
      int n = this.u32(record + 10);
      if (n >= 0 && n <= this.bytes.length - this.extent(record)) {
         return n;
      } else {
         throw new IOException("Invalid CD extent");
      }
   }

   byte[] read(String name) throws IOException {
      int p = this.directory;

      while (p < this.limit) {
         int length = this.bytes[p] & 255;
         if (length != 0) {
            if (length < 34 || p + length > this.limit) {
               throw new IOException("Invalid CD directory");
            }

            int chars = this.bytes[p + 32] & 255;
            if (chars > length - 33) {
               throw new IOException("Invalid CD filename");
            }

            if (name.equals(new String(this.bytes, p + 33, chars, StandardCharsets.US_ASCII))) {
               int at = this.extent(p);
               return Arrays.copyOfRange(this.bytes, at, at + this.size(p));
            }

            p += length;
         } else {
            p += 2048 - p % 2048;
         }
      }

      throw new FileNotFoundException("File missing from CD: " + name);
   }

   byte[] system() throws IOException {
      try {
         return this.read("SYSTEM.WAS;1");
      } catch (FileNotFoundException var2) {
         return null;
      }
   }

   byte[] upgrade(byte[] base, int recorded, int capacity) throws IOException, InterruptedException {
      InstallationCD.Reply release = this.run("install", 1, 0, new byte[0], false, recorded, Math.max(capacity, 16777216));
      if (release.code == 0 && release.writes != null) {
         return StockOsUpgrade.apply(this.stockMedia, base, release.writes, capacity);
      } else {
         throw new IOException("Could not read OS from upgrade disc.");
      }
   }

   InstallationCD.Reply run(String command, int bays, int selected, byte[] base, boolean occupied) throws IOException, InterruptedException {
      return this.run(command, bays, selected, base, occupied, -1);
   }

   InstallationCD.Reply run(String command, int bays, int selected, byte[] base, boolean occupied, int recorded) throws IOException, InterruptedException {
      return this.run(command, bays, selected, base, occupied, recorded, 16777216);
   }

   InstallationCD.Reply run(String command, int bays, int selected, byte[] base, boolean occupied, int recorded, int capacity) throws IOException, InterruptedException {
      if (!"upgrade".equals(command) || !StockOsUpgrade.supported(this.stockMedia)) {
         MDisc state = new MDisc(
            this.bytes.length, recorded == -1 ? this.bytes.length : recorded, Math.max(this.bytes.length, recorded) > 4700000 ? 25000000 : 4700000
         );
         Path shell = Files.createTempFile("industrialoc-cd", ".wasm");
         Process proc = null;
         ScheduledFuture<?> timeout = null;

         try {
            Files.write(shell, this.read("BOOT.BIN;1"));
            proc = new ProcessBuilder(CaseWasm.assets().resolve("industrial-worker.exe").toString(), shell.toString(), "0", shell.toString())
               .redirectErrorStream(true)
               .start();
            timeout = CaseWasm.deadline(proc, 90);
            int initialSelection = selected;
            byte[] staged = null;
            int used = base.length;
            StringBuilder output = new StringBuilder();

            try (
               BufferedReader in = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.US_ASCII));
               PrintWriter out = new PrintWriter(proc.getOutputStream(), true);
            ) {
               int reply = 0;

               for (int tick = 0; tick < 131072; tick++) {
                  out.println("STEP " + tick + " 1 " + reply);
                  String line = in.readLine();
                  if (line != null && line.startsWith("DONE ")) {
                     int code = Integer.parseInt(line.substring(5));
                     return new InstallationCD.Reply(code, selected, output.toString(), code == 0 && staged != null ? Arrays.copyOf(staged, used) : null);
                  }

                  if (line == null || !line.startsWith("PAUSED 0 ")) {
                     if (line == null || !line.startsWith("PAUSED 1 7 ")) {
                        throw new IOException("CD shell failed: " + line);
                     }

                     String[] args = line.split(" ");
                     int op = Integer.parseInt(args[3]);
                     int index = Integer.parseUnsignedInt(args[4]);
                     if (op == 0 && index >= 0) {
                        reply = index < command.length() ? command.charAt(index) : 0;
                     } else if (op == 2) {
                        reply = bays;
                     } else if (op == 3) {
                        reply = selected;
                     } else if (op == 12) {
                        reply = state.logicalFree();
                     } else if (op == 13) {
                        reply = state.recordable();
                     } else if (op == 17) {
                        int cd = Integer.parseUnsignedInt(args[5]);
                        if (index < 0 || index > capacity - 512 || cd < 0 || cd > this.bytes.length - 512) {
                           throw new IOException("Sector comparison bounds");
                        }

                        byte[] disk = staged == null ? base : staged;
                        reply = 1;

                        for (int j = 0; j < 512; j++) {
                           if ((index + j < used ? disk[index + j] : 0) != this.bytes[cd + j]) {
                              reply = 0;
                              break;
                           }
                        }
                     } else if (op == 15) {
                        reply = used;
                     } else if (op == 18) {
                        reply = capacity;
                     } else if (op == 14) {
                        reply = state.capacity;
                     } else if (op == 4 && index >= 0 && index <= this.bytes.length - 4) {
                        reply = this.u32(index);
                     } else if (op == 8 && staged == null) {
                        reply = index >= 0 && index < 4 && (bays & 1 << index) != 0 ? 1 : 0;
                        if (reply == 1) {
                           selected = index;
                        }
                     } else if (op == 9) {
                        if (output.length() < 240 && (index == 10 || index >= 32 && index < 127)) {
                           output.append((char)index);
                        }

                        reply = 1;
                     } else if (op == 10) {
                        reply = occupied ? 1 : 0;
                     } else if (op == 11 && index >= 0 && index <= capacity - 4) {
                        byte[] disk = staged == null ? base : staged;
                        reply = 0;

                        for (int jx = 0; jx < 4 && index + jx < used; jx++) {
                           reply |= (disk[index + jx] & 255) << 8 * jx;
                        }
                     } else {
                        if (op != 5 && op != 6 && op != 16 || selected != initialSelection || selected < 0 || selected >= 4 || (bays & 1 << selected) == 0) {
                           throw new IOException("Unsupported optical operation");
                        }

                        int arg = Integer.parseUnsignedInt(args[5]);
                        int dest = op == 5 ? index : arg;
                        int length = op == 5 ? 4 : 512;
                        if (dest < 0 || dest > capacity - length) {
                           throw new IOException("HDD bounds");
                        }

                        if (staged == null) {
                           staged = Arrays.copyOf(base, Math.max(4096, base.length));
                        }

                        if (dest + length > staged.length) {
                           staged = Arrays.copyOf(staged, Math.min(capacity, Math.max(dest + length, 2 * staged.length)));
                        }

                        if (op == 5) {
                           for (int jx = 0; jx < 4; jx++) {
                              staged[dest + jx] = (byte)(arg >>> 8 * jx);
                           }
                        } else if (op == 16) {
                           if (index < 0 || index > capacity - length) {
                              throw new IOException("HDD source bounds");
                           }

                           int count = Math.max(0, Math.min(length, used - index));
                           if (count > 0) {
                              System.arraycopy(staged, index, staged, dest, count);
                           }

                           Arrays.fill(staged, dest + count, dest + length, (byte)0);
                        } else {
                           if (index < 0 || index > this.bytes.length - length) {
                              throw new IOException("CD bounds");
                           }

                           System.arraycopy(this.bytes, index, staged, dest, length);
                        }

                        used = Math.max(used, dest + length);
                        reply = 1;
                     }
                  }
               }

               throw new IOException("CD shell exceeded its instruction slices");
            }
         } finally {
            if (timeout != null) {
               timeout.cancel(false);
            }

            if (proc != null) {
               proc.destroyForcibly();
               proc.waitFor();
            }

            Files.deleteIfExists(shell);
         }
      } else if (selected >= 0 && selected < 31 && (bays & 1 << selected) != 0 && occupied) {
         try {
            byte[] updated = this.upgrade(base, recorded, capacity);
            return new InstallationCD.Reply(0, selected, "OS upgraded in place. Boot the same HDD.", Arrays.equals(base, updated) ? null : updated);
         } catch (IOException var37) {
            return new InstallationCD.Reply(0, selected, var37.getMessage(), null);
         }
      } else {
         return new InstallationCD.Reply(0, selected, "Select the HDD with the installed OS.", null);
      }
   }

   static final class Reply {
      final int code;
      final int target;
      final String output;
      final byte[] writes;

      Reply(int code, int target, String output, byte[] writes) {
         this.code = code;
         this.target = target;
         this.output = output;
         this.writes = writes;
      }
   }
}
