package dev.industrialoc;

import net.minecraft.world.item.ItemStack;

import java.util.Locale;

final class ClockPage {
   private ClockPage.Control selected = ClockPage.Control.BUS;
   private int pending = -1;
   static final String BUTTONS = "   [ -10 ]      [ -1 ]       [ +1 ]       [ +10 ]      [ Apply ]    [ Cancel ]";

   private boolean editing() {
      return this.pending >= 0;
   }

   void reset() {
      this.selected = ClockPage.Control.BUS;
      this.pending = -1;
   }

   private boolean enabled(RackBios var1, ClockPage.Control var2) {
      if (var2.ordinal() >= 7) {
         ComponentTuning.Memory var3 = ComponentTuning.memory(var1, 0, 0);
         return var3.rated() > 0 && (var2 != ClockPage.Control.VDIMM || var3.maxMV() > var3.stockMV());
      } else if (var2 == ClockPage.Control.BUS) {
         return !var1.lockedBus() && Processor.Board.of(var1).fsbMargin > 0;
      } else {
         return !Processor.Board.of(var1).fixed()
               || var2 != ClockPage.Control.RA && var2 != ClockPage.Control.RB && var2 != ClockPage.Control.VA && var2 != ClockPage.Control.VB
            ? var2.slot == 0 || !var1.blade.parts.getStackInSlot(var2.slot).isEmpty()
            : false;
      }
   }

   private int current(RackBios var1, ClockPage.Control var2) {
      Processor var3 = var1.menu.cpu;

      return switch (var2) {
         case BUS -> var1.bus();
         case RA, RB -> var3.ratio(var1, var2.slot);
         case VA, VB -> var3.voltage(var2.slot);
         case PA, PB -> var1.cpuRail(var2.slot);
         case RAM -> var1.value(BiosSetup.Field.DRAM) + 1;
         case VDIMM -> ComponentTuning.memory(var1, var3.components.dram, 0).mv();
         case CL -> ComponentTuning.memory(var1, 0, var3.components.cas).cl();
      };
   }

   private int value(RackBios var1, ClockPage.Control var2) {
      return this.selected == var2 && this.editing() ? this.pending : this.current(var1, var2);
   }

   private String format(ClockPage.Control var1, int var2) {
      return switch (var1) {
         case BUS -> var2 + " MHz";
         case RA, RB -> var2 / 10.0 + "x";
         case VA, VB, VDIMM -> Processor.volts(var2);
         case PA, PB -> var2 + " RF/t";
         case RAM -> var2 + " MT/s";
         case CL -> "CL" + var2;
      };
   }

   private void change(RackBios var1, int var2) {
      switch (this.selected) {
         case BUS:
            this.pending = Bounds.clamp((long)(this.pending + var2), 1, 2000);
            break;
         case RA:
         case RB:
            this.pending = Bounds.clamp((long)(this.pending + var2), 1, 1000);
            break;
         case VA:
         case VB:
            this.pending = Bounds.clamp((long)(this.pending + 5 * var2), 750, Processor.Board.of(var1).ceiling);
            break;
         case PA:
         case PB:
            this.pending = Bounds.clamp(
               (long)(this.pending + var2), 1, Math.max(1, var1.choices(this.selected == ClockPage.Control.PA ? BiosSetup.Field.CPU_A : BiosSetup.Field.CPU_B))
            );
            break;
         case RAM:
         case VDIMM:
            ComponentTuning.Memory var3 = ComponentTuning.memory(var1, 0, 0);
            this.pending = this.selected == ClockPage.Control.RAM
               ? Bounds.clamp((long)this.pending + var2, 1, var3.rated() * 3 / 2)
               : Bounds.clamp((long)(this.pending + var2 * 5), var3.stockMV() * 8 / 10, var3.maxMV());
            break;
         case CL:
            this.pending = Bounds.clamp((long)(this.pending + var2), 1, 16);
      }
   }

   private void commit(RackBios var1) {
      Processor var2 = var1.menu.cpu;
      switch (this.selected) {
         case BUS:
            var1.apply(BiosSetup.Field.FSB, this.pending - 1);
            break;
         case RA:
            var1.apply(BiosSetup.Field.CLOCK, this.pending - 1);
            break;
         case VA:
            var2.millivoltsA = this.pending;
            break;
         case PA:
         case PB:
            var1.apply(this.selected == ClockPage.Control.PA ? BiosSetup.Field.CPU_A : BiosSetup.Field.CPU_B, this.pending - 1);
            break;
         case RB:
            var2.ratioB = this.pending;
            break;
         case VB:
            var2.millivoltsB = this.pending;
            break;
         case RAM:
            var1.apply(BiosSetup.Field.DRAM, this.pending - 1);
            break;
         case VDIMM:
            var2.components.dram = this.pending;
            break;
         case CL:
            var2.components.cas = this.pending;
      }

      this.pending = -1;
      BoardSettings.save(var1.blade);
      var1.blade.markChanged();
      String var3 = var2.failure(var1);
      var1.status = var3 == null ? "Saved. Clock and power checks passed." : var3;
   }

