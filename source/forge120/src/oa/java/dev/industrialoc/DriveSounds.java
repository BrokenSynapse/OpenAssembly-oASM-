package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.ItemStackHandler;

import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;

final class DriveSounds {
   static final int CD = 0;
   static final int FLOPPY = 1;
   static final int BROWN = 2;
   static final int REX = 3;
   static final int X30K = 4;
   static final int READ = 1;
   static final int WRITE = 2;
   static final int SEEK = 4;
   static final int SPIN = 8;
   static final int REMOVE = 8;
   private static final String[] names = new String[]{"cd", "floppy", "brown", "rex", "x30k"};
   private static final WeakHashMap<BlockEntity, DriveSounds.Head[]> heads = new WeakHashMap<>();
   private static final WeakHashMap<BlockEntity, DriveSounds.Voice[]> voices = new WeakHashMap<>();
   final DriveSounds.Activity activity = new DriveSounds.Activity();
   BlockEntity optical;
   BlockEntity floppy;
   BlockEntity storage;
   int motors;
   ItemStack volume;
   boolean remote;
   static final int SPINDLE_EVENT = 216;
   static final int OPTICAL_EVENT = 222;
   static final int START = 217;
   static final int HOLD = 219;
   static final int PARK = 221;
   static final int X30K_START = 223;
   static final int X30K_HOLD = 224;
   static final int OPTICAL_IDLE_TICKS = 300;
   static final int HDD_IDLE_TICKS = 10 * 60 * 20;
   static final int STAGGER_TICKS = 5;
   // Shared by motor PCM, sustained transfers and individual head sounds.
   static final float HDD_GAIN = 0.5F;
   private static final WeakHashMap<BlockEntity, DriveSounds.MotorBank> banks = new WeakHashMap<>();
   private static final WeakHashMap<BlockEntity, DriveSounds.Rotation> rotation = new WeakHashMap<>();

   static int kind(BootDrive.Model var0) {
      return var0 == BootDrive.Model.BROWN ? BROWN : var0 == BootDrive.Model.VELOCIREX ? REX
         : var0 == BootDrive.Model.X30K ? X30K : -1;
   }

   static int spinTicks(int kind) {
      return kind == X30K ? 160 : kind == REX ? 99 : 65;
   }

   static int idleTicks(int kind) {
      return kind >= BROWN && kind <= X30K ? HDD_IDLE_TICKS : OPTICAL_IDLE_TICKS;
   }

   static boolean driveEvent(int event) {
      return event >= SPINDLE_EVENT && event <= PARK || event == X30K_START || event == X30K_HOLD;
   }

   static int motorEvent(int kind, boolean turning, boolean active) {
      if (!active) return PARK;
      if (kind == X30K) return turning ? X30K_HOLD : X30K_START;
      return (turning ? HOLD : START) + kind - BROWN;
   }

   static int motorKind(int event) {
      if (event == X30K_START || event == X30K_HOLD) return X30K;
      return event == START + 1 || event == HOLD + 1 ? REX : BROWN;
   }

   static boolean holding(int event) {
      return event == HOLD || event == HOLD + 1 || event == X30K_HOLD;
   }

   static float playbackGain(int kind) {
      return kind >= BROWN && kind <= X30K ? HDD_GAIN : 1.0F;
   }

   static void enqueue(BlockEntity var0, int var1, int var2) {
      if (var0 != null && var2 != 0) {
         Level var3 = var0.getLevel();
         if (var3 != null && !var3.isClientSide) {
            DriveSounds.Head[] var4 = heads.computeIfAbsent(var0, var0x -> new DriveSounds.Head[X30K - BROWN + 1]);
            int var5 = var1 - 2;
            if (var4[var5] == null) {
               var4[var5] = new DriveSounds.Head();
            }

            long var6 = var3.getGameTime();
            var4[var5].enqueue(var2, var6, var1);
            var4[var5].tick(var0, var1, var6);
         }
      }
   }

   static DriveSounds.Voice voice(BlockEntity var0, int var1) {
      DriveSounds.Voice[] var2 = voices.computeIfAbsent(var0, var0x -> new DriveSounds.Voice[4]);
      if (var2[var1] == null) {
         var2[var1] = new DriveSounds.Voice();
      }

      return var2[var1];
   }

   static DriveSounds of(CaseWasm var0) {
      if (var0.mechanics == null) {
         var0.mechanics = new DriveSounds();
      }

      return var0.mechanics;
   }

