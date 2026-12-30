package dev.industrialoc;

import java.util.Arrays;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.ItemStackHandler;

final class ClockTuning {
   static final int GPU_CORE_STOCK = 250;
   static final int GPU_MEMORY_STOCK = 200;
   static final int DRAM_STOCK = 200;
   private int gpuCoreMHz = 250;
   private int gpuMemoryMHz = 200;
   private int dramMHz = 200;
   private final int[][] rails = new int[2][19];
   private static final int[] SLOTS = new int[]{0, 1, 2, 5, 6, 7, 8, 3, 4, 17, 18};
   boolean failed;

   private static int min(BiosSetup.Field field) {
      return field == BiosSetup.Field.GPU ? 25 : (field == BiosSetup.Field.GPU_MEMORY ? 100 : 33);
   }

   static boolean handles(BiosSetup.Field field) {
      return field == BiosSetup.Field.GPU || field == BiosSetup.Field.GPU_MEMORY || field == BiosSetup.Field.DRAM;
   }

   static int choices(BiosSetup.Field field) {
      return Integer.MAX_VALUE;
   }

   int value(BiosSetup.Field field) {
      int mhz = field == BiosSetup.Field.GPU ? this.gpuCoreMHz : (field == BiosSetup.Field.GPU_MEMORY ? this.gpuMemoryMHz : this.dramMHz);
      return mhz - min(field);
   }

   void apply(BiosSetup.Field field, int index) {
      int mhz = target(field, index);
      switch (field) {
         case GPU:
            this.gpuCoreMHz = mhz;
            break;
         case GPU_MEMORY:
            this.gpuMemoryMHz = mhz;
            break;
         case DRAM:
            this.dramMHz = mhz;
            break;
         default:
            throw new IllegalArgumentException("Not a clock field");
      }
   }

   private static int clamp(BiosSetup.Field field, int mhz) {
      return Math.max(min(field), mhz);
   }

   static int target(BiosSetup.Field field, int index) {
      return (int)Math.min(2147483647L, (long)min(field) + index);
   }

   static String describe(BiosSetup.Field field, int index, int fsb, int stockFsb) {
      int target = target(field, index);
      if (field == BiosSetup.Field.GPU) {
         return target + " MHz";
      } else {
         long actual = field == BiosSetup.Field.DRAM ? Math.round((double)target * fsb / stockFsb) : target;
         return actual + " MHz / " + 2L * actual + " MT/s";
      }
   }

   double gpuCorePercent() {
      return this.gpuCoreMHz * 100.0 / 250.0;
   }

   double gpuMemoryPercent() {
      return this.gpuMemoryMHz * 100.0 / 200.0;
   }

   double dramRatio() {
      return this.dramMHz / 200.0;
   }

   private double dramScale(int fsb, int stockFsb) {
      return (double)this.dramMHz * fsb / (200.0 * stockFsb);
   }

   void applyClocks(IocClock clock, int fsb, int stockFsb) {
      clock.gpuPercent = this.gpuCorePercent();
      clock.gpuMemoryPercent = this.gpuMemoryPercent();
      clock.memoryClock(this.dramScale(fsb, stockFsb) * 100.0);
   }

   private double gpuPowerScale() {
      return Math.max(this.gpuCoreMHz / 250.0, this.gpuMemoryMHz / 200.0);
   }

   static boolean installed(ItemStackHandler parts, int slot) {
      ItemStack part = parts.getStackInSlot(slot);
      return !part.func_190926_b() && (slot < 5 || slot > 8 || part.func_77973_b() instanceof GraphicsCard);
   }

   private static int stock(ItemStackHandler parts, int slot) {
      if (slot == 0) {
         return 8;
      } else if (slot <= 2) {
         return parts.getStackInSlot(slot).func_77973_b() == IndustrialOC.TIMAX ? 48 : 24;
      } else {
         return slot >= 5 && slot <= 8 ? 16 : 4;
      }
   }

   private static int cpuLimit(ItemStack cpu) {
      if (cpu.func_77973_b() == IndustrialOC.PSY) {
         return 245;
      } else if (cpu.func_77973_b() == IndustrialOC.TIMAX) {
         return 150;
      } else {
         return cpu.func_77973_b() == IndustrialOC.BITMAX ? 115 : 48;
      }
   }

   int supply(boolean server, ItemStackHandler parts, int slot) {
      int value = this.rails[server ? 1 : 0][slot];
      return value > 0 ? value : stock(parts, slot);
   }

   int configuredSupply(int slot) {
      return this.rails[1][slot];
   }

   void setSupply(boolean server, int slot, int rf) {
      this.rails[server ? 1 : 0][slot] = rf;
   }

   int total(boolean server, ItemStackHandler parts) {
      long sum = 0L;

      for (int slot : SLOTS) {
         if (installed(parts, slot)) {
            sum += this.supply(server, parts, slot);
         }
      }

      return (int)Math.min(2147483647L, sum);
   }

