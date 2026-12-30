package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.concurrent.ScheduledFuture;

final class DiskGuest {
   private final GuestRamPages.Owner memoryOwner;
   private static final LinkedHashMap<DiskGuest, DiskGuest.Live> IDLE = new LinkedHashMap<>();
   private Process executing;
   private boolean retired;
   volatile MixedRun mixed;
   volatile RayPool rays;

   DiskGuest() {
      this(new GuestRamPages.Owner());
   }

   DiskGuest(GuestRamPages.Owner memoryOwner) {
      this.memoryOwner = memoryOwner;
   }

   private static int leb(InputStream in) throws IOException {
      int value = 0;

      for (int shift = 0; shift < 35; shift += 7) {
         int b = in.read();
         if (b < 0 || shift == 28 && (b & 240) != 0) {
            throw new IOException("Malformed WASM length");
         }

         value |= (b & 127) << shift;
         if (b < 128 && value >= 0) {
            return value;
         }
      }

      throw new IOException("Malformed WASM length");
   }

   static boolean secondary(byte[] module) throws IOException {
      if (module.length >= 8 && BootDrive.word(module, 0) == 1836278016 && BootDrive.word(module, 4) == 1) {
         ByteArrayInputStream in = new ByteArrayInputStream(module, 8, module.length - 8);

         while (in.available() > 0) {
            int type = in.read();
            int length = leb(in);
            if (length > in.available()) {
               throw new IOException("Truncated WASM section");
            }

            if (type == 7) {
               DataInputStream exports = new DataInputStream(new ByteArrayInputStream(module, module.length - in.available(), length));
               int count = leb(exports);

               for (int i = 0; i < count; i++) {
                  int n = leb(exports);
                  if (n > exports.available()) {
                     throw new IOException("Invalid export");
                  }

                  byte[] name = new byte[n];
                  exports.readFully(name);
                  int kind = exports.readUnsignedByte();
                  leb(exports);
                  if (kind == 0 && "industrial_secondary".equals(new String(name, StandardCharsets.UTF_8))) {
                     return true;
                  }
               }

               return false;
            }

            in.skip(length);
         }

         return false;
      } else {
         throw new IOException("Expected WebAssembly v1");
      }
   }

   synchronized void retire() {
      LiveScanout.release(this);
      RayPool.stop(this);
      this.retired = true;
      if (this.executing != null) {
         this.executing.destroyForcibly();
      }

      DiskGuest.Live idle = this.removeIdle();
      if (idle != null) {
         idle.close();
      }
   }

   private DiskGuest.Live removeIdle() {
      synchronized (TaskMemory.idle(IDLE, this.memoryOwner)) {
         return (DiskGuest.Live)TaskMemory.idle(IDLE, this.memoryOwner).remove(this);
      }
   }

   private synchronized DiskGuest.Live acquire(NBTTagCompound old) {
      DiskGuest.Live live = this.removeIdle();
      if (live != null && (old != live.checkpoint || !live.child.isAlive())) {
         live.close();
         live = null;
      }

      return live;
   }

   private synchronized void release(DiskGuest.Live live, NBTTagCompound checkpoint) {
      this.executing = null;
      if (!this.retired && checkpoint != null && !checkpoint.func_74767_n("Halted")) {
         live.checkpoint = checkpoint;
         DiskGuest.Live evicted = null;
         synchronized (TaskMemory.idle(IDLE, this.memoryOwner)) {
            ((LinkedHashMap<DiskGuest, DiskGuest.Live>)TaskMemory.idle(IDLE, this.memoryOwner)).put(this, live);
            if (TaskMemory.idle(IDLE, this.memoryOwner).size() > TaskMemory.limit(IocClock.workerThreads, this.memoryOwner)) {
               var idle=TaskMemory.idle(IDLE,this.memoryOwner);
               evicted=(DiskGuest.Live)idle.remove(idle.keySet().iterator().next());
            }
         }

         if (evicted != null) {
            evicted.close();
         }
      } else {
         live.close();
      }
   }