   static void source(CaseWasm var0, Object var1, boolean var2) {
      if (var2) {
         of(var0).floppy = (BlockEntity)var1;
      } else {
         of(var0).optical = (BlockEntity)var1;
      }
   }

   static void attach(CaseWasm var0, ItemStack var1, IocClock var2) {
      DriveSounds var3 = of(var0);
      var2.mechanics = var3.activity;
      Object var4 = var0.hardware instanceof RackBlade var6 ? var6.rack : (var0.hardware instanceof BlockEntity var5 ? var5 : null);
      var3.remote = NetBoot.soundDisk(var1) != var1;
      var3.storage = NetBoot.soundSource(var1, (BlockEntity)var4);
      var3.volume = NetBoot.soundDisk(var1);
      var3.activity.pageOffset = NetBoot.soundOffset(var1);
      DriveSounds.MotorBank var8 = banks.get(var3.storage);
      var3.activity.arrayCold = var3.remote && var8 == null
         || var8 != null && var3.storage.getLevel() != null && !var8.atSpeed(var3.volume, var3.storage.getLevel().getGameTime());
   }

   static boolean canDispatch(CaseWasm var0) {
      if (var0.diskCommitted != null && var0.diskCommitted.contains("NasOp")) {
         ItemStack var1 = AppDrive.storage(var0);
         ItemStack var2 = NetBoot.soundDisk(var1);
         return var2 == var1 ? var0.mechanics == null || localInstallReady(var0.mechanics.storage, var2) : arrayReady(NetBoot.soundSource(var1, null), var2);
      } else {
         return true;
      }
   }

   static boolean prepared(CompoundTag var0, CaseWasm var1) {
      DriveSounds var2 = var1.mechanics;
      if (var2 != null && var2.volume != null) {
         return !var0.contains("NasOp") && !var0.contains("Writes") && (var2.activity.touched.get() & 65535) == 0
            ? true
            : ready(var2);
      } else {
         return true;
      }
   }

   private static boolean ready(DriveSounds sounds) {
      return sounds.remote ? arrayReady(sounds.storage, sounds.volume) : localInstallReady(sounds.storage, sounds.volume);
   }

   static boolean localInstallReady(BlockEntity source, ItemStack disk) {
      MotorBank bank = banks.get(source);
      if (bank == null || source.getLevel() == null) return true;
      // Only wait for mounted drives. A removed target must reach the
      // installer's normal drive-change check instead of spinning up forever.
      for (int i = 0; i < StripedDrive.lanes(disk); i++) {
         ItemStack drive = StripedDrive.spindle(disk, i);
         if (drive.getItem() instanceof BootDrive d && kind(d.driveModel) >= 0 && !bank.motors.containsKey(drive)) {
            return true;
         }
      }
      return bank.ready(disk, source.getLevel().getGameTime());
   }

   static boolean arrayReady(BlockEntity var0, ItemStack var1) {
      if (var0 != null && var0.getLevel() != null && var1 != null) {
         return var0 instanceof RackTile var2 && !var2.powered ? true : bank(var0).ready(var1, var0.getLevel().getGameTime());
      } else {
         return true;
      }
   }

   static boolean spinning(BlockEntity source, ItemStack disk) {
      MotorBank bank = banks.get(source);
      return bank != null && disk != null && source.getLevel() != null && bank.atSpeed(disk, source.getLevel().getGameTime());
   }

   static void pump(CaseWasm var0) {
      DriveSounds var1 = var0.mechanics;
      if (var1 != null) {
         flush(var1, var0);
      }
   }

   static void flushStorage(DriveSounds.Activity var0, BlockEntity var1, ItemStack var2) {
      int var3 = var0.touched.getAndSet(0);
      DriveSounds.MotorBank var4 = banks.get(var1);
      if (var3 != 0 && var4 != null && var2 != null) {
         var4.access(var2, var3, var1.getLevel().getGameTime());
      }

      for (int var5 = 2; var5 <= X30K; var5++) {
         AtomicInteger var6 = var0.disks[var5 - 2];
         if (var6.get() != 0) {
            enqueue(var1, var5, var6.getAndSet(0));
         }
      }
   }

