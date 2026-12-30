package dev.industrialoc;

import net.minecraft.util.math.BlockPos;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemRecord;
import net.minecraft.world.World;
import net.minecraft.tileentity.TileEntity;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.ref.SoftReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.WeakHashMap;
import li.cil.oc.api.fs.FileSystem;
import li.cil.oc.api.fs.Handle;
import li.cil.oc.api.fs.Mode;
import li.cil.oc.api.network.Node;

import scala.Option;

final class Removable {
   static final int RENAME = 12;
   static final int LIST = 1;
   static final int READ = 2;
   static final int WRITE = 3;
   static final int REMOVE = 4;
   static final int DIR = 5;
   static final int CHUNK = 16384;
   static final int GAME_BAYS = 6;
   static final int GAME_INDEX = 7;
   static final int GAME_READ = 8;
   static final int GAME_WRITE = 9;
   static final int SPACE = 10;
   static final byte[] EMPTY = new byte[0];
   private static final WeakHashMap<TileEntity, SoftReference<Removable.Cached>> cache = new WeakHashMap<>();

   static int fixed(CaseWasm var0) {
      int var1 = 1;
      if (var0.hardware instanceof RackBlade var2) {
         int var6 = NetBoot.selected(var2) ? -1 : var2.boot;

         for (int var4 = 0; var4 < var2.slots(19); var4++) {
            if (var4 != var6) {
               ItemStack var5 = var2.logicalDrive(var4);
               if (!var5.func_190926_b() && var5.func_77973_b() instanceof BootDrive && !StripedDrive.cacheDisk(var5)) {
                  var1++;
               }
            }
         }
      }

      return var1;
   }

   static List<Removable.Bay> bays(CaseWasm var0) {
      ArrayList var1 = new ArrayList();
      World var2;
      List<BlockPos> var3;
      if (var0.hardware instanceof RackBlade var5) {
         var2 = var5.rack.func_145831_w();
         var3 = FireWire.devices(var5);
      } else {
         if (!(var0.hardware instanceof TileEntity var4)) {
            return var1;
         }

         var2 = var4.func_145831_w();
         var3 = FireWire.devices(var2, var4.func_174877_v());
      }

      for (BlockPos var10 : var3) {
         if (var2.func_175667_e(var10)) {
            TileEntity var7 = var2.func_175625_s(var10);
            if (var7 instanceof RecordDeck.Port) {
               var1.add(new Removable.Bay(var7, -1));
            }

            if (IndustrialOC.HAS_OC) {
               Removable.Floppies.add(var1, var7);
            }
         }
      }

      return var1;
   }

   static void commit(CaseWasm var0, NBTTagCompound var1) {
      byte[] var2 = var1.func_74770_j("RmOp");
      var1.func_82580_o("RmOp");
      var1.func_82580_o("RmReply");

      try {
         Removable.Request var3 = Removable.Request.parse(var2);
         if (var0.suspendedShell != null && !var0.desktop() && var3.op!=RecordTracks.TRACK && (var3.op < 6 || var3.op > 9)) {
            throw new Removable.Error(-4);
         }

         byte[] var4 = var3.op==RecordTracks.TRACK ? RecordTracks.request(var0,var3) : var3.op == 10 ? space(var0, var3) : run(var3, fixed(var0), bays(var0));
         if (var3.op == 0 && var3.offset == 1) {
            StringBuilder var5 = new StringBuilder();
            describe(var5, 1, var0.bootMedium);
            int var6 = 1;
            if (var0.hardware instanceof RackBlade var7) {
               for (int var12 = 1; var12 <= var7.slots(19); var12++) {
                  ItemStack var9 = AppDrive.resolve(var0, var12);
                  if (!var9.func_190926_b()) {
                     describe(var5, ++var6, var9);
                  }
               }
            }

            var4 = var5.append(new String(var4, StandardCharsets.UTF_8)).toString().getBytes(StandardCharsets.UTF_8);
         }

         if (var4.length > 16384) {
            throw new Removable.Error(-4);
         }

         if (var4.length > 0) {
            var1.func_74773_a("RmReply", var4);
         }

         var1.func_74768_a("Reply", var4.length);
      } catch (Removable.Error var10) {
         var1.func_74768_a("Reply", var10.code);
      } catch (RuntimeException | IOException var11) {
         var1.func_74768_a("Reply", -4);
      }
   }

