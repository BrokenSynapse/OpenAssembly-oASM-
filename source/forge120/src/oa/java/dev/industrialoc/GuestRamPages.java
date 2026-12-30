package dev.industrialoc;

import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.ref.Cleaner;
import java.lang.ref.Reference;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.concurrent.TimeUnit;

final class GuestRamPages {
   static final int PAGE_BYTES = 4096;
   private static long cachePages = 65536L;
   private static long cachedPages;
   private static final Cleaner CLEANER = Cleaner.create();
   private static final HashSet<GuestRamPages.Owner> owners = new HashSet<>();
   private static final LinkedHashMap<Long, Boolean> recentMisses = new LinkedHashMap<>();
   private static final int MISS_HISTORY = 16384;
   private static final long IDLE_NANOS = TimeUnit.SECONDS.toNanos(2L);
   private static final ArrayDeque<Long> free = new ArrayDeque<>();
   private static FileChannel disk;
   private static Path scratchDirectory;
   private static long nextSlot;

   private static FileChannel disk() throws IOException {
      if (disk == null) {
         Path file = scratchDirectory == null
            ? Files.createTempFile("oasm-checkpoint-ram-", ".bin")
            : Files.createTempFile(Files.createDirectories(scratchDirectory), "oasm-checkpoint-ram-", ".bin");

         try {
            disk = FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.WRITE, StandardOpenOption.DELETE_ON_CLOSE);
         } catch (IOException var2) {
            Files.deleteIfExists(file);
            throw var2;
         }
      }