   static void flush(DriveSounds var0, CaseWasm var1) {
      if ((var0.activity.touched.get() & 65535) == 0 || ready(var0)) {
         flushStorage(var0.activity, var0.storage, var0.volume);
         int var2 = var0.activity.pending.getAndSet(0);
         if (var2 != 0) {
            if ((var2 & 0xFF) != 0) {
               DriveSounds var3 = of(var1.root());

               for (int var4 = 0; var4 < 2; var4++) {
                  if ((var2 >>> 4 * var4 & 15) != 0) {
                     perform(var4 == 0 ? var3.optical : var3.floppy, var4, var2 >>> 4 * var4 & 15);
                  }
               }
            }

            DriveSounds.Head[] var5 = heads.get(var0.storage);
            if (var5 != null) {
               for (int var6 = 2; var6 <= X30K; var6++) {
                  if ((var2 >>> 4 * var6 & 8) != 0 && var5[var6 - 2] != null) {
                     var5[var6 - 2].removed(var0.storage, var6, var0.storage.getLevel().getGameTime());
                  }
               }
            }
         }
      }
   }

   // A stack has four independent mechanisms. Slot 0 is the optical tray.
   static void floppyRead(BlockEntity tile, int format, boolean seek) {
      Voice drive = voice(tile, FLOPPY + format);
      String clip = drive.burst(FLOPPY, seek ? SEEK : READ, tile.getLevel().getGameTime());
      if (clip != null) play(tile, FLOPPY, clip, clip.equals("read") ? 0.52F : 0.68F, format);
   }

   // A game submits its entire save in one operation. Sound follows a successful
   // commit, never the network fragments, menu preview or a failed write.
   static void mediaWritten(BlockEntity tile, int format, int bytes) {
      if (tile == null || tile.getLevel() == null || tile.getLevel().isClientSide) return;
      Voice drive = voice(tile, format + 1);
      long now = tile.getLevel().getGameTime();
      if (format < 0) opticalActive(tile);
      if (drive.write(now, format, bytes)) writeClip(tile, format);
   }

   private static void writeClip(BlockEntity tile, int format) {
      if (format < 0) play(tile, CD, "write", 0.63F);
      else play(tile, FLOPPY, "write", 0.81F, format);
   }

   static void tickWrites(Level level) {
      long now = level.getGameTime();
      voices.forEach((tile, drives) -> {
         if (tile.getLevel() != level || tile.isRemoved()) return;
         for (int i = 0; i < drives.length; i++) {
            Voice drive = drives[i];
            if (drive != null && drive.nextWrite(now, i - 1)) writeClip(tile, i - 1);
         }
      });
   }

   static void opticalActive(BlockEntity source) {
      Voice cd = voice(source, 0);
      long now = source.getLevel().getGameTime();
      if (cd.last == Long.MIN_VALUE || now - cd.last > OPTICAL_IDLE_TICKS) perform(source, 0, 8);
      else {
         cd.last = now;
         opticalLoop(source, cd, true);
      }
   }

   private static void opticalLoop(BlockEntity source, Voice voice, boolean on) {
      Level level = source.getLevel();
      if (level == null || level.isClientSide || !(source instanceof RecordDeck.Port)) return;
      long now = level.getGameTime();
      if (on && voice.sent != Long.MIN_VALUE && now - voice.sent < 10L) return;
      voice.sent = on ? now : Long.MIN_VALUE;
      level.blockEvent(source.getBlockPos(), source.getBlockState().getBlock(), OPTICAL_EVENT, on ? 1 : 0);
   }

   static void opticalTransfer(BlockEntity var0, boolean var1) {
      if (var0 != null && var0.getLevel() != null && !var0.getLevel().isClientSide) {
         DriveSounds.Voice var2 = voice(var0, 0);
         long var3 = var0.getLevel().getGameTime();
         if (var2.last == Long.MIN_VALUE || var3 - var2.last > OPTICAL_IDLE_TICKS) {
            play(var0, 0, "spin", 0.47F);
            var1 = true;
         }

         var2.last = var3;
         opticalLoop(var0, var2, true);
         if (var1 || var3 >= var2.nextSeek) {
            play(var0, 0, "seek", 0.43F);
            var2.nextSeek = var3 + 63L;
         }

         if (var1 || var3 >= var2.allowed) {
            play(var0, 0, "read", 0.3F);
            var2.allowed = var3 + 20L;
         }

         var2.queued = 0;
      }
   }

