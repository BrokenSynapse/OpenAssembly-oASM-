package dev.industrialoc;

import net.minecraft.world.item.ItemStack;

final class Firmware {
   private static final Processor.Board[] BOARDS = Processor.Board.values();
   private static final String[] LABEL = new String[]{"Frequency / Voltage", "Boot Manager", "Recovery & Power", "Graphics", "Vault RAID", "Boot selected HDD"};
   private static final String[] ROM = new String[]{"AT SETUP", "CMOS SETUP UTILITY", "SERVICE PROCESSOR", "Desktop Setup", "Control Center"};
   private static final Firmware.Box[][] boxes = new Firmware.Box[5][6];
   private static final int[] BASE;

   private static int style(Processor.Board var0) {
      String var1 = var0.family;

      return switch (var1) {
         case "AT" -> 0;
         case "CLASSIC" -> 1;
         case "SERVER" -> 2;
         case "DESK" -> 3;
         default -> 4;
      };
   }

   static Firmware.Box box(Processor.Board var0, int var1) {
      return boxes[style(var0)][var1];
   }

   static int move(Processor.Board var0, int var1, int var2, int var3) {
      byte var4 = switch (style(var0)) {
         case 1 -> 2;
         case 4 -> 3;
         default -> 1;
      };
      if (var2 != 200 && var2 != 208) {
         return Math.floorMod(var1 + (var2 == 203 ? -1 : (var2 != 205 && var2 != 15 ? 0 : 1)), var3);
      } else {
         int var5 = var1 + (var2 == 200 ? -var4 : var4);
         if (var5 < 0) {
            var5 = var1 + (var3 - 1 - var1) / var4 * var4;
         }

         if (var5 >= var3) {
            var5 = var1 % var4;
         }

         return var5;
      }
   }

   static int palette(Processor.Board var0, int var1, int var2) {
      return 1056768 | var1 << 8 | var2 << 5 | var0.ordinal();
   }

   static boolean known(int var0) {
      return (var0 & 16776192) == 1056768 && (var0 & 31) < BOARDS.length;
   }

   static int accent(Processor.Board var0) {
      String var1 = var0.brand;

      return switch (var1) {
         case "AZEO" -> 16759893;
         case "INFINICON" -> 7850751;
         case "EXCEL" -> 7140542;
         case "UBERMACRO" -> 16749435;
         default -> 13349631;
      };
   }

   static long color(String var0, int var1, int var2, int var3) {
      Processor.Board var4 = BOARDS[var3 & 31];
      int var5 = style(var4);
      int var6 = accent(var4);
      int var7 = BASE[var5];
      int var8 = var5 == 0 ? 16762472 : 15462911;
      int var9 = var3 >> 8 & 3;
      int var10 = var3 >> 5 & 7;
      boolean var11 = var9 >= 2;
      if (var5 == 1) {
         var6 = 16777045;
      }

      if (var5 == 2) {
         var6 = 8388586;
      }

      if (var9 == 1) {
         var7 = var5 <= 1 ? 328965 : (var5 == 2 ? 9780 : 725020);
         if (var1 == 5 || var1 == 17 || var1 == 24 || var5 == 4 && var1 >= 11 && var1 <= 15) {
            var8 = var6;
         }

         if (var5 >= 3 && (var1 == 4 || var1 == 6)) {
            var7 = BASE[var5];
         }
      } else if (var1 != 0 && var1 != 24 && (var11 || var1 != 1 && var1 != 3)) {
         if (var11) {
            if (var5 == 2 && var2 < 28) {
               var7 = 8239;
            }

            if (var5 == 3 && var2 < 43 && var1 >= 4 && var1 <= 20) {
               var7 = 14409959;
               var8 = 1516874;
            }

            if (var1 == 2 || var5 == 4 && var1 == 4) {
               var8 = var6;
            }

            for (Firmware.Box var15 : boxes[var5]) {
               if (var15.contains(var2, var1)) {
                  if (var9 != 2 || var15 != boxes[var5][5]) {
                     if (var5 >= 3) {
                        var7 = var5 == 3 ? 3164266 : 2565947;
                     }

                     if (var10 < 6 && var15 == boxes[var5][var10]) {
                        var7 = var5 == 1 ? 11599872 : var6;
                        var8 = var5 == 1 ? 16777215 : 528928;
                     } else if (var5 == 4 && var1 == var15.y + 1) {
                        var8 = var6;
                     }
                  }
                  break;
               }
            }
         } else if (var5 == 2 && var0.startsWith("> ", 42) && var2 >= 42) {
            var7 = var6;
            var8 = 594978;
         } else if (var0.startsWith("> ") && var2 < 38) {
            var7 = var6;
            var8 = 594978;
         } else if (var1 == 5 || var1 == 2 || var1 == 22) {
            var8 = var6;
         } else if (var5 >= 2 && var2 >= 39 && var1 >= 6 && var1 <= 20) {
            var7 = 1055013;
         }
      } else {
         var7 = var5 == 1 ? 11975875 : (var5 == 2 ? 614757 : 527640);
         var8 = var5 == 1 ? 128 : var6;
         if (var1 == 1 && var2 >= var0.indexOf(91) && var2 <= var0.indexOf(93)) {
            var7 = var6;
            var8 = 1119780;
         }
      }

      if (var1 == 22 && var0.contains("POST:")) {
         var8 = 16749435;
      }

      return (long)var8 << 24 | var7;
   }

