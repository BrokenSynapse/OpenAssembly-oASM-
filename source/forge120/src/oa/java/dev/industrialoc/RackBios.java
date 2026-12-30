package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.Future;

final class RackBios implements BiosSetup.Hardware {
   final RackBlade blade;
   final BiosSetup menu = new BiosSetup(true, true, true);
   final ClockTuning tuning = new ClockTuning();
   boolean open;
   boolean optical;
   int entry;
   int fsb;
   int ratio;
   private int memoryTarget;
   private int memoryReferenceBus;
   private final int[] gpuCore = new int[8];
   private final int[] gpuMemory = new int[8];
   String status = "";
   String line = "";
   ItemStack disc = ItemStack.EMPTY;
   ItemStack target = ItemStack.EMPTY;
   byte[] snapshot;
   Future<InstallationCD.Reply> task;
   private ItemStackHandler layout;
   int stockRailLoad;
   int selected = -1;

   RackBios(RackBlade blade) {
      this.blade = blade;
   }

   int background() {
      return Post.palette(this);
   }

   boolean lockedBus() {
      return HardwareItems.spec(this.blade.board(), "FSB / BCLK (MHz)").contains("Locked");
   }

   int base() {
      if (!this.blade.catalogBoard()) {
         return this.blade.z() ? 66 : (this.blade.z11() ? 100 : 133);
      } else {
         String boardClock = HardwareItems.spec(this.blade.board(), "FSB / BCLK (MHz)").split(" ", 2)[0];

         try {
            if (this.lockedBus() || this.blade.parts.getStackInSlot(1).isEmpty()) {
               return Integer.parseInt(boardClock);
            }
         } catch (NumberFormatException var3) {
         }

         return (int)HardwareItems.number(this.blade.cpu(), "FSB / BCLK (MHz)", 66.0);
      }
   }

   int bus() {
      return this.fsb != 0 && !this.lockedBus() ? this.fsb : this.base();
   }

   int multiplier() {
      return this.ratio != 0
         ? this.ratio
         : (this.blade.catalogBoard() ? (int)Math.round(10.0 * HardwareItems.number(this.blade.cpu(), "Multiplier", 2.0)) : (this.blade.z() ? 45 : 20));
   }

   void invalidateLayout() {
      this.layout = null;
   }

   ItemStackHandler rails() {
      if (this.layout != null) {
         return this.layout;
      } else {
         ItemStackHandler p = new ItemStackHandler(19);

         for (int i = 0; i < 3; i++) {
            p.setStackInSlot(i, this.blade.parts.getStackInSlot(i));
         }

         for (int i = 0; i < 4; i++) {
            p.setStackInSlot(i < 2 ? 3 + i : 15 + i, this.blade.parts.getStackInSlot(3 + i));
            p.setStackInSlot(5 + i, this.blade.parts.getStackInSlot(11 + i));
         }

         this.stockRailLoad = new ClockTuning().total(!this.blade.z(), p);
         this.layout = p;
         return p;
      }
   }

   void show() {
      this.cancel();
      this.open = true;
      this.menu.open();
      this.status = "Select a boot device on the Boot page.";
      this.blade.markChanged();
      Post.begin(this);
   }

   void restoreDefaults() {
      this.fsb = this.ratio = this.entry = this.blade.boot = this.memoryTarget = this.memoryReferenceBus = 0;
      Arrays.fill(this.gpuCore, 0);
      Arrays.fill(this.gpuMemory, 0);
      this.tuning.clear();
      this.menu.open();
      this.menu.cpu.clear();
   }

   void cancel() {
      this.selected = -1;
      if (this.task != null) {
         this.task.cancel(false);
      }

      this.task = null;
      this.optical = false;
      this.line = "";
      this.snapshot = null;
      this.target = this.disc = ItemStack.EMPTY;
   }

