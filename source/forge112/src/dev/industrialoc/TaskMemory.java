package dev.industrialoc;

import java.io.IOException;
import java.util.LinkedHashMap;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.config.Configuration;

final class TaskMemory {
   static int warmWorkers = -1;
   private static final LinkedHashMap<DiskGuest, Object> clientIdle = new LinkedHashMap<>();

   static void configure(Configuration var0) {
      warmWorkers = var0.getInt(
         "guestWarmWorkers",
         "memory",
         -1,
         -1,
         64,
         "Server WASM processes retained between epochs. -1 follows hostWorkerThreads. Lower values save resident RAM at the cost of more checkpoint restores. Restart to apply."
      );
   }

   static int limit(int var0, GuestRamPages.Owner var1) {
      if (var1.clientResident) {
         return 4;
      } else {
         return warmWorkers < 0 ? var0 : Math.min(var0, warmWorkers);
      }
   }

   static LinkedHashMap<?, ?> idle(LinkedHashMap<?, ?> var0, GuestRamPages.Owner var1) {
      return var1.clientResident ? clientIdle : var0;
   }

   static DiskGuest privateGuest() {
      GuestRamPages.Owner var0 = new GuestRamPages.Owner();
      var0.clientResident = true;
      return new DiskGuest(var0);
   }

   static NBTTagByteArray save(GuestRamPages.Owner var0, byte[] var1) throws IOException {
      return var0.clientResident ? new NBTTagByteArray(var1) : GuestRamPages.save(var0, var1);
   }

   static void externalize(GuestRamPages.Owner var0, NBTTagCompound var1) throws IOException {
      if (!var0.clientResident) {
         GuestRamPages.externalize(var0, var1);
      }
   }
}