   static void center(char[][] var0, int var1, String var2) {
      BiosSetup.put(var0, var1, Math.max(0, (80 - var2.length()) / 2), 80, var2);
   }

   static String badge(Processor.Board var0) {
      String var1 = var0.brand;

      return switch (var1) {
         case "AZEO" -> "/\\";
         case "EXCEL" -> "E===";
         case "INFINICON" -> "[oo]";
         case "UBERMACRO" -> "|UM|";
         default -> "<<< V >>>";
      } + "  " + var0.brand + "   " + var0.series;
   }

   static void home(RackBios var0, char[][] var1, int var2, int var3, String var4) {
      Processor.Board var5 = Processor.Board.of(var0);
      RackBlade var6 = var0.blade;
      int var7 = style(var5);
      int var8 = Ports.mask(var6);
      String var9 = var0.bus() + " MHz FSB";
      String var10 = var6.memory() + " KiB";
      String var11 = var6.slots(19) + " bays  /  " + (Ports.raid(var6) ? "Vault" : "Standalone");
      String var12 = var5.fixed() ? "Factory locked" : var9;
      int var13 = Backplane.of(var6).video;
      String var14 = NetBoot.selected(var6) ? "QSFP network disk" : "HDD " + (var6.boot + 1);
      String[] var15 = new String[]{
         var12, var14, "Defaults / Shutdown", var13 + " VGA " + (var13 == 1 ? "output" : "outputs"), var6.slots(19) + " drive bays", var14
      };
      center(var1, 0, badge(var5) + "    " + ROM[var7]);
      String var16 = HardwareItems.displayName(var6.parts.getStackInSlot(0));
      if (var7 == 0) {
         BiosSetup.put(var1, 2, 2, 80, "System Configuration     " + var16);
         BiosSetup.put(var1, 4, 2, 80, "-".repeat(75));
         BiosSetup.put(var1, 6, 44, 80, "Base memory   " + var10);
         BiosSetup.put(var1, 8, 44, 80, "Host clock    " + var9);
         BiosSetup.put(var1, 10, 44, 80, "Storage    " + var11);
         BiosSetup.put(var1, 18, 2, 80, "-".repeat(75));
      } else if (var7 == 1) {
         center(var1, 2, var16);

         for (int var20 : new int[]{4, 18}) {
            center(var1, var20, "+" + "=".repeat(36) + "+" + "=".repeat(36) + "+");
         }

         for (int var22 = 5; var22 < 18; var22++) {
            for (int var21 : new int[]{2, 39, 76}) {
               BiosSetup.put(var1, var22, var21, 80, "|");
            }
         }

         center(var1, 20, var9 + "      " + var10 + "      " + var11);
      } else if (var7 != 2 && var7 != 3) {
         center(var1, 2, var16 + "      " + var9 + "      " + var10);
         center(var1, 4, "VRM   " + var5.budget + " RF/t      VCORE MAX   " + Processor.volts(var5.ceiling) + "      " + var11);
      } else {
         int var23 = var7 == 2 ? 31 : 3;
         int var26 = var7 == 2 ? 79 : 42;
         BiosSetup.put(var1, 2, var23, var26, var7 == 2 ? "FRU INVENTORY   /   " + var5.name() : "System Information");
         BiosSetup.put(var1, 5, var23, var26, var16);

         for (int var29 = 1; var29 <= 2; var29++) {
            ItemStack var32 = var6.parts.getStackInSlot(var29);
            if (!var32.isEmpty()) {
               BiosSetup.put(var1, 6 + var29, var23, var26, "CPU " + (var29 == 1 ? "A" : "B") + "   " + HardwareItems.displayName(var32));
            }
         }

         BiosSetup.put(var1, 10, var23, var26, var10 + "   /   " + var9);
         BiosSetup.put(var1, 12, var23, var26, var11);
         BiosSetup.put(var1, 14, var23, var26, "Ethernet   " + ((var8 & 4) != 0 ? "Present" : "Absent"));
         BiosSetup.put(var1, 15, var23, var26, "FireWire   " + ((var8 & 8) != 0 ? "Present" : "Absent"));
         BiosSetup.put(var1, 17, var23, var26, "CPU budget   " + var5.budget + " RF/t");
         BiosSetup.put(var1, 19, var23, var26, var12 + "   " + Processor.volts(var5.ceiling) + " max");
      }

      for (int var24 = 0; var24 <= var3; var24++) {
         Firmware.Box var27 = box(var5, var24);
         int var30 = var24 == var3 ? 5 : var24;
         int var33 = var27.y + (var27.h >= 3 ? 1 : 0);
         BiosSetup.put(
            var1,
            var33,
            var27.x,
            var27.x + var27.w,
            (var24 == var2 ? "> " : "  ") + (var7 == 0 ? var24 + 1 + ".  " : "") + (var30 == 5 && NetBoot.selected(var6) ? "Boot QSFP disk" : LABEL[var30])
         );
         if (var7 == 4) {
            BiosSetup.put(var1, var33 + 1, var27.x + 2, var27.x + var27.w, "-".repeat(20));
            BiosSetup.put(var1, var33 + 3, var27.x + 2, var27.x + var27.w, var15[var30]);
         }
      }

      BiosSetup.put(var1, 22, 1, 80, var4);
      center(
         var1,
         24,
         var5.modern ? "Click to open     |     Arrows to select     |     Enter to open" : "Arrow keys : Select     Enter : Open     Home : Main menu"
      );
   }

