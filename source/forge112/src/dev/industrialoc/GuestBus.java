package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.BitSet;

final class GuestBus {
   PixelGpu gpu;
   private int displayRoute;
   private int integratedCount;
   private boolean routed;
   private boolean pixelTerminal;
   private boolean redrawTerminal;
   private int pixelScale;
   private int cols = 80;
   private int rows = 25;
   private boolean dashboard;
   private byte[] cpuReport;
   private byte[] gpuReport;
   private byte[] displayReport;
   private byte[] terminalArt;
   private int terminalArtRow;
   private boolean terminalArtDirty;
   private static final int ART_ROWS = 18;
   private static final int ART_COLUMNS = 40;
   int diskCapacity = 16777216;
   int diskHead = -1;
   int mixedBytes;
   int sequentialWriteBytes;
   BootDrive.Model driveModel;
   int diskLanes = 1;
   boolean lastWrite;
   long diskCompletion;
   static final int[] BROWN_RATES = new int[]{512, 448, 100, 144, 352, 92, 400};
   static final int[] SSD_RATES = new int[]{2048, 1792, 1792, 1536, 1536, 1408, 1408};
   static final double[] REX_SCALE = new double[]{
      1.1290322580645162, 1.1357142857142857, 1.3865546218487395, 1.700404858299595, 1.187010078387458, 1.4766355140186915, 1.1407407407407408
   };
   private final BitSet changedCells = new BitSet(2000);
   final boolean hasDisk;
   private final byte[] hdd;
   private final int sockets;
   private final CharSequence input;
   private final StringBuilder terminal;
   private final ConsoleHistory history = new ConsoleHistory();
   private char[] cells;
   private int[] foreground;
   private int[] background;
   private int ink;
   private int paper;
   private int consumed;
   private int serialCaret;
   private int screenCaret;
   private int lastTyped;
   private int echoed;
   byte[] writes;
   private final NBTTagCompound pending = new NBTTagCompound();
   final byte[] floppy;
   private final boolean writable;
   final MediaView optical;
   private int status;
   private final byte[][] commands = new byte[2][];
   private final byte[][] results = new byte[2][];
   GameAudio audio;
   StripedDrive.ReadCache readCache;
   Magtech magtech;
   byte[] removableReply;
   StagedWrites stagedWrites;
   int opticalHead;
   long opticalDue;
   int osGeometry;
   boolean continuousInput;
   int osDepth;
   DriveSounds.Activity mechanics;

   private static byte[] reportBytes(String report) {
      return report.getBytes(StandardCharsets.US_ASCII);
   }

   boolean acceptsTerminalArt(int length) {
      return this.pixelTerminal && length > 32 && length <= 4096;
   }

   int attachTerminalArt(byte[] packet) {
      if (this.acceptsTerminalArt(packet.length) && (packet[0] & 127) < this.rows && (packet[1] & 255) == 18) {
         int columns = 0;
         int rows = 1;

         for (int i = 32; i < packet.length; i++) {
            int glyph = packet[i] & 255;
            if (glyph == 10) {
               columns = 0;
               if (++rows > 46) {
                  return 0;
               }
            } else if (glyph < 32 || glyph > 126 || ++columns > 80) {
               return 0;
            }
         }

         if (this.terminalArt != null) {
            this.invalidateArt(this.terminalArtRow);
         }

         this.terminalArt = packet;
         this.terminalArtRow = packet[0] & 127;
         this.terminalArtDirty = true;
         return 1;
      } else {
         return 0;
      }
   }

   private int artColumns() {
      return this.terminalArt != null && (this.terminalArt[0] & 128) != 0 ? 34 : 40;
   }

   private void invalidateArt(int row) {
      for (int y = Math.max(0, row); y < Math.min(this.rows, row + 18); y++) {
         this.changedCells.set(y * this.cols, y * this.cols + this.artColumns());
      }
   }

   private void moveArt(int dy) {
      if (this.terminalArt != null) {
         this.invalidateArt(this.terminalArtRow);
         this.terminalArtRow += dy;
         if (this.terminalArtRow + 18 <= 0 || this.terminalArtRow >= this.rows) {
            this.terminalArt = null;
         }

         this.terminalArtDirty = true;
      }
   }