   private static String amount(long var0, boolean var2) {
      if (var2) {
         return Long.toString(var0);
      } else {
         return var0 < 1024L
            ? var0 + " B"
            : String.format(Locale.ROOT, "%.2f %s", var0 / (var0 < 1048576L ? 1024.0 : 1048576.0), var0 < 1048576L ? "KiB" : "MiB");
      }
   }

   static String usage(int var0, String var1, long var2, long var4, boolean var6) {
      return var2 >= 0L && var4 >= 0L && var4 <= var2
         ? String.format(
            Locale.ROOT,
            "/%-4s %11s %11s %11s %3d%%  %s\n",
            var0 + "/",
            amount(var2, var6),
            amount(var4, var6),
            amount(var2 - var4, var6),
            var2 == 0L ? 0L : var4 * 100L / var2,
            var1
         )
         : "/" + var0 + "/  " + var1 + "  unavailable\n";
   }

   static String discSpace(int var0, MDisc var1, boolean var2, boolean var3) {
      String var4 = var1.capacity == 716800 ? "CD-RW" : (var1.capacity == 25000000 ? "BD" : "M-Disc");
      return usage(var0, var4 + (var2 ? " read/write" : " read-only"), var1.capacity, var1.recorded, var3);
   }

   private static void diskSpace(StringBuilder var0, int var1, ItemStack var2, Removable.Request var3) {
      if (var3.id == 0 || var3.id == var1) {
         StripedDrive var4 = StripedDrive.get(var2);
         String var5 = (var1 == 1 ? "Boot " : "") + (NetBoot.soundDisk(var2) != var2 ? "QSFP " : "") + (var4 == null ? "Disk" : "RAID");
         var0.append(usage(var1, var5, BootDrive.capacity(var2), var4 == null ? BootDrive.blocks(var2).length : var4.usedBytes(), var3.offset != 0));
      }
   }

   static byte[] space(CaseWasm var0, Removable.Request var1) throws IOException {
      StringBuilder var2 = new StringBuilder();
      int var3 = 1;
      diskSpace(var2, var3, var0.bootMedium, var1);
      if (var0.hardware instanceof RackBlade var4) {
         for (int var12 = 1; var12 <= var4.slots(19); var12++) {
            ItemStack var6 = AppDrive.resolve(var0, var12);
            if (!var6.func_190926_b()) {
               diskSpace(var2, ++var3, var6, var1);
            }
         }
      }

      if (var1.id == 0 || var1.id > var3) {
         for (Removable.Bay var13 : bays(var0)) {
            if (++var3 > 96) {
               break;
            }

            if (var1.id == 0 || var1.id == var3) {
               try {
                  if (var13.format >= 0) {
                     var2.append(Removable.Floppies.space(var13, var3, var1.offset));
                  } else {
                     RecordDeck.Port var14 = (RecordDeck.Port)var13.tile;
                     ItemStack var7 = var14.medium();
                     if (var14.doorOpen() || var7.func_190926_b()) {
                        var2.append("/" + var3 + "/  Optical  empty\n");
                     } else if (var7.func_77973_b() instanceof ItemRecord) {
                        var2.append("/" + var3 + "/  Audio record\n");
                     } else {
                        MDisc var8 = MDisc.inspect(var7);
                        boolean var9 = MDisc.blankType(var7) && (!MDisc.readable(var7) || var7.func_77978_p().func_74767_n("OasmDataDisc"));
                        var2.append(discSpace(var3, var8, var9, var1.offset != 0));
                     }
                  }
               } catch (RuntimeException | IOException var10) {
                  var2.append("/" + var3 + "/  Media unavailable\n");
               }
            }
         }
      }

      if (var2.isEmpty()) {
         throw new Removable.Error(-1);
      } else {
         return var2.toString().getBytes(StandardCharsets.UTF_8);
      }
   }

