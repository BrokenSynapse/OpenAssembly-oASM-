package dev.industrialoc;

import java.util.Locale;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

public final class Processor {
   static final int NOMINAL = 1200;
   int ratioB;
   int resolution;
   int depth = 2;
   int millivoltsA = 1200;
   int millivoltsB = 1200;
   final ComponentTuning components = new ComponentTuning();

   void clear() {
      this.components.clear();
      this.depth = 2;
      this.resolution = 0;
      this.ratioB = 0;
      this.millivoltsA = this.millivoltsB = 1200;
   }

   void save(NBTTagCompound var1) {
      this.components.save(var1);
      var1.func_74768_a("OSDepth", this.depth);
      var1.func_74768_a("OSResolution", this.resolution);
      var1.func_74768_a("MultiplierB", this.ratioB);
      var1.func_74768_a("VcoreA", this.millivoltsA);
      var1.func_74768_a("VcoreB", this.millivoltsB);
   }

   void load(NBTTagCompound var1, int var2) {
      this.components.load(var1);
      this.depth = var1.func_74764_b("OSDepth") ? Math.clamp((long)var1.func_74762_e("OSDepth"), 1, 3) : 2;
      this.resolution = Math.clamp((long)var1.func_74762_e("OSResolution"), 0, Resolution.WIDTHS.length * Resolution.RATIOS.length - 1);
      this.ratioB = Math.clamp(var1.func_74764_b("MultiplierB") ? var1.func_74762_e("MultiplierB") : var2, 0, 1000);
      this.millivoltsA = volts(var1, "VcoreA");
      this.millivoltsB = volts(var1, "VcoreB");
   }

   private static int volts(NBTTagCompound var0, String var1) {
      return var0.func_74764_b(var1) ? Math.clamp((long)var0.func_74762_e(var1), 750, 1500) : 1200;
   }

   int ratio(RackBios var1, int var2) {
      if (var2 == 1) {
         return var1.multiplier();
      } else {
         return this.ratioB > 0
            ? this.ratioB
            : (int)Math.round(10.0 * HardwareItems.number(var1.blade.parts.getStackInSlot(2).func_77973_b(), "Multiplier", 2.0));
      }
   }

   static int displayRatio(RackBios var0, int var1) {
      return var0.menu.cpu.ratio(var0, var1);
   }

   int voltage(int var1) {
      return var1 == 1 ? this.millivoltsA : this.millivoltsB;
   }

   static String volts(int var0) {
      return String.format(Locale.ROOT, "%.3f V", var0 / 1000.0);
   }

   static Processor.Reading evaluate(int var0, double var1, int var3, int var4, int var5, int var6) {
      double var7 = var4 * (var5 / 10.0);
      double var9 = var7 / var1;
      double var11 = Math.clamp((var3 - 750) / 500.0, 0.0, 1.0);
      double var13 = var9 > 1.0 ? 1050.0 - 550.0 * var11 : 520.0;
      int var15 = Math.max(750, (int)Math.ceil(1190.0 - 110.0 * var11 + (var9 - 1.0) * var13));
      double var16 = (12 + 4 * var0) * var9 * Math.pow(var6 / 1200.0, 2.0);
      return new Processor.Reading(var7, (int)Math.ceil(var16 * (1.08 - 0.16 * var11)), var15, var3);
   }

   static Processor.Reading read(RackBios var0, int var1, int var2, int var3, int var4) {
      ItemStack var5 = var0.blade.parts.getStackInSlot(var1);
      int var6 = (int)HardwareItems.number(var5.func_77973_b(), "Cores", 1.0);
      double var7 = HardwareItems.number(var5.func_77973_b(), "Stock Clock (MHz)", 1.0);
      return evaluate(var6, var7, SiliconPart.bin(var5), var2, var3, var4);
   }

   static int draw(RackBlade var0, int var1) {
      if (var0.parts.getStackInSlot(var1).func_190926_b()) {
         return 0;
      } else {
         RackBios var2 = var0.bios;
         Processor var3 = var2.menu.cpu;
         return read(var2, var1, var2.bus(), var3.ratio(var2, var1), var3.voltage(var1)).draw();
      }
   }