   void diskAccess(int var1, int var2, boolean var3) {
      FastIo.disk(this, var1, var2, var3);
   }

   void attachGpu(NBTTagCompound old, IocClock clock) {
      this.mechanics = clock.mechanics;
      this.readCache = clock.readCache;
      this.magtech = clock.magtech;
      this.audio = clock.audio;
      FastIo.restore(this, old);
      this.diskLanes = clock.diskLanes;
      this.diskCapacity = clock.diskCapacity;
      this.driveModel = clock.driveModel;
      this.lastWrite = old.func_74767_n("DiskLastWrite");
      this.mixedBytes = old.func_74762_e("DiskMixedBytes");
      this.sequentialWriteBytes = old.func_74762_e("DiskWriteRun");
      this.diskHead = old.func_74764_b("DiskHead") ? old.func_74762_e("DiskHead") : -1;
      this.displayRoute = clock.displayRoute;
      this.integratedCount = clock.integratedCount;
      this.routed = clock.routed;
      int threads = clock.logicalThreads > 0 ? clock.logicalThreads : this.sockets;
      this.cpuReport = reportBytes(clock.cpuReport != null ? clock.cpuReport : "oASM CPU (" + threads + ") @ unknown");
      this.gpuReport = reportBytes(clock.gpuReport != null ? clock.gpuReport : (clock.videoBytes > 0 ? "oASM graphics" : "None"));
      this.displayReport = reportBytes(
         clock.displayReport != null
            ? clock.displayReport
            : (this.displayRoute == 1 ? "CPU integrated graphics" : (this.displayRoute == 2 ? "discrete GPU" : "None"))
      );
      this.gpu = new PixelGpu(
         old.func_74775_l("Graphics"),
         clock.videoBytes,
         clock.gpuPercent,
         clock.gpuMemoryPercent,
         clock.linkedCards,
         clock.linkLimit,
         clock.additionalGpuPercent,
         clock.graphicsBandwidth,
         clock.rasterSamples
      );
      this.osGeometry = Resolution.select(clock, old);
      this.osDepth = Resolution.format(clock, old);
      this.gpu.preferred = this.osGeometry;
      this.pixelScale = Math.max(-1, Math.min(4, Resolution.scale(clock, this.osGeometry)));
      if (this.pixelTerminal
         && (
            Resolution.previous(old.func_74762_e("TerminalScale"), old, this.osGeometry, this.osDepth) != this.pixelScale
               || old.func_74762_e("TerminalGlyphRevision") != 7
         )) {
         this.pixelTerminal = false;
         this.terminalMode(1);
      }

      ComputeBoard.attach(this.gpu, clock);
   }

   private int terminalMode(int enable) {
      if (enable == 0) {
         if (this.pixelTerminal && this.gpu != null) {
            this.gpu.request(6, 0, 0);
         }

         this.pixelTerminal = false;
         return 1;
      } else if (this.displayRoute != 0 && this.gpu != null && this.gpu.capacity != 0) {
         int w = Resolution.width(this.osGeometry);
         int h = Resolution.height(this.osGeometry);
         if (!this.pixelTerminal || this.gpu.width != w || this.gpu.height != h || this.gpu.format != this.osDepth) {
            if (ColorSurface.open(this.gpu, 1, w << 16 | h, this.osDepth) == 0) {
               return 0;
            }

            this.changedCells.set(0, this.cols * this.rows);
            this.redrawTerminal = true;
         }

         this.pixelTerminal = true;
         return 1;
      } else {
         return 0;
      }
   }

   private int dashboardMode(boolean enable) {
      if (this.dashboard == enable && this.pixelTerminal) {
         return this.cols << 16 | this.rows;
      } else {
         this.dashboard = enable;
         this.cols = 80;
         this.rows = 25;
         if (enable) {
            this.cols = 120;
            this.rows = 36;
         }

         this.terminalArt = null;
         this.cells = null;
         this.foreground = new int[0];
         this.background = new int[0];
         this.changedCells.clear();
         this.screenCaret = 0;
         this.pixelTerminal = false;
         return this.terminalMode(1) != 0 ? this.cols << 16 | this.rows : 0;
      }
   }

