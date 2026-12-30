package dev.industrialoc;

import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

final class RackBlade implements WasmHost {
   final RackTile rack;
   final int bay;
   final ItemStack module;
   UUID id = UUID.randomUUID();
   final CaseWasm vm = new CaseWasm();
   final ArrayDeque<byte[]> inbox = new ArrayDeque<>();
   static final int CPU = 1;
   static final int RAM = 3;
   static final int GPU = 11;
   static final int DISK = 19;
   static final int EXTRA_RAM = 35;
   static final int CARD = 43;
   static final int PSU = 45;
   static final int COUNT = 47;
   final RackBios bios = new RackBios(this);
   int boot;
   final ItemStackHandler parts = new ItemStackHandler(63) {
      {
         Objects.requireNonNull(RackBlade.this);
      }

      public int getSlotLimit(int i) {
         return 1;
      }

      public boolean isItemValid(int i, ItemStack s) {
         return RackBlade.this.accepts(i, s);
      }

      protected void onContentsChanged(int i) {
         BoardSettings.inserted(RackBlade.this, i);
         RackBlade.this.bios.invalidateLayout();
         RackBlade.this.rack.setChanged();
         Ports.changed(RackBlade.this, i);
      }
   };
   final StripedDrive.Controller raid = new StripedDrive.Controller();
   private OcRackCard ocCards;
   private RackFloppy rackFloppy;
   private ItemStack cachedDisc;
   private MediaView cachedMedia = MediaView.NONE;
   private final RelayInternet relayInternet = new RelayInternet();
   boolean computeOn;
   int driveMask;
   int panelMask;
   Backplane backplane;

   ItemStack physicalDrive(int var1) {
      return StorageLayout.disk(this, var1);
   }

   RackBlade(RackTile r, int u, ItemStack m) {
      this.rack = r;
      this.bay = u;
      this.module = m;
      this.vm.hardware = this;
      CompoundTag t = m.getTagElement("Chassis");
      if (t != null) {
         if (t.contains("Parts")) {
            CompoundTag saved = t.getCompound("Parts").copy();
            saved.putInt("Size", 63);
            this.parts.deserializeNBT(saved);
         }

         this.boot = Math.floorMod(t.getInt("Boot"), 32);
         this.vm.load(t);
         this.bios.load(t);
         ListTag q = t.getList("Packets", 7);

         for (int i = 0; i < q.size() && i < 32; i++) {
            this.inbox.add(((ByteArrayTag)q.get(i)).getAsByteArray());
         }
      }

      ComputeBoard.restore(this);
      BoardSettings.restore(this);
   }

   int loadRF() {
      if (StorageLayout.compute(this)) {
         return ComputeBoard.load(this);
      } else if (this.isSwitch()) {
         return 4;
      } else {
         return !this.vm.active() && !this.bios.open ? 0 : this.runningRF();
      }
   }

   int runningRF() {
      if (StorageLayout.compute(this)) {
         return ComputeBoard.draw(this);
      } else if (this.catalogBoard()) {
         long rf = 16L;

         for (int i = 1; i < 3; i++) {
            rf += this.cpuDraw(i);
         }

         for (int i = 3; i < 45; i++) {
            ItemStack stack = this.parts.getStackInSlot(i);
            if (!stack.isEmpty() && this.slotEnabled(i)) {
               int g = this.group(i);
               if (g == 3 || g == 35) {
                  double rated = HardwareItems.number(stack.getItem(), "Speed (MT/s)", 1.0);
                  rf += ComponentTuning.draw(stack, 2, this.bios.memoryRate(stack.getItem()) / rated, this, i);
               } else if (stack.getItem() instanceof GraphicsCard) {
                  int slot = i - 11;
                  double scale = Math.max(this.bios.gpuPercent(slot, BiosSetup.Field.GPU), this.bios.gpuPercent(slot, BiosSetup.Field.GPU_MEMORY)) / 100.0;
                  rf += ComponentTuning.draw(stack, 16, scale, this, i);
               } else {
                  rf += 4L;
               }
            }
         }

         return StorageLayout.power((int)Math.min(2147483647L, rf), this);
      } else {
         int rf = 16 + 8 * this.threads();

         for (int ix = 3; ix < 47; ix++) {
            if (!this.parts.getStackInSlot(ix).isEmpty()) {
               rf += this.group(ix) != 3 && this.group(ix) != 35 ? (this.group(ix) == 11 ? 16 : 4) : 2;
            }
         }

         return StorageLayout.power(
            (int)Math.min(2147483647L, (long)rf + Math.max(0, this.bios.tuning.total(!this.z(), this.bios.rails()) - this.bios.stockRailLoad)), this
         );
      }
   }