   private void focus(RackBios var1) {
      if (!this.enabled(var1, this.selected)) {
         this.pending = -1;

         for (ClockPage.Control var5 : ClockPage.Control.values()) {
            if (this.enabled(var1, var5)) {
               this.selected = var5;
               break;
            }
         }
      }
   }

   boolean key(RackBios var1, int var2) {
      this.focus(var1);
      if (var2 != 28 && var2 != 156) {
         if (var2 == 14 || var2 == 1) {
            this.pending = -1;
         } else if (this.editing()) {
            byte var3 = switch (var2) {
               case 200, 201 -> 10;
               default -> 0;
               case 203 -> -1;
               case 205 -> 1;
               case 208, 209 -> -10;
            };
            if (var3 != 0) {
               this.change(var1, var3);
            }
         } else {
            if (var2 != 200 && var2 != 208) {
               return var2 != 203 && var2 != 205 && var2 != 15;
            }

            ClockPage.Control[] var5 = ClockPage.Control.values();

            for (int var4 = 0; var4 < var5.length; var4++) {
               this.selected = var5[Math.floorMod(this.selected.ordinal() + (var2 == 200 ? -1 : 1), var5.length)];
               if (this.enabled(var1, this.selected)) {
                  break;
               }
            }
         }
      } else {
         if (!this.enabled(var1, this.selected)) {
            return true;
         }

         if (this.editing()) {
            this.commit(var1);
         } else {
            this.pending = this.current(var1, this.selected);
         }
      }

      return true;
   }

   void click(RackBios var1, int var2, int var3) {
      if (var3 == 24 && this.editing()) {
         int[] var8 = new int[]{208, 203, 205, 200, 28, 14};
         this.key(var1, var8[Math.min(5, var2 / 13)]);
      } else if (var2 < 38) {
         for (ClockPage.Control var7 : ClockPage.Control.values()) {
            if (var3 == var7.row() && this.enabled(var1, var7)) {
               if (var7 != this.selected || !this.editing()) {
                  this.selected = var7;
                  this.pending = this.current(var1, var7);
               }

               if (var2 >= 30) {
                  this.change(var1, var2 < 34 ? -1 : 1);
               }
               break;
            }
         }
      }
   }