   private int cellWidth() {
      return Resolution.metric(
         this.dashboard ? (this.cols == 120 ? 10 : 16) : TerminalGlyphs.width(this.pixelScale), this.osGeometry, this.dashboard, this.cols, this.rows, 0
      );
   }

   private int cellHeight() {
      return Resolution.metric(
         this.dashboard ? (this.cols == 120 ? 20 : 28) : TerminalGlyphs.height(this.pixelScale), this.osGeometry, this.dashboard, this.cols, this.rows, 1
      );
   }

   private int terminalLeft() {
      return Resolution.metric(this.dashboard && this.cols == 120 ? 40 : 0, this.osGeometry, this.dashboard, this.cols, this.rows, 2);
   }

   private int terminalTop() {
      return Resolution.metric(this.dashboard ? (this.cols == 120 ? 0 : 10) : 4, this.osGeometry, this.dashboard, this.cols, this.rows, 3);
   }

   boolean submitPeripheral(byte[] data) throws IOException {
      if (this.peripheral(0, 0, data.length, 0) == 0) {
         return false;
      } else {
         this.commands[0] = data;
         return this.peripheral(0, 2, 0, 0) == 1;
      }
   }

   byte[] peripheralResult() {
      return this.results[0];
   }

   int drawTextCells(byte[] data) {
      if (data.length % 12 == 0 && data.length <= 24000) {
         ByteBuffer input = ByteBuffer.wrap(data);
         int oldInk = this.ink;
         int oldPaper = this.paper;

         while (input.hasRemaining()) {
            int cell = input.getShort() & '\uffff';
            int glyph = input.getShort() & '\uffff';
            this.ink = input.get() & 16777215;
            this.paper = input.get() & 16777215;
            this.text(5, cell, glyph);
         }

         this.ink = oldInk;
         this.paper = oldPaper;
         return 1;
      } else {
         return 0;
      }
   }

   private int peripheral(int core, int op, int at, int value) throws IOException {
      String pendingKey = "PeripheralCall" + core;
      switch (op) {
         case 0:
            if (!this.pending.func_74764_b(pendingKey) && at >= 1 && at <= 32768) {
               this.commands[core] = new byte[at];
               this.results[core] = new byte[0];
               return 1;
            }

            return 0;
         case 1:
            if (at >= 0 && at < this.commands[core].length && !this.pending.func_74764_b(pendingKey)) {
               for (int i = 0; i < 4 && at + i < this.commands[core].length; i++) {
                  this.commands[core][at + i] = (byte)(value >>> 8 * i);
               }

               return 1;
            } else {
               return 0;
            }
         case 2:
            if (this.commands[core].length != 0 && !this.pending.func_74764_b(pendingKey)) {
               this.pending.func_74773_a(pendingKey, this.commands[core]);
               this.commands[core] = new byte[0];
               return 1;
            }

            return 0;
         case 3:
            return this.results[core].length;
         case 4:
            int word = 0;
            if (at >= 0 && at < this.results[core].length) {
               for (int i = 0; i < 4 && at + i < this.results[core].length; i++) {
                  word |= (this.results[core][at + i] & 255) << 8 * i;
               }
            }

            return word;
         default:
            throw new IOException("Unknown peripheral register");
      }
   }