   static void describe(StringBuilder var0, int var1, ItemStack var2) {
      var0.append('/').append(var1).append("/  ");
      if (var1 == 1) {
         var0.append("Boot  ");
      }

      ItemStack var3 = NetBoot.soundDisk(var2);
      if (var3 != var2) {
         var0.append("QSFP  ");
      }

      if (StripedDrive.get(var3) != null) {
         var0.append("RAID  ");
      }

      if (var3.func_77973_b() instanceof BootDrive var4) {
         var0.append(switch (var4.driveModel) {
            case SSD -> "SSD";
            case BROWN -> "Brown HDD";
            case VELOCIREX -> "VelociRex HDD";
            case X30K -> "Magtech X30K SSHD";
         });
      } else {
         var0.append("Disk");
      }

      var0.append("  ").append(BootDrive.capacity(var2) >>> 20).append(" MiB\n");
   }

   static byte[] run(Removable.Request var0, int var1, List<Removable.Bay> var2) throws IOException {
      if (var0.op == 6) {
         ByteArrayOutputStream var9 = new ByteArrayOutputStream();

         for (Removable.Bay var12 : var2) {
            if (++var1 > 96) {
               break;
            }

            if (var12.format >= 0) {
               Removable.Floppies.gameBay(var9, var1, var12);
            } else {
               opticalBay(var9, var1, var12.tile);
            }
         }

         return var9.toByteArray();
      } else if (var0.op != 0) {
         int var8 = var0.id - var1 - 1;
         if (var8 >= 0 && var8 < var2.size()) {
            Removable.Bay var10 = (Removable.Bay)var2.get(var8);
            if (var10.format >= 0) {
               return Removable.Floppies.access(var10, var0);
            } else if (var0.op >= GAME_INDEX && var0.op <= GAME_WRITE) {
               return opticalGame((RecordDeck.Port)var10.tile, var0, var10.tile);
            } else {
               return optical((RecordDeck.Port)var10.tile, var0, var10.tile);
            }
         } else {
            throw new Removable.Error(-1);
         }
      } else {
         StringBuilder var3 = new StringBuilder();

         for (Removable.Bay var5 : var2) {
            if (++var1 > 96) {
               break;
            }

            var3.append('/').append(var1).append("/  ");
            if (var5.format < 0) {
               RecordDeck.Port var6 = (RecordDeck.Port)var5.tile;
               ItemStack var7 = var6.medium();
               var3.append("Optical  ");
               if (!var6.doorOpen() && !var7.func_190926_b()) {
                  if (var7.func_77973_b() instanceof ItemRecord) {
                     var3.append("Music disc  ").append(RecordTracks.name(RecordDeck.record(var7))).append("  read-only");
                  } else if (var7.func_77973_b() == IndustrialOC.RW_DISC) {
                     var3.append("CD-RW 700 KiB  ")
                        .append(!MDisc.readable(var7) ? "blank" : (var7.func_77978_p().func_74767_n("OasmDataDisc") ? "read/write" : "recorded ISO"));
                  } else {
                     var3.append(
                        MDisc.blankType(var7) && !MDisc.readable(var7)
                           ? "blank"
                           : (var7.func_77942_o() && var7.func_77978_p().func_74767_n("OasmDataDisc") ? "data" : "read-only")
                     );
                  }
               } else {
                  var3.append("empty");
               }
            } else {
               Removable.Floppies.describe(var3, var5);
            }

            var3.append('\n');
         }

         return var3.toString().getBytes(StandardCharsets.UTF_8);
      }
   }

   // The game descriptor is 39 bytes: Cerberus volume, format, mode, UUID.
   private static void gameBay(ByteArrayOutputStream out, int id, int format, int mode, UUID identity) {
      out.write(id);
      out.write(format);
      out.write(mode);
      out.writeBytes(identity.toString().getBytes(StandardCharsets.US_ASCII));
   }

