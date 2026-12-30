package dev.industrialoc;



sealed interface GameLaunch permits DoomLaunch, QuakeLaunch {
   String saves();

   byte[] arguments();

   String label();

   default HybridTasks.App app() {
      return this instanceof QuakeLaunch ? HybridTasks.QUAKE : HybridTasks.DOOM;
   }

   static GameLaunch parse(HybridTasks.App var0, byte[] var1) {
      if (var0 == HybridTasks.QUAKE) {
         return QuakeLaunch.parse(var1);
      } else if (var0 == HybridTasks.DOOM) {
         return DoomLaunch.parse(var1);
      } else {
         throw new IllegalArgumentException("No local import for this app");
      }
   }
}
