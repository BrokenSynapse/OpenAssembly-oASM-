package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.ItemStackHandler;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import li.cil.oc.api.Driver;
import li.cil.oc.api.Items;
import li.cil.oc.api.component.RackBusConnectable;
import li.cil.oc.api.detail.ItemInfo;
import li.cil.oc.api.driver.DriverItem;
import li.cil.oc.api.driver.item.Memory;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.machine.Machine;
import li.cil.oc.api.machine.MachineHost;
import li.cil.oc.api.network.Component;
import li.cil.oc.api.network.ManagedEnvironment;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Visibility;

import org.apache.logging.log4j.LogManager;

public final class IndustrialCase extends PoweredHardware implements MachineHost, WasmHost {
   public IndustrialCase(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(IndustrialCase.class),bp,state);}
   private Node mountedFloppy;
   static final String[] SLOTS = new String[]{
      "motherboard",
      "cpu",
      "cpu",
      "memory",
      "memory",
      "card",
      "card",
      "card",
      "card",
      "component_bus",
      "hdd",
      "hdd",
      "eeprom",
      "eeprom",
      "floppy",
      "component_bus",
      "component_bus",
      "memory",
      "memory",
      "hdd",
      "hdd"
   };
   private static final int BIOS_A = 12;
   private static final int BIOS_B = 13;
   private final ManagedEnvironment[] devices = new ManagedEnvironment[SLOTS.length];
   private final DriverItem[] drivers = new DriverItem[SLOTS.length];
   private final ItemStack[] mounted = new ItemStack[SLOTS.length];
   final CaseWasm wasm = new CaseWasm();
   private final WasmConsole console = new WasmConsole(this);
   private static final Map<Level, Set<IndustrialCase>> interactive = new WeakHashMap<>();
   private Machine machine;
   private CompoundTag savedMachine;
   private final IndustrialCase.Worker worker = new IndustrialCase.Worker();
   private SharedRam sharedRam;
   private CompoundTag savedMailbox = new CompoundTag();
   private byte[] savedRam = new byte[0];
   private ManagedEnvironment copiedBios;
   private CompoundTag copiedBiosState;
   private boolean primaryWasRunning;
   final RelayInternet relayInternet = new RelayInternet();
   private boolean rebuilding = true;
   private boolean loadingBoard;
   private final ItemStackHandler inventory = new ItemStackHandler(SLOTS.length) {
      {
         Objects.requireNonNull(IndustrialCase.this);
      }

      public int getSlotLimit(int slot) {
         return 1;
      }

      public boolean isItemValid(int slot, ItemStack stack) {
         return IndustrialCase.this.accepts(slot, stack);
      }

      public void setStackInSlot(int slot, ItemStack stack) {
         if (!IndustrialCase.this.loadingBoard && IndustrialCase.this.level != null && !IndustrialCase.this.level.isClientSide) {
            IndustrialCase.this.prepareChange(slot);
         }

         super.setStackInSlot(slot, stack);
      }

      public ItemStack extractItem(int slot, int amount, boolean simulate) {
         if (!simulate
            && IndustrialCase.this.level != null
            && !IndustrialCase.this.level.isClientSide
            && amount > 0
            && !this.getStackInSlot(slot).isEmpty()) {
            IndustrialCase.this.prepareChange(slot);
         }

         return super.extractItem(slot, amount, simulate);
      }

      protected void onContentsChanged(int slot) {
         if (!IndustrialCase.this.loadingBoard && IndustrialCase.this.level != null && !IndustrialCase.this.level.isClientSide) {
            if (slot == 0) {
               IndustrialCase.this.installBoard();
            } else {
               IndustrialCase.this.populateBoard();
            }

            IndustrialCase.this.rebuilding = true;
            IndustrialCase.this.setChanged();
         }
      }
   };
   private static final int[][] SERVER_SLOTS = new int[][]{
      {5, 6, 1, 9, 3, 4, 10, 11, 12}, {5, 6, 1, 9, 15, 3, 4, 17, 10, 11, 19, 7, 12}, {5, 6, 1, 9, 15, 16, 3, 4, 17, 18, 10, 11, 19, 20, 7, 8, 12}
   };
   private final StripedDrive.Controller raid = new StripedDrive.Controller();
   private static final int[] BOOT_SLOTS = new int[]{10, 11, 19, 20};
   private int bootDrive;
   private int bootEntry;
   private boolean biosSetup;
   private boolean controller;
   private int postTicks;
   final OpticalPort optical = new OpticalPort();
   final FloppyVolume floppy = new FloppyVolume();
   private boolean opticalBoot;
   private int installBay = -1;
   private ItemStack selectedDisk = ItemStack.EMPTY;
   private Future<InstallationCD.Reply> cdTask;
   private ItemStack[] listedDisks;
   private byte[] opticalDiskSnapshot;
   private String cdMessage = "";
   private ItemStack bootDisc = ItemStack.EMPTY;
   int clockHalfSteps = 2;
   private final BiosSetup bios = new BiosSetup(true, true);
   int biosScale = 3;
   int consoleScale = 3;
   int pixelTextScale = 2;
   private int fsb = 66;
   private int ratio = 45;
   private int s2Fsb = 133;
   private int s2Ratio = 20;
   private final ClockTuning tuning = new ClockTuning();
   private final BiosSetup.Hardware biosHardware = new BiosSetup.Hardware() {
      {
         Objects.requireNonNull(IndustrialCase.this);
      }

      @Override
      public int choices(BiosSetup.Field f) {
         if (f.rail >= 0) {
            return IndustrialCase.this.clockedPower() && ClockTuning.installed(IndustrialCase.this.inventory, f.rail) ? Integer.MAX_VALUE : -1;
         } else if (ClockTuning.handles(f)) {
            return ClockTuning.choices(f);
         } else if (f == BiosSetup.Field.FSB) {
            return !IndustrialCase.this.socket370() && !IndustrialCase.this.s2() ? 1 : Integer.MAX_VALUE;
         } else if (f != BiosSetup.Field.CLOCK || !IndustrialCase.this.socket370() && !IndustrialCase.this.s2()) {
            switch (f) {
               case DEFAULTS:
                  return 2;
               case RAID:
                  return IndustrialCase.BOOT_SLOTS.length + 1;
               case DRIVE:
                  return IndustrialCase.BOOT_SLOTS.length;
               case ENTRY:
               case CLOCK:
                  return 4;
               default:
                  return 0;
            }
         } else {
            return Integer.MAX_VALUE;
         }
      }

      @Override
      public int value(BiosSetup.Field f) {
         if (f.rail >= 0) {
            return IndustrialCase.this.tuning.supply(IndustrialCase.this.s2(), IndustrialCase.this.inventory, f.rail) - 1;
         } else if (ClockTuning.handles(f)) {
            return IndustrialCase.this.tuning.value(f);
         } else if (f == BiosSetup.Field.FSB) {
            return IndustrialCase.this.socket370() ? IndustrialCase.this.fsb - 1 : (IndustrialCase.this.s2() ? IndustrialCase.this.s2Fsb - 1 : 0);
         } else if (f != BiosSetup.Field.CLOCK || !IndustrialCase.this.socket370() && !IndustrialCase.this.s2()) {
            switch (f) {
               case DEFAULTS:
                  return 2;
               case RAID:
               default:
                  return 0;
               case DRIVE:
                  return IndustrialCase.this.bootDrive;
               case ENTRY:
                  return IndustrialCase.this.bootEntry;
               case CLOCK:
                  return IndustrialCase.this.clockHalfSteps - 1;
            }
         } else {
            return (IndustrialCase.this.socket370() ? IndustrialCase.this.ratio : IndustrialCase.this.s2Ratio) - 1;
         }
      }

      @Override
      public String describe(BiosSetup.Field f, int n) {
         if (f.rail >= 0) {
            return n + 1 + " RF/t";
         } else if (ClockTuning.handles(f)) {
            return ClockTuning.describe(
               f,
               n,
               IndustrialCase.this.s2() ? IndustrialCase.this.s2Fsb : (IndustrialCase.this.socket370() ? IndustrialCase.this.fsb : 66),
               IndustrialCase.this.s2() ? 133 : 66
            );
         } else if (f != BiosSetup.Field.FSB) {
            if (f == BiosSetup.Field.DEFAULTS) {
               return n == 0 ? "Cancel" : "Restore";
            } else if (f == BiosSetup.Field.CLOCK) {
               return (n + 1) / (IndustrialCase.this.clockedPower() ? 10.0 : 2.0) + "x";
            } else if (f == BiosSetup.Field.RAID) {
               return n == 0 ? "Cancel" : "Drive " + n + " (blank pair)";
            } else if (f == BiosSetup.Field.DRIVE && StripedDrive.get(IndustrialCase.this.logicalDrive(n)) != null) {
               return "Drive " + (n + 1) + " - RAID 0";
            } else {
               return f == BiosSetup.Field.DRIVE
                  ? "Drive " + (n + 1) + (IndustrialCase.this.logicalDrive(n).isEmpty() ? " - empty" : "")
                  : BootDrive.label(IndustrialCase.this.logicalDrive(IndustrialCase.this.bootDrive), n);
            }
         } else {
            return !IndustrialCase.this.socket370() && !IndustrialCase.this.s2() ? "Fixed" : n + 1 + " MHz";
         }
      }

      @Override
      public void apply(BiosSetup.Field f, int n) {
         if (f.rail >= 0) {
            IndustrialCase.this.tuning.setSupply(IndustrialCase.this.s2(), f.rail, n + 1);
            IndustrialCase.this.setChanged();
         } else {
            switch (f) {
               case DEFAULTS:
                  IndustrialCase.this.resetSetup();
                  return;
               case RAID:
                  if (n == 0) {
                     return;
                  }

                  try {
                     StripedDrive.create(
                        IndustrialCase.this.inventory.getStackInSlot(IndustrialCase.BOOT_SLOTS[IndustrialCase.this.bootDrive]),
                        IndustrialCase.this.inventory.getStackInSlot(IndustrialCase.BOOT_SLOTS[n - 1])
                     );
                     IndustrialCase.this.biosMessage = "RAID 0 created.";
                     IndustrialCase.this.setChanged();
                  } catch (IllegalArgumentException var4) {
                     IndustrialCase.this.biosMessage = var4.getMessage();
                  }

                  return;
               case DRIVE:
                  IndustrialCase.this.bootDrive = n;
                  break;
               case ENTRY:
                  IndustrialCase.this.bootEntry = n;
                  break;
               case CLOCK:
                  if (IndustrialCase.this.socket370()) {
                     IndustrialCase.this.ratio = n + 1;
                  } else if (IndustrialCase.this.s2()) {
                     IndustrialCase.this.s2Ratio = n + 1;
                  } else {
                     IndustrialCase.this.clockHalfSteps = n + 1;
                  }
                  break;
               case GPU:
               case GPU_MEMORY:
               case DRAM:
                  IndustrialCase.this.tuning.apply(f, n);
                  break;
               case FSB:
                  if (IndustrialCase.this.socket370()) {
                     IndustrialCase.this.fsb = n + 1;
                  } else if (IndustrialCase.this.s2()) {
                     IndustrialCase.this.s2Fsb = n + 1;
                  }
                  break;
               case OFF:
                  IndustrialCase.this.toggle();
                  return;
               default:
                  IndustrialCase.this.bootAction(f);
                  return;
            }

            IndustrialCase.this.biosMessage = "Setting saved.";
            IndustrialCase.this.setChanged();
         }
      }

      @Override
      public ItemStack physical(int var1) {
         return IndustrialCase.this.physicalDrive(var1);
      }
   };
   private String biosMessage = "";
   private final BootAssembly.State controllerState = new BootAssembly.State();
   private final byte[] outputs = new byte[6];
   private final BootAssembly.Pins pins = new BootAssembly.Pins() {
      {
         Objects.requireNonNull(IndustrialCase.this);
      }

      @Override
      public int read(int side) {
         Direction face = Direction.values()[side];
         return IndustrialCase.this.level.getSignal(IndustrialCase.this.worldPosition.relative(face), face);
      }

      @Override
      public void write(int side, int level) {
         if (IndustrialCase.this.outputs[side] != level) {
            IndustrialCase.this.outputs[side] = (byte)level;
            IndustrialCase.this.setChanged();
            IndustrialCase.this.level.updateNeighborsAt(IndustrialCase.this.worldPosition, IndustrialCase.this.getBlockState().getBlock());
         }
      }
   };

   ItemStack physicalDrive(int i) {
      return this.inventory.getStackInSlot(BOOT_SLOTS[i]);
   }

   boolean hasDisplayController() {
      return IocClock.hasDisplayController(this.inventory, this.socket370() ? 7 : 8);
   }

   @Override
   public Map<String, PeripheralCalls.Endpoint> discover() throws Exception {
      return CasePeripherals.discover(this);
   }

   @Override
   public MinecraftServer simulationServer() {
      return this.level == null ? null : this.level.getServer();
   }

   @Override
   public boolean onSimulationThread() {
      return this.level != null
         && !this.level.isClientSide
         && this.level.getServer() != null
         && this.level.getServer().isSameThread();
   }

   @Override
   public IocClock clock(long uptime) {
      IocClock c = new IocClock(this.level.getGameTime(), uptime, this.cpuTier(1), this.cpuTier(2), this.clockHalfSteps, this.installedKib());
      c.scanGraphics(this.inventory, this.socket370() ? 7 : 8);
      if (this.socket370()) {
         c.socket370(this.fsb, this.ratio);
      } else if (this.s2()) {
         c.a = (long)Math.min((double)IocClock.maxCoreFuel, IocClock.t4Budget * (this.s2Fsb / 133.0) * (this.s2Ratio / 20.0));
         c.b = c.a;
      }

      if (this.s2() || this.socket370()) {
         c.setPackages(this.inventory.getStackInSlot(1), this.inventory.getStackInSlot(2), this.socket370() ? this.fsb * this.ratio : this.s2Fsb * this.s2Ratio);
      }

      this.tuning.applyClocks(c, this.s2() ? this.s2Fsb : (this.socket370() ? this.fsb : 66), this.s2() ? 133 : 66);
      c.describeCpu(
         this.inventory.getStackInSlot(1),
         this.inventory.getStackInSlot(2),
         this.socket370() ? this.fsb * this.ratio : (this.s2() ? this.s2Fsb * this.s2Ratio : 0)
      );
      c.pixelScale = this.pixelTextScale;
      if (c.videoBytes > 0) {
         c.pixelHeading = this.bootName();
      }

      Numa.adjust(c, this.inventory, null);
      return c;
   }

   @Override
   public boolean floppyWritable() {
      return this.floppy.writable();
   }

   @Override
   public MediaView mountMedia() {
      this.mountedFloppy = this.floppy.identity();
      return this.optical.view(this);
   }

   @Override
   public int commitMedia(MediaView mounted, int command, byte[] data) {
      if (command == 6) {
         this.floppy.invalidate();
      }

      int result = command == 6
         ? 1
         : (command == 1 ? this.floppy.put(this, this.mountedFloppy, data) : this.optical.apply(this, (OpticalPort.View)mounted, command, data));
      this.wasm.floppy = this.floppy.refresh(this);
      return result;
   }

   @Override
   public void requestInputFlush() {
      if (this.level != null && !this.level.isClientSide) {
         interactive.computeIfAbsent(this.level, w -> new HashSet<>()).add(this);
      }
   }

   static void flushInput(Level world) {
      Set<IndustrialCase> machines = interactive.remove(world);
      if (machines != null) {
         for (IndustrialCase machine : machines) {
            if (!machine.isRemoved()
               && world.hasChunkAt(machine.worldPosition)
               && world.getBlockEntity(machine.worldPosition) == machine
               && machine.wasm.active()
               && !machine.setupOpen()
               && machine.wasm.collectInput()) {
               machine.setChanged();
               machine.console.update();
            }
         }
      }
   }

   @Override
   ItemStackHandler inventory() {
      return this.inventory;
   }

   @Override
   boolean accepts(int slot, ItemStack stack) {
      if (!stack.isEmpty() && stack.getItem() != IndustrialOC.VM_MEMORY && !this.running()) {
         return slot == 0 ? this.boardTier(stack) > 0 : this.supports(slot, stack);
      } else {
         return false;
      }
   }

   int boardTier(ItemStack board) {
      if (board.isEmpty()) {
         return 0;
      } else if (board.getItem() != IndustrialOC.S370 && board.getItem() != IndustrialOC.BOARD) {
         ItemInfo info = Items.get(board);
         if (info == null) {
            return 0;
         } else {
            String var3 = info.name();
            switch (var3) {
               case "server1":
                  return 1;
               case "server2":
                  return 2;
               case "server3":
                  return 3;
               default:
                  return 0;
            }
         }
      } else {
         return 4;
      }
   }

   int tier() {
      return this.boardTier(this.inventory.getStackInSlot(0));
   }

   private int limit(int slot) {
      int tier = this.tier();
      if (tier == 4) {
         if (!this.socket370() || slot != 2 && slot != 18 && slot != 8) {
            if (slot == 2) {
               return Integer.MAX_VALUE;
            } else if (slot == 9) {
               return -1;
            } else {
               for (int position : SERVER_SLOTS[2]) {
                  if (position == slot) {
                     return Integer.MAX_VALUE;
                  }
               }

               return -1;
            }
         } else {
            return -1;
         }
      } else if (tier == 0) {
         return -1;
      } else {
         for (int positionx : SERVER_SLOTS[tier - 1]) {
            if (positionx == slot) {
               if (slot == 12) {
                  return Integer.MAX_VALUE;
               }

               if (tier != 1 && slot != 7 && slot != 8 && (tier != 2 || slot != 6)) {
                  return 2;
               }

               return 1;
            }
         }

         return -1;
      }
   }

   boolean enabled(int slot) {
      return slot == 0 || this.limit(slot) >= 0;
   }

   private boolean supports(int slot, ItemStack stack) {
      if (stack.isEmpty() || stack.getItem() == IndustrialOC.VM_MEMORY) {
         return false;
      } else if (this.socket370() && slot == 1 && stack.getItem() != IndustrialOC.BITMAX) {
         return false;
      } else if (stack.getItem() == IndustrialOC.BITMAX && !this.socket370()) {
         return false;
      } else if ((stack.getItem() == IndustrialOC.BUFFERED || stack.getItem() == IndustrialOC.TIMAX)
         && this.inventory.getStackInSlot(0).getItem() != IndustrialOC.BOARD) {
         return false;
      } else if (OcRackCard.isInternetCard(stack)) {
         return false;
      } else {
         DriverItem driver = Driver.driverFor(stack);
         return driver != null && this.enabled(slot) && SLOTS[slot].equals(driver.slot(stack)) && driver.tier(stack) <= this.limit(slot);
      }
   }

   void recoverLegacyParts(Player player) {
      if (!player.level().isClientSide && this.tier() == 4) {
         for (int index : new int[]{9, 13, 14}) {
            if (!this.inventory.getStackInSlot(index).isEmpty()) {
               ItemStack part = this.inventory.extractItem(index, 1, false);
               if (index == 9 && this.inventory.getStackInSlot(15).isEmpty()) {
                  this.inventory.setStackInSlot(15, part);
               } else if (!player.getInventory().add(part)) {
                  player.drop(part,false);
               }
            }
         }
      }
   }

   private void prepareChange(int slot) {
      if (this.machine != null && this.machine.isRunning()) {
         this.machine.stop();
      }

      if (this.worker.vm != null && this.worker.vm.isRunning()) {
         this.worker.vm.stop();
      }

      if (slot == 0) {
         this.populateBoard();
      } else {
         this.saveDevice(slot);
      }
   }

   void populateBoard() {
      ItemStack board = this.inventory.getStackInSlot(0);
      if (!board.isEmpty()) {
         CompoundTag contents = new CompoundTag();

         for (int i = 1; i < SLOTS.length; i++) {
            this.saveDevice(i);
            ItemStack stack = this.inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
               contents.put(Integer.toString(i), stack.save(new CompoundTag()));
            }
         }

         int tier = this.boardTier(board);
         if (tier >= 1 && tier <= 3) {
            ListTag list = new ListTag();
            int[] map = SERVER_SLOTS[tier - 1];

            for (int index = 0; index < map.length; index++) {
               String key = Integer.toString(map[index]);
               if (contents.contains(key)) {
                  CompoundTag entry = new CompoundTag();
                  entry.putByte("slot", (byte)index);
                  entry.put("item", contents.getCompound(key));
                  list.add(entry);
               }
            }

            board.addTagElement("oc:items", list);
         } else {
            board.addTagElement("IndustrialComponents", contents);
            this.saveCopiedBios();
            if (this.copiedBiosState != null) {
               board.addTagElement("WorkerBios", this.copiedBiosState.copy());
            }
         }
      }
   }

   private void installBoard() {
      this.loadingBoard = true;

      try {
         ItemStack board = this.inventory.getStackInSlot(0);
         CompoundTag contents = board.hasTag() ? board.getTag().getCompound("IndustrialComponents") : new CompoundTag();
         int tier = this.boardTier(board);
         if (tier >= 1 && tier <= 3 && board.hasTag()) {
            contents = new CompoundTag();
            int[] map = SERVER_SLOTS[tier - 1];
            ListTag list = board.getTag().getList("oc:items", 10);

            for (int i = 0; i < list.size(); i++) {
               CompoundTag entry = list.getCompound(i);
               int index = entry.contains("slot") ? entry.getByte("slot") : i;
               if (index >= 0 && index < map.length) {
                  contents.put(Integer.toString(map[index]), entry.contains("slot") ? entry.getCompound("item") : entry);
               }
            }
         }

         this.worker.saved = null;

         for (int ix = 1; ix < SLOTS.length; ix++) {
            this.inventory.setStackInSlot(ix, ItemStack.of(contents.getCompound(Integer.toString(ix))));
         }

         if (this.copiedBios != null) {
            this.copiedBios.node().remove();
            this.copiedBios = null;
         }

         this.copiedBiosState = board.hasTag() && board.getTag().contains("WorkerBios", 10)
            ? board.getTag().getCompound("WorkerBios").copy()
            : null;
         this.savedMailbox = new CompoundTag();
         if (this.sharedRam != null) {
            this.sharedRam.resize(0);
            this.sharedRam.loadMailbox(this.savedMailbox);
         }

         this.savedRam = new byte[0];
      } finally {
         this.loadingBoard = false;
      }
   }

   private void saveDevice(int i) {
      if (this.devices[i] != null && this.drivers[i] != null && this.mounted[i] != null && !this.mounted[i].isEmpty()) {
         this.devices[i].saveData(this.drivers[i].dataTag(this.mounted[i]));
      }
   }

   private void connectDevices() {
      this.clearDevices();
      boolean dual = this.dual();
      if (dual) {
         this.node().connect(this.worker.machine().node());
         if (this.sharedRam == null) {
            this.sharedRam = new SharedRam(this);
            this.sharedRam.load(this.savedRam);
            this.sharedRam.loadMailbox(this.savedMailbox);
            this.savedMailbox = new CompoundTag();
            this.savedRam = new byte[0];
         }

         this.sharedRam.resize(this.sharedKib() * 1024);
         this.node().connect(this.sharedRam.node());
         this.worker.machine().node().connect(this.sharedRam.node());
      } else {
         if (this.sharedRam != null) {
            this.sharedRam.node().remove();
            this.sharedRam = null;
         }

         this.worker.detach();
      }

      for (int i = 1; i < SLOTS.length; i++) {
         ItemStack stack = this.inventory.getStackInSlot(i);
         if (!stack.isEmpty()) {
            DriverItem driver = Driver.driverFor(stack);
            if (this.supports(i, stack) && (i != 13 || dual)) {
               MachineHost host = (MachineHost)(i == 13 ? this.worker : this);
               ManagedEnvironment component = driver.createEnvironment(stack, host);
               if (component != null && component.node() != null) {
                  component.loadData(driver.dataTag(stack));
                  this.devices[i] = component;
                  this.drivers[i] = driver;
                  this.mounted[i] = stack;
                  if ((i == 12 || i == 13) && component.node() instanceof Component) {
                     ((Component)component.node()).setVisibility(Visibility.Neighbors);
                  }

                  host.machine().node().connect(component.node());
                  if (dual && i != 12 && i != 13) {
                     this.worker.machine().node().connect(component.node());
                  }
               }
            }
         }
      }

      if (dual && this.devices[13] == null) {
         this.connectCopiedBios();
      }

      this.machine.onHostChanged();
      if (dual) {
         this.worker.machine().onHostChanged();
      }

      this.rebuilding = false;
   }

   private void connectCopiedBios() {
      ItemStack original = this.inventory.getStackInSlot(12);
      if (!original.isEmpty()) {
         DriverItem driver = Driver.driverFor(original);
         if (driver != null) {
            ItemStack clone = original.copy();
            ManagedEnvironment bios = driver.createEnvironment(clone, this.worker);
            if (bios != null && bios.node() instanceof Component) {
               CompoundTag data = this.copiedBiosState;
               if (data == null) {
                  data = driver.dataTag(original).copy();
                  data.remove("node");
                  data.remove("address");
               }

               data = data.copy();
               data.putByteArray("oc:eeprom", WorkerFirmware.CODE);
               bios.loadData(data);
               ((Component)bios.node()).setVisibility(Visibility.Neighbors);
               this.copiedBios = bios;
               this.worker.machine().node().connect(bios.node());
            }
         }
      }
   }

   private void saveCopiedBios() {
      if (this.copiedBios != null) {
         this.copiedBiosState = new CompoundTag();
         this.copiedBios.saveData(this.copiedBiosState);
      }
   }

   private void clearDevices() {
      this.relayInternet.clear();
      if (this.copiedBios != null) {
         this.saveCopiedBios();
         this.copiedBios.node().remove();
         this.copiedBios = null;
      }

      for (int i = 1; i < SLOTS.length; i++) {
         if (this.devices[i] != null) {
            this.saveDevice(i);
            this.devices[i].node().remove();
            this.devices[i] = null;
            this.drivers[i] = null;
            this.mounted[i] = null;
         }
      }
   }

   List<RackBusConnectable> rackPorts() {
      List<RackBusConnectable> ports = new ArrayList<>();

      for (ManagedEnvironment device : this.devices) {
         if (device instanceof RackBusConnectable) {
            ports.add((RackBusConnectable)device);
         }
      }

      return ports;
   }

   private ItemStack logicalDrive(int bay) {
      return this.raid.resolve(bay, BOOT_SLOTS.length, i -> this.inventory.getStackInSlot(BOOT_SLOTS[i]));
   }

   boolean opticalBoot() {
      return this.opticalBoot;
   }

   private ItemStack currentDisc() {
      for (BlockPos p : FireWire.devices(this.level, this.worldPosition)) {
         if (this.level.getBlockEntity(p) instanceof RecordDeck.Port port && !port.doorOpen() && MDisc.readable(port.medium())) {
            DriveSounds.source(this.wasm, port, false);
            return port.medium();
         }
      }

      OpticalTray first = null;
      Node host = this.node();
      if (host != null && host.network() != null) {
         for (Node peer : host.network().nodes(host)) {
            if (peer.host() instanceof OpticalTray) {
               OpticalTray tray = (OpticalTray)peer.host();
               if (!tray.trayOpen && MDisc.readable(tray.disc) && (first == null || peer.address().compareTo(first.node().address()) < 0)) {
                  first = tray;
               }
            }
         }
      }

      return first != null ? first.disc : ItemStack.EMPTY;
   }

   private boolean cdLoaded() {
      return !this.currentDisc().isEmpty();
   }

   private int diskMask() {
      int mask = 0;

      for (int i = 0; i < BOOT_SLOTS.length; i++) {
         if (this.logicalDrive(i).getItem() instanceof BootDrive) {
            mask |= 1 << i;
         }
      }

      return mask;
   }

   private String mediaID() {
      return IndustrialOC.media(this.bootDisc);
   }

   String[] cdRows(String input) {
      String[] output = this.cdMessage.split("\\n", -1);
      String[] lines = new String[output.length + 3];
      lines[0] = "M-Disc / " + (this.mediaID().isEmpty() ? "OpenAssembly" : this.mediaID());
      System.arraycopy(output, 0, lines, 1, output.length);
      lines[lines.length - 2] = "> " + input + "_";
      lines[lines.length - 1] = "Ctrl+1: system BIOS";
      return lines;
   }

   private void leaveCD() {
      if (this.cdTask != null) {
         this.cdTask.cancel(false);
      }

      this.cdTask = null;
      this.listedDisks = null;
      this.opticalDiskSnapshot = null;
      this.opticalBoot = false;
      this.bootDisc = ItemStack.EMPTY;
      this.installBay = -1;
      this.selectedDisk = ItemStack.EMPTY;
   }

   void cdCommand(String cmd) {
      if (this.opticalBoot && this.cdTask == null) {
         this.listedDisks = new ItemStack[4];

         for (int i = 0; i < 4; i++) {
            this.listedDisks[i] = this.logicalDrive(i);
         }

         try {
            this.opticalDiskSnapshot = (byte[])BootDrive.blocks(this.selectedDisk).clone();
            this.cdTask = CaseWasm.runCD(
               this.mediaID(),
               MDisc.savedUsage(this.bootDisc),
               cmd,
               this.diskMask(),
               this.installBay,
               this.opticalDiskSnapshot,
               BootDrive.occupied(this.selectedDisk),
               BootDrive.capacity(this.selectedDisk)
            );
            this.cdMessage = "Reading disc...";
         } catch (RejectedExecutionException var3) {
            this.opticalDiskSnapshot = null;
            this.cdMessage = "Drive busy. Retry.";
         }
      }
   }

   private void updateCD() {
      if (this.currentDisc() != this.bootDisc) {
         this.setup();
         this.biosMessage = "M-Disc removed.";
      } else if (this.cdTask != null && InstallIo.ready(this.cdTask, this.wasm, this.selectedDisk, this.opticalDiskSnapshot)) {
         try {
            InstallationCD.Reply r = this.cdTask.get();
            if (r.code != 0) {
               throw new IOException("Guest exited with status " + r.code);
            }

            if (r.target >= 0 && r.target < 4) {
               if (this.listedDisks[r.target] != this.logicalDrive(r.target)) {
                  throw new IOException("Drive changed.");
               }

               if (r.writes != null) {
                  if (this.selectedDisk != this.listedDisks[r.target]) {
                     throw new IOException("Drive changed.");
                  }

                  if (!Arrays.equals(this.opticalDiskSnapshot, BootDrive.blocks(this.selectedDisk))) {
                     throw new IOException("HDD contents changed. Retry the command.");
                  }

                  BootDrive.commit(this.selectedDisk, r.writes);
                  this.populateBoard();
                  this.setChanged();
               }

               this.installBay = r.target;
               this.selectedDisk = this.listedDisks[r.target];
            }

            this.cdMessage = r.output;
         } catch (Exception var5) {
            this.cdMessage = String.valueOf(var5.getCause() == null ? var5.getMessage() : var5.getCause().getMessage());
         } finally {
            this.cdTask = null;
            this.listedDisks = null;
            this.opticalDiskSnapshot = null;
         }
      }
   }

   int cpuTier(int slot) {
      ItemStack cpu = this.inventory.getStackInSlot(slot);
      DriverItem driver = cpu.isEmpty() ? null : Driver.driverFor(cpu);
      return driver == null ? 1 : driver.tier(cpu) + 1;
   }

   void changeConsoleScale(int delta) {
      if (!this.setupOpen() && !this.posting()) {
         this.pixelTextScale = Math.max(-1, Math.min(4, this.pixelTextScale + delta));
         this.consoleScale = Math.max(1, Math.min(4, this.consoleScale + delta));
      } else {
         this.biosScale = Math.max(1, Math.min(4, this.biosScale + delta));
      }

      this.setChanged();
   }

   private boolean socket370() {
      return this.inventory.getStackInSlot(0).getItem() == IndustrialOC.S370;
   }

   private boolean s2() {
      return this.inventory.getStackInSlot(0).getItem() == IndustrialOC.BOARD;
   }

   private int threads() {
      int n = 0;

      for (int i = 1; i <= 2; i++) {
         ItemStack s = this.inventory.getStackInSlot(i);
         if (!s.isEmpty()) {
            n += s.getItem() == IndustrialOC.TIMAX ? 4 : 1;
         }
      }

      return Math.max(1, n);
   }

   private String boardSummary() {
      if (!this.socket370()) {
         return "Board: "
            + (
               this.inventory.getStackInSlot(0).isEmpty()
                  ? "empty"
                  : (this.s2() ? "Socket S2   " + this.s2Fsb + " MHz FSB x " + this.s2Ratio / 10.0 : "server motherboard")
            );
      } else {
         String clock = "Socket Z   " + this.fsb * (this.ratio / 10.0) + " MHz";
         return this.inventory.getStackInSlot(1).isEmpty() ? clock : clock + "   " + this.boardDemand() + " RF/t";
      }
   }

   private boolean clockedPower() {
      return this.socket370() || this.s2();
   }

   private int boardDemand() {
      return this.tuning.total(this.s2(), this.inventory);
   }

   private boolean stableRails() {
      return this.tuning.stable(this.s2(), this.inventory, this.s2() ? this.s2Fsb : this.fsb, this.s2() ? 133 : 66, this.s2() ? this.s2Ratio : this.ratio);
   }

   private boolean post() {
      if (this.tuning.failed) {
         return false;
      } else if (this.clockedPower() && !this.inventory.getStackInSlot(0).isEmpty() && !this.inventory.getStackInSlot(1).isEmpty()) {
         int demand = this.boardDemand();
         if (this.stableRails() && this.hasRF(this.boardDemand())) {
            return true;
         } else {
            this.tuning.failed = true;
            this.setChanged();
            return false;
         }
      } else {
         return true;
      }
   }

   String[] biosRows() {
      return this.tuning.failed
         ? ClockTuning.failure()
         : this.bios
            .lines(
               this.biosHardware,
               new String[]{
                  this.boardSummary(),
                  "Populated CPU sockets: " + (this.supports(1, this.inventory.getStackInSlot(1)) ? (this.dual() ? 2 : 1) : 0),
                  "Installed RAM: " + this.installedKib() + " KiB",
                  "Assembly EEPROM: " + (this.assemblyInstalled() ? "external" : "onboard"),
                  "Optical media: " + (this.cdLoaded() ? "ready" : "empty"),
                  "Selected boot entry: " + (this.mediumPresent() ? "present" : "missing")
               },
               this.biosMessage
            );
   }

   void biosKey(int key) {
      if (!this.tuning.failed) {
         this.bios.key(key, this.biosHardware);
      }
   }

   private void bootAction(BiosSetup.Field action) {
      String var10000 = Numa.check(this.inventory, null);
      if (var10000 != null) {
         this.biosMessage = var10000;
      } else if (!this.post()) {
         this.powerFault();
      } else if (this.tier() != 4 || !this.supports(1, this.inventory.getStackInSlot(1))) {
         this.biosMessage = "POST: T4 board and CPU A required";
      } else if (action != BiosSetup.Field.OPTICAL) {
         if (action == BiosSetup.Field.EEPROM) {
            if (!this.assemblyInstalled() && !this.inventory.getStackInSlot(12).isEmpty()) {
               this.biosMessage = "Remove the external ROM to use onboard firmware.";
               return;
            }

            this.biosSetup = false;
            this.biosMessage = this.startSelected();
         } else {
            try {
               if (this.installedKib() < 1024) {
                  throw new IOException("POST: at least 1024 KiB RAM required");
               }

               this.wasm.coldBootDisk(BootDrive.read(this.logicalDrive(this.bootDrive), this.bootEntry), this.threads());
               this.wasm.bindDrive(this.logicalDrive(this.bootDrive), this.bootEntry);
               this.biosSetup = false;
               this.wasm.power();
            } catch (IOException var3) {
               this.biosMessage = var3.getMessage();
            }
         }

         this.setChanged();
      } else if (!this.cdLoaded()) {
         this.biosMessage = "Insert an M-Disc into a connected optical drive.";
      } else {
         this.leaveCD();
         this.biosSetup = false;
         this.bootDisc = this.currentDisc();

         try {
            byte[] var5 = new InstallationCD(this.mediaID()).system();
            DriveSounds.boot(this.wasm);
            byte[] program = var5;
            if (program != null) {
               this.wasm.coldBootOptical(program, this.threads());
               this.wasm.bindDrive(this.logicalDrive(this.bootDrive), this.bootEntry);
               this.wasm.power();
               this.setChanged();
               return;
            }
         } catch (IOException var4) {
            this.setup();
            this.biosMessage = var4.getMessage();
            return;
         }

         this.opticalBoot = true;
         this.cdCommand("boot");
         this.setChanged();
      }
   }

   void resetSetup() {
      this.bootDrive = this.bootEntry = 0;
      this.tuning.clear();
      this.fsb = 66;
      this.ratio = 45;
      this.s2Fsb = 133;
      this.s2Ratio = 20;
      this.clockHalfSteps = 2;
      this.setup();
      this.biosMessage = "Setup defaults restored.";
   }

   int signal(Direction toward) {
      return this.outputs[toward.get3DDataValue()];
   }

   private void stopController() {
      this.controller = false;

      for (int side = 0; side < 6; side++) {
         this.pins.write(side, 0);
      }

      this.setChanged();
   }

   boolean assemblyInstalled() {
      return this.inventory.getStackInSlot(12).getItem() == IndustrialOC.EEPROM;
   }

   boolean setupOpen() {
      return this.biosSetup;
   }

   boolean posting() {
      return this.postTicks > 0;
   }

   boolean controllerRunning() {
      return this.controller;
   }

   String bootDevice() {
      return "Drive " + (this.bootDrive + 1);
   }

   String bootName() {
      return BootDrive.label(this.logicalDrive(this.bootDrive), this.bootEntry);
   }

   String biosMessage() {
      return this.biosMessage;
   }

   boolean mediumPresent() {
      return BootDrive.present(this.logicalDrive(this.bootDrive), this.bootEntry);
   }

   private void powerFault() {
      this.tuning.failed = false;
      this.setup();
      this.tuning.failed = true;
      this.biosSetup = false;
      this.console.powerOff();
      this.setChanged();
   }

   void setup() {
      if (!this.tuning.failed || this.biosSetup || this.running()) {
         this.bios.open();
         this.relayInternet.clear();
         this.leaveCD();
         this.postTicks = 0;
         if (this.controller) {
            this.stopController();
         }

         if (this.machine != null && this.machine.isRunning()) {
            this.machine.stop();
         }

         if (this.worker.vm != null && this.worker.vm.isRunning()) {
            this.worker.vm.stop();
         }

         if (this.wasm.active()) {
            this.wasm.power();
         }

         this.biosSetup = true;
         this.biosMessage = "";
         this.setChanged();
      }
   }

   void choose(boolean drive) {
      if (this.biosSetup) {
         if (drive) {
            this.bootDrive = (this.bootDrive + 1) % BOOT_SLOTS.length;
         } else {
            this.bootEntry = (this.bootEntry + 1) % 4;
         }

         this.setChanged();
      }
   }

   boolean running() {
      return this.statusBits() != 0;
   }

   int statusBits() {
      if (this.biosSetup || this.opticalBoot || this.controller || this.postTicks > 0) {
         return 1;
      } else if (this.wasm.selected()) {
         return this.wasm.active() ? (!this.wasm.smp() || this.wasm.diskBoot() && this.wasm.diskCores() < 2 ? 1 : 3) : 0;
      } else {
         return (this.machine != null && this.machine.isRunning() ? 1 : 0) | (this.worker.vm != null && this.worker.vm.isRunning() ? 2 : 0);
      }
   }

   String toggle() {
      if (this.biosSetup || this.opticalBoot || this.postTicks > 0 || this.controller || this.wasm.active()) {
         this.leaveCD();
         this.postTicks = 0;
         this.biosSetup = false;
         if (this.controller) {
            this.stopController();
         }

         if (this.wasm.active()) {
            this.wasm.power();
         }

         this.console.powerOff();
         this.setChanged();
         return "Powered down";
      } else if (!this.post()) {
         this.powerFault();
         return "POST halted. Clear CMOS.";
      } else if (this.tier() == 4 && this.inventory.getStackInSlot(12).isEmpty() && !this.running() && !this.wasm.selected()) {
         this.setup();
         if (BootDrive.present(this.logicalDrive(this.bootDrive), this.bootEntry)) {
            this.bootAction(BiosSetup.Field.DISK);
         } else {
            this.biosMessage = "No boot volume. Select a boot device.";
         }

         return this.biosMessage;
      } else if (this.assemblyInstalled() && !this.running() && !this.biosSetup && this.postTicks == 0) {
         this.postTicks = 20;
         this.setChanged();
         return "OpenAssembly POST";
      } else {
         return this.startSelected();
      }
   }

   private String startSelected() {
      String var10000 = Numa.check(this.inventory, null);
      if (var10000 != null) {
         return var10000;
      } else if (!this.post()) {
         this.powerFault();
         return "POST halted. Clear CMOS.";
      } else if (this.inventory.getStackInSlot(0).isEmpty()) {
         return "Insert a server motherboard.";
      } else if (this.controller) {
         this.stopController();
         return "Controller powered down";
      } else {
         ItemStack rom = this.inventory.getStackInSlot(12);
         if (!this.running() && (rom.getItem() == IndustrialOC.EEPROM || this.tier() == 4 && rom.isEmpty())) {
            try {
               if (this.tier() != 4 || !this.supports(1, this.inventory.getStackInSlot(1))) {
                  return "Install a T4 board and CPU A.";
               }

               this.controllerState.pc = this.controllerState.value = 0;
               int cores = this.threads();
               int target = BootAssembly.run(AssemblyEeprom.image(rom), cores, this.controllerState, this.pins);
               this.biosSetup = false;
               if (target == 4) {
                  this.controller = true;
                  this.setChanged();
                  return "EEPROM controller running";
               }

               if (target == 3) {
                  if (!BootDrive.occupied(this.logicalDrive(this.bootDrive)) && !BootDrive.present(this.logicalDrive(this.bootDrive), this.bootEntry)) {
                     this.setup();
                     return "Onboard BIOS ready. Boot optical media to install an OS.";
                  }

                  if (this.installedKib() < 1024) {
                     throw new IllegalArgumentException("Install at least 1024 KiB RAM.");
                  }

                  this.wasm.coldBootDisk(BootDrive.read(this.logicalDrive(this.bootDrive), this.bootEntry), cores);
                  this.wasm.bindDrive(this.logicalDrive(this.bootDrive), this.bootEntry);
               } else {
                  this.wasm.selectBoot(target);
               }

               this.setChanged();
            } catch (IllegalArgumentException | IOException var4) {
               this.stopController();
               this.setup();
               this.biosMessage = var4.getMessage();
               return this.biosMessage;
            }
         }

         if (!this.wasm.selected()) {
            Machine primary = this.machine();
            if (primary != null && primary.node().network() != null) {
               if (this.rebuilding) {
                  this.connectDevices();
               }

               if (this.running()) {
                  if (this.worker.vm != null) {
                     this.worker.vm.stop();
                  }

                  primary.stop();
                  return "Stopping computer";
               } else {
                  this.selectInternalBootDrive(0, primary);
                  return !primary.start() ? String.valueOf(primary.lastError()) : "Starting computer";
               }
            } else {
               return "The case is joining the network.";
            }
         } else if (this.wasm.active() || this.tier() == 4 && this.supports(1, this.inventory.getStackInSlot(1)) && this.installedKib() >= 1024) {
            if (!this.wasm.active() && this.wasm.smp() && !this.wasm.diskBoot() && !this.dual()) {
               return "Install a processor in socket B to run the two-core firmware.";
            } else {
               String result = this.wasm.power();
               this.setChanged();
               return result;
            }
         } else {
            return "Install a T4 board, CPU A and at least 1024 KiB of RAM.";
         }
      }
   }

   private void selectInternalBootDrive(int index, Machine vm) {
      ManagedEnvironment disk = this.devices[10 + index];
      ManagedEnvironment bios = index == 0 ? this.devices[12] : (this.devices[13] == null ? this.copiedBios : this.devices[13]);
      if (disk != null && bios != null && disk.node() instanceof Component && bios.node() instanceof Component) {
         try {
            Object[] exists = ((Component)disk.node()).invoke("exists", vm, new Object[]{"/init.lua"});
            if (exists != null && exists.length > 0 && Boolean.TRUE.equals(exists[0])) {
               ((Component)bios.node()).invoke("setData", vm, new Object[]{disk.node().address()});
            }
         } catch (Exception var6) {
            LogManager.getLogger("industrialoc").debug("Could not select the internal boot drive", var6);
         }
      }
   }

   public Machine machine() {
      if (this.machine == null && this.level != null && !this.level.isClientSide) {
         this.machine = li.cil.oc.api.Machine.create(this);
         if (this.savedMachine != null) {
            this.machine.loadData(this.savedMachine);
            this.savedMachine = null;
         }
      }

      return this.machine;
   }

   public Node node() {
      Machine host = this.machine();
      return host == null ? null : host.node();
   }

   public void onMachineConnect(Node node) {
   }

   public void onMachineDisconnect(Node node) {
   }

   public Iterable<ItemStack> internalComponents() {
      return this.internalComponents(false);
   }

   private boolean dual() {
      return this.tier() == 4 && this.supports(2, this.inventory.getStackInSlot(2));
   }

   int installedKib() {
      int amount = 0;

      for (int slot : new int[]{3, 4, 17, 18}) {
         ItemStack stack = this.inventory.getStackInSlot(slot);
         DriverItem driver = Driver.driverFor(stack);
         if (driver instanceof Memory) {
            amount += (int)((Memory)driver).amount(stack);
         }
      }

      return this.socket370() ? Math.min(12288, amount) : Math.max(0, amount);
   }

   private int sharedKib() {
      return this.installedKib() / 8;
   }

   private Iterable<ItemStack> internalComponents(boolean forWorker) {
      List<ItemStack> result = new ArrayList<>();
      boolean dual = this.dual();

      for (int i = 1; i < SLOTS.length; i++) {
         if ((i != 1 || !forWorker) && (i != 2 || forWorker) && (i != 12 || !forWorker) && (i != 13 || forWorker) && (!dual || !"memory".equals(SLOTS[i]))) {
            ItemStack stack = this.inventory.getStackInSlot(i);
            if (this.supports(i, stack)) {
               result.add(stack);
            }
         }
      }

      if (dual) {
         int heap = (this.installedKib() - this.sharedKib()) / 2;
         if (heap > 0) {
            ItemStack memory = new ItemStack(IndustrialOC.VM_MEMORY);
            CompoundTag tag = new CompoundTag();
            tag.putInt("Kib", heap);
            memory.setTag(tag);
            result.add(memory);
         }
      }

      return result;
   }

   int vmIndex(Context context) {
      return context == this.machine ? 0 : (context == this.worker.vm ? 1 : -1);
   }

   public int componentSlot(String address) {
      for (int i = 1; i < this.devices.length; i++) {
         if (this.devices[i] != null && address.equals(this.devices[i].node().address())) {
            return i;
         }
      }

      return -1;
   }

   @Override
   void updateHardware() {
      if (super.mains <= 0) {
         if (this.running()) {
            this.powerFault();
         }

         DriveSounds.localMotors(this, this.wasm, this.inventory, this.running());
      } else if (!this.clockedPower()
         || this.biosSetup
         || !this.opticalBoot && !this.controller && !this.wasm.active() && (this.machine == null || !this.machine.isRunning())
         || this.inventory.getStackInSlot(1).isEmpty()
         || this.stableRails() && this.drawRF(this.boardDemand())) {
         if (this.opticalBoot) {
            this.updateCD();
            this.console.update();
            DriveSounds.localMotors(this, this.wasm, this.inventory, this.running());
         } else if (this.postTicks > 0) {
            this.console.update();
            if (--this.postTicks == 0) {
               String status = this.startSelected();
               if (!this.tuning.failed && !this.running() && !this.biosSetup) {
                  this.setup();
                  this.biosMessage = status;
               }
            }

            DriveSounds.localMotors(this, this.wasm, this.inventory, this.running());
         } else if (this.controller) {
            this.console.update();
            int oldPC = this.controllerState.pc;
            int oldValue = this.controllerState.value;

            try {
               if (!this.assemblyInstalled()
                  || BootAssembly.run(AssemblyEeprom.image(this.inventory.getStackInSlot(12)), this.threads(), this.controllerState, this.pins) != 4) {
                  this.stopController();
               } else if (oldPC != this.controllerState.pc || oldValue != this.controllerState.value) {
                  this.setChanged();
               }
            } catch (IllegalArgumentException var6) {
               this.stopController();
               this.setup();
               this.biosMessage = var6.getMessage();
            }

            DriveSounds.localMotors(this, this.wasm, this.inventory, this.running());
         } else if (this.biosSetup) {
            this.console.update();
            DriveSounds.localMotors(this, this.wasm, this.inventory, this.running());
         } else if (this.wasm.selected()) {
            if (!this.wasm.active()) {
               this.relayInternet.clear();
               DriveSounds.localMotors(this, this.wasm, this.inventory, this.running());
            } else {
               if (this.wasm.smp() && !this.wasm.diskBoot() && this.wasm.active() && !this.dual()) {
                  this.wasm.power();
                  this.setChanged();
               }

               this.wasm.hardware = this;
               if (!this.wasm.bindDrive(this.logicalDrive(this.bootDrive), this.bootEntry)) {
                  this.setup();
                  this.biosMessage = "Boot drive changed. Select a bootable entry.";
                  DriveSounds.localMotors(this, this.wasm, this.inventory, this.running());
               } else {
                  if (this.wasm.diskBoot() && this.level.getGameTime() % 20L == 0L) {
                     this.wasm.floppy = this.floppy.refresh(this);
                  }

                  if (this.wasm.tick()) {
                     this.setChanged();
                  }

                  if (this.wasm.takeDiskBootRequest()) {
                     this.setup();
                     this.bootAction(BiosSetup.Field.DISK);
                     this.setChanged();
                  }

                  this.console.update();
                  DriveSounds.localMotors(this, this.wasm, this.inventory, this.running());
               }
            }
         } else {
            if (this.rebuilding) {
               this.connectDevices();
            }

            if (this.console.node() != null) {
               this.console.detach();
            }

            this.machine.update();
            boolean active = this.machine.isRunning();
            if (this.worker.vm != null) {
               if (!active && this.worker.vm.isRunning()) {
                  this.worker.vm.stop();
               }

               if (active && !this.primaryWasRunning && !this.worker.vm.isRunning()) {
                  this.selectInternalBootDrive(1, this.worker.vm);
                  this.worker.vm.start();
               }

               this.worker.vm.update();
            }

            this.primaryWasRunning = active;

            for (ManagedEnvironment device : this.devices) {
               if (device != null && device.canUpdate()) {
                  device.update();
               }
            }

            DriveSounds.localMotors(this, this.wasm, this.inventory, this.running());
         }
      } else {
         this.powerFault();
         this.biosMessage = "Regulator power fault. Clear CMOS.";
         this.setChanged();
         DriveSounds.localMotors(this, this.wasm, this.inventory, this.running());
      }
   }

   @Override
   void disconnectHardware() {
      if (this.opticalBoot) {
         this.leaveCD();
         this.biosSetup = true;
      }

      this.console.detach();
      this.wasm.detach();
      if (this.machine != null) {
         this.savedMachine = new CompoundTag();
         this.machine.saveData(this.savedMachine);
         this.clearDevices();
         this.machine.node().remove();
         this.machine = null;
      }

      this.worker.detach();
      if (this.sharedRam != null) {
         this.savedMailbox = this.sharedRam.saveMailbox();
         this.savedRam = this.sharedRam.save();
         this.sharedRam.node().remove();
         this.sharedRam = null;
      }

      this.rebuilding = true;
   }

   @Override
   public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag tag) {
      super.writeData(tag);
      this.wasm.save(tag);
      tag.putInt("BiosTextScale", this.biosScale);
      tag.putInt("PixelTextScale", this.pixelTextScale);
      tag.putInt("ConsoleTextScale", this.consoleScale);
      CompoundTag nvram = new CompoundTag();
      nvram.putInt("Drive", this.bootDrive);
      nvram.putInt("Entry", this.bootEntry);
      this.tuning.save(nvram);
      nvram.putInt("S2FSB", this.s2Fsb);
      nvram.putInt("S2RatioTenths", this.s2Ratio);
      nvram.putInt("FSB", this.fsb);
      nvram.putInt("RatioTenths", this.ratio);
      nvram.putInt("ClockHalfSteps", this.clockHalfSteps);
      tag.put("IndustrialCMOS", nvram);
      tag.putInt("BiosPOST", this.postTicks);
      tag.putBoolean("BiosSetup", this.biosSetup || this.opticalBoot);
      tag.putBoolean("RomController", this.controller);
      tag.putInt("RomPC", this.controllerState.pc);
      tag.putInt("RomValue", this.controllerState.value);
      tag.putByteArray("RomOutputs", (byte[])this.outputs.clone());

      for (int i = 1; i < SLOTS.length; i++) {
         this.saveDevice(i);
      }

      tag.put("Hardware", this.inventory.serializeNBT());
      this.saveMachines(tag);
      return tag;
   }

   void saveMachines(CompoundTag tag) {
      if (this.machine != null) {
         CompoundTag state = new CompoundTag();
         this.machine.saveData(state);
         tag.put("Machine", state);
      } else if (this.savedMachine != null) {
         tag.put("Machine", this.savedMachine);
      }

      this.saveCopiedBios();
      if (this.copiedBiosState != null) {
         tag.put("CopiedBios", this.copiedBiosState);
      }

      tag.put("SharedMailbox", this.sharedRam == null ? this.savedMailbox.copy() : this.sharedRam.saveMailbox());
      tag.putByteArray("SharedRam", this.sharedRam == null ? this.savedRam : this.sharedRam.save());
      CompoundTag workerState = this.worker.snapshot();
      if (workerState != null) {
         tag.put("Worker", workerState);
      }
   }

   @Override
   public void load(CompoundTag tag) {
      super.load(tag);
      this.wasm.load(tag);
      this.biosScale = tag.contains("BiosTextScale") ? Math.max(1, Math.min(4, tag.getInt("BiosTextScale"))) : 3;
      this.pixelTextScale = tag.contains("PixelTextScale") ? Math.max(-1, Math.min(4, tag.getInt("PixelTextScale"))) : 2;
      this.consoleScale = tag.contains("ConsoleTextScale") ? Math.max(1, Math.min(4, tag.getInt("ConsoleTextScale"))) : 3;
      CompoundTag nvram = tag.getCompound("IndustrialCMOS");
      this.postTicks = Math.max(0, Math.min(20, tag.getInt("BiosPOST")));
      this.tuning.load(nvram);
      this.s2Fsb = nvram.contains("S2FSB") ? Math.max(1, nvram.getInt("S2FSB")) : 133;
      this.s2Ratio = ClockTuning.ratioTenths(nvram, "S2Ratio", 20);
      this.fsb = nvram.contains("FSB") ? Math.max(1, nvram.getInt("FSB")) : 66;
      this.ratio = ClockTuning.ratioTenths(nvram, "Ratio", 45);
      this.clockHalfSteps = nvram.contains("ClockHalfSteps") ? Math.max(1, Math.min(4, nvram.getInt("ClockHalfSteps"))) : 2;
      this.bootDrive = Math.floorMod(nvram.getInt("Drive"), BOOT_SLOTS.length);
      this.bootEntry = Math.floorMod(nvram.getInt("Entry"), 4);
      this.biosSetup = tag.getBoolean("BiosSetup");
      this.controller = tag.getBoolean("RomController");
      this.controllerState.pc = tag.getInt("RomPC");
      this.controllerState.value = tag.getInt("RomValue");
      byte[] storedOutputs = tag.getByteArray("RomOutputs");
      if (this.controller && storedOutputs.length == 6) {
         System.arraycopy(storedOutputs, 0, this.outputs, 0, 6);
      }

      if (tag.contains("Hardware", 10)) {
         CompoundTag hardware = tag.getCompound("Hardware").copy();
         hardware.putInt("Size", SLOTS.length);
         this.inventory.deserializeNBT(hardware);
         if (this.wasm.diskBoot() && !tag.hasUUID("CheckpointDrive")) {
            this.wasm.bindDrive(this.logicalDrive(this.bootDrive), this.bootEntry);
         }
      }

      this.loadMachines(tag);
   }

   void loadMachines(CompoundTag tag) {
      this.savedMachine = tag.contains("Machine", 10) ? tag.getCompound("Machine") : null;
      this.copiedBiosState = tag.contains("CopiedBios", 10) ? tag.getCompound("CopiedBios") : null;
      this.savedMailbox = tag.getCompound("SharedMailbox").copy();
      this.savedRam = tag.getByteArray("SharedRam");
      this.worker.saved = tag.contains("Worker", 10) ? tag.getCompound("Worker") : null;
      this.rebuilding = true;
   }

   public boolean triggerEvent(int var1, int var2) {
      if (DriveSounds.driveEvent(var1)) {
         DriveSounds.receive(this, var1, var2);
         return true;
      } else {
         return super.triggerEvent(var1, var2);
      }
   }

   private final class Worker implements MachineHost {
      private Machine vm;
      private CompoundTag saved;

      private Worker() {
         Objects.requireNonNull(IndustrialCase.this);

      }

      public Machine machine() {
         if (this.vm == null) {
            this.vm = li.cil.oc.api.Machine.create(this);
            if (this.saved != null) {
               this.vm.loadData(this.saved);
               this.saved = null;
            }
         }

         return this.vm;
      }

      CompoundTag snapshot() {
         if (this.vm == null) {
            return this.saved;
         } else {
            CompoundTag data = new CompoundTag();
            this.vm.saveData(data);
            return data;
         }
      }

      void detach() {
         if (this.vm != null) {
            this.saved = this.snapshot();
            this.vm.node().remove();
            this.vm = null;
         }
      }

      public Iterable<ItemStack> internalComponents() {
         return IndustrialCase.this.internalComponents(true);
      }

      public int componentSlot(String address) {
         return IndustrialCase.this.componentSlot(address);
      }

      public void onMachineConnect(Node node) {
      }

      public void onMachineDisconnect(Node node) {
      }

      public Level getEnvironmentLevel() {
         return IndustrialCase.this.getEnvironmentLevel();
      }

      public double xPosition() {
         return IndustrialCase.this.xPosition();
      }

      public double yPosition() {
         return IndustrialCase.this.yPosition();
      }

      public double zPosition() {
         return IndustrialCase.this.zPosition();
      }

      public void markChanged() {
         IndustrialCase.this.markChanged();
      }
   }
}