   private static final String DISC_ID = "OasmSaveDiscId";

   private static boolean saveDisc(RecordDeck.Port port, ItemStack disc) {
      return !port.doorOpen() && disc.func_190916_E() == 1 && MDisc.blankType(disc)
         && (!MDisc.readable(disc) || disc.func_77978_p().func_74767_n("OasmDataDisc"));
   }

   private static void opticalBay(ByteArrayOutputStream out, int id, TileEntity tile) {
      RecordDeck.Port port = (RecordDeck.Port)tile;
      ItemStack disc = port.medium();
      if (!saveDisc(port, disc)) return;
      if(!disc.func_77942_o())disc.func_77982_d(new NBTTagCompound());
      NBTTagCompound tag = disc.func_77978_p();
      // The recording name changes on each edit. Bind requests to the physical disc.
      if (!tag.func_186855_b(DISC_ID)) {
         tag.func_186854_a(DISC_ID, UUID.randomUUID());
         tile.func_70296_d();
      }
      int format = disc.func_77973_b() == IndustrialOC.RW_DISC ? 3 : disc.func_77973_b() == IndustrialOC.BLANK_DISC ? 4 : 5;
      gameBay(out, id, format, 2, tag.func_186857_a(DISC_ID));
   }

   private static Request gameRequest(Request request, UUID id) throws Error {
      String prefix = id + "/";
      if (!request.path.startsWith(prefix)) throw new Error(-5);
      String name = request.path.substring(prefix.length());
      if (request.op == GAME_INDEX) {
         if (request.offset != 0 || !(name.equals("doom") || name.equals("quake"))) throw new Error(-4);
      } else {
         if (!name.matches("doomsav[0-5][.]dsg|quake([0-9]|1[0-9]|20)[.]sav")) throw new Error(-4);
         if (request.op == GAME_WRITE && (request.offset != 0 || request.bytes.length < 64)) throw new Error(-4);
      }
      return new Request(request.op, request.id, request.offset, name, request.bytes);
   }

   @FunctionalInterface
   private interface SlotReader {
      void read(String name, byte[] headers, int offset) throws IOException;
   }

   static byte[] gameIndex(String game, SlotReader reader) throws IOException {
      boolean doom = game.equals("doom");
      byte[] headers = new byte[(doom ? 6 : 21) * 64];
      for (int slot = 0; slot < headers.length / 64; slot++) {
         reader.read(doom ? "doomsav" + slot + ".dsg" : "quake" + slot + ".sav", headers, slot * 64);
      }
      return headers;
   }

   static byte[] opticalIndex(DiscFiles files, String game) throws IOException {
      return gameIndex(game, (name, headers, at) -> {
         DiscFiles.Entry entry = files.find(name);
         if (entry != null && !entry.dir()) {
            System.arraycopy(files.data, entry.start(), headers, at, Math.min(64, entry.size()));
         }
      });
   }

   private static byte[] opticalGame(RecordDeck.Port port, Request request, TileEntity tile) throws IOException {
      ItemStack disc = port.medium();
      if (!saveDisc(port, disc) || !disc.func_77942_o() || !disc.func_77978_p().func_186855_b(DISC_ID)) throw new Error(-5);
      Request slot = gameRequest(request, disc.func_77978_p().func_186857_a(DISC_ID));
      int op = slot.op == GAME_WRITE ? WRITE : slot.op == GAME_READ ? READ : GAME_INDEX;
      return optical(port, new Request(op, slot.id, slot.offset, slot.path, slot.bytes), tile);
   }

   static DiscFiles dataDisc(TileEntity tile,ItemStack medium) throws IOException {
      String id=MDisc.readable(medium)?IndustrialOC.media(medium):"";
      var ref=cache.get(tile);
      var entry=ref==null?null:ref.get();
      if(entry!=null&&entry.id.equals(id))return entry.files;
      DiscFiles files=new DiscFiles(id.isEmpty()?EMPTY:InstallationCD.imageBytes(id));
      cache.put(tile,new SoftReference<>(new Cached(id,files)));
      return files;
   }

