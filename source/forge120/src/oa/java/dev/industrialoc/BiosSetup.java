package dev.industrialoc;

import net.minecraft.world.item.ItemStack;

import java.util.Arrays;

final class BiosSetup {
   static final int BLUE = 5493;
   static final int WHITE = 15001842;
   private final BiosSetup.Field[][] fields;
   private final String[] tabs;
   private int page;
   private int row;
   private int pending = -1;
   private final PoolMenu pool = new PoolMenu();
   private final RaidMenu raidMenu;
   final Processor cpu = new Processor();
   final Post post = new Post();
   private final ClockPage clocks = new ClockPage();
   static final int WIDTH = 80;
   static final int HEIGHT = 25;
   private static final int SIDEBAR = 38;
   private final DisplayPage display = new DisplayPage();
   boolean home = true;
   int tile;

   boolean inPool() {
      return this.pool.open;
   }

   private void network(RackBios var1, boolean var2, int var3) {
      this.pending = -1;
      if (!var2) {
         this.home = false;
         this.page = 1;
         this.row = 2;
      }

      this.pool.show(var1, var2, var3);
   }

   private void afterNetwork() {
      if (!this.pool.open && this.pool.saved) {
         this.home = false;
         this.page = 1;
         this.row = 2;
      }
   }

   BiosSetup(boolean var1) {
      this(var1, false);
   }

   BiosSetup(boolean var1, boolean var2) {
      this(var1, var2, false);
   }

   BiosSetup(boolean var1, boolean var2, boolean var3) {
      this.raidMenu = var2 ? new RaidMenu() : null;
      this.tabs = var3
         ? new String[]{"Main", "Boot", "Recovery", "Graphics", "RAID"}
         : (var2 ? new String[]{"Main", "Boot", "Recovery", "RAID"} : new String[]{"Main", "Boot", "Recovery"});
      BiosSetup.Field[][] var4 = new BiosSetup.Field[][]{
         {
               BiosSetup.Field.FSB,
               BiosSetup.Field.BOARD_RF,
               BiosSetup.Field.CLOCK,
               BiosSetup.Field.CPU_A,
               BiosSetup.Field.CPU_B,
               BiosSetup.Field.GPU,
               BiosSetup.Field.GPU_MEMORY,
               BiosSetup.Field.GPU0,
               BiosSetup.Field.GPU1,
               BiosSetup.Field.GPU2,
               BiosSetup.Field.GPU3,
               BiosSetup.Field.DRAM,
               BiosSetup.Field.DIMM0,
               BiosSetup.Field.DIMM1,
               BiosSetup.Field.DIMM2,
               BiosSetup.Field.DIMM3
         },
         var2
            ? new BiosSetup.Field[]{BiosSetup.Field.DRIVE, BiosSetup.Field.ENTRY, BiosSetup.Field.DISK, BiosSetup.Field.OPTICAL, BiosSetup.Field.EEPROM}
            : (
               var1
                  ? new BiosSetup.Field[]{BiosSetup.Field.DRIVE, BiosSetup.Field.ENTRY, BiosSetup.Field.DISK, BiosSetup.Field.OPTICAL, BiosSetup.Field.EEPROM}
                  : new BiosSetup.Field[]{BiosSetup.Field.DRIVE, BiosSetup.Field.ENTRY, BiosSetup.Field.DISK, BiosSetup.Field.OPTICAL}
            ),
         {BiosSetup.Field.DEFAULTS, BiosSetup.Field.OFF}
      };
      this.fields = var3 ? Arrays.copyOf(var4, this.tabs.length) : var4;
      if (var3) {
         this.fields[3] = new BiosSetup.Field[]{
            BiosSetup.Field.GPU1_CORE,
            BiosSetup.Field.GPU1_MEMORY,
            BiosSetup.Field.GPU2_CORE,
            BiosSetup.Field.GPU2_MEMORY,
            BiosSetup.Field.GPU3_CORE,
            BiosSetup.Field.GPU3_MEMORY,
            BiosSetup.Field.GPU4_CORE,
            BiosSetup.Field.GPU4_MEMORY,
            BiosSetup.Field.GPU5_CORE,
            BiosSetup.Field.GPU5_MEMORY,
            BiosSetup.Field.GPU6_CORE,
            BiosSetup.Field.GPU6_MEMORY,
            BiosSetup.Field.GPU7_CORE,
            BiosSetup.Field.GPU7_MEMORY,
            BiosSetup.Field.GPU8_CORE,
            BiosSetup.Field.GPU8_MEMORY
         };
      }
   }

