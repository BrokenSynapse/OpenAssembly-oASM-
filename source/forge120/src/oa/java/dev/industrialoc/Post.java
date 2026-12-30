package dev.industrialoc;



final class Post {
   private int ticks;
   private BiosSetup.Field boot;

   static void begin(RackBios var0) {
      Post var1 = var0.menu.post;
      var1.ticks = 40;
      var1.boot = null;
   }

   boolean showing() {
      return this.ticks > 0;
   }

   void skip() {
      this.ticks = 0;
      this.boot = null;
   }

   String check(RackBios var1, BiosSetup.Field var2) {
      if (this.showing()) {
         this.boot = var2;
         return "Running power-on self test...";
      } else {
         String var3 = Numa.check(var1.blade.parts, var1.blade);
         return var3 != null ? var3 : var1.menu.cpu.failure(var1);
      }
   }

   static void tick(RackBios var0) {
      Post var1 = var0.menu.post;
      if (var1.showing() && --var1.ticks <= 0) {
         BiosSetup.Field var2 = var1.boot;
         var1.boot = null;
         if (var2 != null) {
            var0.apply(var2, 0);
         } else {
            String var3 = var1.check(var0, BiosSetup.Field.DISK);
            if (var3 != null) {
               var0.status = var3;
            }
         }
      }
   }

   static int palette(RackBios var0) {
      if (!var0.blade.catalogBoard()) {
         return 5493;
      } else {
         BiosSetup var1 = var0.menu;
         return Firmware.palette(
            Processor.Board.of(var0), var1.post.showing() ? 1 : (var1.home && !var1.inPool() ? (Ports.raid(var0.blade) ? 3 : 2) : 0), var1.tile
         );
      }
   }

   void draw(RackBios var1, char[][] var2) {
      Firmware.post(var1, var2, 40 - this.ticks, this.boot != null);
   }
}
