package dev.industrialoc;



import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.regex.Pattern;

final class LocalGames {
   static final String PREFIX = "oasm-local:";
   static final Pattern FILE = Pattern.compile("(?:mari0|quake|librequake|player)/1\\.0\\.apc(?:\\.[0-9]{2})?|(?:player|quake)/1\\.1\\.apc|doom/1\\.[01]\\.apc");
   private static final byte[] HEADER = "APC1\ndoom\n1.1\nhome/doom.wasm\n\n\n".getBytes(StandardCharsets.US_ASCII);
   private static final byte[] LAUNCHER = launcher("doom", HEADER);
   private static final byte[] Q_HEADER = "APC1\nquake\n1.1\nhome/quake.wasm\n\n\n".getBytes(StandardCharsets.US_ASCII);
   private static final byte[] Q_LAUNCHER = launcher("quake", Q_HEADER);

   private static byte[] launcher(String var0, byte[] var1) {
      try (InputStream var2 = LocalGames.class.getResourceAsStream("/assets/industrialoc/private/" + var0 + "-launcher.apc")) {
         if (var2 != null) {
            byte[] var3 = var2.readAllBytes();
            if (var3.length > var1.length && Arrays.mismatch(var3, var1) == var1.length) {
               return var3;
            }
         }

         return new byte[0];
      } catch (IOException var7) {
         return new byte[0];
      }
   }

   static boolean isQuakeLauncher(byte[] var0) {
      return var0 != null
         && var0.length == Q_LAUNCHER.length - Q_HEADER.length
         && Arrays.equals(var0, 0, var0.length, Q_LAUNCHER, Q_HEADER.length, Q_LAUNCHER.length);
   }

   static boolean isDoomLauncher(byte[] var0) {
      if (var0 != null && var0.length == 828) {
         try {
            MessageDigest var1 = MessageDigest.getInstance("SHA-256");
            if (HexFormat.of().formatHex(var1.digest(var0)).equals("6d7aeaf16a4a61ab069f60debb86e3f20068e54d5f31241bd5746d1b07099b7a")) {
               return true;
            }
         } catch (NoSuchAlgorithmException var2) {
            throw new AssertionError(var2);
         }
      }

      return var0 != null && var0.length == LAUNCHER.length - HEADER.length && Arrays.equals(var0, 0, var0.length, LAUNCHER, HEADER.length, LAUNCHER.length);
   }

   static Path folder() {
      return InstallationCD.mediaFolder().resolve("local-apc");
   }

   static boolean local(String var0) {
      return var0.startsWith("oasm-local:") && FILE.matcher(var0.substring("oasm-local:".length())).matches();
   }

   static byte[] load(URI var0) throws IOException {
      return read(folder(), var0.toString());
   }

   static byte[] read(Path var0, String var1) throws IOException {
      if (!local(var1)) {
         throw new IOException("Unknown local package");
      } else if (var1.startsWith("oasm-local:doom/")) {
         if (LAUNCHER.length == 0) {
            throw new IOException("Missing DOOM launcher");
         } else {
            byte[] var8 = (byte[])LAUNCHER.clone();
            if (var1.endsWith("/1.0.apc")) {
               var8["APC1\ndoom\n1.".length()] = 48;
            }

            return var8;
         }
      } else if (var1.equals("oasm-local:quake/1.1.apc")) {
         if (Q_LAUNCHER.length == 0) {
            throw new IOException("Missing Quake launcher");
         } else {
            return (byte[])Q_LAUNCHER.clone();
         }
      } else {
         Path var2 = var0.resolve(var1.substring("oasm-local:".length()));
         if (Files.isRegularFile(var2, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(var2.getParent())) {
            byte[] var5;
            try (InputStream var3 = Files.newInputStream(var2, LinkOption.NOFOLLOW_LINKS)) {
               byte[] var4 = var3.readNBytes(1048577);
               if (var4.length == 0 || var4.length > 1048576) {
                  throw new IOException("Invalid APC part length");
               }

               var5 = var4;
            }

            return var5;
         } else {
            throw new IOException("Missing local package");
         }
      }
   }

   static byte[] catalog(byte[] var0) throws IOException {
      return merge(folder(), var0);
   }

   static byte[] merge(Path var0, byte[] var1) throws IOException {
      String var2 = new String(var1, StandardCharsets.US_ASCII);

      for (String var6 : new String[]{"doom", "mari0", "quake", "librequake", "player"}) {
         boolean var7 = var6.equals("doom") || var6.equals("quake");
         String var8 = var7 || (var6.equals("player") && Files.isRegularFile(var0.resolve("player/1.1.apc"), LinkOption.NOFOLLOW_LINKS)) ? "1.1" : "1.0";
         String var9 = var6 + "/" + var8 + ".apc";
         if (var7 || Files.isRegularFile(var0.resolve(var9), LinkOption.NOFOLLOW_LINKS)) {
            StringBuilder var10 = new StringBuilder();

            for (String var14 : var2.split("\n")) {
               if (!var14.isEmpty() && !var14.startsWith(var6 + "\t")) {
                  var10.append(var14).append('\n');
               }
            }

            var2 = var10.append(var6).append('\t').append(var8).append('\t').append("oasm-local:").append(var9).append('\n').toString();
         }
      }

      if (var2.length() > 65535) {
         throw new IOException("APC catalog too large");
      } else {
         return var2.getBytes(StandardCharsets.US_ASCII);
      }
   }
}