   private int pages(BiosSetup.Hardware var1) {
      int var2 = this.tabs.length;
      if (this.raidMenu != null && var1 instanceof RackBios var3 && !Ports.raid(var3.blade)) {
         var2--;
      }

      if (this.page >= var2) {
         this.open();
      }

      this.tile = Math.min(this.tile, var2);
      return var2;
   }

   private void choose(RackBios var1, int var2) {
      this.tile = var2;
      if (var2 == this.pages(var1)) {
         var1.apply(BiosSetup.Field.DISK, 0);
      } else {
         this.home = false;
         this.page = var2;
         this.row = 0;
         this.focus(var1);
      }
   }

   void open() {
      this.pool.open = false;
      this.home = true;
      this.display.reset();
      this.tile = 0;
      this.post.skip();
      this.clocks.reset();
      if (this.raidMenu != null) {
         this.raidMenu.reset();
      }

      this.page = 0;
      this.row = 0;
      this.pending = -1;
   }

   void key(int var1, BiosSetup.Hardware var2) {
      if (this.post.showing()) {
         if (var1 == 28 || var1 == 156) {
            this.post.skip();
         }
      } else if (var2 instanceof RackBios var3 && this.pool.open) {
         this.pool.key(var3, var1);
         this.afterNetwork();
      } else {
         if (var2 instanceof RackBios var8 && this.pending < 0) {
            boolean var4 = NetBoot.provider(var8.blade);
            if (var1 == 49 || var1 == 31 && var4 && (this.page == 1 || this.onRaid())) {
               this.network(var8, var4 && (this.onRaid() || var1 == 31), this.onRaid() ? this.raidMenu.row() : -1);
               return;
            }

            if (var4 && this.onRaid() && (var1 == 28 || var1 == 156) && this.raidMenu.array(var2)) {
               this.network(var8, true, this.raidMenu.row());
               return;
            }
         }

         int var9 = this.pages(var2);
         if (var2 instanceof RackBios var10 && var10.blade.catalogBoard()) {
            if (!this.home && this.page == 3 && !this.onRaid() && this.pending < 0 && this.display.key(var10, var1)) {
               return;
            }

            if (var1 == 199) {
               this.open();
               return;
            }

            if (this.home) {
               if (var1 != 28 && var1 != 156) {
                  this.tile = Firmware.move(Processor.Board.of(var10), this.tile, var1, var9 + 1);
               } else {
                  this.choose(var10, this.tile);
               }

               return;
            }
         }

         if (!(this.page == 0 && var2 instanceof RackBios var11) || !var11.blade.catalogBoard() || !this.clocks.key(var11, var1)) {
            boolean var12 = var1 == 28 || var1 == 156;
            if (!this.onRaid() || !this.raidMenu.key(var1, var2)) {
               if (this.pending >= 0) {
                  BiosSetup.Field var5 = this.fields[this.page][this.row];
                  if (var12) {
                     int var6 = this.pending;
                     this.pending = -1;
                     if (var5 != BiosSetup.Field.DEFAULTS || var6 == 1) {
                        var2.apply(var5, var6);
                     }
                  } else if (var1 == 1 || var1 == 14) {
                     this.pending = -1;
                  } else if (var1 == 203 || var1 == 200 || var1 == 205 || var1 == 208 || var1 == 201 || var1 == 209) {
                     int var15 = var1 == 201 ? 10 : (var1 == 209 ? -10 : (var1 != 203 && var1 != 208 ? 1 : -1));
                     if (var2.choices(var5) != Integer.MAX_VALUE && var5.rail < 0 && var5 != BiosSetup.Field.CLOCK) {
                        this.pending = Math.floorMod(this.pending + var15, var2.choices(var5));
                     } else {
                        if (var1 == 200 || var1 == 208) {
                           var15 *= 10;
                        }

                        int var7 = Math.min(var2.choices(var5) - 1, var5 == BiosSetup.Field.CLOCK ? 999 : (var5 == BiosSetup.Field.FSB ? 1999 : '\ufffe'));
                        this.pending = Bounds.clamp((long)this.pending + var15, 0, Math.max(var7, var2.value(var5)));
                     }
                  }
               } else if (var1 == 203 || var1 == 205 || var1 == 15) {
                  this.display.reset();
                  this.page = Math.floorMod(this.page + (var1 == 203 ? -1 : 1), var9);
                  this.row = 0;
                  if (this.raidMenu != null) {
                     this.raidMenu.reset();
                  }

                  this.focus(var2);
               } else if (this.fields[this.page].length > 0) {
                  if (var1 == 200 || var1 == 208) {
                     for (int var14 = 0; var14 < this.fields[this.page].length; var14++) {
                        this.row = Math.floorMod(this.row + (var1 == 200 ? -1 : 1), this.fields[this.page].length);
                        if (var2.choices(this.fields[this.page][this.row]) >= 0) {
                           break;
                        }
                     }
                  } else if (var12) {
                     BiosSetup.Field var13 = this.fields[this.page][this.row];
                     if (var2.choices(var13) > 0) {
                        this.pending = var13 == BiosSetup.Field.DEFAULTS ? 0 : Math.max(0, var2.value(var13));
                     } else if (var2.choices(var13) == 0) {
                        var2.apply(var13, 0);
                     }
                  }
               }
            }
         }
      }
   }