   int height() {
      return ServerRack.units(this.module.getItem());
   }

   boolean isSwitch() {
      return Wiring.module(this.module.getItem()) == ServerRack.SWITCH;
   }

   boolean z() {
      return this.parts.getStackInSlot(0).getItem() == IndustrialOC.S370;
   }

   boolean z11() {
      return this.parts.getStackInSlot(0).getItem() == IndustrialOC.Z11;
   }

   Item board() {
      return StorageLayout.compute(this) ? Catalogue.vb16 : this.parts.getStackInSlot(0).getItem();
   }

   Item cpu() {
      return this.parts.getStackInSlot(1).getItem();
   }

   boolean catalogBoard() {
      return HardwareItems.is(this.board(), "Motherboard");
   }

   boolean hasBoard() {
      return this.catalogBoard() || this.z11() || this.z() || this.board() == IndustrialOC.BOARD || this.wide();
   }

   boolean wide() {
      return this.parts.getStackInSlot(0).getItem() == IndustrialOC.RACK_BOARD;
   }

   private int boardSlots(String field) {
      return (int)HardwareItems.number(this.board(), field, 0.0);
   }

   private Item chassisSpec() {
      return this.module.getItem() == ServerRack.FOUR ? ServerRack.GENERAL : this.module.getItem();
   }

   private int chassisSlots(String field) {
      return (int)HardwareItems.number(this.chassisSpec(), field, 0.0);
   }

   int layoutSlots(int group) {
      if (StorageLayout.compute(this)) {
         return StorageLayout.computeSlots(group);
      } else if (group == 47) {
         return StorageLayout.exposed(this);
      } else if (group == 45) {
         return Math.min(2, this.chassisSlots("PSUs Allowed"));
      } else if (!this.catalogBoard()) {
         return this.slots(group);
      } else {
         int dimms = this.boardSlots("DIMM Slots");

         return switch (group) {
            case 1 -> Math.min(2, this.boardSlots("CPU Slots"));
            case 3 -> Math.min(8, dimms);
            case 11 -> Math.min(8, this.boardSlots("GPU/Shared Slots"));
            case 19 -> Math.min(32, this.boardSlots("Drive Connections"));
            case 35 -> Math.max(0, Math.min(8, dimms - 8));
            case 43 -> Math.min(2, this.boardSlots("Card-Only Slots"));
            default -> 0;
         };
      }
   }

   boolean slotEnabled(int slot) {
      if (StorageLayout.compute(this)) {
         return StorageLayout.gpuBank(slot);
      } else if (slot == 0) {
         return true;
      } else {
         int group = this.group(slot);
         int index = slot - group;
         if (index >= this.slots(group)) {
            return false;
         } else if (!this.catalogBoard()) {
            return true;
         } else if (group == 1 && index > 0) {
            return this.parts.getStackInSlot(1).isEmpty()
               ? false
               : this.overrideCpuLimits() || HardwareItems.number(this.cpu(), "CPU Slots", 1.0) > index;
         } else if (group != 3 && group != 35) {
            return true;
         } else {
            int dimm = (group == 35 ? 8 : 0) + index;
            int bankSize = this.dimmBankSize();
            if (bankSize == 0) {
               return false;
            } else {
               int bank = dimm / bankSize;
               ItemStack processor = this.parts.getStackInSlot(1 + bank);
               if (processor.isEmpty()) {
                  return false;
               } else {
                  int perCpu = (int)HardwareItems.number(processor.getItem(), "DIMM Slots", bankSize)
                     / Math.max(1, (int)HardwareItems.number(processor.getItem(), "CPU Slots", 1.0));
                  return this.overrideCpuLimits() || dimm % bankSize < perCpu;
               }
            }
         }
      }
   }

   int dimmBankSize() {
      int sockets = Math.max(1, this.slots(1));
      return (this.boardSlots("DIMM Slots") + sockets - 1) / sockets;
   }