   GuestBus(NBTTagCompound old, byte[] hdd, int sockets, CharSequence input, byte[] floppy, boolean writable, MediaView optical) {
      for (int i = 0; i < 2; i++) {
         this.commands[i] = (byte[])old.func_74770_j("PeripheralBuffer" + i).clone();
         this.results[i] = old.func_74770_j("PeripheralResult" + i);
      }

      history.load(old);
      this.pixelTerminal = old.func_74767_n("PixelTerminal");
      this.dashboard = old.func_74767_n("DashboardText");
      if (this.dashboard && old.func_74762_e("TextColumns") == 120) {
         this.cols = 120;
         this.rows = 36;
      }

      if (old.func_74764_b("TerminalArt")) {
         this.terminalArt = old.func_74770_j("TerminalArt");
         this.terminalArtRow = old.func_74762_e("TerminalArtRow");
      }

      if (this.pixelTerminal && old.func_74762_e("TerminalGlyphRevision") != 7) {
         this.changedCells.set(0, this.cols * this.rows);
      }

      this.floppy = floppy;
      this.writable = writable;
      this.optical = optical;
      this.status = old.func_74762_e("MediaStatus");
      this.hasDisk = hdd != null;
      this.hdd = this.hasDisk ? hdd : new byte[0];
      this.sockets = sockets;
      this.input = input;
      if (old.func_74764_b("TextCells")) {
         this.cells = old.func_74779_i("TextCells").toCharArray();
      }

      this.foreground = (int[])old.func_74759_k("CellFG").clone();
      this.background = (int[])old.func_74759_k("CellBG").clone();
      this.ink = old.func_74764_b("Ink") ? old.func_74762_e("Ink") : 16777215;
      this.paper = old.func_74762_e("Paper");
      this.lastTyped = old.func_74762_e("SerialLastTyped");
      this.echoed = old.func_74762_e("SerialEchoed");
      this.serialCaret = old.func_74762_e("SerialCaret");
      this.screenCaret = old.func_74762_e("ScreenCaret");
      this.terminal = new StringBuilder(old.func_74779_i("Terminal"));
   }