   NBTTagCompound epoch(
      NBTTagCompound old, byte[] program, byte[] hdd, int sockets, CharSequence input, byte[] floppy, boolean writable, MediaView optical, IocClock clock
   ) throws Exception {
      FastIo.opticalBoot(old, program);
      LiveScanout.program(this, program);
      DiskGuest.Live live = this.acquire(old);
      if (live == null) {
         live = new DiskGuest.Live();
      }

      ScheduledFuture<?> timeout = null;
      NBTTagCompound completed = null;

      try {
         if (live.child == null) {
            live.start(program, old, clock, this.memoryOwner);
         }

         synchronized (this) {
            if (this.retired) {
               throw new IOException("Task retired");
            }

            this.executing = live.child;
         }

         timeout = CaseWasm.deadline(live.child, 10);
         CheckpointWire in = live.in;
         PrintWriter out = live.out;
         out.println("CLOCK " + clock.system + " " + clock.uptime);
         NBTTagCompound next = new NBTTagCompound();
         byte[] programArgs = old.func_74770_j("ProgramArgs");
         if (programArgs.length > 0) {
            next.func_74773_a("ProgramArgs", programArgs);
         }

         int tick = old.func_74762_e("Tick");
         int reply = old.func_74762_e("Reply");
         GuestBus bus = new GuestBus(old, hdd, sockets, input, floppy, writable, optical);
         bus.attachGpu(old, clock);
         reply = FastIo.resume(bus, old, reply, in, out);
         long stopAt = 0L;
         int emptyPolls = 0;
         long remaining = MixedRun.debit(clock.a, this);
         int slice = 0;

         while (true) {
            label860: {
               if (slice < 2048 && remaining > 0L && (stopAt == 0L || System.nanoTime() < stopAt)) {
                  out.println("STEP " + Integer.toUnsignedString(++tick) + " 1 " + Integer.toUnsignedString(reply) + " " + Math.min(32000000L, remaining));
                  String line = in.readLine();
                  if (line != null && line.startsWith("CONSOLE ")) {
                     String[] writes = line.split(" ");

                     for (int i = 1; i < writes.length; i += 3) {
                        RayPool.timedRequest(
                           bus,
                           0,
                           8,
                           Integer.parseInt(writes[i]),
                           Integer.parseUnsignedInt(writes[i + 1]),
                           Integer.parseUnsignedInt(writes[i + 2]),
                           this,
                           clock,
                           in,
                           out,
                           stopAt,
                           remaining
                        );
                     }

                     line = in.readLine();
                     if (line != null && line.startsWith("REPLY ")) {
                        reply = Integer.parseUnsignedInt(line.substring(6));
                        line = in.readLine();
                     }
                  }

                  if (line == null) {
                     throw new IOException("Guest worker stopped");
                  }

                  if (line.startsWith("DONE ")) {
                     next.func_74757_a("Halted", true);
                     next.func_74768_a("Exit", Integer.parseUnsignedInt(line.substring(5)));
                  } else {
                     String[] args = line.split(" ");
                     if (args.length != 7 || !"PAUSED".equals(args[0])) {
                        throw new IOException("Guest trap: " + line);
                     }

                     remaining -= Math.max(1L, Long.parseLong(args[6]));
                     if (stopAt == 0L) {
                        stopAt = System.nanoTime() + LiveScanout.epochBudget(this);
                     }

                     if ("0".equals(args[1])) {
                        break label860;
                     }

                     int dev = Integer.parseUnsignedInt(args[2]);
                     int op = Integer.parseUnsignedInt(args[3]);
                     int addr = Integer.parseUnsignedInt(args[4]);
                     int value = Integer.parseUnsignedInt(args[5]);
                     label766:
                     if (!FastIo.defer(bus, dev, op, addr, value, next) && !AppDrive.request(dev, op, addr, value, next, in, out)) {
                        label838: {
                           label731:
                           if (!FastIo.handles(dev, op)) {
                              if (dev == 13 && op >= 61 && op <= 65) {
                                 reply = MonitorModes.query(clock, bus, op, addr, value);
                                 if (op == 63 && reply != 0) {
                                    next.func_74768_a("SetDisplay", MonitorModes.geometry(addr, clock.tube));
                                    next.func_74768_a("SetRefresh", value);
                                    break label766;
                                 }
                                 break label838;
                              }
                              if (dev == 13 && op == 39) {
                                 next.func_74757_a("OsUpgrade", true);
                                 reply = 0;
                                 break label766;
                              }

                              if (dev == 8 && op >= 44 && op <= 47) {
                                 next.func_74768_a("TaskOp", op);
                                 next.func_74768_a("TaskArg", addr);
                                 next.func_74768_a("TaskLane", value);
                                 break label766;
                              }

                              if (dev == 14 && op == 2) {
                                 reply = -1;
                                 if (addr >= 0 && value >= 9 && value <= 4104 && addr <= Integer.MAX_VALUE - value) {
                                    out.println("DUMP " + addr + " " + value);
                                    String hex = in.readLine();
                                    if (hex == null) {
                                       throw new EOFException("Program arguments transfer interrupted");
                                    }

                                    if (hex.length() == value * 2) {
                                       byte[] request = HexFormat.of().parseHex(hex);
                                       int at = BootDrive.word(request, 0);
                                       int length = BootDrive.word(request, 4);
                                       if (request[value - 1] == 0 && length >= 8 && length <= 1048576 && at >= 0 && at <= bus.blocks().length - length) {
                                          next.func_74768_a("SpawnOffset", at);
                                          next.func_74768_a("SpawnLength", length);
                                          next.func_74773_a("SpawnArgs", Arrays.copyOfRange(request, 8, value));
                                       }
                                    }
                                 }
                                 break label766;
                              }

                              if (dev == 14 && op == 3) {
                                 reply = programArgs.length;
                                 break label838;
                              }

                              if (dev == 14 && op == 4) {
                                 reply = 0;
                                 if (addr >= 0 && value == programArgs.length && value > 0 && addr <= Integer.MAX_VALUE - value) {
                                    out.println("DATA " + addr + " " + HexFormat.of().withUpperCase().formatHex(programArgs));
                                    if (!"OK".equals(in.readLine())) {
                                       throw new IOException("Invalid program arguments buffer");
                                    }

                                    reply = value;
                                 }
                                 break label838;
                              }

                              if (dev == 14 && op == 0) {
                                 byte[] storage = bus.blocks();
                                 reply = -1;
                                 if (value >= 8 && value <= 1048576 && addr >= 0 && addr <= storage.length - value) {
                                    next.func_74768_a("SpawnOffset", addr);
                                    next.func_74768_a("SpawnLength", value);
                                 }
                                 break label766;
                              }

                              if (dev == 14 && op == 1) {
                                 reply = -1;
                                 if (value > 0 && value <= 1048576 && addr >= 0 && addr <= Integer.MAX_VALUE - value) {
                                    byte[] encoded = new byte[value];
                                    boolean valid = true;
                                    int offset = 0;

                                    while (offset < value) {
                                       int count = Math.min(4096, value - offset);
                                       out.println("DUMP " + (addr + offset) + " " + count);
                                       String hexx = in.readLine();
                                       if (hexx == null) {
                                          throw new EOFException("Executable transfer interrupted");
                                       }

                                       if (hexx.length() != 2 * count) {
                                          valid = false;
                                          break;
                                       }

                                       byte[] part = HexFormat.of().parseHex(hexx);
                                       System.arraycopy(part, 0, encoded, offset, count);
                                       offset += count;
                                    }

                                    if (valid) {
                                       try {
                                          String source = new String(encoded, StandardCharsets.US_ASCII).replaceAll("[ \\t\\r\\n]", "");
                                          byte[] child = Base64.getDecoder().decode(source);
                                          if (child.length >= 8 && child[0] == 0 && child[1] == 97 && child[2] == 115 && child[3] == 109) {
                                             next.func_74773_a("SpawnImage", child);
                                          }
                                       } catch (IllegalArgumentException var42) {
                                       }
                                    }
                                 }
                                 break label766;
                              }

                              if ((dev != 12 || op != 5) && (dev != 8 || op != 37)) {
                                 if (dev == 12 && op == 6) {
                                    byte[] result = bus.peripheralResult();
                                    reply = 0;
                                    if (addr >= 0 && value == result.length && value > 0 && addr <= Integer.MAX_VALUE - value) {
                                       for (int offset = 0; offset < value; offset += 1024) {
                                          int end = Math.min(offset + 1024, value);
                                          out.println("DATA " + (addr + offset) + " " + HexFormat.of().withUpperCase().formatHex(result, offset, end));
                                          if (!"OK".equals(in.readLine())) {
                                             throw new IOException("Invalid peripheral reply buffer");
                                          }
                                       }

                                       reply = value;
                                    }
                                    break label838;
                                 }

                                 if (dev != 13 || op != 7 && op != 35 && op != 36) {
                                    if (dev == 9 && op == 19) {
                                       out.println("DUMP " + Integer.toUnsignedString(value) + " 1024");
                                       String hexxx = in.readLine();
                                       if (hexxx == null) {
                                          throw new EOFException("HDD transfer interrupted");
                                       }

                                       reply = hexxx.length() == 2048 ? bus.writeBlock(addr, HexFormat.of().parseHex(hexxx)) : 0;
                                       break label838;
                                    }

                                    if (dev == 9 && op == 28 && addr == -1) {
                                       reply = K9Package.length();
                                       break label838;
                                    }
                                    if (dev == 13 && op == 60) {
                                       byte[] atlas = TerminalGlyphs.desktopMasks(value);
                                       reply = 0;
                                       if (atlas != null && addr >= 0 && addr <= Integer.MAX_VALUE - value) {
                                          // Each reply is a bounded line on the guest worker's control stream.
                                          for (int off=0; off<value; off+=4096) {
                                             int end=Math.min(value,off+4096);
                                             out.println("DATA " + (addr+off) + " " + HexFormat.of().withUpperCase().formatHex(atlas,off,end));
                                             if (!"OK".equals(in.readLine())) throw new IOException("Invalid glyph buffer");
                                          }
                                          reply = value;
                                       }
                                       break label838;
                                    }
                                    boolean packageRead = dev == 9 && op == 28;
                                    if (packageRead || (dev == 9 || dev == 10 || dev == 11) && op == 15) {
                                       byte[] source = packageRead ? K9Package.data() : dev == 9 ? bus.blocks() : (dev == 11 ? optical.bytes : floppy);
                                       reply = 0;
                                       if (addr >= 0 && addr < source.length) {
                                          reply = Math.min(1024, source.length - addr);
                                          if (dev == 9 && !packageRead) {
                                             bus.diskAccess(addr, reply, false);
                                          }

                                          String encoded = HexFormat.of().withUpperCase().formatHex(source, addr, addr + reply);
                                          out.println("DATA " + Integer.toUnsignedString(value) + " " + encoded);
                                          String ack = in.readLine();
                                          if (!"OK".equals(ack)) {
                                             throw new IOException("Invalid guest buffer: " + ack);
                                          }
                                       }
                                       break label838;
                                    }
                                    break label731;
                                 }

                                 reply = 0;
                                 if (op == 7 ? !bus.gpu.accepts(value) : (op == 35 ? !bus.gpu.acceptsText(value) : !bus.acceptsTerminalArt(value))) {
                                    break label838;
                                 }

                                 out.println("DUMP " + Integer.toUnsignedString(addr) + " " + value);
                                 String hexxx = in.readLine();
                                 if (hexxx == null) {
                                    throw new EOFException("Pixel transfer interrupted");
                                 }

                                 if (!hexxx.equals("INVALID")) {
                                    if (hexxx.length() != 2 * value) {
                                       throw new IOException("Invalid pixel transfer size");
                                    }

                                    byte[] payload = HexFormat.of().parseHex(hexxx);
                                    reply = op == 7 ? bus.gpu.upload(payload) : (op == 35 ? bus.gpu.drawText(payload) : bus.attachTerminalArt(payload));
                                 }
                                 break label838;
                              }

                              int max = dev == 12 ? '耀' : 24000;
                              reply = 0;
                              if (addr >= 0 && value > 0 && value <= max && addr <= Integer.MAX_VALUE - value) {
                                 byte[] payload = new byte[value];
                                 boolean valid = true;

                                 for (int offsetx = 0; offsetx < value; offsetx += 4096) {
                                    int countx = Math.min(4096, value - offsetx);
                                    out.println("DUMP " + (addr + offsetx) + " " + countx);
                                    String hexxxx = in.readLine();
                                    if (hexxxx == null) {
                                       throw new EOFException("Bulk guest transfer interrupted");
                                    }

                                    if (hexxxx.length() != 2 * countx) {
                                       valid = false;
                                       break;
                                    }

                                    System.arraycopy(HexFormat.of().parseHex(hexxxx), 0, payload, offsetx, countx);
                                 }

                                 if (valid) {
                                    if (dev == 12) {
                                       if (bus.submitPeripheral(payload)) {
                                          reply = 1;
                                          break label766;
                                       }
                                    } else {
                                       reply = bus.drawTextCells(payload);
                                    }
                                 }
                              }
                              break label838;
                           }

                           reply = RayPool.timedRequest(bus, 0, dev, op, addr, value, this, clock, in, out, stopAt, remaining);
                           remaining = MixedRun.debit(remaining, this);
                        }

                        if ((dev != 12 || op != 2 || reply != 1) && (dev != 8 || op != 20)) {
                           label658:
                           if (dev != 8 || reply != 0 || op != 13 && (op != 9 && op != 17 || addr != 1)) {
                              if (dev == 8 && (op == 2 || op == 9 || op == 17) && reply == 0) {
                                 if (++emptyPolls >= 32) {
                                    next.func_74757_a("WaitingForKey", true);
                                    break label658;
                                 }
                              } else {
                                 emptyPolls = 0;
                              }

                              if (dev != 10 && dev != 11 || op != 6 || reply != 0) {
                                 break label860;
                              }
                           } else {
                              next.func_74757_a("WaitingForKey", true);
                           }
                        }
                     }
                  }
               }

               if (!next.func_74767_n("Halted")) {
                  out.println("SAVE");
                  in.readImage(in.readLine(), old, next);
               }

               if (next.func_74767_n("WaitingForKey")) clock.unusedFuel = Math.max(0L, remaining);
               next.func_74768_a("Tick", tick);
               next.func_74768_a("Reply", reply);
               bus.save(next);
               completed = next;
               return next;
            }

            slice++;
         }
      } finally {
         if (timeout != null) {
            timeout.cancel(false);
         }

         this.release(live, completed);
      }
   }

