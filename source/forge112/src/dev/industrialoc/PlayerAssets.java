package dev.industrialoc;



import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

final class PlayerAssets {
   private final Map<Integer, PlayerAssets.Clip> imported;
   final byte[] setup;
   private final int length;
   private static final int START = 2048;
   private static final int DATA = 2560;
   private static final int SAVE_LIMIT = 8388608;
   private final Path save;
   private final int tail;
   byte[] disk;

   int capacity() {
      return this.tail + 8388608;
   }

   static Path directory(Path var0, String... var1) throws IOException {
      Path var2 = var0;
      Files.createDirectories(var0);
      if (!Files.isDirectory(var0, LinkOption.NOFOLLOW_LINKS)) {
         throw new IOException("Invalid media directory");
      } else {
         for (String var6 : var1) {
            var2 = var2.resolve(var6);

            try {
               Files.createDirectory(var2);
            } catch (FileAlreadyExistsException var8) {
            }

            if (!Files.isDirectory(var2, LinkOption.NOFOLLOW_LINKS)) {
               throw new IOException("Invalid private media directory");
            }
         }

         return var2;
      }
   }

   static byte[] read(Path var0, int var1, String var2) throws IOException {
      if (Files.isRegularFile(var0, LinkOption.NOFOLLOW_LINKS) && Files.size(var0) <= var1) {
         byte[] var5;
         try (InputStream var3 = Files.newInputStream(var0, LinkOption.NOFOLLOW_LINKS)) {
            byte[] var4 = var3.readNBytes(var1 + 1);
            if (var4.length > var1) {
               throw new IOException(var2);
            }

            var5 = var4;
         }

         return var5;
      } else {
         throw new IOException(var2);
      }
   }

   static void prepare(Path var0) {
      try {
         directory(var0, "import", "doom", "extra");

         for (QuakeLaunch var4 : QuakeLaunch.values()) {
            directory(var0, "import", "quake", var4.folder());
         }
      } catch (SecurityException | IOException var5) {
         System.err.println("OpenAssembly could not create a game import folder: " + var5.getMessage());
      }
   }

   static PlayerAssets doom(Path var0, UUID var1, UUID var2) throws IOException {
      return doom(var0, var1, var2, DoomLaunch.DEFAULT);
   }

   static PlayerAssets doom(Path var0, UUID var1, UUID var2, DoomLaunch var3) throws IOException {
      DoomWad var4 = DoomWad.load(DoomWad.inputs(var0, var3), var3);
      PlayerAssets var5 = empty(var0, var1, var2, var3, var4);
      var5.copy(var4.data(), 0, var4.data().length);
      return var5;
   }

   static PlayerAssets empty(Path var0, UUID var1, UUID var2, GameLaunch var3, PlayerAssets.Image var4) throws IOException {
      Path var5 = directory(var0, "private-saves", var3.saves(), var1.toString());
      return new PlayerAssets(var4, var5.resolve(var2 + ".bin"));
   }

   void copy(byte[] var1, int var2, int var3) {
      System.arraycopy(var1, var2, this.disk, 2560 + var2, var3 - var2);
   }

   private void ascii(int var1, String var2) {
      byte[] var3 = var2.getBytes(StandardCharsets.US_ASCII);
      System.arraycopy(var3, 0, this.disk, 2048 + var1, var3.length);
   }

   private PlayerAssets(PlayerAssets.Image var1, Path var2) throws IOException {
      this.save = var2;
      this.imported = var1.clips();
      this.setup = var1.setup();
      this.length = var1.data().length;
      this.tail = 2560 + (this.length + 511 & -512);
      String var3 = "Invalid local game save volume";
      byte[] var4 = Files.exists(var2, LinkOption.NOFOLLOW_LINKS) ? read(var2, 8388608, var3) : new byte[1024];
      if (var4.length >= 1024 && var4.length % 512 == 0) {
         this.disk = new byte[this.tail + var4.length];
         this.disk[510] = 85;
         this.disk[511] = -86;
         this.disk[466] = -37;
         ByteBuffer.wrap(this.disk).order(ByteOrder.LITTLE_ENDIAN).putInt(470, 4).putInt(474, (this.disk.length - 2048) / 512);
         this.ascii(0, var1.member());
         this.ascii(100, "0000644");
         this.ascii(124, String.format(Locale.ROOT, "%011o", this.length));
         this.ascii(148, "        0");
         this.ascii(257, "ustar");
         this.ascii(263, "00");
         int var5 = 0;

         for (int var6 = 2048; var6 < 2560; var6++) {
            var5 += this.disk[var6] & 255;
         }

         this.ascii(148, String.format(Locale.ROOT, "%06o", var5));
         this.disk[2202] = 0;
         System.arraycopy(var4, 0, this.disk, this.tail, var4.length);
      } else {
         throw new IOException(var3);
      }
   }

