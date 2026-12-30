package dev.industrialoc.api;



import java.util.Collection;

public interface NativePeripheral {
   String type();

   Collection<String> methods();

   Object[] call(String var1, Object[] var2) throws Exception;
}