   void save(CompoundTag t) {
      t.putBoolean("Setup", this.open);
      t.putInt("Partition", this.entry);
      t.putInt("FSB", this.fsb);
      t.putInt("Multiplier", this.ratio);
      t.putInt("MemoryTargetMTs", this.memoryTarget);
      t.putInt("MemoryReferenceBus", this.memoryReferenceBus);
      this.tuning.save(t);
      t.putIntArray("GpuSlotCore", (int[])this.gpuCore.clone());
      t.putIntArray("GpuSlotMemory", (int[])this.gpuMemory.clone());
   }

   void load(CompoundTag t) {
      this.open = t.getBoolean("Setup");
      this.entry = Math.floorMod(t.getInt("Partition"), 4);
      this.fsb = Math.max(0, t.getInt("FSB"));
      this.ratio = Math.max(0, t.getInt("Multiplier"));
      this.memoryTarget = Math.max(0, t.getInt("MemoryTargetMTs"));
      this.memoryReferenceBus = Math.max(1, t.getInt("MemoryReferenceBus"));
      this.tuning.load(t);
      if (this.blade.catalogBoard()) {
         if (t.contains("GpuSlotCore", 11) && t.contains("GpuSlotMemory", 11)) {
            int[] core = t.getIntArray("GpuSlotCore");
            int[] memory = t.getIntArray("GpuSlotMemory");
            System.arraycopy(core, 0, this.gpuCore, 0, Math.min(core.length, this.gpuCore.length));
            System.arraycopy(memory, 0, this.gpuMemory, 0, Math.min(memory.length, this.gpuMemory.length));
         } else if (this.blade.renderCard() instanceof GraphicsCard render) {
            int linked = 0;

            for (int slot = 0; slot < this.blade.slots(11) && linked < render.linkLimit; slot++) {
               if (this.blade.parts.getStackInSlot(11 + slot).getItem() == render) {
                  this.gpuCore[slot] = this.tuning.value(BiosSetup.Field.GPU) + 1;
                  this.gpuMemory[slot] = this.tuning.value(BiosSetup.Field.GPU_MEMORY) + 1;
                  linked++;
               }
            }
         }
      }
   }

   private int gpuValue(int slot, BiosSetup.Field clock) {
      int setting = (clock == BiosSetup.Field.GPU ? this.gpuCore : this.gpuMemory)[slot];
      if (setting > 0) {
         return setting - 1;
      } else {
         int stock = clock == BiosSetup.Field.GPU ? 250 : 200;
         return stock - ClockTuning.target(clock, 0);
      }
   }

   double gpuPercent(int slot, BiosSetup.Field clock) {
      int stock = clock == BiosSetup.Field.GPU ? 250 : 200;
      return ClockTuning.target(clock, this.gpuValue(slot, clock)) * 100.0 / stock;
   }

   double memoryRate(Item stick) {
      if (this.memoryTarget > 0) {
         return (double)this.memoryTarget * this.bus() / this.memoryReferenceBus;
      } else {
         int referenceBus = Math.max(1, this.base());
         double rated = HardwareItems.number(stick, "Speed (MT/s)", referenceBus);
         return rated * this.bus() / referenceBus * this.tuning.dramRatio();
      }
   }

   double actualMemoryRate() {
      double rate = Double.POSITIVE_INFINITY;

      for (int i = 3; i < 43; i++) {
         int group = this.blade.group(i);
         if (group == 3 || group == 35) {
            ItemStack stick = this.blade.parts.getStackInSlot(i);
            if (!stick.isEmpty() && this.blade.slotEnabled(i)) {
               rate = Math.min(rate, this.memoryRate(stick.getItem()));
            }
         }
      }

      return Double.isFinite(rate) ? rate : this.memoryRate(Items.AIR);
   }

   private int displayedMemoryRate() {
      return (int)Math.max(1L, Math.min(2147483647L, Math.round(this.actualMemoryRate())));
   }