   int request(int core, int dev, int op, int addr, int value) throws IOException {
      if (dev == 8 && op == 90) {
         return GameAudio.post(this, addr, value);
      } else if (dev == 8 && op == 18) {
         return this.terminalMode(addr);
      } else if (dev == 8 && op == 38) {
         return this.dashboardMode(addr != 0);
      } else if (dev == 8 && op >= 22 && op <= 24) {
         byte[] report = op == 22 ? this.cpuReport : (op == 23 ? this.gpuReport : this.displayReport);
         return report != null && addr >= 0 && addr < report.length ? report[addr] & 0xFF : 0;
      } else if (dev == 8 && op == 20) {
         return 1;
      } else {
         if (dev == 8 && op >= 64 && op <= 82) {
            dev = 13;
            op -= 64;
         }

         if (dev == 13) {
            if (op == 27) {
               return this.displayRoute;
            } else if (op == 28) {
               return this.integratedCount;
            } else if (op == 29) {
               return this.routed ? 1 : 0;
            } else {
               int r = this.gpu == null ? 0 : this.gpu.request(op, addr, value);
               if (r != 0 && (op == 1 || op == 6)) {
                  this.pixelTerminal = false;
               }

               return r;
            }
         } else if (dev == 12) {
            return this.peripheral(core, op, addr, value);
         } else {
            int reply = 0;
            if ((dev != 11 || op != 8 && op != 9) && (dev != 10 || op != 8)) {
               if (dev == 11 && op == 10) {
                  return this.optical.query(op);
               } else {
                  if (dev == 10 && op == 3) {
                     reply = this.writable ? 1 : 0;
                  } else if ((dev == 10 || dev == 11) && op == 6) {
                     reply = this.status;
                  } else if ((dev != 10 || op != 4) && (dev != 11 || op != 4 && op != 5)) {
                     if (dev == 11 && op == 18) {
                        reply = this.optical.bytes.length;
                     } else if (dev == 11 && op >= 0 && op <= 3) {
                        reply = this.optical.query(op);
                     } else if (dev == 10 && op == 0) {
                        byte[] var22 = this.floppy;
                        DriveSounds.readFloppy(this, op, addr);
                        reply = var22.length;
                     } else if (dev == 10 && op == 1) {
                        byte[] var21 = this.floppy;
                        DriveSounds.readFloppy(this, op, addr);
                        reply = Arrays.hashCode(var21);
                     } else if (dev == 10 && op == 2) {
                        int var20;
                        label452: {
                           byte[] var10001 = this.floppy;
                           DriveSounds.readFloppy(this, op, addr);
                           if (value == Arrays.hashCode(var10001)) {
                              byte[] var19 = this.floppy;
                              DriveSounds.readFloppy(this, op, addr);
                              if (var19.length > 0) {
                                 byte[] var10002 = this.floppy;
                                 DriveSounds.readFloppy(this, op, addr);
                                 var20 = this.installBytes(addr, var10002);
                                 DriveSounds.copied(var20, this);
                                 break label452;
                              }
                           }

                           var20 = 0;
                        }

                        reply = var20;
                     } else if ((dev == 10 || dev == 11) && op == 7) {
                        byte[] var10000;
                        if (dev == 10) {
                           var10000 = this.floppy;
                           DriveSounds.readFloppy(this, op, addr);
                        } else {
                           var10000 = this.optical.bytes;
                        }

                        byte[] src = var10000;

                        for (int i = 0; i < 4 && addr >= 0 && addr <= src.length - 1 - i; i++) {
                           reply |= (src[addr + i] & 255) << 8 * i;
                        }
                     } else {
                        if (dev == 11 && op == 11) {
                           if (this.hasDisk
                              && this.optical.present
                              && addr >= 0
                              && value >= 0
                              && addr <= this.optical.bytes.length - 2048
                              && value <= this.diskCapacity - 2048) {
                              if (this.writes == null || this.writes.length < value + 2048) {
                                 this.writes = Arrays.copyOf(this.blocks(), Math.max(this.blocks().length, value + 2048));
                              }

                              System.arraycopy(this.optical.bytes, addr, this.writes, value, 2048);
                              return 1;
                           }

                           return 0;
                        }

                        if (dev == 8 && op == 0) {
                           reply = this.sockets;
                        } else if (dev == 8 && op == 3) {
                           reply = 0;
                        } else if (dev == 8 && op == 4) {
                           reply = core;
                        } else if (dev == 8 && op >= 5 && op <= 8) {
                           reply = this.text(op, addr, value);
                        } else if (dev == 8 && op == 10) {
                           int lineStart = this.terminal.lastIndexOf("\n") + 1;
                           this.terminal.setLength(this.terminal.length() - Math.min(Math.max(0, addr), this.terminal.length() - lineStart));
                        } else if (dev == 8 && op == 11) {
                           this.serialCaret = Math.max(0, Math.min(1025, addr));
                        } else if (dev == 8 && op == 12) {
                           this.screenCaret = addr >= 0 && addr < this.cols * this.rows ? addr + 1 : 0;
                        } else if (dev == 8 && op == 14) {
                           this.ink = addr & 16777215;
                           this.paper = value & 16777215;
                        } else {
                           if (dev == 8 && (op == 15 || op == 16)) {
                              int[] colors = op == 15 ? this.foreground : this.background;
                              return addr >= 0 && addr < colors.length ? colors[addr] : (op == 15 ? 16777215 : 0);
                           }

                           if (dev == 8 && op == 1) {
                              if (addr == 12) {
                                 this.terminal.setLength(0);
                                 this.serialCaret = 0;
                                 this.echoed = 0;
                                 this.lastTyped = 0;
                                 return 0;
                              }

                              if (addr == 10 || addr >= 32 && addr < 127) {
                                 this.echoed = addr >= 32 && addr == this.lastTyped ? Math.min(1024, this.echoed + 1) : 0;
                                 this.lastTyped = 0;
                                 this.terminal.append((char)addr);
                              }

                              if (this.terminal.length() > 1024) {
                                 this.terminal.delete(0, this.terminal.length() - 1024);
                              }
                           } else if (dev != 8 || op != 2 && op != 9 && op != 13 && op != 17) {
                              if (dev == 9 && op == 18) {
                                 reply = this.blocks().length;
                              } else if (dev == 9 && op == 0) {
                                 reply = this.hasDisk ? this.diskCapacity : 0;
                              } else {
                                 if (dev != 9 || op != 1 && op != 2 || addr < 0 || (addr & 3) != 0 || addr > this.diskCapacity - 4) {
                                    throw new IOException("Unsupported guest device operation");
                                 }

                                 this.diskAccess(addr, 4, op == 2);
                                 if (op == 1) {
                                    byte[] b = this.writes == null ? this.hdd : this.writes;
                                    reply = addr + 4 <= b.length ? BootDrive.word(b, addr) : 0;
                                 } else {
                                    if (!this.hasDisk) {
                                       return 0;
                                    }

                                    if (this.writes == null) {
                                       this.writes = Arrays.copyOf(this.hdd, Math.max(this.hdd.length, addr + 4));
                                    } else if (this.writes.length < addr + 4) {
                                       this.writes = Arrays.copyOf(this.writes, addr + 4);
                                    }

                                    for (int j = 0; j < 4; j++) {
                                       this.writes[addr + j] = (byte)(value >>> j * 8);
                                    }
                                 }
                              }
                           } else {
                              if (op != 17 && this.input instanceof KeyboardInput) {
                                 while (
                                    this.consumed < this.input.length()
                                       && this.input.charAt(this.consumed) == 0
                                       && ((KeyboardInput)this.input).event(this.consumed) != 0
                                 ) {
                                    if(op==9 && pixelTerminal && !dashboard) history.input(((KeyboardInput)input).event(consumed));
                                    this.consumed++;
                                 }
                                 if(op==9 && consumed<input.length()) history.bottom();
                              }

                              if ((op == 9 || op == 17) && this.input instanceof KeyboardInput) {
                                 int run = ((KeyboardInput)this.input).pasteLength(this.consumed);
                                 if (run > 0) {
                                    return 65536 + run;
                                 }

                                 if (op == 17 && this.consumed < this.input.length()) {
                                    int event = ((KeyboardInput)this.input).event(this.consumed);
                                    if (event != 0) {
                                       this.consumed++;
                                       return event;
                                    }
                                 }
                              }

                              if (this.consumed < this.input.length()) {
                                 reply = this.input.charAt(this.consumed++);
                                 this.lastTyped = reply;
                                 if (op != 13 && reply == 8 && this.echoed > 0 && this.terminal.length() > 0) {
                                    this.terminal.setLength(this.terminal.length() - 1);
                                    this.echoed--;
                                 }

                                 if (reply == 10) {
                                    this.echoed = 0;
                                 }
                              }
                           }
                        }
                     }
                  } else {
                     boolean clear = dev == 11 && op == 5;
                     int max = dev == 10 ? 2097152 : this.optical.query(3);
                     if (!this.pending.func_74764_b("MediaCommand")
                        && (dev == 10 ? this.writable : this.optical.present)
                        && (clear || addr >= 0 && value > 0 && value <= max && addr <= this.blocks().length - value)) {
                        this.pending.func_74768_a("MediaCommand", dev == 10 ? 1 : (clear ? 3 : 2));
                        if (!clear) {
                           this.pending.func_74773_a("MediaData", Arrays.copyOfRange(this.blocks(), addr, addr + value));
                        }

                        this.status = 0;
                        reply = 1;
                     } else {
                        reply = 0;
                     }
                  }

                  return reply;
               }
            } else if (!this.pending.func_74764_b("MediaCommand") && (dev != 11 || this.optical.drive)) {
               this.pending.func_74768_a("MediaCommand", dev == 10 ? 6 : (op == 8 ? 4 : 5));
               this.status = 0;
               return 1;
            } else {
               return 0;
            }
         }
      }
   }

