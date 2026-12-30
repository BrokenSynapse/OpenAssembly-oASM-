package dev.industrialoc;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Read-only local APC source. Only the shipped executable gets the shell's mount and pointer access. */
final class K9Package {
   private static final byte[] HEADER = "APC1\nk9\n1.0\nhome/k9.wasm\n\n\n".getBytes(StandardCharsets.US_ASCII);
   private static final byte[] DATA = load();

   private static byte[] load() {
      try (InputStream in = K9Package.class.getResourceAsStream("/assets/industrialoc/apc/k9.apc")) {
         if (in != null) {
            byte[] data = in.readNBytes(1048577);
            if (data.length >= HEADER.length + 8 && data.length <= 1048576
               && Arrays.equals(HEADER, 0, HEADER.length, data, 0, HEADER.length)) return data;
         }
      } catch (IOException ignored) { }
      return new byte[0];
   }

   static int length() { return DATA.length; }
   static byte[] data() { return DATA; }
   static boolean matches(byte[] wasm) {
      // A K9 desktop already installed by 1.0.9 through 1.0.15 must still accept input for
      // the in-place upgrade. Never grant access on filename or version alone.
      if (wasm.length == 146538 || wasm.length == 144335 || wasm.length == 148420 || wasm.length == 149271 || wasm.length == 155261 || wasm.length == 159922 || wasm.length == 161955) {
         try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(wasm);
            String id = java.util.HexFormat.of().formatHex(digest);
            if (id.equals("a1ebf4f857b81ea80ad94a9d330fdac67b7cebfd298871573115b749ee32847f")
                || id.equals("ce630b20a636c1fa46037a391b363931f9010a44312a69abc36f2a8bbd7a5390")
                || id.equals("5a44e56e2820d152dfadedd3e110b25f0f120d107cc73c71643201886e9e0678")
                || id.equals("7578d95ade2085b69bbbdc0e9fc37ffd393efbfd4f26c3a019a99f58d26e552e")
                || id.equals("b14fd32bad7c6ebd5e334af1e9e8f09e81fc8583dd6cb0c03dc3549666a9e808")
                || id.equals("4adc876a506325ab0d082e76c4e763116fac318982e20225f93899088a3d9930")
                || id.equals("0a0918e02f5fba538125f9dd0573b4da6bc4643094ebeb609cc955c53998df2f")) return true;
         } catch (java.security.NoSuchAlgorithmException ignored) { }
      }
      return DATA.length > 0 && wasm.length == DATA.length - HEADER.length
         && Arrays.equals(DATA, HEADER.length, DATA.length, wasm, 0, wasm.length);
   }
}