   private int cpuRailLimit(int slot) {
      return (int)HardwareItems.number(this.blade.parts.getStackInSlot(slot).getItem(), "Rail Limit", 0.0);
   }

   int cpuRail(int slot) {
      int limit = this.cpuRailLimit(slot);
      int configured = this.tuning.configuredSupply(slot);
      return configured > 0 ? Math.min(limit, configured) : limit;
   }

   @Override
   public int choices(BiosSetup.Field f) {
      int slot = f.gpuSlot();
      if (slot >= 0) {
         return this.blade.catalogBoard() && slot < this.blade.slots(11) && this.blade.parts.getStackInSlot(11 + slot).getItem() instanceof GraphicsCard
            ? Integer.MAX_VALUE
            : -1;
      } else if (!this.blade.catalogBoard() || f != BiosSetup.Field.GPU && f != BiosSetup.Field.GPU_MEMORY) {
         if (!this.blade.catalogBoard() || f != BiosSetup.Field.CPU_A && f != BiosSetup.Field.CPU_B) {
            if (f.rail < 0) {
               switch (f) {
                  case FSB:
                     return this.lockedBus() ? -1 : Integer.MAX_VALUE;
                  case CLOCK:
                     return Integer.MAX_VALUE;
                  case DRAM:
                  case GPU:
                  case GPU_MEMORY:
                     return ClockTuning.choices(f);
                  case ENTRY:
                     return 4;
                  case RAID:
                     return 1 + this.blade.slots(19);
                  case DRIVE:
                     return Math.max(1, this.blade.slots(19));
                  case DEFAULTS:
                     return 2;
                  default:
                     return 0;
               }
            } else {
               return !this.blade.catalogBoard() && ClockTuning.installed(this.rails(), f.rail) ? Integer.MAX_VALUE : -1;
            }
         } else {
            int limit = this.cpuRailLimit(f.rail);
            return limit > 0 ? limit : -1;
         }
      } else {
         return -1;
      }
   }

   @Override
   public int value(BiosSetup.Field f) {
      if (f.gpuSlot() >= 0) {
         return this.gpuValue(f.gpuSlot(), f.clockField());
      } else if (!this.blade.catalogBoard() || f != BiosSetup.Field.CPU_A && f != BiosSetup.Field.CPU_B) {
         if (f.rail >= 0) {
            return this.tuning.supply(!this.blade.z(), this.rails(), f.rail) - 1;
         } else {
            switch (f) {
               case FSB:
                  return this.bus() - 1;
               case CLOCK:
                  return this.multiplier() - 1;
               case DRAM:
                  return this.blade.catalogBoard() ? this.displayedMemoryRate() - 1 : this.tuning.value(f);
               case GPU:
               case GPU_MEMORY:
                  return this.tuning.value(f);
               case ENTRY:
                  return this.entry;
               case RAID:
               default:
                  return 0;
               case DRIVE:
                  return this.blade.boot;
            }
         }
      } else {
         return this.cpuRail(f.rail) - 1;
      }
   }

   @Override
   public String describe(BiosSetup.Field f, int n) {
      if (f.gpuSlot() >= 0) {
         return ClockTuning.describe(f.clockField(), n, this.bus(), this.base());
      } else if (f.rail >= 0) {
         return n + 1 + " RF/t";
      } else if (f == BiosSetup.Field.DRAM && this.blade.catalogBoard()) {
         return n + 1 + " MT/s";
      } else {
         switch (f) {
            case FSB:
               return n + 1 + " MHz";
            case CLOCK:
               return (n + 1) / 10.0 + "x";
            case DRAM:
            case GPU:
            case GPU_MEMORY:
               return ClockTuning.describe(f, n, this.bus(), this.base());
            case ENTRY:
               return BootDrive.label(this.blade.drive(), n);
            case RAID:
               return n == 0 ? "Cancel" : "Drive " + n + " (blank pair)";
            case DRIVE:
               if (StripedDrive.get(this.blade.logicalDrive(n)) != null) {
                  return "Drive " + (n + 1) + " - RAID 0";
               } else {
                  if (StripedDrive.member(this.blade.parts.getStackInSlot(StorageLayout.slot(n))) != null) {
                     return "Bay " + (n + 1) + " - array member";
                  }

                  return "Drive " + (n + 1) + (this.blade.parts.getStackInSlot(StorageLayout.slot(n)).isEmpty() ? " - empty" : "");
               }
            case DEFAULTS:
               return n == 0 ? "Cancel" : "Restore";
            default:
               return "";
         }
      }
   }