   static byte[] optical(RecordDeck.Port var0, Removable.Request var1, TileEntity var2) throws IOException {
      ItemStack var3 = var0.medium();
      if (!var3.func_190926_b() && !var0.doorOpen()) {
         if(var3.func_77973_b() instanceof ItemRecord song)
            return RecordTracks.file(RecordDeck.record(var3),RecordDeck.ticks(RecordDeck.record(var3)),var1);
         boolean var4 = var1.op == 3 || var1.op == 4 || var1.op==RENAME;
         if (var4 && !MDisc.blankType(var3)) {
            throw new Removable.Error(-2);
         } else {
            DiscFiles var8=dataDisc(var2,var3);
            if (var1.op == GAME_INDEX) {
               DriveSounds.perform(var2, DriveSounds.CD, DriveSounds.SEEK);
               return opticalIndex(var8, var1.path);
            }
            if (!var4) {
               DiscFiles.Entry var12 = var8.find(var1.path);
               if (var12 == null) {
                  throw new Removable.Error(-3);
               } else {
                  DriveSounds.perform(var2, 0, var1.offset == 0 ? 4 : 1);
                  if (var1.op == 5 && var12.dir()) {
                     return EMPTY;
                  } else if (var1.op == 1 && var12.dir()) {
                     StringBuilder var14 = new StringBuilder();
                     var8.children(var12).forEach((var1x, var2x) -> var14.append(var1x).append(var2x.dir() ? "/\n" : "\n"));
                     return var14.toString().getBytes(StandardCharsets.UTF_8);
                  } else if (var1.op == 2 && !var12.dir()) {
                     if (var1.offset >= var12.size()) {
                        return EMPTY;
                     } else {
                        int var13 = var12.start() + var1.offset;
                        return Arrays.copyOfRange(var8.data, var13, var13 + Math.min(16384, var12.size() - var1.offset));
                     }
                  } else {
                     throw new Removable.Error(-3);
                  }
               }
            } else if (!var8.writable) {
               throw new Removable.Error(-2);
            } else if (var1.op == 4 && var8.find(var1.path) == null) {
               throw new Removable.Error(-3);
            } else {
               DiscFiles.Session var9 = var1.op==RENAME ? var8.rename(MDisc.inspect(var3),var1.path,var1.destination()) : var8.edit(MDisc.inspect(var3), var1.path, var1.op == 4 ? null : var1.bytes);
               String var10 = MDisc.archive(var9.image(), InstallationCD.mediaFolder().resolve("recordings"));
               ItemStack var11 = MDisc.stack(var9.state(), var10);
               var11.func_77978_p().func_74757_a("OasmDataDisc", true);
               if (var3.func_77942_o() && var3.func_77978_p().func_186855_b(DISC_ID)) {
                  var11.func_77978_p().func_186854_a(DISC_ID, var3.func_77978_p().func_186857_a(DISC_ID));
               }
               var0.medium(var11);
               var2.func_70296_d();
               cache.remove(var2);
               DriveSounds.mediaWritten(var2, -1, var1.bytes.length);
               return EMPTY;
            }
         }
      } else {
         throw new Removable.Error(-1);
      }
   }

   record Bay(TileEntity tile, int format) {
   }

   private record Cached(String id, DiscFiles files) {
   }

   static final class Error extends IOException {
      final int code;

      Error(int var1) {
         this.code = var1;
      }
   }

   static final class Floppies {
      static void add(List<Removable.Bay> var0, TileEntity var1) {
         if (var1 instanceof OcFloppyTray) {
            int var2 = var1.func_145838_q() instanceof WideDrive var3 ? var3.mask : WideDrive.diskBit(0);

            for (int var5 = 0; var5 < 3; var5++) {
               if ((var2 & WideDrive.diskBit(var5)) != 0) {
                  var0.add(new Removable.Bay(var1, var5));
               }
            }
         }
      }

