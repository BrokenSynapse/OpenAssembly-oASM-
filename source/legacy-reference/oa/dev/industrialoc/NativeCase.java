package dev.industrialoc;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Future;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.ItemStackHandler;

public final class NativeCase extends TileEntity implements ITickable, WasmHost, WideRfInput {
   final CaseWasm vm = new CaseWasm();
   final ItemStackHandler parts = new ItemStackHandler(21) {
      {
         Objects.requireNonNull(NativeCase.this);
      }

      public int getSlotLimit(int slot) {
         return 1;
      }

      public boolean isItemValid(int slot, ItemStack stack) {
         Item item = stack.func_77973_b();
         if ((slot == 2 || slot == 18 || slot == 8) && NativeCase.this.socket370()) {
            return false;
         } else {
            switch (slot) {
               case 0:
                  if (item != IndustrialOC.BOARD && item != IndustrialOC.S370) {
                     return false;
                  } else if (item == IndustrialOC.BOARD && this.getStackInSlot(1).func_77973_b() == IndustrialOC.BITMAX) {
                     return false;
                  } else if (item != IndustrialOC.S370
                     || this.getStackInSlot(2).func_190926_b()
                        && this.getStackInSlot(18).func_190926_b()
                        && this.getStackInSlot(8).func_190926_b()
                        && this.getStackInSlot(1).func_77973_b() != IndustrialOC.TIMAX
                        && !NativeCase.this.hasBuffered()) {
                     if (stack.func_77942_o() && stack.func_77978_p().func_74764_b("IndustrialComponents")) {
                        for (int i = 1; i < this.getSlots(); i++) {
                           if (!this.getStackInSlot(i).func_190926_b()) {
                              return false;
                           }
                        }
                     }

                     return true;
                  } else {
                     return false;
                  }
               case 1:
               case 2:
                  return NativeCase.this.socket370()
                     ? item == IndustrialOC.BITMAX
                     : this.getStackInSlot(0).func_77973_b() == IndustrialOC.BOARD && item == IndustrialOC.TIMAX;
               case 3:
               case 4:
               case 17:
               case 18:
                  return item == IndustrialOC.RAM
                     || item == IndustrialOC.RAM_PLUS
                     || this.getStackInSlot(0).func_77973_b() == IndustrialOC.BOARD && item == IndustrialOC.BUFFERED;
               case 5:
               case 6:
               case 7:
               case 8:
                  return item instanceof GraphicsCard;
               case 9:
               case 11:
               case 13:
               case 14:
               case 15:
               case 16:
               default:
                  return false;
               case 10:
                  return item instanceof BootDrive;
               case 12:
                  return item == IndustrialOC.EEPROM;
            }
         }
      }

      protected void onContentsChanged(int slot) {
         if (slot == 0) {
            NativeCase.this.unpackBoard();
         }

         NativeCase.this.func_70296_d();
      }
   };
   int rf;
   private final IEnergyStorage supply = new IEnergyStorage() {
      {
         Objects.requireNonNull(NativeCase.this);
      }

      public int receiveEnergy(int var1, boolean var2) {
         return 0;
      }

      public int extractEnergy(int amount, boolean simulate) {
         return 0;
      }

      public int getEnergyStored() {
         return NativeCase.this.rf;
      }

      public int getMaxEnergyStored() {
         return 200000;
      }

      public boolean canReceive() {
         return true;
      }

      public boolean canExtract() {
         return false;
      }
   };
   final PixelDisplay pixels = new PixelDisplay();
   int[] screenFg = new int[0];
   int[] screenBg = new int[0];
   String display = "";
   String line = "";
   String message = "";
   String mode = "bios";
   private Future<InstallationCD.Reply> task;
   private ItemStack destination;
   private ItemStack medium;
   private byte[] snapshot;
   private int bay = -1;
   private final RelayInternet relayInternet = new RelayInternet();
   int guiBiosScale;
   int biosScale = 2;
   int pixelTextScale = 2;
   private NativeTray mounted;
   private ItemStack mountedItem;
   private MediaView media = MediaView.NONE;
   private final BiosSetup bios = new BiosSetup(true);
   private int clockHalfSteps = 2;
   private int bootEntry;
   private int fsb = 66;
   private int ratio = 45;
   private int s2Fsb = 133;
   private int s2Ratio = 20;
   private final ClockTuning tuning = new ClockTuning();
   private final BiosSetup.Hardware biosHardware = new BiosSetup.Hardware() {
      {
         Objects.requireNonNull(NativeCase.this);
      }

      @Override
      public int choices(BiosSetup.Field f) {
         if (f.rail >= 0) {
            return NativeCase.this.clockedPower() && ClockTuning.installed(NativeCase.this.parts, f.rail) ? Integer.MAX_VALUE : -1;
         } else if (ClockTuning.handles(f)) {
            return ClockTuning.choices(f);
         } else if (f == BiosSetup.Field.FSB) {
            return !NativeCase.this.socket370() && !NativeCase.this.s2() ? 1 : Integer.MAX_VALUE;
         } else if (f != BiosSetup.Field.CLOCK || !NativeCase.this.socket370() && !NativeCase.this.s2()) {
            switch (f) {
               case DEFAULTS:
                  return 2;
               case DRIVE:
                  return 1;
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
            return NativeCase.this.tuning.supply(NativeCase.this.s2(), NativeCase.this.parts, f.rail) - 1;
         } else if (ClockTuning.handles(f)) {
            return NativeCase.this.tuning.value(f);
         } else if (f == BiosSetup.Field.FSB) {
            return NativeCase.this.socket370() ? NativeCase.this.fsb - 1 : (NativeCase.this.s2() ? NativeCase.this.s2Fsb - 1 : 0);
         } else if (f != BiosSetup.Field.CLOCK || !NativeCase.this.socket370() && !NativeCase.this.s2()) {
            return f == BiosSetup.Field.CLOCK ? NativeCase.this.clockHalfSteps - 1 : (f == BiosSetup.Field.ENTRY ? NativeCase.this.bootEntry : 0);
         } else {
            return (NativeCase.this.socket370() ? NativeCase.this.ratio : NativeCase.this.s2Ratio) - 1;
         }
      }

      @Override
      public String describe(BiosSetup.Field f, int n) {
         if (f.rail >= 0) {
            return n + 1 + " RF/t";
         } else if (ClockTuning.handles(f)) {
            return ClockTuning.describe(
               f, n, NativeCase.this.s2() ? NativeCase.this.s2Fsb : (NativeCase.this.socket370() ? NativeCase.this.fsb : 66), NativeCase.this.s2() ? 133 : 66
            );
         } else if (f != BiosSetup.Field.FSB) {
            if (f == BiosSetup.Field.DEFAULTS) {
               return n == 0 ? "Cancel" : "Restore";
            } else if (f == BiosSetup.Field.CLOCK) {
               return (n + 1) / (NativeCase.this.clockedPower() ? 10.0 : 2.0) + "x";
            } else if (f == BiosSetup.Field.DRIVE) {
               return NativeCase.this.parts.getStackInSlot(10).func_190926_b() ? "Drive 1 - empty" : "Drive 1";
            } else {
               return BootDrive.label(NativeCase.this.parts.getStackInSlot(10), n);
            }
         } else {
            return !NativeCase.this.socket370() && !NativeCase.this.s2() ? "Fixed" : n + 1 + " MHz";
         }
      }

      @Override
      public void apply(BiosSetup.Field f, int n) {
         String var10000 = Numa.nativeError(NativeCase.this.parts, f);
         if (var10000 != null) {
            NativeCase.this.message = var10000;
         } else if (f.rail >= 0) {
            NativeCase.this.tuning.setSupply(NativeCase.this.s2(), f.rail, n + 1);
            NativeCase.this.func_70296_d();
         } else {
            switch (f) {
               case DEFAULTS:
                  NativeCase.this.tuning.clear();
                  NativeCase.this.fsb = 66;
                  NativeCase.this.ratio = 45;
                  NativeCase.this.s2Fsb = 133;
                  NativeCase.this.s2Ratio = 20;
                  NativeCase.this.bootEntry = 0;
                  NativeCase.this.clockHalfSteps = 2;
                  NativeCase.this.bios.open();
                  NativeCase.this.message = "Setup defaults restored.";
                  NativeCase.this.func_70296_d();
                  return;
               case DRIVE:
                  break;
               case ENTRY:
                  NativeCase.this.bootEntry = n;
                  break;
               case CLOCK:
                  if (NativeCase.this.socket370()) {
                     NativeCase.this.ratio = n + 1;
                  } else if (NativeCase.this.s2()) {
                     NativeCase.this.s2Ratio = n + 1;
                  } else {
                     NativeCase.this.clockHalfSteps = n + 1;
                  }
                  break;
               case GPU:
               case GPU_MEMORY:
               case DRAM:
                  NativeCase.this.tuning.apply(f, n);
                  break;
               case FSB:
                  if (NativeCase.this.socket370()) {
                     NativeCase.this.fsb = n + 1;
                  } else if (NativeCase.this.s2()) {
                     NativeCase.this.s2Fsb = n + 1;
                  }
                  break;
               case EEPROM:
                  try {
                     int target = BootAssembly.boot(AssemblyEeprom.image(NativeCase.this.parts.getStackInSlot(12)), NativeCase.this.threads());
                     if (target == 3) {
                        if (BootDrive.present(NativeCase.this.parts.getStackInSlot(10), NativeCase.this.bootEntry)) {
                           NativeCase.this.submit("disk");
                        } else {
                           NativeCase.this.message = "No boot volume. Boot optical media to install an OS.";
                        }
                     } else if (NativeCase.this.post()
                        && !NativeCase.this.parts.getStackInSlot(1).func_190926_b()
                        && NativeCase.this.clock(0L).memoryKiB >= 1024) {
                        NativeCase.this.vm.selectBoot(target);
                        NativeCase.this.vm.power();
                        NativeCase.this.mode = "disk";
                     }
                  } catch (IllegalArgumentException var4) {
                     NativeCase.this.message = var4.getMessage();
                  }

                  NativeCase.this.func_70296_d();
                  return;
               case OFF:
                  if (NativeCase.this.vm.active()) {
                     NativeCase.this.vm.power();
                  }

                  NativeCase.this.cancel();
                  NativeCase.this.mode = "off";
                  NativeCase.this.func_70296_d();
                  return;
               default:
                  NativeCase.this.submit(f == BiosSetup.Field.DISK ? "disk" : "disc");
                  return;
            }

            NativeCase.this.message = "Setting saved.";
            NativeCase.this.func_70296_d();
         }
      }
   };
   private static final int[] NO_COLORS = new int[0];

   @Override
   public void markChanged() {
      this.func_70296_d();
   }

   private void unpackBoard() {
      ItemStack b = this.parts.getStackInSlot(0);
      if (b.func_77942_o() && b.func_77978_p().func_74764_b("IndustrialComponents")) {
         NBTTagCompound items = b.func_77978_p().func_74775_l("IndustrialComponents");
         b.func_77978_p().func_82580_o("IndustrialComponents");

         for (int i = 1; i < this.parts.getSlots(); i++) {
            if (this.parts.getStackInSlot(i).func_190926_b() && items.func_74764_b(Integer.toString(i))) {
               this.parts.setStackInSlot(i, new ItemStack(items.func_74775_l(Integer.toString(i))));
            }
         }
      }
   }

   @Override
   public int acceptRf(EnumFacing side, int amount, boolean simulate) {
      return this.supply.receiveEnergy(amount, simulate);
   }

   public boolean hasCapability(Capability<?> cap, EnumFacing face) {
      return cap == CapabilityEnergy.ENERGY || super.hasCapability(cap, face);
   }

   public <T> T getCapability(Capability<T> cap, EnumFacing face) {
      return (T)(cap == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(this.supply) : super.getCapability(cap, face));
   }

   private boolean drawRF() {
      int selected = this.boardDemand();
      if (this.stableRails() && this.rf >= selected) {
         this.rf -= selected;
         this.func_70296_d();
         return true;
      } else {
         return false;
      }
   }

   @Override
   public Map<String, PeripheralCalls.Endpoint> discover() throws Exception {
      Map<String, PeripheralCalls.Endpoint> devices = NativePeripherals.discover(this.field_145850_b, this.field_174879_c, IndustrialOC.ADAPTER);
      this.relayInternet.discover(devices, () -> PatchLinks.relay(this));
      return devices;
   }

   @Override
   public MinecraftServer simulationServer() {
      return this.field_145850_b == null ? null : this.field_145850_b.func_73046_m();
   }

   @Override
   public boolean onSimulationThread() {
      return this.field_145850_b != null
         && !this.field_145850_b.field_72995_K
         && this.field_145850_b.func_73046_m() != null
         && this.field_145850_b.func_73046_m().func_152345_ab();
   }

   @Override
   public IocClock clock(long up) {
      int kib = 0;

      for (int slot : new int[]{3, 4, 17, 18}) {
         ItemStack ram = this.parts.getStackInSlot(slot);
         if (!ram.func_190926_b()) {
            kib += ram.func_77973_b() == IndustrialOC.BUFFERED ? 8192 : (ram.func_77973_b() == IndustrialOC.RAM_PLUS ? 4096 : 2048);
         }
      }

      IocClock c = new IocClock(this.field_145850_b.func_82737_E(), up, 4, 4, this.clockHalfSteps, kib);
      c.scanGraphics(this.parts, this.socket370() ? 7 : 8);
      if (this.socket370()) {
         c.socket370(this.fsb, this.ratio);
      } else if (this.s2()) {
         c.a = (long)Math.min((double)IocClock.maxCoreFuel, IocClock.t4Budget * (this.s2Fsb / 133.0) * (this.s2Ratio / 20.0));
         c.b = c.a;
      }

      if (this.s2() || this.socket370()) {
         c.setPackages(this.parts.getStackInSlot(1), this.parts.getStackInSlot(2), this.socket370() ? this.fsb * this.ratio : this.s2Fsb * this.s2Ratio);
      }

      this.tuning.applyClocks(c, this.s2() ? this.s2Fsb : (this.socket370() ? this.fsb : 66), this.s2() ? 133 : 66);
      c.describeCpu(
         this.parts.getStackInSlot(1), this.parts.getStackInSlot(2), this.socket370() ? this.fsb * this.ratio : (this.s2() ? this.s2Fsb * this.s2Ratio : 0)
      );
      c.pixelScale = this.pixelTextScale;
      if (c.videoBytes > 0) {
         c.pixelHeading = BootDrive.label(this.parts.getStackInSlot(10), this.bootEntry);
      }

      Numa.adjust(c, this.parts, null);
      return c;
   }

   private NativeTray tray() {
      for (BlockPos p : FireWire.devices(this.field_145850_b, this.field_174879_c)) {
         if (this.field_145850_b.func_175625_s(p) instanceof NativeTray) {
            NativeTray var10000 = (NativeTray)this.field_145850_b.func_175625_s(p);
            DriveSounds.source(this.vm, var10000, false);
            return var10000;
         }
      }

      NativeTray var3 = BusCable.connected(this.field_145850_b, this.field_174879_c, NativeTray.class);
      DriveSounds.source(this.vm, var3, false);
      return var3;
   }

   @Override
   public MediaView mountMedia() {
      NativeTray t = this.tray();
      if (t == null) {
         this.mounted = null;
         return this.media = MediaView.NONE;
      } else if (t == this.mounted && t.disc == this.mountedItem && t.open == this.media.open) {
         return this.media;
      } else {
         this.mounted = t;
         this.mountedItem = t.disc;

         try {
            boolean readable = !t.open && MDisc.readable(t.disc);
            return this.media = new MediaView(
               true,
               t.open,
               !t.disc.func_190926_b() && !(t.disc.func_77973_b() instanceof ItemRecord) ? MDisc.inspect(t.disc) : null,
               readable ? InstallationCD.imageBytes(IndustrialOC.media(t.disc)) : new byte[0]
            );
         } catch (Exception var3) {
            return this.media = MediaView.NONE;
         }
      }
   }

   @Override
   public int commitMedia(MediaView prior, int op, byte[] data) {
      if (prior == this.mountMedia() && this.mounted != null) {
         try {
            if (op != 4 && op != 5) {
               if (!prior.present || this.mounted.disc.func_77973_b() == IndustrialOC.DEVKIT_CD || this.mounted.disc.func_77973_b() == IndustrialOC.STITCH_CD) {
                  return -1;
               }

               if (op == 3) {
                  this.mounted.disc = MDisc.stack(prior.usage.clear(), "");
               } else {
                  if (op != 2) {
                     return -1;
                  }

                  this.mounted.disc = MDisc.stack(prior.usage.append(data.length), MDisc.archive(data, InstallationCD.mediaFolder().resolve("recordings")));
               }
            } else {
               this.mounted.open = op == 4;
            }

            this.mounted.func_70296_d();
            return 1;
         } catch (Exception var5) {
            return -1;
         }
      } else {
         return -1;
      }
   }

   private boolean hasBuffered() {
      for (int i : new int[]{3, 4, 17, 18}) {
         if (this.parts.getStackInSlot(i).func_77973_b() == IndustrialOC.BUFFERED) {
            return true;
         }
      }

      return false;
   }

   private boolean socket370() {
      return this.parts.getStackInSlot(0).func_77973_b() == IndustrialOC.S370;
   }

   private boolean s2() {
      return this.parts.getStackInSlot(0).func_77973_b() == IndustrialOC.BOARD;
   }

   private int threads() {
      int n = 0;

      for (int i = 1; i <= 2; i++) {
         ItemStack s = this.parts.getStackInSlot(i);
         if (!s.func_190926_b()) {
            n += s.func_77973_b() == IndustrialOC.TIMAX ? 4 : 1;
         }
      }

      return Math.max(1, n);
   }

   private String boardSummary() {
      if (!this.socket370()) {
         return "Board: "
            + (
               this.parts.getStackInSlot(0).func_190926_b()
                  ? "empty"
                  : (this.s2() ? "Socket S2   " + this.s2Fsb + " MHz FSB x " + this.s2Ratio / 10.0 : "server motherboard")
            );
      } else {
         String clock = "Socket Z   " + this.fsb * (this.ratio / 10.0) + " MHz";
         return this.parts.getStackInSlot(1).func_190926_b() ? clock : clock + "   " + this.boardDemand() + " RF/t";
      }
   }

   private boolean clockedPower() {
      return this.socket370() || this.s2();
   }

   private int boardDemand() {
      return this.tuning.total(this.s2(), this.parts);
   }

   private boolean stableRails() {
      return this.tuning.stable(this.s2(), this.parts, this.s2() ? this.s2Fsb : this.fsb, this.s2() ? 133 : 66, this.s2() ? this.s2Ratio : this.ratio);
   }

   private boolean post() {
      if (this.tuning.failed) {
         return false;
      } else if (this.clockedPower() && !this.parts.getStackInSlot(0).func_190926_b() && !this.parts.getStackInSlot(1).func_190926_b()) {
         int demand = this.boardDemand();
         if (this.stableRails() && this.rf >= this.boardDemand()) {
            return true;
         } else {
            this.tuning.failed = true;
            this.func_70296_d();
            return false;
         }
      } else {
         return true;
      }
   }

   private void powerFault() {
      if (this.vm.active()) {
         this.vm.power();
      }

      this.cancel();
      this.mode = "off";
      this.tuning.failed = true;
      this.func_70296_d();
   }

   void clearCMOS() {
      if (this.vm.active()) {
         this.vm.power();
      }

      this.cancel();
      this.mode = "bios";
      this.biosHardware.apply(BiosSetup.Field.DEFAULTS, 1);
   }

   void input(int code) {
      if (!this.tuning.failed) {
         if (code == 1) {
            if (this.vm.active()) {
               this.vm.power();
            }

            this.cancel();
            this.bios.open();
            this.mode = "bios";
            this.line = "";
            this.message = "";
            this.func_70296_d();
         } else if (this.mode.equals("disk")) {
            if (code == 4) {
               this.vm.key('\u0000', 29, true);
               this.vm.key('\u0004', 32, true);
               this.vm.key('\u0004', 32, false);
               this.vm.key('\u0000', 29, false);
            } else {
               this.vm.input((char)code);
            }
         } else if (this.mode.equals("bios")) {
            int key = code == 2
               ? 203
               : (code == 6 ? 205 : (code == 16 ? 200 : (code == 14 ? 208 : (code == 10 ? 28 : (code == 8 ? 14 : (code == 9 ? 15 : 0))))));
            this.bios.key(key, this.biosHardware);
         } else if (this.task == null) {
            if (code == 8 && !this.line.isEmpty()) {
               this.line = this.line.substring(0, this.line.length() - 1);
            } else if (code == 10) {
               String cmd = this.line.trim().toLowerCase(Locale.ROOT);
               this.line = "";
               this.submit(cmd);
            } else if (code >= 32 && code < 127 && this.line.length() < 32) {
               this.line = this.line + (char)code;
            }
         }
      }
   }

   private void submit(String cmd) {
      String var10000 = Numa.check(this.parts, null);
      if (var10000 != null) {
         this.message = var10000;
      } else {
         try {
            ItemStack drive;
            drive = this.parts.getStackInSlot(10);
            label68:
            if (this.mode.equals("bios")) {
               if (!this.post()) {
                  this.powerFault();
                  return;
               }

               if (!this.parts.getStackInSlot(0).func_190926_b() && !this.parts.getStackInSlot(1).func_190926_b() && this.clock(0L).memoryKiB >= 1024) {
                  if (cmd.equals("disk")) {
                     this.vm.coldBootDisk(BootDrive.read(drive, this.bootEntry), this.threads());
                     this.vm.bindDrive(drive, this.bootEntry);
                     if (!this.vm.active()) {
                        this.vm.power();
                     }

                     this.mode = "disk";
                     this.func_70296_d();
                     return;
                  }

                  if (!cmd.equals("disc")) {
                     throw new IllegalArgumentException("Enter disk or disc.");
                  }

                  NativeTray t = this.tray();
                  if (t != null && !t.open && MDisc.readable(t.disc)) {
                     this.medium = t.disc;
                     byte[] var6 = new InstallationCD(IndustrialOC.media(this.medium)).system();
                     DriveSounds.boot(this.vm);
                     byte[] program = var6;
                     if (program != null) {
                        this.vm.coldBootOptical(program, this.threads());
                        this.vm.bindDrive(drive, this.bootEntry);
                        this.vm.power();
                        this.mode = "disk";
                        this.func_70296_d();
                        return;
                     }

                     this.mode = "disc";
                     this.bay = -1;
                     cmd = "boot";
                     break label68;
                  }

                  throw new IllegalStateException("Insert disc in adjacent tray.");
               }

               throw new IllegalStateException("Install a board, CPU A and RAM.");
            }

            if (this.tray() == null || this.tray().disc != this.medium || this.tray().open) {
               throw new IllegalStateException("Disc changed.");
            }

            this.destination = drive;
            this.snapshot = (byte[])BootDrive.blocks(drive).clone();
            this.task = CaseWasm.runCD(
               IndustrialOC.media(this.medium),
               MDisc.savedUsage(this.medium),
               cmd,
               drive.func_190926_b() ? 0 : 1,
               this.bay,
               this.snapshot,
               BootDrive.occupied(drive),
               BootDrive.capacity(drive)
            );
         } catch (Exception var5) {
            this.message = var5.getMessage();
         }
      }
   }

   void cancel() {
      if (this.task != null) {
         this.task.cancel(false);
      }

      this.task = null;
      this.medium = null;
      this.snapshot = null;
      this.destination = null;
   }

   public void func_73660_a() {
      this.rf = Wiring.supply(this, this.rf, 200000);
      if (!Wiring.nativePower(this)) {
         DriveSounds.localMotors(this, this.vm, this.parts, this.mode.equals("off") ^ true);
      } else if (this.field_145850_b.field_72995_K) {
         DriveSounds.localMotors(this, this.vm, this.parts, this.mode.equals("off") ^ true);
      } else {
         this.vm.hardware = this;
         if (this.clockedPower() && (this.mode.equals("disc") || this.mode.equals("disk") && this.vm.active()) && !this.drawRF()) {
            this.powerFault();
         }

         if (this.task != null && InstallIo.ready(this.task, this.vm, this.destination, this.snapshot)) {
            try {
               InstallationCD.Reply r = this.task.get();
               if (r.code != 0
                  || this.destination != this.parts.getStackInSlot(10)
                  || this.tray() == null
                  || this.tray().open
                  || this.tray().disc != this.medium) {
                  throw new IllegalStateException("Installation interrupted.");
               }

               if (r.writes != null) {
                  if (!Arrays.equals(this.snapshot, BootDrive.blocks(this.destination))) {
                     throw new IllegalStateException("Drive changed.");
                  }

                  BootDrive.commit(this.destination, r.writes);
                  this.func_70296_d();
               }

               this.bay = r.target;
               this.message = r.output;
            } catch (Exception var10) {
               this.message = String.valueOf(var10.getMessage());
            }

            this.task = null;
            this.destination = null;
            this.snapshot = null;
         }

         if (this.mode.equals("disk")) {
            if (!this.vm.bindDrive(this.parts.getStackInSlot(10), this.bootEntry)) {
               this.mode = "bios";
               this.message = "Drive changed.";
            } else if (this.vm.tick()) {
               this.func_70296_d();
            }

            if (this.vm.takeDiskBootRequest()) {
               this.mode = "bios";
               this.submit("disk");
               this.func_70296_d();
            }
         }

         boolean signal = IocClock.hasDisplayController(this.parts, this.socket370() ? 7 : 8);
         this.pixels.publish(this, signal && this.mode.equals("disk") ? this.vm.scanout() : null);
         if (!signal) {
            if (!this.display.isEmpty() || this.screenFg.length != 0 || this.screenBg.length != 0) {
               this.display = "";
               this.screenFg = this.screenBg = NO_COLORS;
               this.field_145850_b
                  .func_184138_a(
                     this.field_174879_c, this.field_145850_b.func_180495_p(this.field_174879_c), this.field_145850_b.func_180495_p(this.field_174879_c), 2
                  );
            }

            DriveSounds.localMotors(this, this.vm, this.parts, this.mode.equals("off") ^ true);
         } else {
            String current = this.tuning.failed
               ? ""
               : (
                  this.mode.equals("disk")
                     ? this.vm.displayTerminal() + (this.vm.active() ? "" : "\n" + this.vm.status())
                     : this.message + "\n> " + this.line + "_"
               );
            int[] fg = this.mode.equals("disk") ? this.vm.cellColors(true) : NO_COLORS;
            int[] bg = this.mode.equals("disk") ? this.vm.cellColors(false) : NO_COLORS;
            if (this.mode.equals("bios")) {
               String[] lines = this.tuning.failed
                  ? ClockTuning.failure()
                  : this.bios
                     .lines(
                        this.biosHardware,
                        new String[]{
                           this.boardSummary(),
                           "Populated CPU sockets: "
                              + ((this.parts.getStackInSlot(1).func_190926_b() ? 0 : 1) + (this.parts.getStackInSlot(2).func_190926_b() ? 0 : 1)),
                           "Installed RAM: " + this.clock(0L).memoryKiB + " KiB",
                           "Assembly EEPROM: " + (this.parts.getStackInSlot(12).func_190926_b() ? "onboard" : "external")
                        },
                        this.message
                     );
               current = String.join("\n", lines);
               if (current.equals(this.display)) {
                  DriveSounds.localMotors(this, this.vm, this.parts, this.mode.equals("off") ^ true);
                  return;
               }

               fg = new int[80 * lines.length];
               bg = new int[fg.length];

               for (int y = 0; y < lines.length; y++) {
                  for (int x = 0; x < Math.min(80, lines[y].length()); x++) {
                     long color = BiosSetup.color(lines[y], y, x);
                     fg[y * 80 + x] = (int)(color >>> 24);
                     bg[y * 80 + x] = (int)color & 16777215;
                  }
               }
            }

            if (!current.equals(this.display) || !Arrays.equals(fg, this.screenFg) || !Arrays.equals(bg, this.screenBg)) {
               this.display = current;
               this.screenFg = fg;
               this.screenBg = bg;
               this.field_145850_b
                  .func_184138_a(
                     this.field_174879_c, this.field_145850_b.func_180495_p(this.field_174879_c), this.field_145850_b.func_180495_p(this.field_174879_c), 2
                  );
            }

            DriveSounds.localMotors(this, this.vm, this.parts, this.mode.equals("off") ^ true);
         }
      }
   }

   public NBTTagCompound func_189517_E_() {
      NBTTagCompound n = new NBTTagCompound();
      n.func_74782_a("Scanout", this.pixels.packet());
      n.func_74768_a("GuiBiosScale", "bios".equals(this.mode) ? this.biosScale : 0);
      n.func_74778_a("Display", this.display);
      n.func_74783_a("FG", this.screenFg);
      n.func_74783_a("BG", this.screenBg);
      n.func_74768_a("x", this.field_174879_c.func_177958_n());
      n.func_74768_a("y", this.field_174879_c.func_177956_o());
      n.func_74768_a("z", this.field_174879_c.func_177952_p());
      return n;
   }

   public void handleUpdateTag(NBTTagCompound n) {
      this.pixels.receive(n.func_74775_l("Scanout"));
      this.guiBiosScale = n.func_74762_e("GuiBiosScale");
      this.display = n.func_74779_i("Display");
      this.screenFg = n.func_74759_k("FG");
      this.screenBg = n.func_74759_k("BG");
   }

   public SPacketUpdateTileEntity func_189518_D_() {
      return new SPacketUpdateTileEntity(this.field_174879_c, 0, this.func_189517_E_());
   }

   public void onDataPacket(NetworkManager m, SPacketUpdateTileEntity p) {
      if (p.func_148857_g().func_74767_n("PixelPatch")) {
         this.pixels.receive(p.func_148857_g());
      } else {
         this.handleUpdateTag(p.func_148857_g());
      }
   }

   public NBTTagCompound func_189515_b(NBTTagCompound n) {
      super.func_189515_b(n);
      this.vm.save(n);
      n.func_74768_a("RF", this.rf);
      this.tuning.save(n);
      n.func_74768_a("S2FSB", this.s2Fsb);
      n.func_74768_a("S2RatioTenths", this.s2Ratio);
      n.func_74768_a("FSB", this.fsb);
      n.func_74768_a("RatioTenths", this.ratio);
      n.func_74768_a("BootEntry", this.bootEntry);
      n.func_74768_a("ClockHalfSteps", this.clockHalfSteps);
      n.func_74768_a("BiosTextScale", this.biosScale);
      n.func_74768_a("PixelTextScale", this.pixelTextScale);
      n.func_74782_a("Hardware", this.parts.serializeNBT());
      n.func_74778_a("NativeMode", this.mode);
      return n;
   }

   public void func_145839_a(NBTTagCompound n) {
      super.func_145839_a(n);
      this.rf = Math.max(0, Math.min(200000, n.func_74762_e("RF")));
      this.tuning.load(n);
      this.s2Fsb = n.func_74764_b("S2FSB") ? Math.max(1, n.func_74762_e("S2FSB")) : 133;
      this.s2Ratio = ClockTuning.ratioTenths(n, "S2Ratio", 20);
      this.fsb = n.func_74764_b("FSB") ? Math.max(1, n.func_74762_e("FSB")) : 66;
      this.ratio = ClockTuning.ratioTenths(n, "Ratio", 45);
      this.bootEntry = Math.floorMod(n.func_74762_e("BootEntry"), 4);
      this.clockHalfSteps = n.func_74764_b("ClockHalfSteps") ? Math.max(1, Math.min(4, n.func_74762_e("ClockHalfSteps"))) : 2;
      this.biosScale = n.func_74764_b("BiosTextScale") ? Math.max(1, Math.min(4, n.func_74762_e("BiosTextScale"))) : 2;
      this.pixelTextScale = n.func_74764_b("PixelTextScale") ? Math.max(-1, Math.min(4, n.func_74762_e("PixelTextScale"))) : 2;
      if (n.func_74764_b("Hardware")) {
         this.parts.deserializeNBT(n.func_74775_l("Hardware"));
         this.unpackBoard();
      }

      this.vm.load(n);
      this.mode = this.tuning.failed ? "off" : ("disk".equals(n.func_74779_i("NativeMode")) ? "disk" : "bios");
   }

   public void onChunkUnload() {
      this.cancel();
      this.relayInternet.clear();
      this.vm.detach();
      super.onChunkUnload();
   }

   public void func_145843_s() {
      this.cancel();
      this.relayInternet.clear();
      this.vm.detach();
      super.func_145843_s();
   }

   void drop() {
      for (int i = 0; i < this.parts.getSlots(); i++) {
         InventoryHelper.func_180173_a(
            this.field_145850_b,
            this.field_174879_c.func_177958_n(),
            this.field_174879_c.func_177956_o(),
            this.field_174879_c.func_177952_p(),
            this.parts.getStackInSlot(i)
         );
      }
   }

   public boolean func_145842_c(int var1, int var2) {
      if (var1 >= DriveSounds.SPINDLE_EVENT && var1 <= DriveSounds.PARK) {
         DriveSounds.receive(this, var1, var2);
         return true;
      } else {
         return super.func_145842_c(var1, var2);
      }
   }
}