   boolean stable(boolean server, ItemStackHandler parts, int fsb, int stockFsb, int ratio) {
      double bus = (double)fsb / stockFsb;
      double speed = bus * ratio / (server ? 20.0 : 45.0);
      if (!this.passes(parts.getStackInSlot(0), server, this.total(server, parts))) {
         return false;
      } else {
         for (int slot : SLOTS) {
            if (installed(parts, slot)) {
               int rf = this.supply(server, parts, slot);
               int base = stock(parts, slot);
               double required;
               if (slot == 0) {
                  required = 8.0 * bus + 48.0 * Math.pow(Math.max(0.0, bus - 1.0), 2.0) * Math.pow(1000.0 / SiliconPart.bin(parts.getStackInSlot(0)), 4.0);
               } else if (slot <= 2) {
                  if (rf > cpuLimit(parts.getStackInSlot(slot))) {
                     return false;
                  }

                  required = SiliconPart.cpuLoad(base, speed, SiliconPart.bin(parts.getStackInSlot(slot)));
               } else {
                  required = base * Math.pow(slot >= 5 && slot <= 8 ? this.gpuPowerScale() : this.dramScale(fsb, stockFsb), 2.0);
               }

               if (rf + 1.0E-9 < required) {
                  return false;
               }
            }
         }

         return true;
      }
   }

   private void loadRails(NBTTagCompound n, int index, String key) {
      int[] saved = n.func_74759_k(key);
      Arrays.fill(this.rails[index], 0);
      if (saved.length == this.rails[index].length) {
         System.arraycopy(saved, 0, this.rails[index], 0, saved.length);
      }
   }

   static int ratioTenths(NBTTagCompound tag, String key, int stock) {
      if (tag.func_74764_b(key + "Tenths")) {
         return Math.max(1, tag.func_74762_e(key + "Tenths"));
      } else {
         return !tag.func_74764_b(key) ? stock : (int)Math.min(2147483647L, 5L * Math.max(1, tag.func_74762_e(key)));
      }
   }

   void clear() {
      this.gpuCoreMHz = 250;
      this.gpuMemoryMHz = 200;
      this.dramMHz = 200;

      for (int[] board : this.rails) {
         Arrays.fill(board, 0);
      }

      this.failed = false;
   }

   void save(NBTTagCompound n) {
      n.func_74783_a("ZRails", (int[])this.rails[0].clone());
      n.func_74783_a("S2Rails", (int[])this.rails[1].clone());
      n.func_74768_a("MemoryClockModel", 2);
      n.func_74768_a("GpuCoreMHz", this.gpuCoreMHz);
      n.func_74768_a("GpuMemoryMHz", this.gpuMemoryMHz);
      n.func_74768_a("DramTargetMHz", this.dramMHz);
      n.func_74757_a("FailedPOST", this.failed);
   }

   private static int loadPercent(NBTTagCompound n, String key) {
      return n.func_74764_b(key) ? Math.max(5, Math.min(500, n.func_74762_e(key))) : 100;
   }

   private static int loadMHz(NBTTagCompound n, BiosSetup.Field field, String key, String legacy, int stock) {
      int mhz = n.func_74764_b(key) ? n.func_74762_e(key) : Math.round(stock * loadPercent(n, legacy) / 100.0F);
      return clamp(field, mhz);
   }

   private static int loadMemoryMHz(NBTTagCompound n, BiosSetup.Field field, String key, String legacy, int stock, int previousStock) {
      if (n.func_74764_b(key) && n.func_74762_e("MemoryClockModel") < 2) {
         int rebased = (int)Math.min(2147483647L, Math.round((double)clamp(field, n.func_74762_e(key)) * stock / previousStock));
         return clamp(field, rebased);
      } else {
         return loadMHz(n, field, key, legacy, stock);
      }
   }

   void load(NBTTagCompound n) {
      this.loadRails(n, 0, "ZRails");
      this.loadRails(n, 1, "S2Rails");
      this.gpuCoreMHz = loadMHz(n, BiosSetup.Field.GPU, "GpuCoreMHz", "GpuClock", 250);
      this.gpuMemoryMHz = loadMemoryMHz(n, BiosSetup.Field.GPU_MEMORY, "GpuMemoryMHz", "GpuClock", 200, 500);
      this.dramMHz = loadMemoryMHz(n, BiosSetup.Field.DRAM, "DramTargetMHz", "DramClock", 200, 133);
      this.failed = n.func_74767_n("FailedPOST");
   }

   int peripheralRf(ItemStackHandler slots) {
      double load = 0.0;

      for (int i = 5; i <= 8; i++) {
         if (slots.getStackInSlot(i).func_77973_b() instanceof GraphicsCard) {
            load += 16.0 * Math.pow(this.gpuPowerScale(), 2.0);
         }
      }

      for (int ix : new int[]{3, 4, 17, 18}) {
         if (!slots.getStackInSlot(ix).func_190926_b()) {
            load += 4.0 * Math.pow(this.dramScale(1, 1), 2.0);
         }
      }

      return (int)Math.ceil(load);
   }

   boolean passes(ItemStack board, boolean server, long demand) {
      return demand <= (server ? 320L : 160L) * SiliconPart.bin(board) / 1000L;
   }

   static String[] failure() {
      return new String[]{"OpenAssembly POST halted", "Clock settings exceed available power or board stability.", "Open the case and press Clear CMOS."};
   }
}