   static void perform(BlockEntity var0, int var1, int var2) {
      if (var0 != null && var0.getLevel() != null && !var0.getLevel().isClientSide) {
         int format = var1 == FLOPPY && var0.getBlockState().getBlock() instanceof WideDrive ? WideSlot.active(var0) : 0;
         DriveSounds.Voice var3 = voice(var0, var1 + format);
         String var4 = var3.burst(var1, var2, var0.getLevel().getGameTime());
         if (var1 == CD) opticalLoop(var0, var3, true);
         if (var4 != null) {
            float var5 = switch (var4) {
               case "read" -> 0.29F;
               case "spin" -> 0.47F;
               default -> 0.43F;
            };
            if (var1 == 1) {
               var5 = var4.equals("read") ? 0.52F : 0.68F;
            }

            play(var0, var1, var4, var5);
         }
      }
   }

   static boolean slot(BlockEntity var0, boolean var1, boolean var2, ItemStack var3) {
      return slot(var0, var1, var2, var3, 0);
   }

   static boolean slot(BlockEntity var0, boolean var1, boolean var2, ItemStack var3, int var4) {
      boolean var5 = !var3.isEmpty();
      if (var1 && var5 != var2) {
         TrayMotion.floppy(var0, var5, var4);
         tray(var0, true, var5, var4);
      }

      return var5;
   }

   static void tray(BlockEntity var0, boolean var1, boolean var2) {
      tray(var0, var1, var2, 0);
   }

   static void tray(BlockEntity var0, boolean var1, boolean var2, int var3) {
      if (var0 != null && var0.getLevel() != null && !var0.getLevel().isClientSide) {
         int var4 = var1 ? 1 : 0;
         DriveSounds.Voice var5 = voice(var0, var1 ? FLOPPY + var3 : CD);
         var5.reset();
         if (!var1) opticalLoop(var0, var5, false);
         play(var0, var4, var2 ? "insert" : "eject", var1 ? 0.78F : 0.66F, var3);
      }
   }

   static void committed(int var0, CaseWasm var1, int var2) {
      if (var0 == 1) {
         DriveSounds var3 = of(var1.root());
         switch (var2) {
            case 1:
               mediaWritten(var3.floppy, var3.floppy != null && var3.floppy.getBlockState().getBlock() instanceof WideDrive ? WideSlot.active(var3.floppy) : 0, 0);
               break;
            case 2:
            case 3:
               mediaWritten(var3.optical, -1, 0);
               break;
            case 4:
            case 5:
               tray(var3.optical, false, var2 == 5);
               break;
            case 6:
               of(var1).activity.floppyHead = -1;
               perform(var3.floppy, 1, 4);
         }
      }
   }

   static void boot(CaseWasm var0) {
      perform(of(var0.root()).optical, 0, 8);
   }

   static void readFloppy(GuestBus var0, int var1, int var2) {
      if (var0.mechanics != null && var1 == 7) {
         var0.mechanics.floppy(var2, var0.floppy.length);
      }
   }

   static void copied(int var0, GuestBus var1) {
      if (var0 == 1 && var1.mechanics != null) {
         var1.mechanics.signal(1, 1);
         var1.mechanics.touch(0, 1024, var1.diskLanes, null);
         var1.mechanics.disk(var1.driveModel, true, false, 1024);
      }
   }

   static void motors(RackBlade var0) {
      updateMotors(var0.rack, var0.vm, var0.parts, var0, var0.rack.powered && (var0.bios.open || var0.vm.active()));
   }

   static void localMotors(BlockEntity var0, CaseWasm var1, ItemStackHandler var2, boolean var3) {
      if (var0.getLevel() != null && !var0.getLevel().isClientSide) {
         updateMotors(var0, var1, var2, null, var3);
         sync(var0, of(var1).motors);
      }
   }

   static void rackMotors(RackTile var0) {
      if (!var0.getLevel().isClientSide) {
         int var1 = 0;
         if (var0.powered) {
            for (RackBlade var5 : var0.blades) {
               if (var5 != null && var5.vm.mechanics != null) {
                  var1 |= var5.vm.mechanics.motors;
               }
            }
         }

         sync(var0, var1);
      }
   }