   static void post(RackBios var0, char[][] var1, int var2, boolean var3) {
      Processor.Board var4 = Processor.Board.of(var0);
      RackBlade var5 = var0.blade;
      int var6 = style(var4);
      String var7 = HardwareItems.displayName(var5.parts.getStackInSlot(0));
      String var8 = var2 < 13 ? "CPU initialization" : (var2 < 27 ? "Memory test" : "Storage scan");
      String var9 = "[" + "=".repeat(var2 / 2) + " ".repeat(20 - var2 / 2) + "]";
      String var10 = var5.slots(19) + " bays    " + (Ports.raid(var5) ? "Vault RAID ROM" : "Standalone disks");
      if (var6 <= 1) {
         BiosSetup.put(var1, 0, 1, 80, ROM[var6] + "   REV " + (1 + var4.ordinal()) + ".00");
         BiosSetup.put(var1, 5, 2, 80, badge(var4));
         BiosSetup.put(var1, 6, 2, 80, var7);
         BiosSetup.put(var1, 13, 2, 80, "Memory Test : " + var5.memory() * Math.min(27, var2) / 27 + " KiB");
         if (var2 >= 27) {
            BiosSetup.put(var1, 15, 2, 80, "Detecting disks ...   " + var10);
         }

         if (var6 == 1) {
            BiosSetup.put(var1, 3, 59, 80, "[ Energy Saver ]");
         }
      } else if (var6 == 2) {
         center(var1, 0, "SERVER MANAGEMENT   /   POWER ON DIAGNOSTICS");
         BiosSetup.put(var1, 5, 4, 80, badge(var4));
         BiosSetup.put(var1, 7, 4, 80, "Board ID    " + var7);
         BiosSetup.put(var1, 13, 4, 80, "RAM         " + var5.memory() + " KiB");
         BiosSetup.put(var1, 15, 4, 80, "Storage     " + var10);
         BiosSetup.put(var1, 19, 4, 80, "POST CODE   " + (var2 < 13 ? "10" : (var2 < 27 ? "2E" : "75")) + "   " + var8);
      } else {
         center(var1, 5, badge(var4));
         center(var1, 7, var7);
         center(var1, 9, var6 == 4 ? "/////    " + var0.bus() + " MHz    /////" : "Desktop Firmware    |    " + var5.memory() + " KiB");
         if (var6 == 4) {
            String var12 = var4.brand;

            String[] var11 = switch (var12) {
               case "VARIA" -> new String[]{"\\\\        //", " \\\\      // ", "  \\\\    //  ", "   \\\\  //   ", "    \\\\//    "};
               case "UBERMACRO" -> new String[]{"||   ||  |\\    /|", "||   ||  | \\  / |", "||   ||  |  \\/  |", "||   ||  |      |", " \\===/   |      |"};
               default -> new String[]{"========", "==      ", "======  ", "==      ", "========"};
            };

            for (int var15 = 0; var15 < var11.length; var15++) {
               center(var1, 11 + var15, var11[var15]);
            }
         }

         center(var1, 17, var9);
         center(var1, 19, var2 < 27 ? var8 : var10);
      }

      if (var6 <= 2) {
         for (int var14 = 1; var14 <= 2; var14++) {
            ItemStack var16 = var5.parts.getStackInSlot(var14);
            if (!var16.isEmpty()) {
               BiosSetup.put(
                  var1,
                  8 + var14,
                  4,
                  80,
                  "CPU " + (var14 == 1 ? "A" : "B") + "       " + HardwareItems.displayName(var16) + "    " + var0.bus() * var0.menu.cpu.ratio(var0, var14) / 10.0 + " MHz"
               );
            }
         }
      }

      if (var6 <= 1) {
         BiosSetup.put(var1, 17, 2, 80, var9 + "   " + var8);
      }

      center(var1, 22, var3 ? "Booting selected drive" : "Entering setup");
      center(var1, 24, var4.modern ? "Click or press Enter for setup" : "Press Enter for setup");
   }

   static {
      for (int var0 = 0; var0 < 6; var0++) {
         boxes[0][var0] = new Firmware.Box(6, 6 + var0 * 2, 34, 1);
         boxes[1][var0] = new Firmware.Box(4 + var0 % 2 * 37, 6 + var0 / 2 * 4, 35, 3);
         boxes[2][var0] = new Firmware.Box(1, 4 + var0 * 3, 26, 3);
         boxes[3][var0] = new Firmware.Box(46, 4 + var0 * 3, 31, 2);
         boxes[4][var0] = new Firmware.Box(2 + var0 % 3 * 26, 7 + var0 / 3 * 7, 24, 6);
      }

      BASE = new int[]{589824, 128, 12352, 1648960, 1381159};
   }

   record Box(int x, int y, int w, int h) {
      boolean contains(int var1, int var2) {
         return var1 >= this.x && var1 < this.x + this.w && var2 >= this.y && var2 < this.y + this.h;
      }
   }
}
