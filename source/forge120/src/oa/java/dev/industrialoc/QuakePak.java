package dev.industrialoc;



import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.zip.Deflater;

record QuakePak(byte[] data, byte[] setup, Map<Integer, PlayerAssets.Clip> clips) implements PlayerAssets.Image {
   static final int DIR = 34816;
   static final int MAX = 134217728;

   @Override
   public String member() {
      return "home/.apc-quake-1.0.dat";
   }

   static List<DoomWad.Input> inputs(Path var0, QuakeLaunch var1) throws IOException {
      ArrayList var2 = new ArrayList();

      for (QuakeLaunch var6 : QuakeLaunch.values()) {
         if (var6 == QuakeLaunch.ID1 || var6 == var1) {
            Path var7 = PlayerAssets.directory(var0, "import", "quake", var6.folder());
            String var8 = "config/OpenAssembly/media/import/quake/" + var6.folder() + "/";
            var2.add(DoomWad.find(var7, "pak0.pak", var8));
            if (var6 == QuakeLaunch.ID1) {
               var2.add(DoomWad.find(var7, "pak1.pak", var8));
            }
         }
      }

      return var2;
   }

   private static void check(boolean var0, String var1) throws IOException {
      if (!var0) {
         throw new IOException(var1);
      }
   }

   static ByteBuffer le(byte[] var0) {
      return ByteBuffer.wrap(var0).order(ByteOrder.LITTLE_ENDIAN);
   }

   static ByteBuffer alloc(int var0) {
      return le(new byte[var0]);
   }

   static byte[] slice(byte[] var0, int var1, int var2) throws IOException {
      check(var1 >= 0 && var2 >= 0 && var1 <= var0.length - var2, "Truncated Quake resource");
      return Arrays.copyOfRange(var0, var1, var1 + var2);
   }

   private static void index(Map<String, byte[]> var0, byte[] var1) throws IOException {
      ByteBuffer var2 = le(var1);
      check(var1.length >= 12 && var2.getInt() == 1262698832, "Expected a classic Quake PACK");
      int var3 = var2.getInt();
      int var4 = var2.getInt();
      check(var3 >= 12 && var4 > 0 && var4 % 64 == 0 && var3 <= var1.length - var4 && var4 <= 262144, "Invalid PAK directory");
      int var5 = var1.length;

      for (int var6 = var3; var6 < var3 + var4; var6 += 64) {
         int var7 = 0;

         while (var7 < 56 && var1[var6 + var7] != 0) {
            var7++;
         }

         String var8 = new String(var1, var6, var7, StandardCharsets.US_ASCII).toLowerCase(Locale.ROOT);
         int var9 = var2.getInt(var6 + 56);
         int var10 = var2.getInt(var6 + 60);
         check(var9 >= 0 && var10 >= 0 && var9 <= var1.length - var10, "Incomplete PAK entry");
         if (var10 != 0
            && var8.matches("[a-z0-9_./+-]{1,55}")
            && !var8.contains("..")
            && (
               var8.equals("progs.dat")
                  || var8.equals("gfx.wad")
                  || var8.endsWith(".bsp")
                  || var8.endsWith(".mdl")
                  || var8.endsWith(".spr")
                  || var8.startsWith("gfx/") && var8.endsWith(".lmp")
                  || var8.startsWith("sound/") && var8.endsWith(".wav")
            )) {
            check(var10 <= 10000000 && var10 <= var5, "Oversized PAK resource " + var8);
            var5 -= var10;
            var0.put(var8, slice(var1, var9, var10));
         }
      }
   }