   static void updateMotors(BlockEntity var0, CaseWasm var1, ItemStackHandler var2, RackBlade var3, boolean var4) {
      DriveSounds var5 = of(var1);
      if (!var4) {
         var5.motors = 0;
      } else {
         long var6 = var0.getLevel().getGameTime();
         int var8 = 1;
         int var9 = var3 == null ? var2.getSlots() : var3.slots(19);

         for (int var10 = 0; var10 < var9; var10++) {
            ItemStack var11 = var2.getStackInSlot(var3 == null ? var10 : StorageLayout.slot(var10));
            if (var11.getItem() instanceof BootDrive var12) {
               int var17 = kind(var12.driveModel);
               if (var17 >= 0) {
                  var8 |= 1 << var17;
                  DriveSounds.MotorBank var14 = bank(var0);
                  boolean var15 = false;
                  if (var3 != null && NetBoot.provider(var3) && !var14.motors.containsKey(var11)) {
                     int var16 = NetBoot.head(var3, var10);
                     var15 = var16 >= 0 && NetBoot.partitionCount(StorageLayout.disk(var3, var16)) > 0;
                  }

                  var14.present(var11, var17, var6, var15);
               }
            }
         }

         var5.motors = var8;
      }
   }

   static DriveSounds.MotorBank bank(BlockEntity var0) {
      return banks.computeIfAbsent(var0, var0x -> new DriveSounds.MotorBank());
   }

   static void sync(BlockEntity var0, int var1) {
      int var2 = 0;
      Level var3 = var0.getLevel();
      long var4 = var3.getGameTime();
      DriveSounds.Head[] var6 = heads.get(var0);
      if (var6 != null) {
         for (int var7 = 2; var7 <= X30K; var7++) {
            if ((var1 & 1 << var7) == 0) {
               var6[var7 - 2] = null;
            } else if (var6[var7 - 2] != null) {
               DriveSounds.Head var8 = var6[var7 - 2];
               var8.tick(var0, var7, var4);
               if (var4 < var8.busyUntil) {
                  // Channel 2 is reserved for the optical drive.
                  var2 |= var7 == X30K ? (var8.streamWrite ? 16 : 8) : 1 << (var7 - BROWN);
               }
            }
         }

         if (var6[0] == null && var6[1] == null && var6[2] == null) {
            heads.remove(var0);
         }
      }

      DriveSounds.MotorBank var12 = banks.get(var0);
      if (var12 != null && !var12.sync(var0, var4)) {
         banks.remove(var0);
      }

      DriveSounds.Rotation var13 = rotation.get(var0);
      if (var13 != null || var2 != 0) {
         int var9 = (var13 == null ? 0 : var13.mask) ^ var2;
         if (var9 != 0 || var4 - var13.tick >= 5L) {
            BlockPos var10 = var0.getBlockPos();
            if (var3.hasChunkAt(var10) && var3.getBlockEntity(var10) == var0) {
               if (var2 == 0) {
                  rotation.remove(var0);
               } else {
                  rotation.put(var0, new DriveSounds.Rotation(var2, var4));
               }

               var3.blockEvent(var10, var3.getBlockState(var10).getBlock(), 216, var2);
            } else {
               rotation.remove(var0);
            }
         }
      }
   }

   static void receive(BlockEntity var0, int var1, int var2) {
      if (var0.getLevel().isClientSide) {
         if (var1 == 216) {
            SpindleLoop.receive(var0, var2);
         } else {
            MotorSound.receive(var0, var1, var2);
         }
      }
   }

   private static void play(BlockEntity var0, int var1, String var2, float var3) {
      play(var0, var1, var2, var3, var1 == 1 && var0.getBlockState().getBlock() instanceof WideDrive ? WideSlot.active(var0) : 0);
   }