   @Override
   public String label(BiosSetup.Field f) {
      if (this.blade.catalogBoard() && f == BiosSetup.Field.CLOCK) {
         return "Shared CPU multiplier";
      } else if (f == BiosSetup.Field.DRAM && this.blade.catalogBoard()) {
         String family = HardwareItems.spec(this.blade.board(), "Memory Type").split(" ", 2)[0];
         return !family.isEmpty() && !family.equals("N/A") ? family + " clock" : "Memory clock";
      } else {
         return BiosSetup.Hardware.super.label(f);
      }
   }

   @Override
   public void apply(BiosSetup.Field f, int n) {
      String var10000 = Numa.rackError(this, f);
      if (var10000 != null) {
         this.status = var10000;
         BoardSettings.save(this.blade);
      } else {
         this.status = "Setting saved.";
         if (f.gpuSlot() >= 0) {
            if (this.choices(f) > 0) {
               int[] settings = f.clockField() == BiosSetup.Field.GPU ? this.gpuCore : this.gpuMemory;
               settings[f.gpuSlot()] = n + 1;
               this.blade.markChanged();
            }

            BoardSettings.save(this.blade);
         } else {
            label132: {
               if (f.rail >= 0) {
                  this.tuning.setSupply(this.blade.catalogBoard() || !this.blade.z(), f.rail, n + 1);
               } else {
                  switch (f) {
                     case FSB:
                        if (!this.lockedBus()) {
                           this.fsb = n + 1;
                        }
                        break;
                     case CLOCK:
                        this.ratio = n + 1;
                        break;
                     case DRAM:
                        if (this.blade.catalogBoard()) {
                           this.memoryTarget = n + 1;
                           this.memoryReferenceBus = this.bus();
                        } else {
                           this.tuning.apply(f, n);
                        }
                        break;
                     case GPU:
                     case GPU_MEMORY:
                        this.tuning.apply(f, n);
                        break;
                     case ENTRY:
                        this.entry = n;
                        break;
                     case RAID:
                        if (n == 0) {
                           BoardSettings.save(this.blade);
                           return;
                        }

                        try {
                           StripedDrive.create(this.blade.parts.getStackInSlot(19 + this.blade.boot), this.blade.parts.getStackInSlot(19 + n - 1));
                           this.status = "RAID 0 created.";
                        } catch (IllegalArgumentException var4) {
                           this.status = var4.getMessage();
                        }
                        break;
                     case DRIVE:
                        this.blade.boot = n;
                        break;
                     case DEFAULTS:
                        this.restoreDefaults();
                        break;
                     case OFF:
                        this.blade.power();
                        BoardSettings.save(this.blade);
                        return;
                     case EEPROM:
                     case DISK:
                     case OPTICAL:
                        try {
                           if (this.blade.catalogBoard()
                              ? !this.blade.catalogStable()
                              : !this.tuning.stable(!this.blade.z(), this.rails(), this.bus(), this.base(), this.multiplier())) {
                              this.blade.power();
                              this.status = "Powered down: unstable clocks.";
                              break label132;
                           }

                           if (this.blade.rack.stored < this.blade.rack.demand()) {
                              throw new IllegalStateException(this.blade.rack.powerWarning());
                           }

                           if (f == BiosSetup.Field.OPTICAL) {
                              this.disc = this.medium();
                              if (this.disc.isEmpty()) {
                                 throw new IllegalStateException("Insert an M-Disc in a connected reader.");
                              }

                              byte[] var7 = new InstallationCD(IndustrialOC.media(this.disc)).system();
                              DriveSounds.boot(this.blade.vm);
                              byte[] system = var7;
                              if (system == null) {
                                 this.optical = true;
                                 this.submit("boot");
                              } else {
                                 this.start(system, true);
                              }
                           } else {
                              if (f == BiosSetup.Field.EEPROM) {
                                 BootAssembly.boot(AssemblyEeprom.image(ItemStack.EMPTY), this.blade.threads());
                              }

                              if (!BootDrive.occupied(this.blade.drive()) && !BootDrive.present(this.blade.drive(), this.entry)) {
                                 this.status = "No boot volume. Boot optical media to install an OS.";
                              } else {
                                 this.start(BootDrive.read(this.blade.drive(), this.entry), false);
                              }
                           }
                        } catch (Exception var5) {
                           this.status = String.valueOf(var5.getMessage());
                        }
                  }
               }

               this.blade.markChanged();
               BoardSettings.save(this.blade);
               return;
            }

            BoardSettings.save(this.blade);
         }
      }
   }