   byte[] blocks() {
      return this.writes == null ? this.hdd : this.writes;
   }

   int writeBlock(int at, byte[] data) {
      if (this.hasDisk && at >= 0 && data.length == 1024 && at <= this.diskCapacity - data.length) {
         this.diskAccess(at, data.length, true);
         if (this.writes == null || at + data.length > this.writes.length) {
            this.writes = Arrays.copyOf(this.blocks(), Math.max(this.blocks().length, at + data.length));
         }

         System.arraycopy(data, 0, this.writes, at, data.length);
         return data.length;
      } else {
         return 0;
      }
   }

   int installBytes(int at, byte[] data) {
      if (at >= 0 && (at & 3) == 0 && at <= this.diskCapacity - data.length - 4) {
         this.writes = Arrays.copyOf(this.blocks(), Math.max(this.blocks().length, at + data.length + 4));
         System.arraycopy(data, 0, this.writes, at, data.length);
         Arrays.fill(this.writes, at + data.length, at + data.length + 4, (byte)0);
         return 1;
      } else {
         return 0;
      }
   }

   private int text(int op, int addr, int value) {
      if (this.cells == null || this.cells.length != this.cols * this.rows) {
         this.cells = new char[this.cols * this.rows];
         Arrays.fill(this.cells, ' ');
      }

      if (this.foreground.length != this.cells.length || this.background.length != this.cells.length) {
         this.foreground = new int[this.cells.length];
         Arrays.fill(this.foreground, 16777215);
         this.background = new int[this.cells.length];
      }

      char ch = value >= 32 && value <= 65535 ? (char)value : 63;
      if (op != 5 && op != 8) {
         int x = addr & 0xFF;
         int y = addr >>> 8 & 0xFF;
         int w = Math.min(addr >>> 16 & 0xFF, this.cols - x);
         int h = Math.min(addr >>> 24, this.rows - y);
         int dx = (byte)value;
         int dy = (byte)(value >>> 8);
         if(op==6 && x==0 && y==0 && w==cols && h==rows) history.clear();
         if (op == 7 && x == 0 && y == 1 && w == this.cols && h == this.rows - 1 && dx == 0 && dy == -1) {
            if (pixelTerminal && !dashboard && cols==80) history.append(cells,foreground,background);
            this.moveArt(-1);
         } else if (op == 6 && x == 0 && y == 0 && w == this.cols && h == this.rows && this.terminalArt != null) {
            this.invalidateArt(this.terminalArtRow);
            this.terminalArt = null;
         }

         if (op == 7) {
            int left = Math.max(x, -dx);
            int right = Math.min(x + w, this.cols - dx);
            int top = Math.max(y, -dy);
            int bottom = Math.min(y + h, this.rows - dy);
            if (left >= right || top >= bottom || dx == 0 && dy == 0) {
               return 1;
            }

            int length = right - left;

            for (int i = 0; i < bottom - top; i++) {
               int row = dy > 0 ? bottom - 1 - i : top + i;
               int src = row * this.cols + left;
               int dst = src + dy * this.cols + dx;
               if (this.pixelTerminal) {
                  for (int j = 0; j < length; j++) {
                     if (this.cells[src + j] != this.cells[dst + j]
                        || this.foreground[src + j] != this.foreground[dst + j]
                        || this.background[src + j] != this.background[dst + j]) {
                        this.changedCells.set(dst + j);
                     }
                  }
               }

               System.arraycopy(this.cells, src, this.cells, dst, length);
               System.arraycopy(this.foreground, src, this.foreground, dst, length);
               System.arraycopy(this.background, src, this.background, dst, length);
            }
         } else if (w > 0) {
            for (int row = y; row < y + h; row++) {
               int start = row * this.cols + x;
               int end = start + w;
               if (this.pixelTerminal) {
                  for (int i = start; i < end; i++) {
                     if (this.cells[i] != ch || this.foreground[i] != this.ink || this.background[i] != this.paper) {
                        this.changedCells.set(i);
                     }
                  }
               }

               Arrays.fill(this.cells, start, end, ch);
               Arrays.fill(this.foreground, start, end, this.ink);
               Arrays.fill(this.background, start, end, this.paper);
            }
         }
      } else {
         if (addr < 0 || addr >= this.cells.length) {
            return 0;
         }

         if (op == 8) {
            return this.cells[addr];
         }

         if (this.pixelTerminal && (this.cells[addr] != ch || this.foreground[addr] != this.ink || this.background[addr] != this.paper)) {
            this.changedCells.set(addr);
         }

         this.cells[addr] = ch;
         this.foreground[addr] = this.ink;
         this.background[addr] = this.paper;
      }

      return 1;
   }