      static ItemStack mounted(TileEntity var0) {
         return (var0 instanceof PairedDrive var1 ? var1.floppy : (DiscMenu.Tray)var0).medium();
      }

      static ItemStack disk(Removable.Bay var0) {
         ItemStack var1 = mounted(var0.tile);
         return !var1.func_190926_b() && FloppyMedia.format(var1) == var0.format ? var1 : WideSlot.parked(var0.tile, var0.format);
      }

      static void describe(StringBuilder var0, Removable.Bay var1) {
         ItemStack var2 = disk(var1);
         var0.append(FloppyMedia.SIZE[var1.format])
            .append(" in floppy  ")
            .append(var2.func_190926_b() ? "empty" : (FloppyMedia.locked(var2) ? "read-only" : "read/write"));
      }

      static void gameBay(ByteArrayOutputStream var0, int var1, Removable.Bay var2) {
         ItemStack var3 = disk(var2);
         UUID id = new UUID(0, 0);
         if (!var3.func_190926_b()) {
            NBTTagCompound tag = var3.func_179543_a("OasmFloppy");
            boolean fresh = tag == null || !tag.func_186855_b("Id");
            id = FloppyMedia.identity(var3);
            if (fresh) {
               // A parked slot returns a deserialized copy rather than a live stack.
               ItemStack active = mounted(var2.tile);
               if (active.func_190926_b() || FloppyMedia.format(active) != var2.format) {
                  WideSlot.park(var2.tile, var2.format, var3);
               }
               var2.tile.func_70296_d();
            }
         }
         Removable.gameBay(var0, var1, var2.format, var3.func_190926_b() ? 0 : FloppyMedia.locked(var3) ? 1 : 2, id);
      }

      static String space(Removable.Bay var0, int var1, int var2) throws IOException {
         ItemStack var3 = disk(var0);
         String var4 = FloppyMedia.SIZE[var0.format] + " in floppy";
         if (var3.func_190926_b()) {
            return "/" + var1 + "/  " + var4 + "  empty\n";
         } else {
            var4 = var4 + (FloppyMedia.locked(var3) ? " read-only" : " read/write");
            NBTTagCompound var5 = var3.func_179543_a("OasmFloppy");
            ItemStack var6 = mounted(var0.tile);
            return (var5 == null || !var5.func_186855_b("Id")) && (var6.func_190926_b() || FloppyMedia.format(var6) != var0.format)
               ? Removable.usage(var1, var4, FloppyMedia.KIB[var0.format] * 1024L, 0L, var2 != 0)
               : new String(access(var0, new Removable.Request(10, var1, var2, var4, Removable.EMPTY)), StandardCharsets.UTF_8);
         }
      }