   void start(byte[] image, boolean media) throws Exception {
      if (media) {
         this.blade.vm.coldBootOptical(image, this.blade.threads());
      } else {
         this.blade.vm.coldBootDisk(image, this.blade.threads());
      }

      this.blade.vm.bindDrive(this.blade.drive(), this.entry);
      this.blade.vm.power();
      this.open = false;
   }

   ItemStack medium() {
      for (BlockPos p : FireWire.devices(this.blade)) {
         if (this.blade.rack.getLevel().getBlockEntity(p) instanceof RecordDeck.Port tray && !tray.doorOpen() && MDisc.readable(tray.medium())) {
            DriveSounds.source(this.blade.vm, tray, false);
            return tray.medium();
         }
      }

      for (BlockPos origin : new BlockPos[]{this.blade.rack.getBlockPos(), this.blade.rack.getBlockPos().above()}) {
         for (BlockPos px : BusCable.ports(this.blade.rack.getLevel(), origin, IndustrialOC.ADAPTER)) {
            for (Direction face : Direction.values()) {
               BlockPos at = px.relative(face);
               if (this.blade.rack.getLevel().hasChunkAt(at)
                  && this.blade.rack.getLevel().getBlockEntity(at) instanceof RecordDeck.Port tray
                  && !tray.doorOpen()
                  && MDisc.readable(tray.medium())) {
                  DriveSounds.source(this.blade.vm, tray, false);
                  return tray.medium();
               }
            }
         }
      }

      return ItemStack.EMPTY;
   }

   void submit(String cmd) {
      if (this.task == null) {
         if (this.disc != this.medium()) {
            this.show();
            this.status = "Optical media changed.";
         } else {
            int bays = 0;

            for (int i = 0; i < this.blade.slots(19); i++) {
               if (!NetBoot.installer(this.blade, i).isEmpty()) {
                  bays |= 1 << i;
               }
            }

            this.target = this.selected < 0 ? ItemStack.EMPTY : NetBoot.installer(this.blade, this.selected);
            this.snapshot = (byte[])BootDrive.blocks(this.target).clone();

            try {
               this.task = CaseWasm.runCD(
                  IndustrialOC.media(this.disc),
                  MDisc.savedUsage(this.disc),
                  cmd,
                  bays,
                  this.selected,
                  this.snapshot,
                  BootDrive.occupied(this.target),
                  BootDrive.capacity(this.target)
               );
               this.status = "Reading disc...";
            } catch (RuntimeException var4) {
               this.status = var4.getMessage();
            }
         }
      }
   }

