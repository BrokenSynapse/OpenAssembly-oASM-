package dev.industrialoc;

import java.util.WeakHashMap;
import net.minecraft.world.item.ItemStack;

/** X30K timing controller. Disk contents stay in the ordinary, authoritative block store. */
final class Magtech {
   static final int PAGE = 4096, CACHE = 64 * 1024;
   static final long REVOLUTION = 2_000_000L, HALF_TURN = REVOLUTION / 2;
   static final long SEEK = Math.round(3_800_000.0 / 3);
   private static final WeakHashMap<ItemStack, Unit> units = new WeakHashMap<>();
   private final Unit[] lanes;
   private final int offset;

   static synchronized Magtech mount(ItemStack volume) {
      if (volume == null || !(volume.getItem() instanceof BootDrive drive) || drive.driveModel != BootDrive.Model.X30K)
         return null;
      ItemStack physical = NetBoot.soundDisk(volume);
      Unit[] unitsForVolume = new Unit[StripedDrive.lanes(physical)];
      for (int i = 0; i < unitsForVolume.length; ++i) {
         ItemStack spindle = StripedDrive.spindle(physical, i);
         unitsForVolume[i] = units.computeIfAbsent(spindle, ignored -> new Unit());
      }
      return new Magtech(unitsForVolume, NetBoot.soundOffset(volume));
   }

   private Magtech(Unit[] lanes, int offset) {
      this.lanes = lanes;
      this.offset = offset;
   }

   // Private games have a separate address space. Never share their tags with a server VM.
   Magtech(int count) {
      this(new Unit[count], 0);
      for (int i = 0; i < count; ++i) lanes[i] = new Unit();
   }

   boolean contains(int address, int bytes) {
      if (address < 0 || bytes <= 0 || bytes > CACHE * lanes.length) return false;
      int last = offset + (address + bytes - 1) / PAGE;
      for (int page = offset + address / PAGE; page <= last; ++page) {
         if (!lanes[page % lanes.length].has(page / lanes.length)) return false;
      }
      return true;
   }

   record Transfer(long nanos, int mechanical, boolean seek) {}

   Transfer access(int address, int bytes, boolean write, int profile, long now) {
      // Match the 4 KiB stripe mapping, including non-aligned network partitions.
      int start = address + offset * PAGE;
      int end = start + bytes;
      int first = start / PAGE;
      int last = (end - 1) / PAGE;
      long duration = 0;
      int mechanical = 0;
      boolean seek = false;
      for (int i = first; i <= last && i < first + lanes.length; ++i) {
         int finalPage = last - (last - i) % lanes.length;
         int localStart = i / lanes.length * PAGE + (i == first ? start % PAGE : 0);
         int localEnd = finalPage / lanes.length * PAGE + (finalPage == last ? end - last * PAGE : PAGE);
         Transfer part = lanes[i % lanes.length].access(localStart, localEnd, write, profile, now);
         duration = Math.max(duration, part.nanos);
         mechanical += part.mechanical;
         seek |= part.seek;
      }
      return new Transfer(duration, mechanical, seek);
   }

   static boolean randomProfile(int profile) {
      return profile == 2 || profile == 3 || profile == 5;
   }

   static long transferTime(int bytes, double rate) {
      return Math.round(bytes * 1e9 / (1024 * rate));
   }

   static long rotation(long now, int address, int arm) {
      // Opposing heads pass each sector half a revolution apart.
      long sector = (address / 512L) * (REVOLUTION / 8);
      return Math.floorMod(sector - arm * HALF_TURN - now, REVOLUTION);
   }

   private static final class Unit {
      private final int[] tags = new int[CACHE / PAGE]; // MRU first, zero is empty
      private final long[] available = {Long.MIN_VALUE, Long.MIN_VALUE};
      private final int[] position = {-1, -1};
      private int buffered;
      private long drainAt;

      synchronized boolean has(int page) {
         for (int tag : tags) if (tag == page + 1) return true;
         return false;
      }

      private boolean touch(int page) {
         int index = 0;
         while (index < tags.length && tags[index] != page + 1) ++index;
         System.arraycopy(tags, 0, tags, 1, Math.min(index, tags.length - 1));
         tags[0] = page + 1;
         return index < tags.length;
      }

      synchronized Transfer access(int start, int end, boolean write, int profile, long now) {
         int bytes = end - start;
         int flash = 0;
         for (int at = start; at < end;) {
            int next = Math.min(end, (at / PAGE + 1) * PAGE);
            if (touch(at / PAGE) && !write) flash += next - at;
            at = next;
         }
         if (write) {
            // Keep the burst window across guest calls and scheduler quanta.
            if (now >= drainAt && (now - drainAt > 50_000_000L || randomProfile(profile))) buffered = 0;
            flash = Math.min(CACHE - buffered, bytes);
            buffered += flash;
         }
         long cached = transferTime(flash, FastIo.rate(BootDrive.Model.SSD, profile == 6 ? 1 : profile));
         boolean random = randomProfile(profile);
         if (!write && flash == bytes) return new Transfer(random ? Math.max(90_000L, cached) : cached, 0, false);

         // Independent in-flight operations use the next available arm. Long sequential
         // runs interleave both arms, even when the guest submits one small sector at a time.
         boolean dual = !random && (bytes >= PAGE * 2 || position[0] == start || position[1] == start);
         double rate = FastIo.rate(BootDrive.Model.X30K, profile);
         if (!random && !dual) rate *= 0.5;
         long a = arrival(0, now, start, random);
         long b = arrival(1, now, start, random);
         int arm = a <= b ? 0 : 1;
         boolean seek = random && position[arm] != start;
         long positioning = (dual ? Math.max(a, b) : Math.min(a, b)) - now;
         int platter = bytes - flash;
         long latency = positioning + transferTime(platter, rate);
         // The flash accepts a burst at the Simtongue rate. Its background flush
         // keeps a head occupied, without making the guest wait on every seek.
         long done = now + latency + (write ? transferTime(flash, rate) : 0);
         if (write) drainAt = done;
         available[arm] = done;
         position[arm] = end;
         if (dual) {
            available[1 - arm] = done;
            position[1 - arm] = end;
         }
         long elapsed = cached + (platter == 0 ? 0 : latency);
         return new Transfer(random && flash > 0 ? Math.max(90_000L, elapsed) : elapsed,
            write ? bytes : platter, seek);
      }

      private long arrival(int arm, long now, int address, boolean random) {
         long ready = Math.max(now, available[arm]);
         if (!random || position[arm] == address) return ready;
         ready += SEEK;
         return ready + rotation(ready, address, arm);
      }
   }
}