      static byte[] access(Removable.Bay var0, Removable.Request var1) throws IOException {
         ItemStack var2 = disk(var0);
         if (var2.func_190926_b()) {
            throw new Removable.Error(-1);
         } else {
            if (var1.op >= 7 && var1.op <= 9) {
               var1 = gameRequest(var1, FloppyMedia.identity(var2));
            }

            boolean var13 = var1.op == 3 || var1.op == 4 || var1.op == 9 || var1.op==RENAME;
            if (var13 && FloppyMedia.locked(var2)) {
               throw new Removable.Error(-2);
            } else {
               ItemStack var5 = mounted(var0.tile);
               boolean var6 = var5.func_190926_b() || FloppyMedia.format(var5) != var0.format;
               FileSystem var4;
               if (var6) {
                  NBTTagCompound var7 = var2.func_179543_a("OasmFloppy");
                  if (var7 == null || !var7.func_186855_b("Id")) {
                     throw new Removable.Error(-1);
                  }

                  var4 = li.cil.oc.api.FileSystem.fromSaveDirectory(FloppyMedia.identity(var2).toString(), FloppyMedia.KIB[var0.format] * 1024L, false);
               } else {
                  Option var14 = ((OcFloppyTray)var0.tile).filesystemNode();
                  if (!var14.isDefined() || !(((Node)var14.get()).host() instanceof li.cil.oc.server.component.FileSystem var8)) {
                     throw new Removable.Error(-1);
                  }

                  var4 = var8.fileSystem();
               }

               if (var4 == null) {
                  throw new Removable.Error(-1);
               } else {
                  byte[] var15;
                  try {
                     if (var1.op != 10) {
                        var15 = var1.op == RecordTracks.TRACK ? RecordTracks.floppy(var4) : var1.op >= 7 && var1.op<=9 ? gameOperation(var4, var1) : operation(var4, var1);
                        if (var1.op == RecordTracks.TRACK) return var15;
                        if (var13) {
                           var0.tile.func_70296_d();
                           DriveSounds.mediaWritten(var0.tile, var0.format, var1.bytes.length);
                        } else {
                           DriveSounds.floppyRead(var0.tile, var0.format, var1.offset == 0);
                        }
                        return var15;
                     }

                     var15 = stats(var4, var1);
                  } finally {
                     if (var6) {
                        var4.close();
                     }
                  }

                  return var15;
               }
            }
         }
      }

      static byte[] stats(FileSystem var0, Removable.Request var1) {
         return Removable.usage(var1.id, var1.path, var0.spaceTotal(), var0.spaceUsed(), var1.offset != 0).getBytes(StandardCharsets.UTF_8);
      }

      static byte[] gameOperation(FileSystem var0, Removable.Request var1) throws IOException {
         if (var1.op == GAME_INDEX) {
            return gameIndex(var1.path, (name, headers, at) -> {
               if (!var0.exists(name) || var0.isDirectory(name)) return;
               Handle file = var0.getHandle(var0.open(name, Mode.Read));
               try {
                  byte[] header = new byte[64];
                  int length = file.read(header);
                  if (length > 0) System.arraycopy(header, 0, headers, at, length);
               } finally {
                  file.close();
               }
            });
         } else if (var1.op == 8) {
            return operation(var0, new Removable.Request(2, var1.id, var1.offset, var1.path, Removable.EMPTY));
         } else if (var1.op != 9 || var1.offset != 0 || var1.bytes.length < 64) {
            throw new Removable.Error(-4);
         } else if (var0.isReadOnly()) {
            throw new Removable.Error(-2);
         } else if (var0.spaceTotal() - var0.spaceUsed() < var1.bytes.length) {
            throw new Removable.Error(-6);
         } else {
            String var2 = "prev-" + UUID.randomUUID() + ".tmp";
            boolean var3 = var0.exists(var1.path);
            if (!var3 || !var0.isDirectory(var1.path) && var0.rename(var1.path, var2)) {
               try {
                  operation(var0, new Removable.Request(3, var1.id, 0, var1.path, var1.bytes));
               } catch (RuntimeException | IOException var13) {
                  if (var3) {
                     var0.rename(var2, var1.path);
                  }

                  throw var13;
               }

               if (var3) {
                  var0.delete(var2);
               }

               return Removable.EMPTY;
            } else {
               throw new Removable.Error(-4);
            }
         }
      }

