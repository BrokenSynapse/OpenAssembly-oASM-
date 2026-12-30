package dev.industrialoc;



import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

record DoomLaunch(String base, List<String> patches) implements GameLaunch {
   static final DoomLaunch DEFAULT = new DoomLaunch("DOOM", List.of());
   static final String USAGE = "Use doom.wasm -doom, -doom2, -plutonia, -tnt, -dtwid, -nrftl, -sigil, -sigil2 or -rust. Use -file for classic PWADs.";

   // Stable indices are also the guest's two-file playlist identifiers.
   enum Campaign {
      DTWID(0, "DOOM", "DTWID.WAD", "E1M1"),
      NERVE(1, "DOOM2", "NERVE.WAD", "MAP01"),
      SIGIL(2, "DOOM", "SIGIL.WAD", "E5M1"),
      SIGIL2(3, "DOOM", "SIGIL2.WAD", "E6M1"),
      RUST(4, "DOOM2", "ID1.WAD", "MAP01");

      final int id;
      final DoomLaunch launch;
      final String start;
      Campaign(int id, String base, String file, String start) {
         this.id = id;
         this.launch = new DoomLaunch(base, List.of(file));
         this.start = start;
      }
   }

   Campaign campaign() {
      for (Campaign campaign : Campaign.values()) if (equals(campaign.launch)) return campaign;
      return null;
   }

   DoomLaunch next() {
      if (equals(DEFAULT)) return Campaign.SIGIL.launch;
      if (equals(Campaign.SIGIL.launch)) return Campaign.SIGIL2.launch;
      return null;
   }

   @Override
   public HybridTasks.App app() {
      Campaign type = campaign();
      return type == null ? HybridTasks.DOOM : type == Campaign.RUST ? HybridTasks.RUST : HybridTasks.CAMPAIGN;
   }

   static DoomLaunch parse(byte[] var0) {
      if (var0.length == 0) {
         return DEFAULT;
      } else if (var0.length <= 1024 && var0[var0.length - 1] == 0) {
         String args = new String(var0, 0, var0.length - 1, StandardCharsets.US_ASCII);
         Campaign selected = switch (args.toUpperCase(Locale.ROOT)) {
            case "-DTWID" -> Campaign.DTWID;
            case "-NRFTL", "-NERVE" -> Campaign.NERVE;
            case "-SIGIL" -> Campaign.SIGIL;
            case "-SIGIL2" -> Campaign.SIGIL2;
            case "-RUST", "-LEGACY", "-ID1" -> Campaign.RUST;
            default -> null;
         };
         if (selected != null) return selected.launch;
         String var1 = null;
         boolean var2 = false;
         ArrayList var3 = new ArrayList();

         for (String var7 : args.split("\u0000", -1)) {
            String var8 = var7.toUpperCase(Locale.ROOT);
            if (var8.equals("-FILE")) {
               var2 = true;
            } else if (var8.startsWith("-")) {
               if (var1 != null || !Set.of("-DOOM", "-DOOM2", "-PLUTONIA", "-TNT").contains(var8)) {
                  throw new IllegalArgumentException(USAGE);
               }

               var1 = var8.substring(1);
            } else {
               if (!var2 || var3.size() == 8 || !var8.matches("[A-Z0-9_][A-Z0-9_ .-]{0,70}") || var8.contains("..")) {
                  throw new IllegalArgumentException(USAGE);
               }

               String var9 = var8.endsWith(".WAD") ? var8 : var8 + ".WAD";
               if (var3.contains(var9)) {
                  throw new IllegalArgumentException("Duplicate PWAD " + var9);
               }

               var3.add(var9);
            }
         }

         if (var2 && var3.isEmpty()) {
            throw new IllegalArgumentException(USAGE);
         } else {
            return new DoomLaunch(var1 == null ? "DOOM" : var1, List.copyOf(var3));
         }
      } else {
         throw new IllegalArgumentException(USAGE);
      }
   }

   @Override
   public String label() {
      return this.base + ".WAD" + (this.patches.isEmpty() ? "" : " + add-ons");
   }

   @Override
   public byte[] arguments() {
      String var1 = "-" + this.base + "\u0000";
      if (!this.patches.isEmpty()) {
         var1 = var1 + "-file\u0000" + String.join("\u0000", this.patches) + "\u0000";
      }

      return var1.getBytes(StandardCharsets.US_ASCII);
   }

   int mission() {
      String var1 = this.base;

      return switch (var1) {
         case "TNT" -> 2;
         case "PLUTONIA" -> 3;
         case "DOOM2" -> 1;
         default -> 0;
      };
   }

   @Override
   public String saves() {
      if (this.equals(DEFAULT)) {
         return "doom";
      } else {
         String var1 = this.base.toLowerCase(Locale.ROOT);
         return this.patches.isEmpty() ? var1 : var1 + "-" + UUID.nameUUIDFromBytes(this.arguments());
      }
   }
}
