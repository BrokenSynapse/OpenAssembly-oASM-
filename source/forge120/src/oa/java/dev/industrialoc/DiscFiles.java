package dev.industrialoc;



import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

final class DiscFiles {
   static final int SECTOR = 2048;
   static final int PVD = 32768;
   private static final String LABEL = "OASM_DATA";
   final byte[] data;
   final boolean writable;
   final DiscFiles.Entry root;

   DiscFiles(byte[] var1) throws IOException {
      this.data = var1;
      if (this.data.length == 0) {
         this.writable = true;
         this.root = new DiscFiles.Entry(0, 0, true);
      } else if (this.data.length >= 34816 && this.data['耀'] == 1 && this.text(32769, 5).equals("CD001")) {
         this.root = this.extent(32924);
         this.writable = this.text(32808, 32).trim().equals("OASM_DATA");
      } else {
         throw new IOException("No data volume");
      }
   }

   private String text(int var1, int var2) {
      return new String(this.data, var1, var2, StandardCharsets.US_ASCII);
   }

   private DiscFiles.Entry extent(int var1) throws IOException {
      ByteBuffer directory = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
      long var2 = directory.getInt(var1 + 2) * 2048L;
      int var4 = directory.getInt(var1 + 10);
      if (var2 >= 0L && var4 >= 0 && var2 + var4 <= this.data.length) {
         return new DiscFiles.Entry((int)var2, var4, (this.data[var1 + 25] & 2) != 0);
      } else {
         throw new IOException("Invalid ISO extent");
      }
   }

   Map<String, DiscFiles.Entry> children(DiscFiles.Entry var1) throws IOException {
      if (!var1.dir) {
         throw new IOException("Not a directory");
      } else {
         LinkedHashMap var2 = new LinkedHashMap();
         int var3 = var1.start;
         int var4 = var3 + var1.size;

         while (var3 < var4) {
            int var5 = this.data[var3] & 255;
            if (var5 != 0) {
               if (var5 >= 34 && var3 + var5 <= var4 && var2.size() < 4096) {
                  int var6 = this.data[var3 + 32] & 255;
                  if (var6 != 0 && var6 + 33 <= var5) {
                     if (var6 > 1 || this.data[var3 + 33] > 1) {
                        String var7 = this.text(var3 + 33, var6).replaceFirst(";[0-9]+$", "");
                        var2.put(var7, this.extent(var3));
                     }

                     var3 += var5;
                     continue;
                  }

                  throw new IOException("Invalid ISO entry");
               }

               throw new IOException("Invalid ISO directory");
            } else {
               var3 = (var3 / 2048 + 1) * 2048;
            }
         }

         return var2;
      }
   }

   DiscFiles.Entry find(String var1) throws IOException {
      DiscFiles.Entry var2 = this.root;
      if (!var1.isEmpty()) {
         for (String var6 : var1.split("/")) {
            var2 = this.children(var2)
               .entrySet()
               .stream()
               .filter(var1x -> var1x.getKey().equalsIgnoreCase(var6))
               .map(Map.Entry::getValue)
               .findFirst()
               .orElse(null);
            if (var2 == null) {
               break;
            }
         }
      }

      return var2;
   }

   private static int sectors(int var0) {
      return (var0 + 2048 - 1) / 2048;
   }

   private static void put(byte[] var0, int var1, String var2) {
      byte[] var3 = var2.getBytes(StandardCharsets.US_ASCII);
      System.arraycopy(var3, 0, var0, var1, var3.length);
   }

   private static void both(byte[] var0, int var1, int var2, int var3) {
      for (int var4 = 0; var4 < var3; var4++) {
         var0[var1 + var4] = var0[var1 + 2 * var3 - var4 - 1] = (byte)(var2 >>> var4 * 8);
      }
   }

   private static int record(byte[] var0, int var1, String var2, int var3, int var4, boolean var5) {
      int var6 = 34 + var2.length() & -2;
      var0[var1] = (byte)var6;
      both(var0, var1 + 2, var3, 4);
      both(var0, var1 + 10, var4, 4);
      var0[var1 + 18] = 100;
      var0[var1 + 19] = 1;
      var0[var1 + 20] = 1;
      var0[var1 + 25] = (byte)(var5 ? 2 : 0);
      both(var0, var1 + 28, 1, 2);
      var0[var1 + 32] = (byte)var2.length();
      put(var0, var1 + 33, var2);
      return var1 + var6;
   }