   void tick() {
      Post.tick(this);
      if (this.task != null && InstallIo.ready(this.task, this.blade.vm, this.target, this.snapshot)) {
         try {
            InstallationCD.Reply r = this.task.get();
            if (this.disc != this.medium()) {
               throw new IllegalStateException("Installer disc changed.");
            }

            if (r.code != 0) {
               throw new IllegalStateException(r.output.isEmpty() ? "Installer exited with status " + r.code : r.output);
            }

            if (r.writes != null) {
               if (r.target != this.selected
                  || this.selected < 0
                  || this.target != NetBoot.installer(this.blade, this.selected)
                  || this.target.isEmpty()
                  || !Arrays.equals(this.snapshot, BootDrive.blocks(this.target))) {
                  throw new IllegalStateException("Drive changed.");
               }

               BootDrive.commit(this.target, r.writes);
            }

            this.selected = r.target;
            this.status = r.output;
            this.blade.markChanged();
         } catch (Exception var5) {
            this.status = String.valueOf(var5.getMessage());
         } finally {
            this.task = null;
            this.snapshot = null;
         }
      }
   }

   String[] lines() {
      if (this.optical) {
         return ("M-Disc installer (numbered chassis drives)\n" + this.status + "\n> " + this.line + "_").split("\n");
      } else {
         String memory = this.blade.memory() + " KiB installed RAM";
         if (this.blade.catalogBoard()) {
            memory = memory + String.format(Locale.ROOT, " @ %.2f MT/s", this.actualMemoryRate());
         }

         if (!this.blade.catalogBoard()) {
            return this.menu
               .lines(
                  this,
                  new String[]{
                     HardwareItems.displayName(this.blade.parts.getStackInSlot(0)),
                     this.blade.threads() + " logical CPUs",
                     memory,
                     "Assembly EEPROM: onboard",
                     "Rack unit " + (this.blade.bay + 1)
                  },
                  this.status
               );
         } else {
            ArrayList<String> info = new ArrayList<>();
            info.add(HardwareItems.displayName(this.blade.parts.getStackInSlot(0)));
            info.add(memory);
            info.add(this.blade.runningRF() + " / " + this.blade.powerCapacity() + " RF/t");

            for (int slot = 1; slot < 3; slot++) {
               ItemStack cpu = this.blade.parts.getStackInSlot(slot);
               if (!cpu.isEmpty()) {
                  info.add("CPU " + (char)(65 + slot - 1) + ": " + HardwareItems.displayName(cpu));
                  info.add(
                     String.format(
                        Locale.ROOT,
                        "  %.1f MHz   %d / %d RF/t",
                        (double)this.bus() * Processor.displayRatio(this, slot) / 10.0,
                        this.blade.cpuDraw(slot),
                        this.cpuRail(slot)
                     )
                  );
               }
            }

            Item render = this.blade.renderCard();
            boolean scanout = false;
            int linked = 0;

            for (int slotx = 0; slotx < this.blade.slots(11); slotx++) {
               ItemStack stack = this.blade.parts.getStackInSlot(11 + slotx);
               if (stack.getItem() instanceof GraphicsCard gpu) {
                  boolean activeDisplay = gpu.displayOutput && !scanout;
                  scanout |= activeDisplay;
                  boolean activeRender = gpu == render && linked < gpu.linkLimit;
                  if (activeRender) {
                     linked++;
                  }

                  String role = activeRender ? (activeDisplay ? "R+D" : "R") : (activeDisplay ? "D" : "-");
                  info.add("GPU " + (slotx + 1) + " " + role + " " + HardwareItems.displayName(stack));
               }
            }

            info.add("R Render  D Display  - Standby");
            return this.menu.lines(this, info.toArray(String[]::new), this.status);
         }
      }
   }

   @Override
   public ItemStack physical(int var1) {
      return this.blade.physicalDrive(var1);
   }
}
