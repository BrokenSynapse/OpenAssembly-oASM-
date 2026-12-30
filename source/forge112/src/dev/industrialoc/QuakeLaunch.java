package dev.industrialoc;



import java.nio.charset.StandardCharsets;
import java.util.Locale;

enum QuakeLaunch implements GameLaunch {
   ID1,
   HIPNOTIC,
   ROGUE;

   static QuakeLaunch parse(byte[] var0) {
      if (var0.length == 0) {
         return ID1;
      } else {
         String var1 = new String(var0, StandardCharsets.US_ASCII).toUpperCase(Locale.ROOT);

         return switch (var1) {
            case "-QUAKE\u0000", "-ID1\u0000" -> ID1;
            case "-HIPNOTIC\u0000" -> HIPNOTIC;
            case "-ROGUE\u0000" -> ROGUE;
            default -> throw new IllegalArgumentException("Use quake.wasm [-QUAKE | -HIPNOTIC | -ROGUE]");
         };
      }
   }

   String folder() {
      return this.name().toLowerCase(Locale.ROOT);
   }

   @Override
   public String label() {
      return "Quake / " + this.folder();
   }

   @Override
   public String saves() {
      return "quake-" + this.folder();
   }

   @Override
   public byte[] arguments() {
      return ("-" + this.name() + "\u0000").getBytes(StandardCharsets.US_ASCII);
   }
}