   String failure(RackBios var1) {
      if (!var1.blade.catalogBoard()) {
         return null;
      } else {
         Processor.Board var2 = Processor.Board.of(var1);
         int var3 = var2.maxBus(var1.base());
         if (var1.bus() > var3) {
            return "POST: FSB exceeds " + var3 + " MHz on " + var2.series;
         } else {
            int var4 = 0;

            for (int var5 = 1; var5 <= 2; var5++) {
               if (!var1.blade.parts.getStackInSlot(var5).func_190926_b()) {
                  String var6 = var5 == 1 ? "POST: CPU A " : "POST: CPU B ";
                  int var7 = this.voltage(var5);
                  if (var2.fixed()
                     && (
                        var7 != 1200
                           || this.ratio(var1, var5)
                              != Math.round(10.0 * HardwareItems.number(var1.blade.parts.getStackInSlot(var5).func_77973_b(), "Multiplier", 2.0))
                     )) {
                     return var6 + "chipset requires stock ratio and voltage. Load defaults.";
                  }

                  Processor.Reading var8 = read(var1, var5, var1.bus(), this.ratio(var1, var5), var7);
                  if (var7 > var2.ceiling) {
                     return var6 + "exceeds board voltage limit.";
                  }

                  if (var7 < var8.required()) {
                     return var6 + "unstable. Lower multiplier or increase Vcore.";
                  }

                  if (var8.draw() > var1.cpuRail(var5)) {
                     return var6 + "needs " + var8.draw() + " RF/t. Check rail limit.";
                  }

                  var4 += var8.draw();
               }
            }

            if (var4 > var2.budget) {
               return "POST: CPU power exceeds board VRM budget of " + var2.budget + " RF/t.";
            } else {
               String var9 = this.components.failure(var1);
               if (var9 != null) {
                  return var9;
               } else {
                  return var1.blade.runningRF() > var1.blade.powerCapacity() ? "POST: Insufficient PSU capacity." : null;
               }
            }
         }
      }
   }

   static void split(IocClock var0, RackBlade var1) {
      Resolution.configure(var0, var1);
      if (var1.catalogBoard() && !var1.parts.getStackInSlot(2).func_190926_b()) {
         RackBios var2 = var1.bios;
         int var3 = var2.multiplier();
         int var4 = var2.menu.cpu.ratio(var2, 2);
         var0.b = Math.clamp(Math.round(var0.a * ((double)var4 / var3)), 1L, IocClock.maxCoreFuel);
         var0.cpuReport = var1.parts.getStackInSlot(1).func_82833_r()
            + " ("
            + var0.logicalThreads
            + ") A "
            + var2.bus() * var3 / 10.0
            + " MHz / B "
            + var2.bus() * var4 / 10.0
            + " MHz";
         var0.splitSockets = true;
      }
   }

   static long jobFuel(IocClock var0, int var1, int var2, int var3) {
      if (var0.splitSockets && var0.coreFor(var3) >= var0.physicalCores / 2) {
         long var4 = var0.a;

         long var6;
         try {
            var0.a = var0.b;
            var6 = var0.taskFuel(var1, var2);
         } finally {
            var0.a = var4;
         }

         return var6;
      } else {
         return var0.taskFuel(var1, var2);
      }
   }

   static void threadFuel(IocClock var0, ProcessBuilder var1) {
      if (var0.splitSockets && var0.logicalThreads >= 2) {
         int var2 = Math.max(1, var0.logicalThreads / Math.max(1, var0.physicalCores));
         String[] var3 = new String[var0.logicalThreads];

         for (int var4 = 0; var4 < var3.length; var4++) {
            var3[var4] = Long.toString(jobFuel(var0, var2, var2, var4));
         }

         var1.environment().put("IOC_THREAD_FUEL", String.join(",", var3));
      }
   }