   boolean overrideCpuLimits() {
      Processor.Board chipset = Processor.Board.of(this.bios);
      return chipset == Processor.Board.Z202AE || chipset == Processor.Board.TWIN;
   }

   int slots(int group) {
      if (StorageLayout.compute(this)) {
         return StorageLayout.computeSlots(group);
      } else if (group == 47) {
         return Math.max(this.slots(19) - 16, 0);
      } else if (group == 45) {
         return this.layoutSlots(group);
      } else if (!this.hasBoard()) {
         return 0;
      } else if (this.catalogBoard()) {
         int maxExpansion = this.chassisSlots("Maximum Expansion Cards");

         int limit = switch (group) {
            case 11 -> maxExpansion;
            case 19 -> this.chassisSlots("Drive Bays");
            case 43 -> Math.max(0, maxExpansion - this.layoutSlots(11));
            default -> this.layoutSlots(group);
         };
         return Math.min(this.layoutSlots(group), limit);
      } else {
         switch (group) {
            case 1:
               return this.z() ? 1 : 2;
            case 3:
               return Math.min(this.z() ? 3 : (!this.z11() && !this.wide() ? 4 : 8), this.height() == 1 ? 4 : 8);
            case 11:
               return Math.min(!this.z() && !this.z11() ? (this.wide() ? 6 : 4) : 3, this.height() == 4 ? 6 : 1);
            case 19:
               return Math.min(this.z() ? 4 : (this.z11() ? 8 : 14), this.height() == 1 ? 4 : (this.height() == 2 ? 12 : 2));
            case 35:
               return this.z11() && this.height() == 4 ? 8 : 0;
            case 43:
               return this.z11() ? 2 : 0;
            default:
               return 0;
         }
      }
   }

   int group(int var1) {
      return StorageLayout.group(var1);
   }

   boolean accepts(int i, ItemStack s) {
      if (StorageLayout.compute(this)) {
         return ComputeBoard.accepts(this, i, s);
      } else if (Ports.accepts(this, i, s)) {
         return true;
      } else {
         Item item = s.getItem();
         if (i == 0) {
            return (
                  HardwareItems.is(item, "Motherboard") && !HardwareItems.spec(item, "Socket").equals("Embedded")
                     || item == IndustrialOC.Z11
                     || item == IndustrialOC.BOARD
                     || item == IndustrialOC.RACK_BOARD
                     || item == IndustrialOC.S370
               )
               && s.getTagElement("IndustrialComponents") == null
               && this.boardFits(item);
         } else if (!this.slotEnabled(i)) {
            return false;
         } else {
            int g = StorageLayout.inputGroup(this.group(i));
            if (g == 45) {
               return HardwareItems.is(item, "Power Supply")
                  && HardwareItems.spec(item, "Form Factor").equals(HardwareItems.spec(this.chassisSpec(), "PSU Form Factor"));
            } else if (g == 19) {
               return item instanceof BootDrive;
            } else if (g != 11 && g != 43) {
               if (this.catalogBoard()) {
                  if (g == 1) {
                     return HardwareItems.is(item, "CPU")
                        && HardwareItems.spec(item, "Socket").equals(HardwareItems.spec(this.board(), "Socket"))
                        && (i == 1 || item == this.cpu());
                  } else {
                     String memory = HardwareItems.spec(this.board(), "Memory Type");
                     boolean buffered = HardwareItems.spec(item, "Buffered").equals("Yes");
                     int dimm = (g == 35 ? 8 : 0) + i - g;
                     Item processor = this.parts.getStackInSlot(1 + dimm / this.dimmBankSize()).getItem();
                     boolean cpuRequiresBuffer = !this.overrideCpuLimits() && HardwareItems.spec(processor, "Requires Buffered?").equals("Yes");
                     return HardwareItems.is(item, "RAM")
                        && memory.split(" ", 2)[0].equals(HardwareItems.spec(item, "Memory Type"))
                        && (!memory.endsWith(" Buffered") && !cpuRequiresBuffer || buffered)
                        && (!memory.endsWith(" Unbuffered") || !buffered);
                  }
               } else if (g != 3 && g != 35) {
                  if (this.z11()) {
                     return item == IndustrialOC.PSY;
                  } else {
                     return this.z() ? item == IndustrialOC.BITMAX : item == IndustrialOC.TIMAX;
                  }
               } else {
                  return item == IndustrialOC.RAM || item == IndustrialOC.RAM_PLUS || !this.z() && item == IndustrialOC.BUFFERED;
               }
            } else if (item instanceof GraphicsCard) {
               return g == 11;
            } else {
               return !ModList.get().isLoaded("opencomputers") ? false : OcRackCard.accepts(s, g == 11);
            }
         }
      }
   }

