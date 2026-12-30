package dev.industrialoc;



import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

final class ProfilePaths {
   private static final String NAME = "OpenAssembly";

   private static void migrate(Path var0, Path var1) throws IOException {
      if (Files.exists(var0, LinkOption.NOFOLLOW_LINKS) && Files.notExists(var1, LinkOption.NOFOLLOW_LINKS)) {
         if (Files.isSymbolicLink(var0)) {
            throw new IOException("Cannot migrate redirected path " + var0);
         }

         Files.move(var0, var1);
      }
   }

   static File configure(File var0) {
      Path var1 = var0.toPath().toAbsolutePath().getParent();
      Path var2 = var1.resolve("OpenAssembly.cfg");
      Path var3 = var1.resolve("OpenAssembly");

      try {
         migrate(var1.resolve("industrialoc.cfg"), var2);
         Path var4 = var1.resolve("industrialoc");
         migrate(var4, var3);
         if (Files.isDirectory(var4, LinkOption.NOFOLLOW_LINKS) && Files.isDirectory(var3, LinkOption.NOFOLLOW_LINKS)) {
            migrate(var4.resolve("media"), var3.resolve("media"));
         }
      } catch (IOException var5) {
         throw new IllegalStateException("OpenAssembly could not migrate the old configuration in " + var1, var5);
      }

      return var2.toFile();
   }

   static Path media(Path var0) {
      return var0.resolve("OpenAssembly").resolve("media");
   }
}