   Map<Integer, PlayerAssets.Clip> effects() {
      if (this.imported != null) {
         return this.imported;
      } else {
         HashMap var1 = new HashMap();
         int var2 = 16777216;
         ByteBuffer var3 = ByteBuffer.wrap(this.disk).order(ByteOrder.LITTLE_ENDIAN);
         // Read the patch directory last so its effects override the base WAD.
         int[] offsets = setup.length == 12 ? new int[]{2560, 2560 + ByteBuffer.wrap(setup).order(ByteOrder.LITTLE_ENDIAN).getInt(4)}
                                            : new int[]{2560};
         for (int offset : offsets) {
            int var4 = offset + var3.getInt(offset + 8);
            int var5 = var3.getInt(offset + 4);

            for (int var6 = 0; var6 < var5; var6++) {
               int var7 = var4 + 16 * var6;
               if (this.disk[var7 + 8] == 68 && this.disk[var7 + 9] == 83) {
                  int var8 = offset + var3.getInt(var7);
                  int var9 = var3.getInt(var7 + 4);
                  if (var9 >= 8 && var3.getShort(var8) == 3) {
                     int var10 = var3.getInt(var8 + 4);
                     int var11 = Short.toUnsignedInt(var3.getShort(var8 + 2));
                     if (var10 > 0 && var10 <= var9 - 8 && var11 >= 4000 && var11 <= 48000) {
                        int var12 = -519297933;

                        for (int var13 = 10; var13 < 16 && this.disk[var7 + var13] != 0; var13++) {
                           var12 = (var12 ^ Character.toLowerCase(this.disk[var7 + var13])) * 16777619;
                        }

                        if (var10 <= 1048576) {
                           PlayerAssets.Clip var14 = (PlayerAssets.Clip)var1.remove(var12);
                           if (var14 != null) {
                              var2 += var14.samples.length;
                           }

                           if (var10 <= var2) {
                              var2 -= var10;
                              var1.put(var12, new PlayerAssets.Clip(var11, Arrays.copyOfRange(this.disk, var8 + 8, var8 + 8 + var10)));
                           }
                        }
                     }
                  }
               }
            }

         }
         return Map.copyOf(var1);
      }
   }

   void commit(byte[] var1) throws IOException {
      if (var1.length >= this.tail + 1024 && var1.length <= this.capacity() && Arrays.equals(this.disk, 2048, this.tail, var1, 2048, this.tail)) {
         int var2 = ByteBuffer.wrap(var1).order(ByteOrder.LITTLE_ENDIAN).getInt(474);
         if (var2 >= (this.tail + 1024 - 2048) / 512 && var2 <= (var1.length - 2048) / 512) {
            int var3 = 2048 + var2 * 512;
            if (this.disk.length < var3 || !Arrays.equals(this.disk, this.tail, var3, var1, this.tail, var3)) {
               Path var4 = Files.createTempFile(this.save.getParent(), "save-", ".tmp");

               try {
                  try (OutputStream var5 = Files.newOutputStream(var4, LinkOption.NOFOLLOW_LINKS)) {
                     var5.write(var1, this.tail, var3 - this.tail);
                  }

                  Files.move(var4, this.save, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
               } finally {
                  Files.deleteIfExists(var4);
               }
            }

            this.disk = var1;
         } else {
            throw new IOException("Invalid private disk size");
         }
      } else {
         throw new IOException("Private game attempted to overwrite read-only media");
      }
   }

   record Clip(int rate, byte[] samples) {
   }

   interface Image {
      String member();

      byte[] data();

      byte[] setup();

      Map<Integer, PlayerAssets.Clip> clips();
   }
}