   private boolean boardFits(Item item) {
      if (!(Block.byItem(this.module.getItem()) instanceof DesktopCaseBlock)) {
         return true;
      } else {
         String size = HardwareItems.spec(item, "Form Factor");
         String max = HardwareItems.spec(this.chassisSpec(), "Maximum Motherboard Size");
         return size.equals("ABX") || size.equals("EABX") && max.equals("EABX");
      }
   }

   boolean canRemove(int i) {
      if (StorageLayout.compute(this)) {
         return ComputeBoard.removable(this, i);
      } else if (this.vm.active()) {
         return StorageLayout.removable(false, this, i);
      } else {
         if (i == 0 || i == 1 || i == 2) {
            if (i == 1 && !this.parts.getStackInSlot(2).isEmpty()) {
               return StorageLayout.removable(false, this, i);
            }

            for (int n = 3; n < 45; n++) {
               if (!this.parts.getStackInSlot(n).isEmpty() && (i == 0 || this.group(n) == 3 || this.group(n) == 35)) {
                  return StorageLayout.removable(false, this, i);
               }
            }
         }

         return StorageLayout.removable(true, this, i);
      }
   }

   ItemStack drive() {
      return NetBoot.drive(this);
   }

   ItemStack logicalDrive(int var1) {
      return Ports.volume(this.raid, var1, this);
   }

   String power() {
      return this.power(false);
   }

   String power(boolean setup) {
      if (StorageLayout.compute(this)) {
         return ComputeBoard.power(this);
      } else if (this.vm.active()) {
         this.closeCards();
         return this.vm.power();
      } else if (this.bios.open) {
         this.bios.cancel();
         this.bios.open = false;
         this.markChanged();
         return "Powered down";
      } else if (this.hasBoard() && !this.parts.getStackInSlot(1).isEmpty() && this.memory() != 0) {
         if (this.catalogBoard() && this.runningRF() > this.powerCapacity()) {
            return "Install enough " + HardwareItems.spec(this.chassisSpec(), "PSU Form Factor") + " power supplies";
         } else if (this.rack.stored < (long)this.rack.demand() + this.runningRF()) {
            return this.rack.powerWarning();
         } else {
            this.bios.show();
            if (!setup) {
               this.bios.apply(BiosSetup.Field.DISK, 0);
            }

            return this.vm.active() ? "Booting selected HDD" : this.bios.status;
         }
      } else {
         return "Install a CPU and RAM";
      }
   }

   void clearCmos() {
      if (this.vm.active() || this.bios.open) {
         this.power();
      }

      this.bios.cancel();
      this.bios.restoreDefaults();
      this.markChanged();
      BoardSettings.save(this);
   }

   int threads() {
      int n = 0;

      for (int i = 1; i < 3; i++) {
         ItemStack s = this.parts.getStackInSlot(i);
         if (!s.isEmpty()) {
            n += (int)HardwareItems.number(
               s.getItem(), "Threads", s.getItem() == IndustrialOC.PSY ? 32.0 : (s.getItem() == IndustrialOC.TIMAX ? 4.0 : 1.0)
            );
         }
      }

      return n;
   }

   int memory() {
      if (this.catalogBoard()) return Numa.addressable(this);
      int total = 0;
      for (int i = 3; i < 43; i++) {
         if (this.group(i) == 3 || this.group(i) == 35) {
            ItemStack s = this.parts.getStackInSlot(i);
            if (!s.isEmpty() && this.slotEnabled(i)) {
               total += s.getItem() == IndustrialOC.BUFFERED ? 8192 : (s.getItem() == IndustrialOC.RAM_PLUS ? 4096 : 2048);
            }
         }
      }
      return total;
   }

   double memoryBandwidth() {
      return ComponentTuning.bandwidth(this);
   }

