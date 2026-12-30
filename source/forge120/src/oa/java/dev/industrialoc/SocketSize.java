package dev.industrialoc;



public enum SocketSize {
   VGA(30.81, 12.55),
   ETHERNET(15.9, 13.5),
   FIREWIRE(11.3, 6.2);

   public static final double SCALE = 352.0;
   public static final double PLATE = 0.375;
   public static final double HEIGHT = 0.045454545454545456;
   public final double mmW;
   public final double mmH;
   public final double w;
   public final double h;

   private SocketSize(double nullxx, double nullxxx) {
      this.mmW = nullxx;
      this.mmH = nullxxx;
      this.w = nullxx / 352.0;
      this.h = nullxxx / 352.0;
   }

   public static SocketSize of(int var0) {
      return var0 < 0 ? VGA : (var0 < 16 ? ETHERNET : FIREWIRE);
   }
}