   private boolean onRaid() {
      return this.raidMenu != null && this.page == this.tabs.length - 1;
   }

   static void pointer(RackBlade var0, int var1, int var2, int var3, int var4) {
      RackBios var5 = var0.bios;
      if (var5.open && !var5.optical && var1 == 0 && var4 == 0 && var2 >= 1 && var2 <= 80 && var3 >= 1 && var3 <= 25 && Processor.Board.of(var5).modern) {
         var5.menu.click(var5, var2 - 1, var3 - 1);
         var0.markChanged();
      }
   }

   private void click(RackBios var1, int var2, int var3) {
      if (this.pool.open) {
         this.pool.click(var1, var2, var3);
         this.afterNetwork();
      } else if (this.post.showing()) {
         this.post.skip();
      } else {
         int var4 = this.pages(var1);
         if (this.home && var1.blade.catalogBoard()) {
            for (int var10 = 0; var10 <= var4; var10++) {
               if (Firmware.box(Processor.Board.of(var1), var10).contains(var2, var3)) {
                  this.choose(var1, var10);
                  break;
               }
            }
         } else if (var3 == 1 && var2 >= 68) {
            this.open();
         } else {
            if (var3 == 1) {
               int var5 = 0;

               for (int var6 = 1; var5 < var4; var5++) {
                  int var7 = var6 + this.tabs[var5].length() + 2;
                  if (var2 >= var6 && var2 < var7) {
                     this.display.reset();
                     this.page = var5;
                     this.row = 0;
                     this.pending = -1;
                     this.clocks.reset();
                     this.raidMenu.reset();
                     this.focus(var1);
                     return;
                  }

                  var6 = var7 + 2;
               }
            } else if (this.page == 0) {
               this.clocks.click(var1, var2, var3);
            } else if (this.page == 3 && !this.onRaid() && this.pending < 0) {
               this.display.click(var1, var2, var3);
            } else if (this.onRaid()) {
               if (var3 == 23 && NetBoot.provider(var1.blade)) {
                  this.network(var1, true, this.raidMenu.row());
               } else if (this.raidMenu.arrayClick(var3, var1) && NetBoot.provider(var1.blade)) {
                  this.network(var1, true, this.raidMenu.row());
               } else {
                  this.raidMenu.click(var3, var1);
               }
            } else if (this.page == 1 && var3 == 13) {
               this.network(var1, false, -1);
            } else if (this.page == 1 && var3 == 15 && NetBoot.provider(var1.blade)) {
               this.network(var1, true, -1);
            } else if (var3 == 24 && this.pending >= 0) {
               int[] var9 = new int[]{208, 203, 205, 200, 28, 14};
               this.key(var9[Math.min(5, var2 / 13)], var1);
            } else if (var3 >= 5 && var3 < 5 + this.fields[this.page].length && (this.page != 3 || var2 < 38)) {
               BiosSetup.Field var8 = this.fields[this.page][var3 - 5];
               if (var1.choices(var8) < 0) {
                  return;
               }

               if (this.pending >= 0 && this.row == var3 - 5) {
                  return;
               }

               this.row = var3 - 5;
               this.pending = -1;
               this.key(28, var1);
            }
         }
      }
   }

