package dev.industrialoc;



import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

final class WorkerFirmware {
   static final byte[] CODE = load();

   private static byte[] load() {
      ByteArrayOutputStream out = new ByteArrayOutputStream();

      for (String name : new String[]{"worker-boot.lua", "industrial_pair/industrial-worker.lua"}) {
         try (InputStream input = WorkerFirmware.class.getResourceAsStream("/assets/industrialoc/" + name)) {
            if (input == null) {
               throw new IllegalStateException("Missing worker firmware: " + name);
            }

            input.transferTo(out);
            out.write(10);
         } catch (IOException var10) {
            throw new IllegalStateException("Unable to load worker firmware", var10);
         }
      }

      return out.toByteArray();
   }
}