   int powerCapacity() {
      int total = 0;

      for (int i = 45; i < 45 + this.slots(45); i++) {
         total += (int)HardwareItems.number(this.parts.getStackInSlot(i).getItem(), "Maximum System Power (RF/t)", 0.0);
      }

      return total;
   }

   Item renderCard() {
      Item display = Items.AIR;

      for (int i = 11; i < 11 + this.slots(11); i++) {
         Item item = this.parts.getStackInSlot(i).getItem();
         if (item instanceof GraphicsCard card) {
            if (!card.displayOutput) {
               return item;
            }

            if (display == Items.AIR) {
               display = item;
            }
         }
      }

      return display;
   }

   int cpuDraw(int var1) {
      return Processor.draw(this, var1);
   }

   private static int partDraw(ItemStack stack, int stock, double speed) {
      return (int)Math.max(1.0, Math.ceil(SiliconPart.cpuLoad(stock, speed, SiliconPart.bin(stack))));
   }

   boolean catalogStable() {
      if (this.runningRF() > this.powerCapacity()) {
         return false;
      } else {
         for (int i = 1; i < 3; i++) {
            if (this.cpuDraw(i) > this.bios.cpuRail(i)) {
               return false;
            }
         }

         return true;
      }
   }

   private void closeCards() {
      if (this.ocCards != null) {
         this.ocCards.close();
         this.ocCards = null;
      }
   }

   void detach() {
      this.bios.cancel();
      this.closeCards();
      this.relayInternet.clear();
      this.vm.detach();
   }

   void tick() {
      if (StorageLayout.compute(this)) {
         ComputeBoard.tick(this);
         DriveSounds.motors(this);
      } else {
         NetBoot.tick(this);
         if (this.bios.open) {
            if (!this.rack.powered) {
               this.bios.cancel();
               this.bios.open = false;
               this.markChanged();
            } else {
               this.bios.tick();
            }
         }

         if (this.vm.active() && this.rack.powered && ModList.get().isLoaded("opencomputers")) {
            if (this.ocCards == null) {
               for (int i = 11; i < 47; i++) {
                  if (this.group(i) == 11 || this.group(i) == 43) {
                     ItemStack stack = this.parts.getStackInSlot(i);
                     if (!stack.isEmpty()) {
                        Item var10000 = stack.getItem();
                        if (!(Ports.adapter(var10000) | var10000 instanceof GraphicsCard)) {
                           this.ocCards = new OcRackCard(this);
                           break;
                        }
                     }
                  }
               }
            }

            if (this.ocCards != null) {
               this.ocCards.tick();
            }
         } else {
            this.closeCards();
         }

         if (this.vm.active()) {
            if (!this.rack.powered) {
               this.vm.power();
            } else if (this.vm.bindDrive(this.drive(), this.bios.entry)) {
               this.vm.tick();
            }

            this.rack.setChanged();
         }

         if (this.vm.takeDiskBootRequest()) {
            this.bios.show();
            this.bios.apply(BiosSetup.Field.DISK, 0);
         }

         DriveSounds.motors(this);
      }
   }

   ItemStack snapshot() {
      BoardSettings.save(this);
      if (this.ocCards != null) {
         this.ocCards.save();
      }

      ItemStack out = new ItemStack(this.module.getItem());
      CompoundTag t = out.getOrCreateTagElement("Chassis");
      this.vm.save(t);
      this.bios.save(t);
      t.putInt("Boot", this.boot);
      t.put("Parts", this.parts.serializeNBT());
      ListTag q = new ListTag();

      for (byte[] msg : this.inbox) {
         q.add(new ByteArrayTag(msg));
      }

      t.put("Packets", q);
      return ComputeBoard.save(out, this);
   }

   ItemStack pack() {
      this.computeOn = false;
      ItemStack out = this.snapshot();
      this.detach();
      return out;
   }

   @Override
   public void markChanged() {
      this.rack.setChanged();
   }

   @Override
   public MinecraftServer simulationServer() {
      return this.rack.getLevel().getServer();
   }

   @Override
   public boolean onSimulationThread() {
      return this.simulationServer() != null && this.simulationServer().isSameThread();
   }

   @Override
   public IocClock clock(long tick) {
      return this.clockAt(this.rack.getLevel().getGameTime(), tick);
   }

