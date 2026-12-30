package dev.industrialoc;

import net.minecraft.server.MinecraftServer;

interface WasmHost extends PeripheralCalls.Discovery {
   void markChanged();

   default boolean onSimulationThread() {
      return true;
   }

   default MinecraftServer simulationServer() {
      return null;
   }

   IocClock clock(long var1);

   default void requestInputFlush() {
   }

   default boolean floppyWritable() {
      return false;
   }

   default MediaView mountMedia() {
      return MediaView.NONE;
   }

   default int commitMedia(MediaView mounted, int operation, byte[] data) {
      return -1;
   }
}
