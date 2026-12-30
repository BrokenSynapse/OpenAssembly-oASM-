package dev.industrialoc;



import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ApcStream {
   static final String PREFIX = "oasm-data:";
   private static final Pattern RANGE = Pattern.compile("oasm-data:([0-9]{2}):([0-9]{2}):(.{1,511}\\.apc)");
   private static final int LIMIT = 1048576;
   private final String token = "oasm-data:" + UUID.randomUUID();
   private final String base;
   private final PatchLinks.End source;
   private final int end;
   private int index;
   private int received;
   private String current;
   private String ahead;
   private boolean ready;

   private ApcStream(PatchLinks.End var1, String var2, int var3, int var4) {
      this.source = var1;
      this.base = var2;
      this.index = var3;
      this.end = var4;
   }

   private String fetch(RelayInternet var1, int var2) throws IOException {
      Object[] var3 = var1.requestOne(this.source, new Object[]{this.base + String.format(Locale.ROOT, ".%02d", var2)});
      return var3.length == 1 && var3[0] instanceof String var4 ? var4 : null;
   }

   static Object[] request(RelayInternet var0, PatchLinks.End var1, Object[] var2) throws IOException {
      if (var2.length == 0) {
         return var0.requestOne(var1, var2);
      } else {
         String var3 = RelayInternet.string(var2[0]);
         if (!var3.startsWith("oasm-data:")) {
            return var0.requestOne(var1, var2);
         } else {
            Matcher var4 = RANGE.matcher(var3);
            if (var2.length == 1 && var4.matches()) {
               int var5 = Integer.parseInt(var4.group(1));
               int var6 = Integer.parseInt(var4.group(2));
               String var7 = var4.group(3);
               if (var5 < var6 && var6 <= 48 && (LocalGames.local(var7) || var7.startsWith("https://raw.githubusercontent.com/"))) {
                  ApcStream var8 = var0.apcData;
                  if (var8 != null && var0.streams.containsKey(var8.current)) {
                     return error("APC download already active");
                  } else {
                     ApcStream var9 = new ApcStream(var1, var7, var5, var6);
                     var9.current = var9.fetch(var0, var5);
                     if (var9.current == null) {
                        return error("APC relay busy");
                     } else {
                        var0.apcData = var9;
                        return new Object[]{var9.token};
                     }
                  }
               } else {
                  return error("Invalid APC range or repository");
               }
            } else {
               return error("Invalid APC stream");
            }
         }
      }
   }

   private static Object[] error(String var0) {
      return new Object[]{null, var0};
   }

   static Object[] operate(RelayInternet var0, PatchLinks.End var1, Object[] var2) throws Exception {
      ApcStream var3 = var0.apcData;
      if (var3 == null || var2.length < 2 || !var3.token.equals(RelayInternet.string(var2[0]))) {
         return var0.operateOne(var1, var2);
      } else if (!var3.source.same(var1)) {
         return error("APC connection interrupted");
      } else {
         String var4 = RelayInternet.string(var2[1]);
         if (var4.equals("close")) {
            var0.apcData = null;
            var3.close(var0);
            return new Object[0];
         } else {
            return var4.equals("read") ? var3.read(var0) : var0.operateOne(var1, new Object[]{var3.current, var4});
         }
      }
   }

   private void close(RelayInternet var1) throws Exception {
      if (this.current != null) {
         var1.operateOne(this.source, new Object[]{this.current, "close"});
      }

      if (this.ahead != null) {
         var1.operateOne(this.source, new Object[]{this.ahead, "close"});
      }
   }

   private Object[] read(RelayInternet var1) throws Exception {
      if (!this.ready) {
         Object[] var2 = var1.operateOne(this.source, new Object[]{this.current, "finishConnect"});
         if (var2.length != 1) {
            return error("APC connection interrupted");
         }

         if (Boolean.FALSE.equals(var2[0])) {
            return new Object[]{new byte[0]};
         }

         Object[] var3 = var1.operateOne(this.source, new Object[]{this.current, "response"});
         if (var3.length == 0 || !Integer.valueOf(200).equals(var3[0])) {
            return error("APC transfer failed");
         }

         this.ready = true;
         if (this.index + 1 < this.end) {
            this.ahead = this.fetch(var1, this.index + 1);
         }
      }

      byte[] var7 = new byte[16384];
      int var8 = 0;

      while (var8 < var7.length) {
         Object[] var4 = var1.operateOne(this.source, new Object[]{this.current, "read", var7.length - var8});
         if (var4.length != 0) {
            if (var4.length == 1 && var4[0] instanceof byte[] var5 && var5.length != 0) {
               System.arraycopy(var5, 0, var7, var8, var5.length);
               var8 += var5.length;
               continue;
            }

            return error("APC read failed");
         }
         break;
      }

      this.received += var8;
      if (var8 != 0) {
         return new Object[]{var8 == var7.length ? var7 : Arrays.copyOf(var7, var8)};
      } else if (this.index + 1 == this.end) {
         return new Object[0];
      } else if (this.received != 1048576) {
         return error("Short APC transfer");
      } else {
         var1.operateOne(this.source, new Object[]{this.current, "close"});
         this.index++;
         this.current = this.ahead == null ? this.fetch(var1, this.index) : this.ahead;
         this.ahead = null;
         this.ready = false;
         this.received = 0;
         return this.current == null ? error("APC relay busy") : this.read(var1);
      }
   }
}