   IocClock clockAt(long worldTick, long tick) {
      IocClock c = new IocClock(worldTick, tick, 4, 4, 2, this.memory());
      if (this.z()) {
         c.socket370(this.bios.bus(), this.bios.multiplier());
      } else {
         c.a = (long)Math.min((double)IocClock.maxCoreFuel, c.a * ((double)this.bios.bus() / this.bios.base()) * (this.bios.multiplier() / 20.0));
         c.b = c.a;
      }

      if (this.catalogBoard()) {
         c.setCatalogPackages(this.parts.getStackInSlot(1), this.parts.getStackInSlot(2), this.bios.bus() * this.bios.multiplier());
      } else {
         c.setPackages(this.parts.getStackInSlot(1), this.parts.getStackInSlot(2), this.bios.bus() * this.bios.multiplier());
      }

      if (this.catalogBoard()) {
         double bandwidth = this.memoryBandwidth();
         if (bandwidth > 0.0) {
            c.memoryClock(bandwidth / 528.0 * 100.0);
         }
      } else {
         this.bios.tuning.applyClocks(c, this.bios.bus(), this.bios.base());
      }

      if (!this.catalogBoard()) {
         c.describeCpu(this.parts.getStackInSlot(1), this.parts.getStackInSlot(2), this.bios.bus() * this.bios.multiplier());
      }

      ItemStackHandler layout = new ItemStackHandler(13);

      for (int i = 1; i <= 2; i++) {
         if (!this.catalogBoard() || HardwareItems.spec(this.parts.getStackInSlot(i).getItem(), "iGPU").equals("Yes")) {
            layout.setStackInSlot(i, this.parts.getStackInSlot(i));
         }
      }

      for (int ix = 0; ix < this.slots(11); ix++) {
         layout.setStackInSlot(5 + ix, this.parts.getStackInSlot(11 + ix));
      }

      c.scanGraphics(layout, 12);
      if (this.catalogBoard() && c.linkedCards > 0 && this.renderCard() instanceof GraphicsCard render) {
         double core = 0.0;
         double memory = 0.0;
         double weights = 0.0;
         int linked = 0;

         for (int slot = 0; slot < this.slots(11) && linked < c.linkedCards; slot++) {
            if (this.parts.getStackInSlot(11 + slot).getItem() == render) {
               double weight = linked++ == 0 ? 1.0 : c.additionalGpuPercent / 100.0;
               core += weight * this.bios.gpuPercent(slot, BiosSetup.Field.GPU);
               memory += weight * this.bios.gpuPercent(slot, BiosSetup.Field.GPU_MEMORY);
               weights += weight;
            }
         }

         c.gpuPercent = core / weights;
         c.gpuMemoryPercent = memory / weights;
      }

      Processor.split(c, this);
      Numa.adjust(c, this.parts, this);
      return c;
   }

   @Override
   public boolean floppyWritable() {
      return this.rackFloppy != null && this.rackFloppy.volume.writable();
   }

   @Override
   public int commitMedia(MediaView mounted, int cmd, byte[] data) {
      return this.rackFloppy == null ? -1 : this.rackFloppy.commit(this, cmd, data);
   }

   @Override
   public MediaView mountMedia() {
      if (IndustrialOC.HAS_OC) {
         if (this.rackFloppy == null) {
            this.rackFloppy = new RackFloppy();
         }

         this.vm.floppy = this.rackFloppy.refresh(this);
      }

      ItemStack item = this.bios.medium();
      if (item == this.cachedDisc) {
         return this.cachedMedia;
      } else {
         this.cachedDisc = item;

         try {
            this.cachedMedia = item.isEmpty()
               ? MediaView.NONE
               : new MediaView(true, false, MDisc.inspect(item), InstallationCD.imageBytes(IndustrialOC.media(item)));
         } catch (Exception var3) {
            this.cachedMedia = MediaView.NONE;
         }

         return this.cachedMedia;
      }
   }