   static QuakePak load(List<DoomWad.Input> var0, QuakeLaunch var1) throws IOException {
      LinkedHashMap<String,byte[]> var2 = new LinkedHashMap<>();
      long var3 = Math.min(134217728L, Runtime.getRuntime().maxMemory() / 8L);

      try {
         for (DoomWad.Input var6 : var0) {
            check(var6.size() >= 12L && var6.size() <= var3, "Use the classic Quake PAKs. Check file size and client memory");
            var3 -= var6.size();
            index(var2, PlayerAssets.read(var6.path(), (int)var6.size(), "PAK changed during import"));
         }

         for (String var7 : List.of(
            "progs.dat",
            "gfx.wad",
            "gfx/colormap.lmp",
            "gfx/palette.lmp",
            "maps/start.bsp",
            "maps/e1m1.bsp",
            "maps/e2m1.bsp",
            "gfx/mainmenu.lmp",
            "gfx/conback.lmp"
         )) {
            check(var2.containsKey(var7), "Missing " + var7 + " in classic Quake PAKs");
         }

         if (var1 != QuakeLaunch.ID1) {
            check(var2.containsKey(var1 == QuakeLaunch.HIPNOTIC ? "maps/hip1m1.bsp" : "maps/r1m1.bsp"), "Incorrect mission pack for " + var1.folder());
         }

         HashMap var23 = new HashMap();
         ByteBuffer var24 = alloc(34816);
         ByteArrayOutputStream var8 = new ByteArrayOutputStream(16777216);
         var8.write(var24.array());
         Deflater var9 = new Deflater(1, true);

         try {
            for (Entry var11 : var2.entrySet()) {
               String var12 = (String)var11.getKey();
               byte[] var13 = (byte[])var11.getValue();
               var11.setValue(null);
               if (var12.startsWith("sound/")) {
                  effect(var23, var12.substring(6), var13);
               } else {
                  check(var24.remaining() >= 68, "Too many Quake resources");
                  int var14 = var8.size();
                  if (var12.endsWith(".bsp")) {
                     var13 = brush(var13);
                  }

                  if (var12.endsWith(".mdl")) {
                     mesh(var13, var8, var9);
                  } else {
                     compress(var8, var13, var9);
                  }

                  int var15 = var24.position() + 56;
                  var24.put(var12.getBytes(StandardCharsets.US_ASCII)).position(var15);
                  var24.putInt(var14).putInt(var8.size() - var14).putInt(var13.length);
               }
            }
         } finally {
            var9.end();
         }

         byte[] var25 = var8.toByteArray();
         System.arraycopy(var24.array(), 0, var25, 0, 34816);
         return new QuakePak(var25, new byte[]{(byte)var1.ordinal()}, Map.copyOf(var23));
      } catch (BufferOverflowException | BufferUnderflowException | ArithmeticException | IndexOutOfBoundsException var20) {
         throw new IOException("Invalid classic Quake resource layout", var20);
      }
   }

   private static void compress(ByteArrayOutputStream var0, byte[] var1, Deflater var2) throws IOException {
      var2.reset();
      var2.setInput(var1);
      var2.finish();
      byte[] var3 = new byte[16384];

      while (!var2.finished()) {
         int var4 = var2.deflate(var3);
         check(var4 > 0 && var0.size() <= 134217728 - var4, "Quake media too large");
         var0.write(var3, 0, var4);
      }
   }

   private static void texels(ByteBuffer var0, byte[] var1, int var2, int var3, int var4) throws IOException {
      check(var2 >= 0 && var3 > 0 && var4 > 0 && var3 <= 4096 && var4 <= 4096 && var2 <= var1.length - var3 * var4, "Invalid Quake texture");

      for (int var5 = 0; var5 < 64; var5++) {
         for (int var6 = 0; var6 < 64; var6++) {
            var0.put(var1[var2 + var5 * var4 / 64 * var3 + var6 * var3 / 64]);
         }
      }
   }

   static byte[] brush(byte[] var0) throws IOException {
      ByteBuffer var1 = le(var0);
      check(var1.getInt() == 29 && var0.length >= 124, "Expected a Quake BSP v29 map");
      byte[][] var2 = new byte[15][];
      int var3 = var0.length;

      for (int var4 = 0; var4 < 15; var4++) {
         int var5 = var1.getInt();
         int var6 = var1.getInt();
         check(var6 <= var3, "Overlapping BSP lumps");
         var2[var4] = slice(var0, var5, var6);
         var3 -= var6;
      }

      ByteBuffer var14 = le(var2[7]);
      check(var14.capacity() % 20 == 0, "Invalid BSP faces");
      ByteArrayOutputStream var15 = new ByteArrayOutputStream();

      for (int var16 = 16; var16 < var14.capacity(); var16 += 20) {
         int var7 = var14.getInt(var16);
         if (var7 >= 0) {
            var14.putInt(var16, var15.size());
            var15.write(var2[8][var7]);
         }
      }

      var2[8] = var15.toByteArray();
      if (var2[2].length > 4) {
         ByteBuffer var17 = le(var2[2]);
         int var19 = var17.getInt();
         check(var19 >= 0 && var19 <= 2048 && var19 * 4 <= var17.remaining(), "Invalid BSP texture table");
         ByteBuffer var8 = alloc(4 + var19 * 4140);
         var8.put(var2[2], 0, 4 + var19 * 4);

         for (int var9 = 0; var9 < var19; var9++) {
            int var10 = var17.getInt();
            if (var10 >= 0) {
               int var11 = var17.getInt(var10 + 16);
               int var12 = var17.getInt(var10 + 20);
               int var13 = var17.getInt(var10 + 24);
               var8.putInt(4 + 4 * var9, var8.position());
               var8.put(var2[2], var10, 40);
               if (var13 != 0) {
                  texels(var8, var2[2], Math.addExact(var10, var13), var11, var12);
               }
            }
         }

         var2[2] = Arrays.copyOf(var8.array(), var8.position());
      }

      int var18 = 124;

      for (byte[] var25 : var2) {
         var18 = (var18 + 3 & -4) + var25.length;
      }

      check(var18 <= 10000000, "Map exceeds guest memory limit");
      ByteBuffer var21 = alloc(var18);
      var21.putInt(29).position(124);

      for (int var23 = 0; var23 < 15; var23++) {
         var21.position(var21.position() + 3 & -4);
         var21.putInt(4 + var23 * 8, var21.position()).putInt(8 + var23 * 8, var2[var23].length);
         var21.put(var2[var23]);
      }

      return var21.array();
   }

