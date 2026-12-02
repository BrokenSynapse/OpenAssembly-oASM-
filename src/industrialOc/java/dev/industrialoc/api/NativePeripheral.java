package dev.industrialoc.api;

import java.util.Collection;

/** Optional tile contract for an IOC adapter. Calls run on the Minecraft server thread. */
public interface NativePeripheral {
    String type();
    Collection<String> methods();
    Object[] call(String method,Object[] arguments) throws Exception;
}
