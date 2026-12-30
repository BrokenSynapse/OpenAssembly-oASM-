package dev.industrialoc;



import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class PrivateImport {
   final ClientGrant.Import request;
   private final Path root;
   private final UUID player;
   private final UUID machine;
   private long checkAt;
   private long start;
   private List<DoomWad.Input> seen;
   private byte[] payload;
   byte[] fingerprint;
   private PlayerAssets volume;
   private Path receipt;
   private int cursor;
   volatile String status;
   volatile boolean writing;
   volatile boolean needsMotor;

   PrivateImport(Path var1, UUID var2, UUID var3, ClientGrant.Import var4) {
      this.root = var1;
      this.player = var2;
      this.machine = var3;
      this.request = var4;
      this.status = "Checking " + var4.launch().label();
   }

   private int transferred(long var1) {
      double var3 = Math.max(0L, var1 - this.start) * 1.0E-9;
      double var5 = 1024.0 * FastIo.burstRate(this.request.model()) * this.request.lanes();
      int var7 = Math.min(FastIo.writeBurst(request.model(), request.lanes()), this.payload.length);
      if (var3 * var5 < var7) {
         return (int)(var3 * var5);
      } else {
         double var8 = 1024.0 * FastIo.rate(this.request.model(), 6) * this.request.lanes();
         return (int)Math.min((double)this.payload.length, var7 + (var3 - var7 / var5) * var8);
      }
   }

   private List<DoomWad.Input> inputs(GameLaunch var1) throws IOException {
      return var1 instanceof QuakeLaunch var2 ? QuakePak.inputs(this.root, var2) : DoomWad.inputs(this.root, (DoomLaunch)var1);
   }

   PlayerAssets advance(long var1) throws Exception {
      return advance(var1, true);
   }

   PlayerAssets advance(long var1, boolean diskReady) throws Exception {
      if (this.payload == null) {
         if (var1 < this.checkAt) {
            return null;
         }

         this.checkAt = var1 + 400000000L;
         GameLaunch var3 = this.request.launch();

         try {
            List var4 = this.inputs(var3);
            if (!var4.equals(this.seen)) {
               this.seen = var4;
               this.status = "Checking " + var3.label() + " for changes...";
               return null;
            }

            this.status = "Preparing " + var3.label() + "...";
            Object var5 = var3 instanceof QuakeLaunch var6 ? QuakePak.load(var4, var6) : DoomWad.load(var4, (DoomLaunch)var3);
            if (!var4.equals(this.inputs(var3))) {
               this.seen = null;
               return null;
            }

            this.volume = PlayerAssets.empty(this.root, this.player, this.machine, var3, (PlayerAssets.Image)var5);
            this.receipt = PlayerAssets.directory(this.root, "private-imports", var3.saves(), this.player.toString()).resolve(this.machine + ".bin");
            this.fingerprint = MessageDigest.getInstance("SHA-256").digest(((PlayerAssets.Image)var5).data());
            boolean var14 = Files.isRegularFile(this.receipt, LinkOption.NOFOLLOW_LINKS)
               && Files.size(this.receipt) == this.fingerprint.length
               && Arrays.equals(this.fingerprint, PlayerAssets.read(this.receipt, this.fingerprint.length, "Invalid import receipt"));
            this.payload = ((PlayerAssets.Image)var5).data();
            if (var14) {
               this.cursor = this.payload.length;
            }

            this.start = var1;
         } catch (IOException var11) {
            this.status = var11.getMessage();
            if (!this.status.startsWith("Waiting for ")) {
               this.status = this.status + "   /   Replace the file to retry or Ctrl+C to cancel";
               this.checkAt = var1 + 2000000000L;
            }

            return null;
         }
      }

      if (this.cursor == this.payload.length) {
         this.volume.copy(this.payload, 0, this.cursor);
      } else {
         needsMotor = request.model() != BootDrive.Model.SSD;
         if (needsMotor && !diskReady) {
            writing = false;
            start = 0;
            status = "Spinning up " + request.launch().label() + " drive...";
            return null;
         }
         if (start == 0) start = var1;
         int var12 = Math.max(cursor, this.transferred(var1));
         this.volume.copy(this.payload, this.cursor, var12);
         this.cursor = var12;
         this.writing = this.cursor < this.payload.length;
         if (this.writing) {
            this.status = String.format(
               Locale.ROOT,
               "Copying %s   %d%%   %.1f / %.1f MiB",
               this.request.launch().label(),
               100L * this.cursor / this.payload.length,
               this.cursor / 1048576.0,
               this.payload.length / 1048576.0
            );
            return null;
         }

         needsMotor = false;
         Path var13 = Files.createTempFile(this.receipt.getParent(), "import-", ".tmp");

         try {
            Files.write(var13, this.fingerprint, LinkOption.NOFOLLOW_LINKS);
            Files.move(var13, this.receipt, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
         } finally {
            Files.deleteIfExists(var13);
         }
      }

      this.payload = null;
      this.status = null;
      return this.volume;
   }
}
