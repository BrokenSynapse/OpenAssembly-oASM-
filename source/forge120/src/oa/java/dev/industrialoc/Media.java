package dev.industrialoc;



public enum Media {
   CAT3("Cat 3", "RJ45", 100, 10, "16 MHz"),
   CAT5("Cat 5", "RJ45", 100, 100, "100 MHz"),
   CAT5E("Cat 5e", "RJ45", 100, 1000, "100 MHz"),
   CAT6("Cat 6", "RJ45", 55, 10000, "250 MHz"),
   CAT6A("Cat 6A", "RJ45", 100, 10000, "500 MHz"),
   CAT8("Cat 8", "RJ45", 30, 40000, "2000 MHz"),
   RG11("RG-11", "F", 200, 1000, "Satellite coax"),
   DAC("Passive DAC", "QSFP", 5, 40000, "4 x 10G copper"),
   ACTIVE("Active DAC", "QSFP", 10, 40000, "4 x 10G copper"),
   AOC("Active optical", "QSFP", 100, 100000, "4 x 25G"),
   MMF("Multimode fiber", "QSFP", 300, 100000, "SR4 transceiver pair"),
   SMF("Single-mode fiber", "QSFP", 2000, 100000, "LR4 transceiver pair"),
   OPTICAL("TOSLINK", "TOSLINK", 10, 0, "Digital audio"),
   TRS("1/4 inch TRS", "TRS", 30, 0, "Balanced mono / stereo"),
   RCA("RCA audio", "RCA", 12, 0, "Unbalanced coax"),
   DA15("DA-15", "DA15", 15, 0, "Multicore breakout"),
   SVIDEO("S-Video", "Mini-DIN", 12, 0, "Separate Y/C"),
   COMPOSITE("Composite RCA", "CVBS", 20, 0, "75 ohm video"),
   IEC("IEC C13/C14", "IEC", 8, 0, "US outlet to equipment"),
   PS2("PS/2", "PS/2", 5, 0, "6-pin mini-DIN keyboard or mouse");

   public final String title;
   public final String plug;
   public final String detail;
   public final int length;
   public final int mbps;

   private Media(String nullxx, String nullxxx, int nullxxxx, int nullxxxxx, String nullxxxxxx) {
      this.title = nullxx;
      this.plug = nullxxx;
      this.length = nullxxxx;
      this.mbps = nullxxxxx;
      this.detail = nullxxxxxx;
   }

   public int jacket() {
      return switch (this) {
         case CAT3 -> 12958111;
         case CAT5 -> 7836070;
         case CAT5E -> 4424138;
         case CAT6 -> 2247081;
         case CAT6A -> 6704305;
         case CAT8 -> 5265761;
         case RG11 -> 3554372;
         default -> 2435380;
         case AOC -> 16026155;
         case MMF -> 4381134;
         case SMF -> 16764451;
         case TRS -> 4277580;
         case DA15 -> 8750992;
      };
   }

   public int band() {
      return switch (this) {
         case RG11 -> 4425913;
         case DAC -> 8427936;
         case ACTIVE -> 7519062;
         default -> this.jacket();
         case OPTICAL -> 13837862;
         case TRS -> 14133856;
         case RCA -> 14694452;
         case DA15 -> 11821880;
         case SVIDEO -> 9795033;
         case COMPOSITE -> 16765983;
         case IEC -> 5660003;
         case PS2 -> 11437528;
      };
   }

   public int rate(String var1, int var2, String var3, int var4, double var5) {
      return this.plug.equals(var1) && this.plug.equals(var3) && var5 <= this.length ? Math.min(this.mbps, Math.min(var2, var4)) : 0;
   }

   public static Media find(String var0) {
      if (var0.isEmpty()) {
         return null;
      } else {
         for (Media var4 : values()) {
            if (var4.name().equals(var0)) {
               return var4;
            }
         }

         return null;
      }
   }
}
