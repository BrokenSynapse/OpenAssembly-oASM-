package dev.industrialoc;



import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

record DoomWad(byte[] data, byte[] setup) implements PlayerAssets.Image {
   static final String FOLDER = "config/OpenAssembly/media/import/doom/";
   private static final List<String> MAP = List.of("THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SEGS", "SSECTORS", "NODES", "SECTORS", "REJECT", "BLOCKMAP");

   @Override
   public String member() {
      return "home/.apc-doom-1.0.dat";
   }

   @Override
   public Map<Integer, PlayerAssets.Clip> clips() {
      return null;
   }

   static DoomWad.Input find(Path var0, String var1, String var2) throws IOException {
      try (DirectoryStream<Path> var3 = Files.newDirectoryStream(var0)) {
         for (Path var5 : var3) {
            if (var5.getFileName().toString().equalsIgnoreCase(var1)) {
               BasicFileAttributes var6 = Files.readAttributes(var5, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
               if (!var6.isRegularFile()) {
                  throw new IOException("Expected a regular file for " + var1);
               }

               return new DoomWad.Input(var5, var6.size(), var6.lastModifiedTime());
            }
         }
      }

      throw new IOException("Waiting for " + var2 + var1 + "   /   Ctrl+C cancels");
   }

   static List<DoomWad.Input> inputs(Path var0, DoomLaunch var1) throws IOException {
      Path var2 = PlayerAssets.directory(var0, "import", "doom");
      ArrayList var3 = new ArrayList();
      var3.add(find(var2, var1.base() + ".WAD", "config/OpenAssembly/media/import/doom/"));
      if (!var1.patches().isEmpty()) {
         Path var4 = PlayerAssets.directory(var2, "extra");

         for (String var6 : var1.patches()) {
            var3.add(find(var4, var6, "config/OpenAssembly/media/import/doom/extra/"));
         }
      }

      return var3;
   }

   private static String name(byte[] var0, int var1) {
      int var2 = 0;

      while (var2 < 8 && var0[var1 + var2] != 0) {
         var2++;
      }

      return new String(var0, var1, var2, StandardCharsets.ISO_8859_1).toUpperCase(Locale.ROOT);
   }

   // Availability is checked locally. Never send a file name or save to the server.
   private static boolean hasNext(Path folder, DoomLaunch current) {
      DoomLaunch next = current.next();
      if (next == null) return false;
      try {
         return find(PlayerAssets.directory(folder, "extra"), next.patches().get(0), "").size >= 12;
      } catch (IOException missing) {
         return false;
      }
   }

   static DoomWad load(List<DoomWad.Input> var0, DoomLaunch var1) throws IOException {
      DoomLaunch.Campaign campaign = var1.campaign();
      boolean follow = hasNext(var0.get(0).path.getParent(), var1);
      long var2 = Math.min(134217728L, Runtime.getRuntime().maxMemory() / 16L);
      int var4 = 0;
      int var5 = 0;
      boolean var6 = var1.mission() != 0;
      ArrayList<DoomWad.Lump> var7 = new ArrayList<>();
      byte[] var8 = null;

      label238:
      for (DoomWad.Input var25 : var0) {
         boolean var26 = var8 != null;
         String var28 = var25.path.getFileName().toString();
         if (var25.size < 12L) {
            throw new IOException(var28 + " has an incomplete WAD header");
         }

         if (var25.size > var2) {
            throw new IOException("Not enough private media memory for " + var28);
         }

         var2 -= var25.size;
         byte[] var31 = PlayerAssets.read(var25.path, (int)var25.size, "Unable to read " + var28);
         if (var31.length != var25.size) {
            throw new IOException("Waiting for " + var28 + " to finish copying");
         }

         ByteBuffer var33 = ByteBuffer.wrap(var31).order(ByteOrder.LITTLE_ENDIAN);
         if (var33.getInt() != (var26 ? 1145132880 : 1145132873)) {
            throw new IOException(var28 + " must be a " + (var26 ? "PWAD in extra/" : "base IWAD"));
         }

         int var34 = var33.getInt();
         int var35 = var33.getInt();
         if (var34 > 0 && var34 <= 65535 - var7.size() && var35 >= 12 && var35 <= var31.length - 16 * var34) {
            ArrayList<Lump> var17 = new ArrayList<>(var34);
            HashSet var18 = new HashSet();
            int var19 = 0;

            while (true) {
               if (var19 < var34) {
                  int var37 = var35 + 16 * var19;
                  int var38 = var33.getInt(var37);
                  int var39 = var33.getInt(var37 + 4);
                  String var23 = name(var31, var37 + 8);
                  if (var39 == 0) {
                     var38 = 0;
                  }

                  if (var38 >= 0 && var39 >= 0 && var38 <= var31.length - var39) {
                     if (!var23.equals("TEXTMAP") && !var23.equals("BEHAVIOR") && (var26 && campaign != null || !var23.equals("DEHACKED"))) {
                        var18.add(var23);
                        var17.add(new DoomWad.Lump(var23, var31, var38, var39));
                        var19++;
                        continue;
                     }

                     throw new IOException(var28 + " requires engine extensions not available in this port");
                  }

                  throw new IOException(var28 + " has a broken lump " + var23);
               }

               if (!var26) {
                  if (!var18.containsAll(List.of("PLAYPAL", "COLORMAP", "PNAMES", "TEXTURE1", "S_START", "S_END", "F_START", "F_END"))
                     || !var18.contains(var6 ? "MAP01" : "E1M1")
                     || var18.contains(var6 ? "E1M1" : "MAP01")) {
                     throw new IOException(var28 + " is not a compatible " + (var6 ? "DOOM II" : "DOOM") + " IWAD");
                  }

                  var8 = var31;
               }

               for (int var36 = 0; var36 < var34; var36++) {
                  String var20 = ((DoomWad.Lump)var17.get(var36)).name;
                  boolean var21 = var20.length() == 5 && var20.matches("MAP[0-9]{2}");
                  if (var21 || var20.length() == 4 && var20.matches("E[1-9]M[1-9]")) {
                     if (var21 != var6) {
                        throw new IOException(var28 + " uses a different game’s map format");
                     }

                     for (int var22 = 0; var22 < MAP.size(); var22++) {
                        if (var36 + var22 + 1 >= var34 || !((DoomWad.Lump)var17.get(var36 + var22 + 1)).name.equals(MAP.get(var22))) {
                           throw new IOException(var28 + " has an incomplete classic map " + var20);
                        }
                     }

                     if (var26 && campaign == null && var4 == 0) {
                        var4 = var21 ? Integer.parseInt(var20.substring(3)) : var20.charAt(3) - '0';
                        var5 = var21 ? 1 : var20.charAt(1) - '0';
                        if (var4 < 1 || var4 > (var6 ? 32 : 9) || var5 > 4) {
                           throw new IOException("Unsupported start map " + var20);
                        }
                     }
                  }
               }

               if (!var26) {
                  var7.addAll(var17);
               } else {
                  if (campaign != null) {
                     if (var0.size() != 2 || !var18.contains(campaign.start)) {
                        throw new IOException(var28 + " is missing the campaign start map " + campaign.start);
                     }
                     // This core centers title art but draws STBAR from the left edge.
                     // Fix only our private copy of the widescreen status bar.
                     for (Lump lump : var7) if (lump.name.equals("STBAR")) fitClassicScreen(lump);
                     for (Lump lump : var17) if (lump.name.equals("STBAR")) fitClassicScreen(lump);
                     // Preserve both original directories and marker namespaces for MBF21.
                     byte[] data = java.util.Arrays.copyOf(var8, var8.length + var31.length);
                     System.arraycopy(var31, 0, data, var8.length, var31.length);
                     return new DoomWad(data, ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                        .putInt(campaign.id | (follow ? 0x10000 : 0)).putInt(var8.length).putInt(var31.length).array());
                  }
                  merge(var7, var17);
               }
               continue label238;
            }
         }

         throw new IOException(var28 + " has an invalid or incomplete WAD directory");
      }

      for (Lump lump : var7) {
         fitClassicScreen(lump);
      }

      byte[] var24 = new byte[]{79, 65, (byte)var1.mission(), (byte)var5, (byte)var4, (byte)(var0.size() > 1 ? 1 : 0)};
      if (var0.size() == 1) {
         if (follow) var24[5] |= 2;
         return new DoomWad(var8, var24);
      } else {
         int var10 = 12 + 16 * var7.size();
         LinkedHashMap<byte[], Integer> var11 = new LinkedHashMap<>();

         for (DoomWad.Lump var13 : var7) {
            if (!var11.containsKey(var13.source)) {
               var11.put(var13.source, var10);
               var10 += var13.source.length;
            }
         }

         ByteBuffer var27 = ByteBuffer.allocate(var10).order(ByteOrder.LITTLE_ENDIAN);
         var27.putInt(1145132873).putInt(var7.size()).putInt(12);

         for (DoomWad.Lump var14 : var7) {
            var27.putInt((Integer)var11.get(var14.source) + var14.offset).putInt(var14.length);
            int var15 = var27.position() + 8;
            byte[] var16 = var14.name.getBytes(StandardCharsets.ISO_8859_1);
            var27.put(var16, 0, Math.min(8, var16.length)).position(var15);
         }

         for (byte[] var32 : var11.keySet()) {
            var27.put(var32);
         }

         return new DoomWad(var27.array(), var24);
      }
   }

   // V_DrawPatch rejects a patch that extends past the screen. Widescreen
   // editions add art on both sides of the classic menu and status bar.
   // Repoint the in-memory column table, keeping all pixels and lump offsets
   // intact. The player's import files are never opened for writing.
   private static void fitClassicScreen(Lump lump) throws IOException {
      int height = switch (lump.name) {
         case "STBAR" -> 32;
         case "TITLEPIC", "INTERPIC", "CREDIT", "HELP", "HELP1", "HELP2",
              "VICTORY2", "BOSSBACK", "ENDPIC", "PFUB1", "PFUB2",
              "WIMAP0", "WIMAP1", "WIMAP2" -> 200;
         default -> 0;
      };
      if (height == 0 || lump.length < 8) return;

      ByteBuffer patch = ByteBuffer.wrap(lump.source, lump.offset, lump.length).slice().order(ByteOrder.LITTLE_ENDIAN);
      int width = patch.getShort(0);
      if (width <= 320 || patch.getShort(2) != height) return;
      int tableEnd = 8 + width * 4;
      int first = 8 + ((width - 320) / 2) * 4;
      if (tableEnd > lump.length) throw new IOException("Incomplete column table in " + lump.name);
      for (int x = 0; x < 320; x++) {
         int column = patch.getInt(first + 4 * x);
         if (column < tableEnd || column >= lump.length) throw new IOException("Invalid column in " + lump.name);
      }
      System.arraycopy(lump.source, lump.offset + first, lump.source, lump.offset + 8, 320 * 4);
      patch.putShort(0, (short)320);
      patch.putShort(4, (short)0);
   }

   private static void merge(ArrayList<DoomWad.Lump> var0, List<DoomWad.Lump> var1) throws IOException {
      String var2 = null;
      LinkedHashMap var3 = new LinkedHashMap();

      for (DoomWad.Lump var5 : var1) {
         String var6 = var5.name;
         if (!var6.matches("(S|SS|F|FF)_START")) {
            if (var6.matches("(S|SS|F|FF)_END")) {
               if (var2 != null && var6.startsWith(var2)) {
                  int var7 = -1;
                  int var8 = -1;

                  for (int var9 = 0; var9 < var0.size(); var9++) {
                     String var10 = ((DoomWad.Lump)var0.get(var9)).name;
                     if (var10.equals(var2 + "_START")) {
                        var7 = var9;
                     }

                     if (var10.equals(var2 + "_END")) {
                        var8 = var9;
                     }
                  }

                  if (var7 >= 0 && var8 > var7) {
                     for (int var11 = var7 + 1; var11 < var8; var11++) {
                        DoomWad.Lump var12 = (DoomWad.Lump)var3.remove(((DoomWad.Lump)var0.get(var11)).name);
                        if (var12 != null) {
                           var0.set(var11, var12);
                        }
                     }

                     var0.addAll(var8, var3.values());
                     var3.clear();
                     var2 = null;
                     continue;
                  }

                  throw new IOException("Missing IWAD namespace");
               }

               throw new IOException("Unmatched PWAD marker");
            } else if (var2 != null) {
               var3.put(var6, var5);
            } else {
               var0.add(var5);
            }
         } else {
            if (var2 != null) {
               throw new IOException("Nested PWAD markers");
            }

            var2 = var6.substring(0, 1);
         }
      }

      if (var2 != null) {
         throw new IOException("Unclosed PWAD marker");
      }
   }

   record Input(Path path, long size, FileTime modified) {
   }

   private record Lump(String name, byte[] source, int offset, int length) {
   }
}