   void save(NBTTagCompound next) {
      history.save(next);
      int back=pixelTerminal && !dashboard && cols==80 && cells!=null && cells.length==cols*rows ? history.offset():0;
      char[] shown=cells;
      int[] fg=foreground,bg=background;
      if(back>0) {
         shown=cells.clone();fg=foreground.clone();bg=background.clone();
         history.project(shown,fg,bg);
      }
      if(history.changed())changedCells.set(0,cols*rows);
      FastIo.save(this, next);
      next.func_74768_a("DiskHead", this.diskHead);
      next.func_74757_a("DiskLastWrite", this.lastWrite);
      next.func_74768_a("DiskMixedBytes", this.mixedBytes);
      next.func_74768_a("DiskWriteRun", this.sequentialWriteBytes);
      if (this.dashboard) {
         next.func_74757_a("DashboardText", true);
      }

      next.func_74768_a("TextColumns", this.cols);
      if (this.pixelTerminal && this.gpu != null && this.gpu.format == this.osDepth) {
         boolean drew = this.redrawTerminal;
         next.func_74768_a("TerminalScale", this.pixelScale);
         if (!this.dashboard && this.cells != null && this.foreground.length == this.cells.length && this.background.length == this.cells.length) {
            for (int i = this.changedCells.nextSetBit(0); i >= 0 && i < this.cells.length; i = this.changedCells.nextSetBit(i + 1)) {
               ColorSurface.cell(
                  this.gpu, i, shown[i], fg[i], bg[i], this.cols, this.cellWidth(), this.cellHeight(), this.terminalTop()
               );
               drew = true;
            }
         }

         if (this.terminalArt != null && (drew || this.terminalArtDirty)) {
            ColorSurface.art(this.gpu, this.terminalArt, this.terminalArtRow+back, 18, this.artColumns(), this.pixelScale);
            drew = true;
         }

         if (drew) {
            this.gpu.request(5, 0, 0);
         }

         next.func_74757_a("PixelTerminal", true);
         next.func_74768_a("TerminalGlyphRevision", 7);
      }

      if (this.gpu != null && this.gpu.sequence != 0) {
         NBTTagCompound graphics = this.gpu.save();
         if (this.pixelTerminal && this.terminalArt == null && !this.gpu.mixedGraphics && this.cells != null && this.cells.length == this.cols * this.rows) {
            NBTTagCompound text = new NBTTagCompound();
            text.func_74768_a("Scale", this.pixelScale);
            if (this.dashboard) {
               text.func_74757_a("NativeDashboard", true);
            }

            text.func_74768_a("Cols", this.cols);
            text.func_74768_a("Rows", this.rows);
            text.func_74768_a("CellW", this.cellWidth());
            text.func_74768_a("CellH", this.cellHeight());
            text.func_74768_a("Top", this.terminalTop());
            text.func_74768_a("Left", this.terminalLeft());
            text.func_74778_a("Cells", new String(shown));
            text.func_74783_a("FG", ColorSurface.colors(fg, this.osDepth));
            text.func_74783_a("BG", ColorSurface.colors(bg, this.osDepth));
            graphics.func_74782_a("GuiText", text);
         }

         if (this.routed) {
            graphics.func_74768_a("OutputRoute", this.displayRoute);
         }

         next.func_74782_a("Graphics", graphics);
      }

      if (this.terminalArt != null) {
         next.func_74773_a("TerminalArt", this.terminalArt);
         next.func_74768_a("TerminalArtRow", this.terminalArtRow);
      }

      next.func_74768_a("SerialCaret", this.serialCaret);
      next.func_74768_a("ScreenCaret", this.screenCaret);
      next.func_74768_a("SerialLastTyped", this.lastTyped);
      next.func_74768_a("SerialEchoed", this.echoed);

      for (int i = 0; i < 2; i++) {
         if (this.commands[i].length > 0) {
            next.func_74773_a("PeripheralBuffer" + i, this.commands[i]);
         }

         if (this.results[i].length > 0) {
            next.func_74773_a("PeripheralResult" + i, this.results[i]);
         }
      }

      next.func_179237_a(this.pending);
      next.func_74768_a("MediaStatus", this.status);
      next.func_74768_a("Ink", this.ink);
      next.func_74768_a("Paper", this.paper);
      if (this.foreground.length > 0) {
         next.func_74783_a("CellFG", this.foreground);
         next.func_74783_a("CellBG", this.background);
      }

      if (this.cells != null) {
         next.func_74778_a("TextCells", new String(this.cells));
      }

      next.func_74768_a("Consumed", this.consumed);
      next.func_74778_a("Terminal", this.terminal.toString());
      if (this.writes != null) {
         next.func_74773_a("Writes", this.writes);
      }
   }
}