      static byte[] operation(FileSystem var0, Removable.Request var1) throws IOException {
         String var2 = var1.path;
         if ((var1.op == 3 || var1.op == 4 || var1.op==RENAME) && var0.isReadOnly()) {
            throw new Removable.Error(-2);
         } else {
            if (var1.op==RENAME) {
               if (!var0.exists(var2)||var0.isDirectory(var2)) throw new Error(-3);
               if (var0.exists(var1.destination())) throw new Error(-8);
               if (!var0.rename(var2,var1.destination())) throw new Error(-4);
            } else if (var1.op == 3) {
               byte[] var3 = var2.getBytes(StandardCharsets.US_ASCII);
               byte[] var4 = new byte[2 + var3.length + var1.bytes.length];
               var4[0] = (byte)var3.length;
               System.arraycopy(var3, 0, var4, 2, var3.length);
               System.arraycopy(var1.bytes, 0, var4, 2 + var3.length, var1.bytes.length);
               FloppyVolume.writeFile(var0, var4);
            } else if (var1.op == 4) {
               if (!var0.exists(var2) || var0.isDirectory(var2) || !var0.delete(var2)) {
                  throw new Removable.Error(-3);
               }
            } else {
               if (var1.op != 5 && var1.op != 1) {
                  if (var0.exists(var2) && !var0.isDirectory(var2)) {
                     Handle var11 = var0.getHandle(var0.open(var2, Mode.Read));

                     byte[] var12;
                     try {
                        if (var1.offset < var11.length()) {
                           var11.seek(var1.offset);
                           var12 = new byte[16384];
                           int var5 = var11.read(var12);
                           return var5 <= 0 ? Removable.EMPTY : Arrays.copyOf(var12, var5);
                        }

                        var12 = Removable.EMPTY;
                     } finally {
                        var11.close();
                     }

                     return var12;
                  }

                  throw new Removable.Error(-3);
               }

               if (!var2.isEmpty() && !var0.isDirectory(var2)) {
                  throw new Removable.Error(-3);
               }

               if (var1.op == 1) {
                  String[] var10 = var0.list(var2);
                  if (var10 == null) {
                     throw new Removable.Error(-3);
                  }

                  return (var10.length == 0 ? "" : String.join("\n", var10) + "\n").getBytes(StandardCharsets.UTF_8);
               }
            }

            return Removable.EMPTY;
         }
      }
   }

   record Request(int op, int id, int offset, String path, byte[] bytes) {
      String destination(){return new String(bytes,StandardCharsets.US_ASCII);}
      static Removable.Request parse(byte[] var0) throws IOException {
         if (var0.length >= 7 && var0.length <= 1048684) {
            int var1 = 6;

            while (var1 < var0.length && var0[var1] != 0) {
               var1++;
            }

            String var2 = new String(var0, 6, var1 - 6, StandardCharsets.US_ASCII);
            int var3 = var0[0] & 255;
            int var4 = java.nio.ByteBuffer.wrap(var0).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(2);
            if (var3 != 10 || var2.isEmpty() && var4 <= 1) {
               if (var1 != var0.length
                  && var2.length() <= 100
                  && var3 <= RENAME
                  && (var3!=RecordTracks.TRACK || var4<=3 && (var4==0 || var2.endsWith(".mdk")))
                  && var4 >= 0
                  && var0.length - var1 - 1 <= 1048576
                  && (var3 == 3 || var3 == 9 || var3==RENAME || var0.length == var1 + 1)) {
                  if (var3==RENAME) {
                     if (var2.isEmpty() || var4!=0 || var0.length-var1-1>100) throw new Error(-4);
                     String dest=new String(var0,var1+1,var0.length-var1-1,StandardCharsets.US_ASCII);
                     for (String part:dest.split("/",-1))
                        if (!part.matches("[A-Za-z0-9_. -]+") || part.equals(".") || part.equals("..")) throw new Error(-4);
                  }
                  if (!var2.isEmpty()) {
                     for (String var8 : var2.split("/", -1)) {
                        if (!var8.matches("[A-Za-z0-9_. -]+") || var8.equals(".") || var8.equals("..")) {
                           throw new Removable.Error(-4);
                        }
                     }
                  }

                  if (!var2.isEmpty() || var3 != 3 && var3 != 4 && var3 != 2) {
                     return new Removable.Request(var3, var0[1] & 255, var4, var2, Arrays.copyOfRange(var0, var1 + 1, var0.length));
                  } else {
                     throw new Removable.Error(-3);
                  }
               } else {
                  throw new Removable.Error(-4);
               }
            } else {
               throw new Removable.Error(-4);
            }
         } else {
            throw new Removable.Error(-4);
         }
      }
   }
}
