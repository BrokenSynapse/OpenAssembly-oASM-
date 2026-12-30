package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;

final class CheckpointWire implements Closeable {
   final DataInputStream input;
   private final GuestRamPages.Owner owner;

   CheckpointWire(InputStream stream) {
      this(stream, new GuestRamPages.Owner());
   }

   CheckpointWire(InputStream stream, GuestRamPages.Owner owner) {
      this.input = new DataInputStream(new BufferedInputStream(stream, 65536));
      this.owner = owner;
   }

   String readLine() throws IOException {
      return this.input.readLine();
   }

   void readImage(String header, CompoundTag previous, CompoundTag next) throws IOException {
      try {
         this.decode(header, previous, next);
      } catch (EOFException var5) {
         throw new CheckpointWire.InterruptedFrame(var5);
      }
   }

   private void decode(String header, CompoundTag previous, CompoundTag next) throws IOException {
      if (header == null) {
         throw new EOFException("Missing checkpoint frame");
      } else {
         String[] fields = header.split(" ", -1);
         boolean pages = fields.length == 3 && fields[0].equals("PAGES");
         if (pages || fields.length == 2 && fields[0].equals("IMAGE")) {
            int size = Integer.parseInt(fields[1]);
            if (size > 0 && size <= 67108864) {
               byte[] metadata = this.payload(size);
               if (pages) {
                  int ram = Integer.parseInt(fields[2]);
                  if (ram < 0 || ram > 2147479552 || ram % 4096 != 0) {
                     throw new IOException("Invalid RAM length");
                  }

                  CompoundTag base = previous.getCompound("RamPages");
                  CompoundTag result = new CompoundTag();

                  for (String key : base.getAllKeys()) {
                     int i = Integer.parseInt(key);
                     if (i >= 0 && i < ram / 4096) {
                        result.put(key, base.get(key));
                     }
                  }

                  int last = -1;

                  while (true) {
                     int record = Integer.reverseBytes(this.input.readInt());
                     if (record == -1) {
                        next.putInt("RamBytes", ram);
                        next.put("RamPages", result);
                        TaskMemory.externalize(this.owner, next);
                        break;
                     }

                     int index = record & 2147483647;
                     if (index <= last || index >= ram / 4096) {
                        throw new IOException("Invalid checkpoint page index");
                     }

                     String keyx = Integer.toString(index);
                     if (record < 0) {
                        result.remove(keyx);
                     } else {
                        result.put(keyx, TaskMemory.save(this.owner, this.payload(4096)));
                     }

                     last = index;
                  }
               }

               next.putByteArray("Image", metadata);
            } else {
               throw new IOException("Invalid checkpoint length");
            }
         } else {
            throw new IOException("Invalid checkpoint frame");
         }
      }
   }

   private byte[] payload(int size) throws IOException {
      byte[] bytes = new byte[size];
      this.input.readFully(bytes);
      CRC32 crc = new CRC32();
      crc.update(bytes);
      if ((int)crc.getValue() != Integer.reverseBytes(this.input.readInt())) {
         throw new IOException("Checkpoint checksum mismatch");
      } else {
         return bytes;
      }
   }

   static void writeRam(CompoundTag state, OutputStream destination) throws IOException {
      int size = state.getInt("RamBytes");
      if (size >= 0 && size <= 2147479552 && size % 4096 == 0) {
         CompoundTag pages = state.getCompound("RamPages");
         byte[] zero = new byte[4096];

         for (int at = 0; at < size; at += 4096) {
            String key = Integer.toString(at / 4096);
            byte[] page = pages.contains(key) ? pages.getByteArray(key) : zero;
            if (page.length != 4096) {
               throw new IOException("Invalid saved RAM page");
            }

            destination.write(page);
         }
      } else {
         throw new IOException("Invalid saved RAM size");
      }
   }

   static void writeGroup(CompoundTag state, Path path) throws IOException {
      byte[] image = state.getByteArray("Image");

      try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(path))) {
         if (!state.contains("RamPages")) {
            out.write(image);
            return;
         }

         if (image.length < 16) {
            throw new IOException("Incomplete group metadata");
         }

         int prefix;
         if (image[6] == 51) {
            prefix = 16;
            if (BootDrive.word(image, 12) != state.getInt("RamBytes")) {
               throw new IOException("Group RAM size mismatch");
            }
         } else {
            if (image[6] != 49 || state.getInt("RamBytes") != 65536) {
               throw new IOException("Unknown paged group format");
            }

            prefix = 12;
         }

         out.write(image, 0, prefix);
         writeRam(state, out);
         out.write(image, prefix, image.length - prefix);
      }
   }

   @Override
   public void close() throws IOException {
      this.input.close();
   }

   static final class InterruptedFrame extends IOException {
      InterruptedFrame(IOException cause) {
         super("Worker interrupted during checkpoint transfer", cause);
      }
   }
}