   public static enum Board {
      A1180("aze_a1180_p5", "AZEO", "P5", "AT", 8, 1250, 38),
      Z101("inf_z101", "INFINICON", "GXE", "CLASSIC", 15, 1350, 105),
      S1("ex_s1", "EXCEL", "BV9", "SERVER", 12, 1300, 155),
      Z11("ub_z11", "UBERMACRO", "Z11", "SERVER", 18, 1350, 185),
      Z202("inf_z202", "INFINICON", "GXE II", "DESK", 21, 1400, 128),
      Z202AE("ub_z202", "UBERMACRO", "AE3", "LAB", 0, 1425, 195),
      S2("ex_s2", "EXCEL", "BV11", "DESK", 17, 1375, 205),
      Z15("ub_z15", "UBERMACRO", "A2M", "LAB", 25, 1450, 285),
      FZ300("var_fz300", "VARIA", "ROTOMA", "LAB", 32, 1500, 165),
      P3("aze_p3", "AZEO", "P3 Office", "AT", 0, 1200, 24, "A1180", 1, 2, 1, 1, 1, "ABX"),
      P7("aze_p7", "AZEO", "P7 Turbo", "CLASSIC", 30, 1425, 58, "A1180", 1, 4, 3, 1, 4, "ABX"),
      TWIN("ex_twins", "EXCEL", "Gemini 33", "SERVER", 12, 1325, 62, "A1180", 2, 6, 2, 2, 4, "ABX"),
      LX("inf_101lx", "INFINICON", "101 LX", "AT", 0, 1200, 55, "Z101", 1, 2, 1, 1, 2, "ABX"),
      ZX("var_101zx", "VARIA", "ZX 66R", "CLASSIC", 28, 1450, 125, "Z101", 1, 3, 3, 1, 6, "ABX"),
      E85("inf_e85", "INFINICON", "E85 Value", "CLASSIC", 0, 1200, 62, "Z202", 1, 2, 2, 1, 3, "ABX"),
      V85("var_v85", "VARIA", "V85 Vector", "LAB", 34, 1500, 150, "Z202", 1, 3, 3, 1, 6, "ABX"),
      B6("ex_b6", "EXCEL", "BV6 Compact", "AT", 4, 1225, 70, "S1", 1, 4, 2, 1, 4, "ABX"),
      S1D("ub_s1d", "UBERMACRO", "D100 Forge", "CLASSIC", 22, 1425, 180, "S1", 2, 8, 4, 2, 8, "EABX"),
      B10("ex_b10", "EXCEL", "BV10 Storage", "SERVER", 0, 1200, 140, "S2", 2, 8, 2, 2, 16, "EABX"),
      S2X("var_s2x", "VARIA", "SX 133", "DESK", 29, 1475, 128, "S2", 1, 4, 3, 1, 6, "ABX"),
      Z11C("ub_z11c", "UBERMACRO", "Z11C", "CLASSIC", 6, 1250, 90, "Z11", 1, 8, 2, 2, 4, "ABX"),
      Z11D("ex_z11d", "EXCEL", "D115 Meridian", "SERVER", 12, 1325, 165, "Z11", 2, 12, 3, 2, 14, "EABX"),
      Z15C("inf_z15c", "INFINICON", "Z15 Studio", "DESK", 12, 1325, 115, "Z15", 1, 8, 3, 1, 6, "ABX"),
      Z15R("ex_z15r", "EXCEL", "R15 Vault", "SERVER", 0, 1200, 170, "Z15", 2, 16, 4, 2, 16, "EABX"),
      F3("inf_f3", "INFINICON", "F3 Essential", "DESK", 5, 1250, 52, "FZ300", 1, 2, 1, 2, 3, "ABX"),
      F9("var_f9", "VARIA", "F9 Apex", "LAB", 42, 1500, 198, "FZ300", 1, 6, 6, 2, 10, "EABX"),
      LEGACY("", "OPENASSEMBLY", "AT", "CLASSIC", 12, 1300, 160);

      public final String id;
      public final String brand;
      public final String series;
      public final String family;
      public final String socket;
      public final String size;
      public final boolean modern;
      public final int fsbMargin;
      public final int ceiling;
      public final int budget;
      public final int sockets;
      public final int dimms;
      public final int shared;
      public final int cards;
      public final int drives;

      private Board(String nullxx, String nullxxx, String nullxxxx, String nullxxxxx, int nullxxxxxx, int nullxxxxxxx, int nullxxxxxxxx) {
         this(nullxx, nullxxx, nullxxxx, nullxxxxx, nullxxxxxx, nullxxxxxxx, nullxxxxxxxx, "", 0, 0, 0, 0, 0, "");
      }

      private Board(
         String nullxx,
         String nullxxx,
         String nullxxxx,
         String nullxxxxx,
         int nullxxxxxx,
         int nullxxxxxxx,
         int nullxxxxxxxx,
         String nullxxxxxxxxx,
         int nullxxxxxxxxxx,
         int nullxxxxxxxxxxx,
         int nullxxxxxxxxxxxx,
         int nullxxxxxxxxxxxxx,
         int nullxxxxxxxxxxxxxx,
         String nullxxxxxxxxxxxxxxx
      ) {
         this.id = nullxx;
         this.brand = nullxxx;
         this.series = nullxxxx;
         this.family = nullxxxxx;
         this.modern = nullxxxxx.equals("DESK") || nullxxxxx.equals("LAB");
         this.fsbMargin = nullxxxxxx;
         this.ceiling = nullxxxxxxx;
         this.budget = nullxxxxxxxx;
         this.socket = nullxxxxxxxxx;
         this.sockets = nullxxxxxxxxxx;
         this.dimms = nullxxxxxxxxxxx;
         this.shared = nullxxxxxxxxxxxx;
         this.cards = nullxxxxxxxxxxxxx;
         this.drives = nullxxxxxxxxxxxxxx;
         this.size = nullxxxxxxxxxxxxxxx;
      }

      boolean fixed() {
         return this.fsbMargin == 0 && this != Z202AE;
      }

      static Processor.Board of(RackBios var0) {
         String var1 = HardwareItems.spec(var0.blade.board(), "Chipset");

         for (Processor.Board var5 : values()) {
            if (var5.name().equals(var1)) {
               return var5;
            }
         }

         return LEGACY;
      }

      int maxBus(int var1) {
         return var1 * (100 + this.fsbMargin) / 100;
      }
   }

   record Reading(double mhz, int draw, int required, int quality) {
   }
}
