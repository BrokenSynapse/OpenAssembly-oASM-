package dev.industrialoc;



public enum ShaderArch {
   CONSOLE("", "Console", 8, 200, 8, 4, 100),
   INTEGRATED("", "Iris", 32, 400, 16, 6, 128),
   G80("ttx_8800", "Ember", 128, 1350, 32, 8, 320),
   PI("graphics_t4", "Vega Pi", 768, 1024, 32, 12, 280),
   S("ttx_titan_s", "Stratus", 2048, 1200, 32, 16, 244),
   B("ttx_titan_b", "Boreal", 3072, 1400, 32, 20, 180),
   QUINTO("ttx_quinto_bg100", "Quinto", 5120, 1500, 16, 24, 160),
   T30("ttx_torr_t30", "Torr", 2560, 1250, 32, 20, 210),
   B105("ttx_torr_b105", "Torr B", 6144, 1600, 16, 28, 144);

   public final String id;
   public final String name;
   public final int cores;
   public final int mhz;
   public final int warp;
   public final int warps;
   public final int latency;

   private ShaderArch(String nullxx, String nullxxx, int nullxxxx, int nullxxxxx, int nullxxxxxx, int nullxxxxxxx, int nullxxxxxxxx) {
      this.id = nullxx;
      this.name = nullxxx;
      this.cores = nullxxxx;
      this.mhz = nullxxxxx;
      this.warp = nullxxxxxx;
      this.warps = nullxxxxxxx;
      this.latency = nullxxxxxxxx;
   }

   public static ShaderArch identify(int var0, int var1, int var2) {
      return switch (var0) {
         case 786432 -> var2 == 1 ? CONSOLE : G80;
         case 4194304 -> var1 == 2097152 ? INTEGRATED : PI;
         case 12582912 -> var2 == 1 ? B : S;
         case 25165824 -> T30;
         case 33554432 -> QUINTO;
         case 50331648 -> B105;
         default -> CONSOLE;
      };
   }
}
