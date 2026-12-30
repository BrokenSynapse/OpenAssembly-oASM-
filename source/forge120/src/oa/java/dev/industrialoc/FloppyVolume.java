package dev.industrialoc;

import net.minecraft.core.BlockPos;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import li.cil.oc.api.fs.Handle;
import li.cil.oc.api.fs.Mode;
import li.cil.oc.api.network.Node;
import li.cil.oc.common.blockentity.DiskDrive;
import li.cil.oc.server.component.FileSystem;

import org.apache.logging.log4j.LogManager;
import scala.Option;

final class FloppyVolume {
   static final byte[] EMPTY = new byte[0];
   static final int MAX = 2097152;
   private Node mounted;
   private byte[] bytes = EMPTY;

   byte[] refresh(IndustrialCase computer) {
      Node host = computer.node();

      for (BlockPos pos : FireWire.devices(computer.getLevel(), computer.getBlockPos())) {
         Object tray = computer.getLevel().getBlockEntity(pos);
         if (tray instanceof OcFloppyTray var10000) {
            DriveSounds.source(computer.wasm, (OcFloppyTray)tray, true);
            Option<Node> fs = var10000.filesystemNode();
            if (fs.isDefined()) {
               return this.snapshot((Node)fs.get());
            }
         }
      }

      Node media = null;
      if (host != null && host.network() != null) {
         for (Node n : host.reachableNodes()) {
            if (n.host() instanceof DiskDrive) {
               Option<Node> fs = ((DiskDrive)n.host()).filesystemNode();
               if (fs.isDefined()
                  && ((Node)fs.get()).host() instanceof FileSystem
                  && (media == null || ((Node)fs.get()).address().compareTo(media.address()) < 0)) {
                  media = (Node)fs.get();
               }
            }
         }
      }

      return this.snapshot(media);
   }

   byte[] snapshot(Node media) {
      if (media != this.mounted) {
         this.mounted = media;
         this.bytes = EMPTY;
         if (media != null) {
            try {
               li.cil.oc.api.fs.FileSystem fs = ((FileSystem)media.host()).fileSystem();
               this.bytes = image(fs);
            } catch (RuntimeException | IOException var3) {
               LogManager.getLogger("industrialoc").warn("Cannot read OC floppy", var3);
            }
         }
      }

      return this.bytes;
   }

   void invalidate() {
      this.mounted = null;
      this.bytes = EMPTY;
   }

   Node identity() {
      return this.mounted;
   }

   boolean writable() {
      return this.mounted != null && !this.filesystem().isReadOnly();
   }

   private li.cil.oc.api.fs.FileSystem filesystem() {
      return ((FileSystem)this.mounted.host()).fileSystem();
   }

   int put(IndustrialCase host, Node expected, byte[] packet) {
      this.refresh(host);
      if (expected != null && this.mounted == expected && this.writable()) {
         try {
            writeFile(this.filesystem(), packet);
            this.bytes = image(this.filesystem());
            return 1;
         } catch (RuntimeException | IOException var5) {
            this.mounted = null;
            this.bytes = EMPTY;
            return -2;
         }
      } else {
         return -1;
      }
   }

   static void writeFile(li.cil.oc.api.fs.FileSystem fs, byte[] packet) throws IOException {
      if (!fs.isReadOnly() && packet.length >= 3) {
         int n = packet[0] & 255 | (packet[1] & 255) << 8;
         if (n >= 1 && n <= 255 && n + 2 <= packet.length) {
            String path = new String(packet, 2, n, StandardCharsets.UTF_8);
            if (!path.matches("[a-zA-Z0-9_. -]+(/[a-zA-Z0-9_. -]+)*")) {
               throw new IOException("Invalid floppy path");
            } else {
               for (String part : path.split("/")) {
                  if (part.equals(".") || part.equals("..")) {
                     throw new IOException("Invalid path component");
                  }
               }

               int slash = path.lastIndexOf(47);
               String parent = slash < 0 ? "" : path.substring(0, slash + 1);
               String temp = parent + "ioc-" + UUID.randomUUID() + ".tmp";
               byte[] data = Arrays.copyOfRange(packet, n + 2, packet.length);
               if (fs.isDirectory(path)) {
                  throw new IOException("Destination is a directory");
               } else {
                  Handle h = fs.getHandle(fs.open(temp, Mode.Write));

                  try {
                     try {
                        h.write(data);
                     } finally {
                        h.close();
                     }

                     if (!fs.rename(temp, path)) {
                        throw new IOException("Destination rename refused");
                     }
                  } finally {
                     if (fs.exists(temp)) {
                        fs.delete(temp);
                     }
                  }
               }
            }
         } else {
            throw new IOException("Invalid floppy path");
         }
      } else {
         throw new IOException("Read-only or invalid floppy write");
      }
   }

   static byte[] image(li.cil.oc.api.fs.FileSystem fs) throws IOException {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      list(fs, "", out, 0, new int[1]);
      return out.toByteArray();
   }

   private static void le(ByteArrayOutputStream out, int n, int bytes) {
      for (int i = 0; i < bytes; i++) {
         out.write(n >>> 8 * i);
      }
   }

   private static void list(li.cil.oc.api.fs.FileSystem fs, String dir, ByteArrayOutputStream out, int depth, int[] entries) throws IOException {
      if (depth > 32) {
         throw new IOException("Floppy directory depth exceeded");
      } else {
         String[] names = fs.list(dir);
         if (names == null) {
            throw new IOException("Unreadable floppy directory");
         } else {
            Arrays.sort((Object[])names);

            for (String entry : names) {
               String name = entry.endsWith("/") ? entry.substring(0, entry.length() - 1) : entry;
               if (++entries[0] > 4096 || name.isEmpty() || name.equals(".") || name.equals("..") || name.contains("/")) {
                  throw new IOException("Invalid floppy directory");
               }

               String path = dir + "/" + name;
               if (fs.isDirectory(path)) {
                  list(fs, path, out, depth + 1, entries);
               } else {
                  byte[] key = path.getBytes(StandardCharsets.UTF_8);
                  long size = fs.size(path);
                  if (size < 0L || key.length > 65535 || size + out.size() + key.length + 16L > 2097152L) {
                     throw new IOException("Oversized floppy");
                  }

                  int len = 6 + key.length + (int)size;
                  le(out, len, 4);
                  le(out, key.length, 2);
                  out.write(key);
                  le(out, (int)size, 4);
                  Handle h = fs.getHandle(fs.open(path, Mode.Read));

                  try {
                     byte[] buf = new byte[4096];
                     long left = size;

                     while (left > 0L) {
                        int n = h.read(buf);
                        if (n <= 0 || n > left) {
                           throw new IOException("Floppy changed");
                        }

                        out.write(buf, 0, n);
                        left -= n;
                     }
                  } finally {
                     h.close();
                  }

                  while (out.size() % 4 != 0) {
                     out.write(0);
                  }
               }
            }
         }
      }
   }
}