   private static final class Live {
      Path module;
      Path image;
      Path ram;
      Process child;
      CheckpointWire in;
      PrintWriter out;
      NBTTagCompound checkpoint;

      void start(byte[] program, NBTTagCompound old, IocClock clock, GuestRamPages.Owner owner) throws IOException {
         this.module = Files.createTempFile("ioc-boot", ".wasm");
         this.image = Files.createTempFile("ioc-cpu", ".vm");
         Files.write(this.module, program);
         ProcessBuilder launch = new ProcessBuilder(
            CaseWasm.assets().resolve("industrial-worker.exe").toString(), this.module.toString(), "0", this.image.toString()
         );
         clock.apply(launch);
         launch.environment().put("IOC_BATCH_CONSOLE", "1");
         launch.environment().put("IOC_CHECKPOINT_PIPE", "1");
         launch.environment().put("IOC_MEMORY_KIB", Integer.toString(clock.memoryKiB));
         launch.environment().put("IOC_CHECKPOINT_PAGES", "1");
         launch.environment().remove("IOC_RESTORE_RAM");
         if (old.func_74764_b("RamPages")) {
            this.ram = Files.createTempFile("ioc-ram", ".bin");

            try (OutputStream target = new BufferedOutputStream(Files.newOutputStream(this.ram))) {
               CheckpointWire.writeRam(old, target);
            }

            launch.environment().put("IOC_RESTORE_RAM", this.ram.toString());
         }

         if (old.func_74764_b("Image")) {
            Files.write(this.image, old.func_74770_j("Image"));
            launch.command().add(this.image.toString());
         }

         this.child = launch.redirectErrorStream(true).start();
         this.in = new CheckpointWire(this.child.getInputStream(), owner);
         this.out = new PrintWriter(this.child.getOutputStream(), true);
      }

      void close() {
         if (this.child != null) {
            this.child.destroyForcibly();
         }

         if (this.out != null) {
            this.out.close();
         }

         try {
            if (this.in != null) {
               this.in.close();
            }
         } catch (IOException var7) {
         }

         for (Path path : new Path[]{this.module, this.image, this.ram}) {
            if (path != null) {
               try {
                  Files.deleteIfExists(path);
               } catch (IOException var6) {
                  path.toFile().deleteOnExit();
               }
            }
         }
      }
   }
}
