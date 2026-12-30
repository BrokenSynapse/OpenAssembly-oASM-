package dev.industrialoc;



import java.util.ArrayList;
import java.util.List;

public final class RackFace {
   public final int units;
   public final int accent;
   public final List<RackFace.Part> parts;
   public final String id;
   private static final int DARK = 725015;
   private static final int DEEP = 329741;
   private static final int STEEL = 4477284;
   private static final int LIGHT = 10333374;
   private static final int WHITE = 14015712;
   private static final int CYAN = 5299181;
   private static final int MINT = 6545071;
   private static final int AMBER = 16758844;
   private static final int ICE = 8631039;
   private static final int COPPER = 13989698;
   private static final int SLATE = 2107958;
   private final List<RackFace.Part> drawing = new ArrayList<>();
   public static final RackFace EDGE = new RackFace("ethernet_switch", 1, 6545071);
   public static final RackFace ROUTER = new RackFace("router", 1, 8631039);
   public static final RackFace MODEM = new RackFace("gateway", 1, 16758844);
   public static final RackFace FABRIC = new RackFace("fabric", 1, 11900159);
   public static final RackFace STUDIO = new RackFace("rca_box", 1, 15628629);
   public static final RackFace SERVER = new RackFace("chassis_1u", 1, 5299181);
   public static final RackFace STORAGE = new RackFace("chassis_2u", 2, 16758844);
   public static final RackFace VAULT = new RackFace("chassis_4u_storage", 4, 5228466);
   public static final RackFace GENERAL = new RackFace("chassis_4u_general", 4, 8631039);
   public static final RackFace COMPUTE = new RackFace("chassis_4u_compute", 4, 13989698);
   public static final RackFace POWER = new RackFace("power", 2, 6545071);
   public static final List<RackFace> ALL = List.of(EDGE, ROUTER, MODEM, FABRIC, STUDIO, SERVER, STORAGE, VAULT, GENERAL, COMPUTE, POWER);

   public static RackFace module(String var0) {
      return switch (var0) {
         case "router" -> ROUTER;
         case "gateway" -> MODEM;
         case "fabric" -> FABRIC;
         case "rca_box" -> STUDIO;
         default -> EDGE;
      };
   }

   private void bar(int var1, int var2, int var3, int var4, int var5, int var6) {
      this.drawing.add(new RackFace.Part(var2, var3, var4, var5, var1, var6, 0));
   }

   private void led(int var1, int var2, int var3, int var4, int var5, int var6) {
      this.drawing.add(new RackFace.Part(var1, var2, var3, var4, 6, var5, var6));
   }

   private void bevel(int var1, int var2, int var3, int var4, int var5, int var6, int var7) {
      this.bar(var1, var2, var3, var4, var5, 329741);
      this.bar(var1 + 1, var2 + 1, var3 + 1, var4 - 2, var5 - 2, var7);
      this.bar(var1 + 2, var2 + 2, var3 + 2, var4 - 3, var5 - 3, var6);
   }

   private void vents(int var1, int var2, int var3, int var4, int var5) {
      this.bar(1, var1, var2, var3, var4, 4477284);
      int var6 = var1 + 2;

      while (var6 < var1 + var3 - var5 + 1) {
         this.bar(2, var6, var2 + 1, var5 - 2, var4 - 3, 329741);
         var6 += var5;
      }
   }

   private void ear(int var1) {
      int var2 = 30 * this.units;
      this.bevel(1, var1, 2, 16, var2 - 4, 2107958, 10333374);

      for (int var6 : new int[]{6, var2 - 10}) {
         this.bar(4, var1 + 5, var6, 7, 5, 725015);
         this.bar(5, var1 + 6, var6 + 1, 5, 2, 10333374);
      }

      if (this.units > 1) {
         this.bevel(3, var1 + 3, 14, 10, var2 - 28, 4477284, 10333374);
         this.bar(6, var1 + 6, 17, 5, var2 - 34, 725015);
      } else {
         this.bar(4, var1 + 3, 13, 10, 4, this.accent);
      }
   }

   private void disk(int var1, int var2, int var3, int var4, int var5) {
      this.bevel(1, var2, var3, var4, var5, 3226440, 6451331);
      this.bar(4, var2 + 3, var3 + 3, 6, var5 - 6, 725015);
      this.bar(5, var2 + 4, var3 + 4, 3, var5 - 9, this.accent);

      for (int var6 = var2 + 12; var6 < var2 + var4 - 12; var6 += 5) {
         this.bar(4, var6, var3 + 5, 3, var5 - 10, 329741);
      }

      this.bar(4, var2 + var4 - 10, var3 + 4, 7, var5 - 8, 2107958);
      this.led(var2 + var4 - 9, var3 + 5, 4, 4, 6545071, 1 << var1);
      this.bar(5, var2 + var4 - 9, var3 + var5 - 9, 4, 3, 10333374);
   }