   @Override
   public Map<String, PeripheralCalls.Endpoint> discover() throws Exception {
      Map<String, PeripheralCalls.Endpoint> devices = new AudioBus(this.rack.getBlockPos());
      devices.put(
         this.id.toString(),
         new PeripheralCalls.Endpoint() {
            {
               Objects.requireNonNull(RackBlade.this);
            }

            @Override
            public String type() {
               return "ethernet";
            }

            @Override
            public Collection<String> methods() {
               return Arrays.asList("connected", "send", "receive");
            }

            @Override
            public Object[] call(String method, Object[] args) {
               if (method.equals("connected")) {
                  return new Object[]{
                     Ports.occupied(PatchLinks.get(RackBlade.this.rack.getLevel()), RackBlade.this.rack.port(RackBlade.this, 0), RackBlade.this) != null
                  };
               } else if (method.equals("receive")) {
                  byte[] message = RackBlade.this.inbox.poll();
                  if (message != null) {
                     RackBlade.this.rack.setChanged();
                  }

                  return new Object[]{message};
               } else if (method.equals("send") && args.length == 1 && args[0] instanceof byte[] && ((byte[])args[0]).length <= 1500) {
                  return new Object[]{RackBlade.this.send((byte[])args[0])};
               } else {
                  throw new IllegalArgumentException("Expected a frame of at most 1500 bytes");
               }
            }
         }
      );

      for (int n = 0; n < this.slots(19); n++) {
         final ItemStack s = this.logicalDrive(n);
         if (!s.isEmpty() && n != this.boot) {
            devices.put(BootDrive.identity(s).toString(), new PeripheralCalls.Endpoint() {
               {
                  Objects.requireNonNull(RackBlade.this);
               }

               @Override
               public String type() {
                  return "block_drive";
               }

               @Override
               public Collection<String> methods() {
                  return Arrays.asList("capacity", "read", "write");
               }

               @Override
               public Object[] call(String method, Object[] args) throws Exception {
                  int cap = BootDrive.capacity(s);
                  if (method.equals("capacity")) {
                     return new Object[]{cap};
                  } else if (args.length == 2 && args[0] instanceof Number) {
                     long off = ((Number)args[0]).longValue();
                     boolean write = method.equals("write");
                     long len = write ? ((byte[])args[1]).length : ((Number)args[1]).longValue();
                     if (off >= 0L && len >= 0L && len <= 4096L && off <= cap - len) {
                        byte[] raw = BootDrive.blocks(s);
                        int at = (int)off;
                        int n = (int)len;
                        if (write) {
                           byte[] next = Arrays.copyOf(raw, Math.max(raw.length, at + n));
                           System.arraycopy(args[1], 0, next, at, n);
                           BootDrive.commit(s, next);
                           RackBlade.this.rack.setChanged();
                           return new Object[]{n};
                        } else {
                           byte[] data = new byte[n];
                           if (at < raw.length) {
                              System.arraycopy(raw, at, data, 0, Math.min(n, raw.length - at));
                           }

                           return new Object[]{data};
                        }
                     } else {
                        throw new IllegalArgumentException("Drive bounds");
                     }
                  } else {
                     throw new IllegalArgumentException("Expected offset and length or bytes");
                  }
               }
            });
         }
      }

      NativePeripherals.fireWire(this, devices);
      if (this.ocCards != null) {
         this.ocCards.discover(devices);
      }

      this.relayInternet.discover(devices, () -> PatchLinks.relay(this));
      return (Map<String, PeripheralCalls.Endpoint>)Ports.network(devices, this);
   }

   private int send(byte[] frame) {
      Set<UUID> seen = new HashSet<>();
      ArrayDeque<RackBlade> queue = new ArrayDeque<>();
      seen.add(this.id);
      queue.add(this);
      int count = 0;
      PatchLinks links = PatchLinks.get(this.rack.getLevel());

      while (!queue.isEmpty()) {
         RackBlade b = queue.remove();

         for (int p = 0; p < (b.isSwitch() ? 8 : Ports.nics(b)); p++) {
            PatchLinks.End here = b.rack.port(b, p);
            PatchLinks.Link l = Wiring.through(links, here, this.rack.getLevel(), frame.length);
            if (l != null) {
               RackBlade dest = (l.a.same(here) ? l.b : l.a).blade(this.rack.getLevel());
               if (dest != null && seen.add(dest.id) && dest.rack.powered) {
                  if (dest.isSwitch()) {
                     queue.add(dest);
                  } else if (dest.vm.active() && dest.inbox.size() < 32) {
                     dest.inbox.add((byte[])frame.clone());
                     dest.rack.setChanged();
                     count++;
                  }
               }
            }
         }
      }

      return count;
   }
}