      return disk;
   }

   private static void remember(GuestRamPages.Owner owner, long slot, byte[] bytes) {
      if (cachePages != 0L) {
         owner.lastAccess = System.nanoTime();
         owners.add(owner);
         if (owner.cache.put(slot, bytes) == null) {
            cachedPages++;
         }

         if (cachedPages > cachePages) {
            evict(owner);
         }
      }
   }

   private static void evict(GuestRamPages.Owner requester) {
      long now = System.nanoTime();
      GuestRamPages.Owner idle = null;
      GuestRamPages.Owner largest = null;
      int active = 0;

      for (GuestRamPages.Owner candidate : owners) {
         if (now - candidate.lastAccess >= IDLE_NANOS) {
            if (idle == null || candidate.lastAccess - idle.lastAccess < 0L) {
               idle = candidate;
            }
         } else {
            active++;
         }

         if (largest == null
            || candidate.cache.size() > largest.cache.size()
            || candidate.cache.size() == largest.cache.size() && candidate.lastAccess - largest.lastAccess < 0L) {
            largest = candidate;
         }
      }

      long fairShare = cachePages / Math.max(1, active);
      GuestRamPages.Owner victim = idle != null ? idle : (requester != null && requester.cache.size() > fairShare ? requester : largest);
      victim.cache.remove(victim.cache.keySet().iterator().next());
      cachedPages--;
      if (victim.cache.isEmpty()) {
         owners.remove(victim);
      }
   }

   static synchronized void configure(int mib, String directory) {
      cachePages = 256L * mib;
      scratchDirectory = directory.isBlank() ? null : Path.of(directory);
      recentMisses.clear();

      while (cachedPages > cachePages) {
         evict(null);
      }
   }

   static synchronized ByteArrayTag save(GuestRamPages.Owner owner, byte[] bytes) throws IOException {
      if (bytes.length != 4096) {
         throw new IOException("Invalid guest RAM page size");
      } else {
         long slot = free.isEmpty() ? nextSlot++ : free.removeFirst();

         try {
            FileChannel channel = disk();
            ByteBuffer buffer = ByteBuffer.wrap(bytes);

            while (buffer.hasRemaining()) {
               if (channel.write(buffer, slot * 4096L + buffer.position()) <= 0) {
                  throw new IOException("Guest RAM page write made no progress");
               }
            }

            return new GuestRamPages.Page(owner, slot);
         } catch (IOException var6) {
            free.addFirst(slot);
            throw var6;
         }
      }
   }

   private static synchronized byte[] read(GuestRamPages.Owner owner, long slot) throws IOException {
      owner.lastAccess = System.nanoTime();
      byte[] bytes = owner.cache.get(slot);
      if (bytes != null) {
         return bytes;
      } else {
         bytes = readDisk(slot);
         if (cachePages > 0L) {
            if (recentMisses.remove(slot) != null) {
               remember(owner, slot, bytes);
            } else {
               recentMisses.put(slot, Boolean.TRUE);
               if (recentMisses.size() > 16384) {
                  recentMisses.remove(recentMisses.keySet().iterator().next());
               }
            }
         }

         return bytes;
      }
   }

   private static synchronized byte[] readDisk(long slot) throws IOException {
      byte[] bytes = new byte[4096];
      FileChannel channel = disk();
      ByteBuffer buffer = ByteBuffer.wrap(bytes);

      while (buffer.hasRemaining()) {
         if (channel.read(buffer, slot * 4096L + buffer.position()) <= 0) {
            throw new IOException("Incomplete guest RAM page");
         }
      }

      return bytes;
   }

   private static synchronized void release(GuestRamPages.Owner owner, long slot) {
      recentMisses.remove(slot);
      if (owner.cache.remove(slot) != null) {
         cachedPages--;
      }

      if (owner.cache.isEmpty()) {
         owners.remove(owner);
      }

      free.addFirst(slot);
   }

   static void externalize(GuestRamPages.Owner owner, CompoundTag state) throws IOException {
      CompoundTag pages = state.getCompound("RamPages");

      for (String key : pages.getAllKeys()) {
         if (!(pages.get(key) instanceof GuestRamPages.Page)) {
            pages.put(key, save(owner, pages.getByteArray(key)));
         }
      }
   }

   static CompoundTag fromWorldSave(GuestRamPages.Owner owner, CompoundTag state) {
      if (!state.contains("RamPages")) {
         return state;
      } else {
         CompoundTag restored = state.copy();

         try {
            externalize(owner, restored);
            return restored;
         } catch (IOException var4) {
            throw new UncheckedIOException("Could not stage saved guest RAM", var4);
         }
      }
   }

   static CompoundTag forWorldSave(CompoundTag state) {
      if (!state.contains("RamPages")) {
         return state;
      } else {
         CompoundTag result = state.copy();
         CompoundTag source = state.getCompound("RamPages");
         CompoundTag pages = new CompoundTag();

         for (String key : source.getAllKeys()) {
            byte[] bytes = source.get(key) instanceof GuestRamPages.Page page ? page.forSave() : source.getByteArray(key);
            pages.putByteArray(key, bytes);
         }

         result.put("RamPages", pages);
         return result;
      }
   }

   static final class Owner {
      private final LinkedHashMap<Long, byte[]> cache = new LinkedHashMap<>(16, 0.75F, true);
      private long lastAccess;
      boolean clientResident;
   }

   private static final class Page extends ByteArrayTag {
      private final long slot;
      private final GuestRamPages.Owner owner;

      Page(GuestRamPages.Owner owner, long slot) {
         super(new byte[0]);
         this.owner = owner;
         this.slot = slot;
         GuestRamPages.CLEANER.register(this, new GuestRamPages.Release(owner, slot));
      }

      public byte[] getAsByteArray() {
         byte[] error;
         try {
            error = GuestRamPages.read(this.owner, this.slot);
         } catch (IOException var5) {
            throw new UncheckedIOException("Could not read guest RAM", var5);
         } finally {
            Reference.reachabilityFence(this);
         }

         return error;
      }

      public ByteArrayTag copy() {
         return this;
      }

      byte[] forSave() {
         byte[] error;
         try {
            error = GuestRamPages.readDisk(this.slot);
         } catch (IOException var5) {
            throw new UncheckedIOException("Could not save guest RAM", var5);
         } finally {
            Reference.reachabilityFence(this);
         }

         return error;
      }
   }

   private record Release(GuestRamPages.Owner owner, long slot) implements Runnable {
      @Override
      public void run() {
         GuestRamPages.release(this.owner, this.slot);
      }
   }
}