   private void switchbank(int var1, int var2, int var3, int var4) {
      this.bevel(1, var1, 5, var2 * var3 + 6, 20, 2107958, 4477284);

      for (int var5 = 0; var5 < var2; var5++) {
         int var6 = var1 + 5 + var5 * var3;
         this.bar(4, var6, 9, var3 - 3, 11, 725015);
         this.bar(5, var6 + 1, 10, var3 - 6, 3, var4);
         this.bar(5, var6 + 1, 16, var3 - 8, 2, 4477284);
      }
   }

   private void scope(int var1, int var2, int var3, int var4, int var5) {
      this.bevel(1, var1, var2, var3, var4, 726817, 4477284);
      this.bar(4, var1 + 5, var2 + 5, var3 / 3, 2, var5);

      for (int var6 = 0; var6 < 4; var6++) {
         this.bar(4, var1 + 6 + (var3 - 12) * var6 / 4, var2 + var4 - 7, (var3 - 14) / 4 - 2, 2, var5);
      }

      for (int var7 = 0; var7 < 4; var7++) {
         this.bar(4, var1 + var3 - 20 + var7 * 4, var2 + 10 - var7 * 2, 2, 2 + var7 * 2, var5);
      }
   }

   private void dial(int var1, int var2) {
      this.bar(2, var1 - 6, var2 - 4, 13, 9, 725015);
      this.bar(2, var1 - 4, var2 - 6, 9, 13, 725015);
      this.bar(3, var1 - 5, var2 - 3, 11, 7, 10333374);
      this.bar(3, var1 - 3, var2 - 5, 7, 11, 10333374);
      this.bar(4, var1 - 3, var2 - 3, 7, 7, 4477284);
      this.bar(5, var1, var2 - 5, 2, 5, 14015712);
   }

   private void fan(int var1, int var2, int var3) {
      this.bevel(1, var1 - var3 - 3, var2 - var3 - 3, 2 * var3 + 6, 2 * var3 + 6, 2107958, 4477284);

      for (int var4 = -var3 + 2; var4 < var3; var4 += 4) {
         int var5 = (int)Math.round(Math.sqrt(var3 * var3 - var4 * var4));
         this.bar(4, var1 - var5, var2 + var4 - 1, 2 * var5, 3, 329741);
      }

      for (int var6 = -1; var6 <= 1; var6 += 2) {
         this.bar(5, var1 + var6 * var3 / 2 - 1, var2 - var3 + 4, 2, var3 * 2 - 8, 4477284);
      }

      this.bevel(5, var1 - 7, var2 - 7, 14, 14, 725015, 4477284);
      this.bar(8, var1 - 3, var2 - 3, 6, 6, this.accent);
   }

   private void badge(int var1, int var2, int var3) {
      this.bar(2, var1, var2, 17, 11, 725015);
      this.bar(3, var1 + 2, var2 + 2, 4, 7, var3);
      this.bar(3, var1 + 8, var2 + 2, 7, 2, var3);
      this.bar(3, var1 + 8, var2 + 6, 5, 3, var3);
   }