   static void mesh(byte[] var0, ByteArrayOutputStream var1, Deflater var2) throws IOException {
      ByteBuffer var3 = le(var0);
      check(var3.getInt() == 1330660425 && var3.getInt() == 6, "Expected Quake alias model v6");
      var3.position(48);
      int var4 = var3.getInt();
      int var5 = var3.getInt();
      int var6 = var3.getInt();
      int var7 = var3.getInt();
      int var8 = var3.getInt();
      int var9 = var3.getInt();
      check(
         var4 > 0
            && var4 <= 256
            && var5 > 0
            && var6 > 0
            && var5 <= 4096
            && var6 <= 4096
            && var7 > 0
            && var7 <= 1024
            && var8 > 0
            && var8 <= 4096
            && var9 > 0
            && var9 <= 4096,
         "Invalid Quake mesh"
      );
      ByteBuffer var10 = alloc(65536);
      var10.put(var0, 0, 84);
      int var11 = 84;

      for (int var12 = 0; var12 < var4; var12++) {
         int var13 = 1;
         if (var3.getInt(var11) != 0) {
            var13 = var3.getInt(var11 + 4);
            check(var13 > 0 && var13 <= 256, "Invalid skin group");
            var11 += 4 + 4 * var13;
         }

         var11 += 4;
         if (var12 == 0) {
            texels(var10, var0, var11, var5, var6);
         }

         var11 = Math.addExact(var11, Math.multiplyExact(var5 * var6, var13));
      }

      int var22 = 12 * var7 + 16 * var8;
      var10.put(var0, var11, var22);
      var11 += var22;
      ArrayList<byte[]> var23 = new ArrayList<>();
      int var14 = var11;

      for (int var15 = 0; var15 < var9; var15++) {
         int var16 = var11;
         int var17 = 1;
         if (var3.getInt(var11) != 0) {
            var17 = var3.getInt(var11 + 4);
            check(var17 > 0 && var17 <= 1024, "Invalid pose group");
            var11 += 12 + var17 * 4;
         }

         var11 += 4 + (24 + var7 * 4) * var17;
         check(var11 - var16 <= 65536 && var11 <= var0.length, "Invalid Quake pose");
         if (var11 - var14 > 65536) {
            var23.add(slice(var0, var14, var16 - var14));
            var14 = var16;
         }

         var10.putInt(var23.size() + 1).putInt(var16 - var14);
      }

      var23.add(slice(var0, var14, var11 - var14));
      var23.add(0,Arrays.copyOf(var10.array(), var10.position()));
      ByteBuffer var24 = alloc(var23.size() * 8);
      ByteArrayOutputStream var25 = new ByteArrayOutputStream();

      for (byte[] var18 : var23) {
         int var19 = var25.size();
         compress(var25, var18, var2);
         var24.putInt(var1.size() + var24.capacity() + var19).putInt(var25.size() - var19);
      }

      var1.write(var24.array());
      var25.writeTo(var1);
   }

   private static void effect(Map<Integer, PlayerAssets.Clip> var0, String var1, byte[] var2) {
      if (var2.length >= 44 && var2.length <= 1048576) {
         ByteBuffer var3 = le(var2);
         if (var3.getInt(0) == 1179011410 && var3.getInt(8) == 1163280727) {
            int var4 = 0;
            int var5 = 12;

            while (var5 <= var2.length - 8) {
               int var6 = var3.getInt(var5);
               int var7 = var3.getInt(var5 + 4);
               var5 += 8;
               if (var7 < 0 || var7 > var2.length - var5) {
                  return;
               }

               if (var6 == 544501094 && var7 >= 16 && var3.getShort(var5) == 1 && var3.getShort(var5 + 2) == 1 && var3.getShort(var5 + 14) == 8) {
                  var4 = var3.getInt(var5 + 4);
               }

               if (var6 == 1635017060 && var4 >= 4000 && var4 <= 48000 && var7 > 0) {
                  int var8 = -200523172;

                  for (int var9 = 0; var9 < var1.length(); var9++) {
                     var8 = (var8 ^ var1.charAt(var9)) * 16777619;
                  }

                  var0.put(var8, new PlayerAssets.Clip(var4, Arrays.copyOfRange(var2, var5, var5 + var7)));
                  return;
               }

               var5 += var7 + (var7 & 1);
            }
         }
      }
   }
}