   void draw(RackBios var1, char[][] var2, String var3) {
      this.focus(var1);
      Processor.Board var4 = Processor.Board.of(var1);
      String var5 = var4.family;

      BiosSetup.put(var2, 3, 1, 38, switch (var5) {
         case "AT" -> "CPU SETUP / JUMPERS";
         case "CLASSIC" -> "Chipset Features Setup";
         case "SERVER" -> "Processor provisioning";
         case "LAB" -> var4.series + "   |   OC Tuner";
         default -> "Frequency and voltage";
      });
      BiosSetup.put(var2, 3, 40, 80, "Processor diagnostics");

      for (ClockPage.Control var8 : ClockPage.Control.values()) {
         if (var8.slot <= 0 || !var1.blade.parts.getStackInSlot(var8.slot).isEmpty()) {
            BiosSetup.put(var2, var8.row(), 0, 20, (var8 == this.selected ? "> " : "  ") + var8.label);
            BiosSetup.put(var2, var8.row(), 20, 31, this.format(var8, this.value(var1, var8)));
            if (!this.enabled(var1, var8)) {
               BiosSetup.put(var2, var8.row(), 30, 38, "Locked");
            } else if (var4.modern) {
               BiosSetup.put(var2, var8.row(), 30, 38, "[-] [+]");
            }
         }
      }

      int var16 = this.value(var1, ClockPage.Control.BUS);
      int var18 = 0;

      for (int var19 = 1; var19 <= 2; var19++) {
         ItemStack var21 = var1.blade.parts.getStackInSlot(var19);
         if (!var21.isEmpty()) {
            int var9 = 5 + (var19 - 1) * 6;
            int var10 = this.value(var1, var19 == 1 ? ClockPage.Control.RA : ClockPage.Control.RB);
            int var11 = this.value(var1, var19 == 1 ? ClockPage.Control.VA : ClockPage.Control.VB);
            int var12 = this.value(var1, var19 == 1 ? ClockPage.Control.PA : ClockPage.Control.PB);
            Processor.Reading var13 = Processor.read(var1, var19, var16, var10, var11);
            var18 += var13.draw();
            ComponentTuning.Controller var14 = ComponentTuning.controller(var1.blade, var19);
            if (var14 != null) {
               BiosSetup.put(var2, var9 + 4, 40, 80, var14.label(var19 == 1 ? "A" : "B"));
            }

            BiosSetup.put(var2, var9, 40, 80, (var19 == 1 ? "A  " : "B  ") + HardwareItems.displayName(var21));
            BiosSetup.put(var2, var9 + 1, 40, 80, String.format(Locale.ROOT, "   %.1f MHz    %s", var13.mhz(), Processor.volts(var11)));
            BiosSetup.put(var2, var9 + 2, 40, 80, "   Silicon " + var13.quality() + "   " + var13.draw() + " / " + var12 + " RF/t");
            BiosSetup.put(
               var2, var9 + 3, 40, 80, var11 < var13.required() ? "   LOW VCORE" : (var13.draw() > var12 ? "   RAIL OVERLOAD" : "   Within CPU limits")
            );
         }
      }

      BiosSetup.put(var2, 17, 40, 80, "VRM  " + var18 + " / " + var4.budget + " RF/t");
      BiosSetup.put(var2, 18, 40, 80, "FSB limit  " + var4.maxBus(var1.base()) + " MHz");
      BiosSetup.put(var2, 19, 40, 80, "Vcore limit  " + Processor.volts(var4.ceiling));
      ComponentTuning.Memory var20 = ComponentTuning.memory(var1, this.value(var1, ClockPage.Control.VDIMM), this.value(var1, ClockPage.Control.CL));
      if (var20.rated() > 0) {
         BiosSetup.put(var2, 19, 1, 38, "SPD " + var20.rated() + " MT/s  CL" + var20.stockCL() + "  " + Processor.volts(var20.stockMV()));
         BiosSetup.put(
            var2,
            20,
            1,
            38,
            "DIMM "
               + var20.dimm()
               + " limit "
               + var20.limit()
               + " MT/s  "
               + String.format(Locale.ROOT, "%.1f ns", 1000.0 * var20.cl() / this.value(var1, ClockPage.Control.RAM))
         );
      }

      if (var4.family.equals("LAB")) {
         int var22 = Math.min(24, 24 * var18 / var4.budget);
         BiosSetup.put(var2, 16, 40, 80, "VRM  [" + "#".repeat(var22) + ".".repeat(24 - var22) + "]");
         BiosSetup.put(var2, 4, 40, 80, "Chipset   " + var4.name());
         BiosSetup.put(var2, 20, 40, 80, "FSB headroom   +" + var4.fsbMargin + "%");
      } else if (var4.family.equals("SERVER")) {
         for (int var23 = 3; var23 <= 20; var23++) {
            char[] var25 = (char[])var2[var23].clone();
            System.arraycopy(var25, 39, var2[var23], 0, 41);
            System.arraycopy(var25, 0, var2[var23], 42, 38);
            var2[var23][41] = '|';
         }
      } else if (var4.family.equals("CLASSIC")) {
         for (int var24 = 4; var24 <= 20; var24++) {
            var2[var24][38] = '|';
         }

         BiosSetup.put(var2, 21, 0, 80, "=".repeat(80));
      }

      BiosSetup.put(
         var2,
         22,
         1,
         80,
         this.editing()
            ? this.selected.label + "   " + this.format(this.selected, this.current(var1, this.selected)) + " -> " + this.format(this.selected, this.pending)
            : var3
      );
      BiosSetup.put(
         var2,
         24,
         0,
         80,
         this.editing() && var4.modern
            ? "   [ -10 ]      [ -1 ]       [ +1 ]       [ +10 ]      [ Apply ]    [ Cancel ]"
            : (
               this.editing()
                  ? " Left/Right +/-1    Up/Down +/-10    Enter save    Backspace cancel"
                  : (
                     var4.modern
                        ? " Click a setting to edit     [-] [+] fine adjustment     Click a tab to switch"
                        : " Left/Right page     Up/Down select     Enter edit"
                  )
            )
      );
   }

   static enum Control {
      BUS("Shared FSB", 0),
      RA("CPU A multiplier", 1),
      VA("CPU A Vcore", 1),
      PA("CPU A rail", 1),
      RB("CPU B multiplier", 2),
      VB("CPU B Vcore", 2),
      PB("CPU B rail", 2),
      RAM("Memory rate", 0),
      VDIMM("DIMM voltage", 0),
      CL("CAS latency", 0);

      final String label;
      final int slot;

      private Control(String nullxx, int nullxxx) {
         this.label = nullxx;
         this.slot = nullxxx;
      }

      int row() {
         return this.ordinal() >= 7 ? 8 + this.ordinal() : 5 + this.ordinal() + (this.ordinal() + 2) / 3;
      }
   }
}