   private RackFace(String var1, int var2, int var3) {
      this.id = var1;
      this.units = var2;
      this.accent = var3;
      int var4 = 30 * var2;

      int var5 = switch (var1) {
         case "router" -> 13489886;
         case "gateway" -> 3491418;
         case "rca_box" -> 9995895;
         case "fabric" -> 2630454;
         case "ethernet_switch" -> 1456706;
         case "power" -> 2436663;
         default -> 1383720;
      };
      this.bar(0, 0, 0, 448, var4, var5);
      this.bar(1, 0, 0, 448, 1, 10333374);
      this.bar(1, 0, var4 - 2, 448, 2, 329741);
      this.ear(1);
      this.ear(431);
      switch (var1) {
         case "ethernet_switch":
            this.badge(28, 9, 6545071);
            this.vents(59, 7, 95, 16, 6);
            this.switchbank(169, 4, 27, 6545071);
            this.switchbank(293, 4, 27, 6545071);
            this.bar(3, 416, 8, 4, 14, 6545071);
            break;
         case "router":
            this.badge(30, 9, 8631039);

            for (int var21 = 0; var21 < 6; var21++) {
               this.bar(2, 65 + var21 * 13, 13, 6, 4, var21 == 0 ? 2254268 : 4544887);
            }

            this.bar(1, 148, 2, 64, 26, 3688030);

            for (int var22 = 0; var22 < 5; var22++) {
               this.bar(2, 159 + 9 * var22, 19 - var22 * 3, 6, 4 + var22 * 3, 8631039);
            }

            for (int var23 = 0; var23 < 3; var23++) {
               this.bar(2, 231, 6 + 7 * var23, 152, 3, 4477284);
            }

            this.bar(2, 397, 5, 20, 19, 4477284);
            this.bar(3, 401, 9, 12, 11, 8631039);
            break;
         case "gateway":
            this.vents(24, 5, 102, 20, 5);
            this.scope(137, 4, 80, 22, 16758844);

            for (int var19 = 0; var19 < 3; var19++) {
               this.bar(2, 224 + 9 * var19, 12, 6, 6, 10333374);
            }

            this.vents(254, 5, 102, 20, 5);
            this.bar(2, 368, 4, 50, 21, 725015);

            for (int var20 = 0; var20 < 3; var20++) {
               this.bar(3, 375 + 13 * var20, 8, 8, 13, var20 == 0 ? 16758844 : 4477284);
            }
            break;
         case "fabric":
            this.badge(25, 9, var3);
            this.switchbank(54, 4, 31, var3);
            this.switchbank(193, 4, 31, 5299181);
            this.vents(336, 6, 82, 18, 4);
            break;
         case "rca_box":
            this.bar(1, 27, 4, 38, 21, 3680554);
            this.badge(37, 9, var3);

            for (int var18 = 0; var18 < 7; var18++) {
               int var9 = 84 + 48 * var18;
               this.dial(var9, 14);
               this.bar(2, var9 + 11, 6, 20, 17, 2107958);

               for (int var10 = 0; var10 < 4; var10++) {
                  this.bar(3, var9 + 14, 8 + var10 * 4, 14, 2, var10 == 0 ? var3 : (var10 == 1 ? 16758844 : 6545071));
               }
            }

            this.bar(2, 407, 6, 12, 17, 725015);
            this.bar(3, 410, 8, 6, 5, var3);
            break;
         case "chassis_1u":
            for (int var17 = 0; var17 < 4; var17++) {
               this.disk(var17, 22 + var17 * 77, 3, 75, 23);
            }

            this.vents(335, 5, 42, 19, 4);
            this.badge(386, 9, 5299181);
            this.led(411, 11, 9, 7, 5299181, -1);
            break;
         case "chassis_2u":
            for (int var16 = 0; var16 < 16; var16++) {
               this.disk(var16, 21 + var16 % 8 * 43, 4 + var16 / 8 * 26, 42, 25);
            }

            this.scope(371, 6, 52, 22, 16758844);
            this.vents(371, 33, 37, 19, 4);
            this.led(414, 37, 8, 9, 16758844, -1);
            break;
         case "chassis_4u_storage":
            for (int var15 = 0; var15 < 32; var15++) {
               this.disk(var15, 21 + var15 % 8 * 43, 5 + var15 / 8 * 28, 42, 27);
            }

            this.scope(371, 8, 52, 22, var3);
            this.vents(371, 36, 52, 40, 5);
            this.badge(372, 92, var3);
            this.led(405, 93, 14, 9, var3, -1);
            break;
         case "chassis_4u_general":
            for (int var13 = 0; var13 < 8; var13++) {
               this.disk(var13, 22 + var13 % 2 * 97, 6 + var13 / 2 * 27, 95, 26);
            }

            this.fan(266, 60, 40);
            this.fan(357, 60, 40);
            this.bar(2, 224, 6, 176, 4, var3);
            this.badge(406, 10, 8631039);
            this.led(410, 93, 9, 12, 8631039, -1);

            for (int var14 = 0; var14 < 3; var14++) {
               this.bar(2, 410, 36 + 12 * var14, 9, 5, 4477284);
            }
            break;
         case "chassis_4u_compute":
            this.bar(1, 22, 6, 402, 6, var3);

            for (int var12 = 0; var12 < 4; var12++) {
               this.fan(73 + 100 * var12, 60, 43);
            }

            this.bar(1, 22, 110, 358, 3, 4477284);
            this.led(390, 109, 30, 5, var3, -1);
            break;
         case "power":
            this.vents(25, 7, 126, 45, 6);
            this.vents(296, 7, 126, 45, 6);
            this.bevel(1, 162, 6, 124, 47, 725015, 4477284);
            this.badge(173, 23, 6545071);
            this.bar(4, 198, 15, 4, 28, 4477284);

            for (int var8 = 0; var8 < 5; var8++) {
               this.led(213 + var8 * 12, 22, 8, 14, 6545071, -1);
            }
            break;
         default:
            throw new IllegalArgumentException(var1);
      }

      this.parts = List.copyOf(this.drawing);
   }

   public record Part(int x, int y, int w, int h, int layer, int color, int indicator) {
   }
}