   private void focus(BiosSetup.Hardware var1) {
      if (!this.onRaid() && this.pending < 0) {
         for (int var2 = 0; var2 < this.fields[this.page].length && var1.choices(this.fields[this.page][this.row]) < 0; var2++) {
            this.row = (this.row + 1) % this.fields[this.page].length;
         }
      }
   }

   static void put(char[][] var0, int var1, int var2, int var3, String var4) {
      int var5 = Math.min(var3 - var2, var4.length());
      var4.getChars(0, var5, var0[var1], var2);
   }

   String[] lines(BiosSetup.Hardware var1, String[] var2, String var3) {
      char[][] var4 = new char[25][80];

      for (char[] var8 : var4) {
         Arrays.fill(var8, ' ');
      }

      int var15 = this.pages(var1);
      if (this.pool.open && var1 instanceof RackBios var18) {
         this.pool.draw(var18, var4);
         return Arrays.stream(var4).map(String::new).toArray(String[]::new);
      } else if (var1 instanceof RackBios var16 && this.home && var16.blade.catalogBoard() && !this.post.showing()) {
         Firmware.home(var16, var4, this.tile, var15, var3);
         return Arrays.stream(var4).map(String::new).toArray(String[]::new);
      } else {
         put(var4, 0, 1, 80, "OpenAssembly BIOS Setup Utility");
         StringBuilder var17 = new StringBuilder();

         for (int var19 = 0; var19 < var15; var19++) {
            var17.append(var19 == this.page ? "[" : " ").append(this.tabs[var19]).append(var19 == this.page ? "]  " : "   ");
         }

         put(var4, 1, 1, 80, var17.toString());
         if (var1 instanceof RackBios var20) {
            if (this.post.showing()) {
               for (char[] var41 : var4) {
                  Arrays.fill(var41, ' ');
               }

               this.post.draw(var20, var4);
               return Arrays.stream(var4).map(String::new).toArray(String[]::new);
            }

            Processor.Board var24 = Processor.Board.of(var20);
            Arrays.fill(var4[0], ' ');
            put(var4, 0, 1, 80, var24.brand + "  /  " + var24.series + (var24.modern ? "     SYSTEM CONTROL" : "    ROM BIOS SETUP UTILITY"));
            if (var20.blade.catalogBoard()) {
               put(var4, 1, 68, 80, "[ Home ]");
            }

            put(var4, 2, 1, 80, Numa.summary(var20.blade));
            if (this.page == 0 && var20.blade.catalogBoard()) {
               this.clocks.draw(var20, var4, var3);
               return Arrays.stream(var4).map(String::new).toArray(String[]::new);
            }

            if (this.page == 3 && !this.onRaid() && var20.blade.catalogBoard()) {
               if (this.display.tuning) {
                  this.display.gpu.draw(var20, var4, var3);
               } else {
                  this.display.draw(var20, var4, var3);
               }

               return Arrays.stream(var4).map(String::new).toArray(String[]::new);
            }

            if (this.page == 3 && Arrays.stream(this.fields[this.page]).allMatch(var1x -> var1.choices(var1x) < 0)) {
               put(var4, 5, 1, 38, "No tunable graphics cards installed");
            }
         }

         if (this.onRaid()) {
            this.raidMenu.draw(var4, var1);
            if (var1 instanceof RackBios var22 && NetBoot.provider(var22.blade)) {
               put(var4, 23, 1, 80, "[N] Share volumes on QSFP     Select any RAID member to share its array");
            }

            if (var1 instanceof RackBios var23 && Processor.Board.of(var23).modern) {
               Arrays.fill(var4[24], ' ');
               put(var4, 24, 1, 80, "[ Reset selection ]" + (Ports.caching(var23.blade) ? "   C: select/release read cache" : ""));
            }

            return Arrays.stream(var4).map(String::new).toArray(String[]::new);
         } else {
            this.focus(var1);
            put(var4, 3, 1, 80, new String[]{"Clocks and power", "Boot configuration", "Recovery", "Per-card graphics clocks"}[this.page]);
            int var21 = this.page != 0 && this.page != 3 ? 80 : 38;

            for (int var25 = 0; var25 < this.fields[this.page].length; var25++) {
               BiosSetup.Field var9 = this.fields[this.page][var25];
               int var10 = var1.choices(var9);
               if (var10 >= 0) {
                  boolean var11 = var25 == this.row;
                  String var12 = var10 > 0 && (var9 != BiosSetup.Field.DEFAULTS || this.pending >= 0)
                     ? " [" + var1.describe(var9, var11 && this.pending >= 0 ? this.pending : var1.value(var9)) + "]"
                     : "";
                  String var13 = var1.label(var9);
                  if (this.page == 1 && var1 instanceof RackBios var14 && NetBoot.selected(var14.blade)) {
                     if (var9 == BiosSetup.Field.DRIVE) {
                        var13 = "Local bay";
                     }

                     if (var9 == BiosSetup.Field.DISK) {
                        var13 = "Boot QSFP disk";
                     }
                  }

                  put(var4, 5 + var25, 0, var21, (var11 ? "> " : "  ") + var13 + var12);
               }
            }

            if (this.page == 0 || this.page == 3) {
               put(var4, 3, 40, 80, "System information");
               int var26 = 5;

               for (String var42 : var2) {
                  for (int var43 = 0; var43 < var42.length() && var26 < 22; var43 += 40) {
                     put(var4, var26++, 40, 80, var42.substring(var43));
                  }
               }
            }

            if (this.page == 1 && var1 instanceof RackBios var27) {
               put(var4, 11, 1, 80, "BOOT TARGET    " + NetBoot.label(var27.blade));
               put(var4, 13, 1, 80, "[N] Network boot    Choose a QSFP disk or return to local storage");
               if (NetBoot.provider(var27.blade)) {
                  put(var4, 15, 1, 80, "[S] Share volumes   Make a disk or RAID array discoverable on QSFP");
               }
            }

            String var28 = var3;
            BiosSetup.Field var31 = this.fields[this.page][this.row];
            if (this.pending >= 0) {
               var28 = var1.label(var31) + ": " + var1.describe(var31, var1.value(var31)) + " -> " + var1.describe(var31, this.pending);
               if ((var31 == BiosSetup.Field.CLOCK || var31 == BiosSetup.Field.FSB) && var1.choices(BiosSetup.Field.CLOCK) == Integer.MAX_VALUE) {
                  int var34 = 1 + (var31 == BiosSetup.Field.FSB ? this.pending : var1.value(BiosSetup.Field.FSB));
                  int var39 = 1 + (var31 == BiosSetup.Field.CLOCK ? this.pending : var1.value(BiosSetup.Field.CLOCK));
                  var28 = var28 + "  CPU " + (long)var34 * var39 / 10.0 + " MHz";
               }
            }

            put(var4, 22, 1, 80, var28);
            put(
               var4,
               24,
               1,
               80,
               this.pending >= 0
                  ? "Left/Right: fine   Up/Down: adjust   Enter: confirm   Backspace: cancel"
                  : "Left/Right: page   Up/Down: select   Enter: open"
            );
            if (var1 instanceof RackBios var35 && Processor.Board.of(var35).modern) {
               Arrays.fill(var4[24], ' ');
               put(
                  var4,
                  24,
                  0,
                  80,
                  this.pending >= 0
                     ? "   [ -10 ]      [ -1 ]       [ +1 ]       [ +10 ]      [ Apply ]    [ Cancel ]"
                     : " Click a tab or setting     Arrow keys and Enter also supported"
               );
            }

            String[] var36 = new String[25];

            for (int var40 = 0; var40 < 25; var40++) {
               var36[var40] = new String(var4[var40]);
            }

            return var36;
         }
      }
   }