   DiscFiles.Session edit(MDisc var1, String var2, byte[] var3) throws IOException {
      return change(var1,var2,var3,null);
   }

   // Rebuild just one directory session, reusing the original file extent.
   DiscFiles.Session rename(MDisc disc, String from, String to) throws IOException {
      if (to.isEmpty() || to.contains("/") || to.length()>96) throw new Removable.Error(-3);
      if (find(to)!=null && !from.equalsIgnoreCase(to)) throw new Removable.Error(-8);
      return change(disc,from,null,to);
   }

   private DiscFiles.Session change(MDisc var1,String var2,byte[] var3,String rename) throws IOException {
      if (this.writable && !var2.isEmpty() && !var2.contains("/") && var2.length() <= 96) {
         var var4 = this.children(this.root);
         boolean var5 = var4.keySet().removeIf(var1x -> var1x.equalsIgnoreCase(var2));
         if (var3 == null && !var5) {
            throw new IOException("File missing");
         } else {
            if (rename != null) {
               var4.put(rename,find(var2));
            } else if (var3 != null) {
               var4.put(var2, new DiscFiles.Entry(0, var3.length, false));
            }

            int var6 = 68;

            for (Map.Entry var8 : var4.entrySet()) {
               if (((DiscFiles.Entry)var8.getValue()).dir || ((String)var8.getKey()).length() > 96) {
                  throw new IOException("Invalid data session");
               }

               var6 += 36 + ((String)var8.getKey()).length() & -2;
            }

            if (var6 > 2048) {
               throw new IOException("Directory full");
            } else {
               int var18 = 21;

               for (DiscFiles.Entry var9 : var4.values()) {
                  var18 = Math.addExact(var18, sectors(var9.size));
               }

               int var20 = (this.data.length == 0 ? 21 : 1) + (var3 == null ? 0 : sectors(var3.length));
               int var21 = var1.capacity == 716800 ? var18 * 2048 : var1.recorded + var20 * 2048;
               if (var21 > var1.capacity) throw new Removable.Error(-6);
               MDisc var10 = new MDisc(var18 * 2048, var21, var1.capacity);
               byte[] var11 = new byte[var10.visible];
               char var12 = '耀';
               put(var11, var12, "\u0001CD001\u0001");
               put(var11, var12 + 2048 + 1, "CD001\u0001");
               var11[var12 + 2048] = -1;
               Arrays.fill(var11, var12 + '\b', var12 + 'H', (byte)32);
               put(var11, var12 + '\b', "OASM");
               put(var11, var12 + '(', "OASM_DATA");
               both(var11, var12 + 'P', var18, 4);
               both(var11, var12 + 'x', 1, 2);
               both(var11, var12 + '|', 1, 2);
               both(var11, var12 + 128, 2048, 2);
               both(var11, var12 + 132, 10, 4);
               var11[var12 + 140] = 18;
               var11[var12 + 151] = 19;
               var11['退'] = var11['頀'] = 1;
               var11['适'] = var11['項'] = 20;
               var11['逆'] = var11['頇'] = 1;
               record(var11, var12 + 156, "\u0000", 20, 2048, true);
               Arrays.fill(var11, var12 + 190, var12 + 813, (byte)32);

               for (int var13 = 0; var13 < 4; var13++) {
                  put(var11, var12 + 813 + 17 * var13, "0000000000000000");
               }

               var11[var12 + 881] = 1;
               int var22 = record(var11, 40960, "\u0000", 20, 2048, true);
               var22 = record(var11, var22, "\u0001", 20, 2048, true);
               int var14 = 21;

               for (Map.Entry var16 : var4.entrySet()) {
                  DiscFiles.Entry var17 = (DiscFiles.Entry)var16.getValue();
                  var22 = record(var11, var22, (String)var16.getKey() + ";1", var14, var17.size, false);
                  System.arraycopy(var3!=null && ((String)var16.getKey()).equals(var2) ? var3 : this.data, var17.start, var11, var14 * 2048, var17.size);
                  var14 += sectors(var17.size);
               }

               return new DiscFiles.Session(var11, var10);
            }
         }
      } else {
         throw new IOException("Expected root file");
      }
   }

   record Entry(int start, int size, boolean dir) {
   }

   record Session(byte[] image, MDisc state) {
   }
}
