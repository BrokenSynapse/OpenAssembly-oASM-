package dev.industrialoc;

interface WasmHost extends PeripheralCalls.Discovery {
    void markChanged();
    default boolean onSimulationThread(){return true;}
    default net.minecraft.server.MinecraftServer simulationServer(){return null;}
    IocClock clock(long poweredTicks);
    default void requestInputFlush(){}
    default boolean floppyWritable(){return false;}
    default MediaView mountMedia(){return MediaView.NONE;}
    default int commitMedia(MediaView mounted,int operation,byte[] data){return -1;}
}