   static long color(String var0, int var1, int var2) {
      return color(var0, var1, var2, 5493);
   }

   static long color(String var0, int var1, int var2, int var3) {
      if (Firmware.known(var3)) {
         return Firmware.color(var0, var1, var2, var3);
      } else {
         int var4 = 15001842;
         int var5 = var3;
         if (var1 == 0 || var1 == 3) {
            var4 = 16777215;
            var5 = 593441;
         }

         if (var1 == 1) {
            var4 = 792133;
            var5 = 15001842;
            if (var2 >= var0.indexOf(91) && var2 <= var0.indexOf(93)) {
               var4 = 16777215;
               var5 = var3;
            }
         }

         if (var0.startsWith("> ") && var2 < 38) {
            var4 = 330006;
            var5 = 15001842;
         }

         return (long)var4 << 24 | var5;
      }
   }

   static enum Field {
      RAID("Create RAID 0 with"),
      DRIVE("Hard disk"),
      ENTRY("Boot partition"),
      DISK("Boot selected HDD"),
      OPTICAL("Boot optical drive"),
      EEPROM("Boot Assembly EEPROM"),
      FSB("Front-side bus"),
      CLOCK("CPU multiplier"),
      BOARD_RF("  FSB supply", 0),
      CPU_A("  CPU A supply", 1),
      CPU_B("  CPU B supply", 2),
      GPU("GPU core"),
      GPU_MEMORY("GPU memory"),
      DRAM("Memory clock"),
      GPU0("  GPU 1 supply", 5),
      GPU1("  GPU 2 supply", 6),
      GPU2("  GPU 3 supply", 7),
      GPU3("  GPU 4 supply", 8),
      DIMM0("  DIMM 1 supply", 3),
      DIMM1("  DIMM 2 supply", 4),
      DIMM2("  DIMM 3 supply", 17),
      DIMM3("  DIMM 4 supply", 18),
      OFF("Power off"),
      DEFAULTS("Restore setup defaults"),
      GPU1_CORE("GPU 1 core"),
      GPU1_MEMORY("GPU 1 memory"),
      GPU2_CORE("GPU 2 core"),
      GPU2_MEMORY("GPU 2 memory"),
      GPU3_CORE("GPU 3 core"),
      GPU3_MEMORY("GPU 3 memory"),
      GPU4_CORE("GPU 4 core"),
      GPU4_MEMORY("GPU 4 memory"),
      GPU5_CORE("GPU 5 core"),
      GPU5_MEMORY("GPU 5 memory"),
      GPU6_CORE("GPU 6 core"),
      GPU6_MEMORY("GPU 6 memory"),
      GPU7_CORE("GPU 7 core"),
      GPU7_MEMORY("GPU 7 memory"),
      GPU8_CORE("GPU 8 core"),
      GPU8_MEMORY("GPU 8 memory");

      final String label;
      final int rail;

      int gpuSlot() {
         return this.ordinal() < GPU1_CORE.ordinal() ? -1 : (this.ordinal() - GPU1_CORE.ordinal()) / 2;
      }

      BiosSetup.Field clockField() {
         return (this.ordinal() - GPU1_CORE.ordinal()) % 2 == 0 ? GPU : GPU_MEMORY;
      }

      private Field(String nullxx) {
         this(nullxx, -1);
      }

      private Field(String nullxx, int nullxxx) {
         this.label = nullxx;
         this.rail = nullxxx;
      }
   }

   interface Hardware {
      default ItemStack physical(int var1) {
         return ItemStack.EMPTY;
      }

      int value(BiosSetup.Field var1);

      int choices(BiosSetup.Field var1);

      String describe(BiosSetup.Field var1, int var2);

      void apply(BiosSetup.Field var1, int var2);

      default String label(BiosSetup.Field var1) {
         return var1.label;
      }
   }
}