   private static void play(BlockEntity var0, int var1, String var2, float var3, int var4) {
      Level var5 = var0.getLevel();
      BlockPos var6 = var0.getBlockPos();
      if (var5 != null && !var5.isClientSide && var5.getServer() != null && var5.hasChunkAt(var6) && var5.getBlockEntity(var6) == var0) {
         double var7 = var6.getX() + 0.5;
         double var9 = var6.getY() + (var1 < 2 ? 0.18 : 0.5);
         double var11 = var6.getZ() + 0.5;
         String var13 = names[var1];
         var3 *= playbackGain(var1);
         if (var1 == 1 && var4 > 0) {
            var13 = var4 == 1 ? "floppy525" : "floppy8";
            var3 *= var4 == 1 ? 1.08F : 1.18F;
         }

         ClientboundSoundPacket var14 = new ClientboundSoundPacket(net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(new net.minecraft.resources.ResourceLocation("industrialoc:drives/" + var13 + "_" + var2))), SoundSource.BLOCKS, var7, var9, var11, var3, var1 == 2 ? 86.7F / 120F : 1.0F, java.util.concurrent.ThreadLocalRandom.current().nextLong());

         for (ServerPlayer var16 : var5.getServer().getPlayerList().getPlayers()) {
            if (var16.level() == var5 && var16.distanceToSqr(var7, var9, var11) < 256.0) {
               var16.connection.send(var14);
            }
         }
      }
   }

   static final class Activity {
      final AtomicInteger pending = new AtomicInteger();
      final AtomicInteger touched = new AtomicInteger();
      int pageOffset;
      volatile boolean arrayCold;
      final AtomicInteger[] disks = new AtomicInteger[]{new AtomicInteger(), new AtomicInteger(), new AtomicInteger()};
      int floppyHead = -1;

      void touch(int var1, int var2, int var3, StripedDrive.ReadCache var4) {
         if (var2 > 0 && var1 >= 0) {
            int var5 = var1 / 4096;
            int var6 = (int)(((long)var1 + var2 - 1L) / 4096L);
            int var7 = 0;
            var3 = Math.min(16, Math.max(1, var3));
            if (var4 != null) {
               for (int var8 = var5; var8 <= var6 && var8 <= var5 + 1; var8++) {
                  var7 |= var4.slot(var8) < var4.firstPages ? 65536 : 131072;
               }
            } else {
               for (int var10 = var5; var10 <= var6 && var10 < var5 + var3; var10++) {
                  var7 |= 1 << (var10 + this.pageOffset) % var3;
               }
            }

            int var11 = this.touched.get();

            while ((var11 & var7) != var7 && !this.touched.compareAndSet(var11, var11 | var7)) {
               var11 = this.touched.get();
            }
         }
      }

      void signal(int var1, int var2) {
         if (var1 >= 0) {
            int var3 = var2 << 4 * var1;
            int var4 = this.pending.get();

            while ((var4 & var3) != var3 && !this.pending.compareAndSet(var4, var4 | var3)) {
               var4 = this.pending.get();
            }
         }
      }

      void disk(BootDrive.Model var1, boolean var2, boolean var3, int var4) {
         int var5 = DriveSounds.kind(var1);
         if (var5 >= 0 && var4 > 0) {
            AtomicInteger var6 = this.disks[var5 - 2];
            int var7 = var6.get();

            while (true) {
               int var8 = Math.min(255, (var7 >>> 2 & 0xFF) + (var3 ? 1 : 0));
               int var9 = Math.min(1048576, (var7 >>> 10) + (var2 || var5 == X30K ? Math.min(var4, 1048576) : 0));
               int var10 = var9 << 10 | var8 << 2 | var7 & 3 | (var2 ? 2 : 1);
               if (var7 == var10 || var6.compareAndSet(var7, var10)) {
                  return;
               }

               var7 = var6.get();
            }
         }
      }

      void floppy(int var1, int var2) {
         if (var1 >= 0 && var2 > 0 && var1 < var2) {
            boolean var3 = this.floppyHead < 0 || var1 != this.floppyHead && var1 / 512 != (this.floppyHead - 1) / 512;
            this.floppyHead = Math.min(var1 + 4, var2);
            this.signal(1, 1 | (var3 ? 4 : 0));
         }
      }
   }

   static final class Head {
      private int seeks;
      private boolean reading;
      private boolean writing;
      private long lastPage = Long.MIN_VALUE;
      private long busyUntil = Long.MIN_VALUE;
      private long nextSeek;
      private long nextRead;
      private long nextWrite;
      private long nextRemove;

      void removed(BlockEntity var1, int var2, long var3) {
         if (var3 >= this.nextRemove) {
            DriveSounds.play(var1, var2, "remove", 0.42F);
            this.nextRemove = var3 + 9L;
            this.nextWrite = this.nextRead = var3 + 4L;
         }
      }

      private boolean streamWrite;

      void enqueue(int var1, long var2, int kind) {
         if (kind == X30K) {
            boolean sequential = (var1 & 1020) == 0;
            if (sequential && ((var1 >>> 10) >= 8192 || lastPage >= var2 - 3)) {
               streamWrite = (var1 & WRITE) != 0;
               busyUntil = var2 + 6;
            }
            lastPage = sequential ? var2 : Long.MIN_VALUE;
            writing |= (var1 & WRITE) != 0;
            reading |= (var1 & READ) != 0;
            return;
         }
         this.seeks = Math.min(32, this.seeks + (var1 >>> 2 & 0xFF));
         this.writing |= (var1 & 2) != 0;
         int var4 = var1 >>> 10;
         if (var4 >= 8192) {
            if (var4 >= 65536 || this.lastPage >= var2 - 6L) {
               this.busyUntil = var2 + 6L;
            }

            this.lastPage = var2;
         }

         this.reading |= (var1 & 1) != 0;
      }

      void tick(BlockEntity var1, int var2, long var3) {
         if (var2 == X30K) {
            if (var3 >= busyUntil && var3 >= nextWrite && (writing || reading)) {
               DriveSounds.play(var1, X30K, writing ? "chatter" : "read", 0.43F);
               nextWrite = var3 + 6;
            }
            reading = writing = false;
            return;
         }
         if (var3 < this.busyUntil) this.seeks = 0;
         if (this.seeks != 0 && var3 >= this.nextSeek) {
            int var5 = Integer.highestOneBit(Math.min(8, this.seeks));
            DriveSounds.play(var1, var2, "step" + var5, 0.28F);
            this.seeks -= var5;
            this.nextSeek = var3 + (var2 == 2 ? 3L : 2L);
         }

         if (var3 < this.busyUntil) {
            this.reading = this.writing = false;
         } else if (this.writing) {
            if (var3 < this.nextWrite) {
               return;
            }

            DriveSounds.play(var1, var2, "chatter", 0.41F);
            this.nextRead = this.nextWrite = var3 + (var2 == 3 ? 3 : 4);
            this.reading = this.writing = false;
         } else if (this.reading && var3 >= this.nextRead) {
            DriveSounds.play(var1, var2, "read", 0.27F);
            this.nextRead = var3 + 7L;
            this.reading = false;
         }
      }
   }

   static final class MotorBank {
      private final IdentityHashMap<ItemStack, DriveSounds.MotorBank.Motor> motors = new IdentityHashMap<>();
      private final BitSet ids = new BitSet();
      long nextStart;

      void present(ItemStack var1, int var2, long var3) {
         this.present(var1, var2, var3, false);
      }

      void present(ItemStack var1, int var2, long var3, boolean var5) {
         DriveSounds.MotorBank.Motor var6 = this.motors.get(var1);
         if (var6 == null) {
            int var7 = this.ids.nextClearBit(0);
            if (var7 > 255) {
               return;
            }

            this.ids.set(var7);
            this.motors.put(var1, var6 = new DriveSounds.MotorBank.Motor(var7, var2, var3));
            if (var5) {
               var6.used = var3 - idleTicks(var2);
            }
         }

         var6.seen = var3;
      }

      boolean atSpeed(ItemStack var1, long var2) {
         for (int var4 = 0; var4 < StripedDrive.lanes(var1); var4++) {
            ItemStack var5 = StripedDrive.spindle(var1, var4);
            DriveSounds.MotorBank.Motor var6 = this.motors.get(var5);
            if ((var6 != null || !(var5.getItem() instanceof BootDrive var7 && DriveSounds.kind(var7.driveModel) < 0))
               && (var6 == null || !var6.turning || var2 < var6.locked || !var6.awake(var2))) {
               return false;
            }
         }

         return true;
      }

      boolean ready(ItemStack var1, long var2) {
         boolean var4 = true;

         for (int var5 = 0; var5 < StripedDrive.lanes(var1); var5++) {
            ItemStack var6 = StripedDrive.spindle(var1, var5);
            DriveSounds.MotorBank.Motor var7 = this.motors.get(var6);
            if (var7 == null) {
               if (!(var6.getItem() instanceof BootDrive var8) || DriveSounds.kind(var8.driveModel) < 0) {
                  continue;
               }

               this.present(var6, DriveSounds.kind(var8.driveModel), var2, true);
               var7 = this.motors.get(var6);
               if (var7 == null) {
                  continue;
               }
            }

            var7.used = var2;
            if (!var7.turning && var7.scheduled == Long.MIN_VALUE) {
               var7.scheduled = Math.max(this.nextStart, var2);
               this.nextStart = var7.scheduled + STAGGER_TICKS;
            }

            var4 &= var7.turning && var2 >= var7.locked;
         }

         return var4;
      }

      void access(ItemStack var1, int var2, long var3) {
         StripedDrive.ReadCache var5 = var2 >>> 16 == 0 ? null : StripedDrive.accelerator(var1);

         while (var2 != 0) {
            int var6 = Integer.numberOfTrailingZeros(var2);
            var2 &= var2 - 1;
            ItemStack var7 = var6 < 16 ? StripedDrive.spindle(var1, var6) : (var5 == null ? null : (var6 == 16 ? var5.disk : var5.second));
            DriveSounds.MotorBank.Motor var8 = this.motors.get(var7);
            if (var8 != null) {
               var8.used = var3;
            }
         }
      }

      boolean sync(BlockEntity var1, long var2) {
         Level var4 = var1.getLevel();
         BlockPos var5 = var1.getBlockPos();
         if (var4.hasChunkAt(var5) && var4.getBlockEntity(var5) == var1) {
            Iterator var6 = this.motors.values().iterator();

            while (var6.hasNext()) {
               DriveSounds.MotorBank.Motor var7 = (DriveSounds.MotorBank.Motor)var6.next();
               boolean var8 = var7.seen == var2 && var7.awake(var2) && var2 >= var7.scheduled;
               if (var8 && !var7.turning) {
                  var7.locked = var2 + spinTicks(var7.kind);
                  var7.scheduled = Long.MIN_VALUE;
               }

               if (var8 != var7.turning || var8 && var2 - var7.sent >= 40L) {
                  int var9 = motorEvent(var7.kind, var7.turning, var8);
                  var4.blockEvent(var5, var4.getBlockState(var5).getBlock(), var9, var7.id);
                  var7.turning = var8;
                  var7.sent = var2;
               }

               if (var7.seen != var2) {
                  this.ids.clear(var7.id);
                  var6.remove();
               }
            }

            return !this.motors.isEmpty();
         } else {
            return false;
         }
      }

      static final class Motor {
         final int id;
         final int kind;
         long seen;
         long used;
         long sent;
         long locked;
         long scheduled = Long.MIN_VALUE;
         boolean turning;

         boolean awake(long now) {
            return now - used < idleTicks(kind);
         }

         Motor(int var1, int var2, long var3) {
            this.id = var1;
            this.kind = var2;
            this.used = var3;
         }
      }
   }

   private record Rotation(int mask, long tick) {
   }

   static final class Voice {
      long nextSeek;
      long sent = Long.MIN_VALUE;
      long allowed = Long.MIN_VALUE;
      long last = Long.MIN_VALUE;
      int queued;
      int playing;
      private int writesLeft;

      void reset() {
         playing = queued = writesLeft = 0;
         last = allowed = Long.MIN_VALUE;
         nextSeek = 0;
      }

      boolean write(long now, int format, int bytes) {
         // One burst per ~24 KiB of floppy data, bounded to avoid long tails.
         // Optical media uses a longer, faster transfer sample.
         int count = format < 0 ? 1 : Math.min(5, 1 + Math.max(0, bytes - 1) / 24576);
         boolean busy = playing == WRITE && now < allowed;
         writesLeft = Math.max(writesLeft, count - (busy ? 0 : 1));
         if (busy) return false;
         startWrite(now, format);
         return true;
      }

      boolean nextWrite(long now, int format) {
         if (writesLeft == 0 || now < allowed) return false;
         writesLeft--;
         startWrite(now, format);
         return true;
      }

      private void startWrite(long now, int format) {
         queued = 0;
         playing = WRITE;
         last = now;
         allowed = now + (format < 0 ? 18 : 13);
      }

      String burst(int var1, int var2, long var3) {
         if (var2 == 0 || writesLeft != 0) {
            return null;
         } else {
            if (this.last != Long.MIN_VALUE && var3 - this.last > 20L) {
               this.queued = 0;
            }

            if (var1 == 0 && (this.last == Long.MIN_VALUE || var3 - this.last > OPTICAL_IDLE_TICKS)) {
               var2 |= 8;
            }

            this.last = var3;
            if (var3 >= this.allowed || var1 == 1 && (var2 & 2) != 0 && (this.playing & 2) == 0) {
               var2 |= this.queued;
               this.queued = 0;
               this.playing = var2;
               if (var1 == CD && (var2 & SPIN) != 0) {
                  this.allowed = var3 + 49L;
                  return "spin";
               } else {
                  boolean var5 = (var2 & 2) != 0;
                  boolean var6 = (var2 & 4) != 0;

                  int var7 = switch (var1) {
                     case 0 -> var6 && !var5 ? 11 : 20;
                     case 1 -> !var5 && !var6 ? 10 : 13;
                     default -> throw new IllegalArgumentException("Not a removable drive");
                  };
                  this.allowed = var3 + var7;
                  return var5 ? "write" : (var6 ? "seek" : "read");
               }
            } else {
               this.queued |= var2 & 6;
               return null;
            }
         }
      }
   }
}
