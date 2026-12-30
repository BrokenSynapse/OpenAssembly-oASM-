package dev.industrialoc;

import net.minecraft.item.Item;
import net.minecraftforge.common.config.Configuration;
import net.minecraft.item.ItemStack;

import net.minecraftforge.items.ItemStackHandler;

import java.io.File;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

final class IocClock {
   int pixelScale = 2;
   String pixelHeading = "oASM";
   static final int HZ = 20;
   static int workerThreads = Math.min(64, Math.max(1, Runtime.getRuntime().availableProcessors() - 1));
   static int t4Budget = 768000000;
   int diskLanes = 1;
   int diskCapacity = 16777216;
   BootDrive.Model driveModel;
   double gpuPercent = 100.0;
   double gpuMemoryPercent = 100.0;
   int rasterSamples;
   int graphicsBandwidth;
   int videoBytes;
   int linkedCards;
   int linkLimit;
   int additionalGpuPercent;
   int integratedCount;
   int displayRoute = 2;
   String cpuReport;
   String gpuReport;
   boolean routed;
   String displayReport;
   final long system;
   final long uptime;
   static long maxCoreFuel = 256000000000L;
   long a;
   long b;
   long unusedFuel; // Returned by the guest after a blocking keyboard read.
   final int memoryKiB;
   private int threadsPerCore = 1;
   private double catalogSmt = -1.0;
   int physicalCores;
   int logicalThreads;
   GameAudio audio;
   StripedDrive.ReadCache readCache;
   Magtech magtech;
   int[] dramProfile;
   long baseFuel;
   int osDepth;
   int osMode;
   boolean tube;
   int refresh = 60;
   ComputeBoard.Pool remote;
   boolean splitSockets;
   DriveSounds.Activity mechanics;

   static void configure(File file) {
      Configuration cfg = new Configuration(file);
      cfg.load();
      workerThreads = cfg.getInt(
         "hostWorkerThreads", "clock", workerThreads, 1, 64, "Maximum concurrent host execution slices shared by all oASM computers. Restart to apply."
      );
      t4Budget = cfg.getInt(
         "tier4FuelPerTick", "clock", t4Budget, 100000, 1000000000, "Maximum WASM fuel per logical Tier 4 CPU per simulation tick at stock clock."
      );
      maxCoreFuel = cfg.getInt(
            "maxCoreFuelMillions", "clock", 256000, 1, 1000000, "Maximum base WASM fuel per physical core per game tick, in millions. Restart to apply."
         )
         * 1000000L;
      GuestRamPages.configure(
         cfg.getInt(
            "guestRamCacheMiB",
            "memory",
            256,
            0,
            Integer.MAX_VALUE,
            "Shared on-heap cache for disk-backed guest checkpoint pages, in MiB. Zero disables caching. Restart to apply."
         ),
         cfg.getString(
            "guestRamScratchDirectory",
            "memory",
            "",
            "Directory for the shared guest RAM scratch file. Blank uses the JVM temporary directory. Restart to apply."
         )
      );
      TaskMemory.configure(cfg);
      RelayInternet.configure(cfg);
      if (cfg.hasChanged()) {
         cfg.save();
      }
   }

   void memoryClock(double percent) {
      this.baseFuel = this.a;
      double factor = 1.0 / (0.75 + 25.0 / percent);
      this.a = (long)Math.min((double)maxCoreFuel, this.a * factor);
      this.b = (long)Math.min((double)maxCoreFuel, this.b * factor);
   }

   private static int packageThreads(ItemStack cpu) {
      return cpu.func_77973_b() == IndustrialOC.PSY ? 32 : (cpu.func_77973_b() == IndustrialOC.TIMAX ? 4 : 1);
   }

   void describeCpu(ItemStack first, ItemStack second, int clockTenths) {
      Set<String> names = new LinkedHashSet<>();
      int count = 0;

      for (ItemStack cpu : new ItemStack[]{first, second}) {
         if (!cpu.func_190926_b()) {
            names.add(partName(cpu));
            count += packageThreads(cpu);
         }
      }

      if (count != 0) {
         this.cpuReport = String.join(" + ", names) + " (" + count + ") @ " + clockFrequency(clockTenths);
      }
   }

   private static String clockFrequency(int tenths) {
      return tenths <= 0 ? "unknown" : tenths / 10 + (tenths % 10 == 0 ? "" : "." + tenths % 10) + " MHz";
   }

   private static String partName(ItemStack stack) {
      Item item = stack.func_77973_b();
      if (item == IndustrialOC.BITMAX) {
         return "Bitmax Z5";
      } else if (item == IndustrialOC.TIMAX) {
         return "Timax S1540";
      } else if (item == IndustrialOC.PSY) {
         return "Timax Psy 7915X";
      } else if (item == IndustrialOC.GPU) {
         return "TTX 680 Pi";
      } else if (item == IndustrialOC.GPU_8800) {
         return "8800 TTX";
      } else if (item == IndustrialOC.TITAN) {
         return "TTX Titan B";
      } else if (item == IndustrialOC.TITAN_S) {
         return "TTX Titan S";
      } else if (item == IndustrialOC.QUINTO) {
         return "TTX Quinto BG100";
      } else if (item == IndustrialOC.TORR) {
         return "TTX Torr T30";
      } else {
         return item == IndustrialOC.TORR_B105 ? "TTX Torr B105" : HardwareItems.displayName(stack);
      }
   }

   static boolean hasDisplayController(ItemStackHandler inventory, int last) {
      if (inventory.getStackInSlot(1).func_190926_b() && inventory.getStackInSlot(2).func_190926_b()) {
         for (int i = 5; i <= last; i++) {
            Item item = inventory.getStackInSlot(i).func_77973_b();
            if (item instanceof GraphicsCard && ((GraphicsCard)item).displayOutput) {
               return true;
            }
         }

         return false;
      } else {
         return true;
      }
   }

   void scanGraphics(ItemStackHandler inventory, int last) {
      GraphicsCard display = null;
      GraphicsCard accelerator = null;
      this.integratedCount = 0;

      for (int slot = 1; slot <= 2; slot++) {
         if (!inventory.getStackInSlot(slot).func_190926_b()) {
            this.integratedCount++;
         }
      }

      for (int slotx = 5; slotx <= last; slotx++) {
         if (inventory.getStackInSlot(slotx).func_77973_b() instanceof GraphicsCard card) {
            if (card.displayOutput && display == null) {
               display = card;
            }

            if (!card.displayOutput && accelerator == null) {
               accelerator = card;
            }
         }
      }

      GraphicsCard primary = accelerator != null ? accelerator : display;
      this.displayRoute = display != null ? 2 : (this.integratedCount > 0 ? 1 : 0);
      this.displayReport = display != null ? partName(new ItemStack(display)) : (this.integratedCount > 0 ? "CPU integrated graphics" : "None");
      this.routed = accelerator != null;
      this.linkedCards = 0;
      this.gpuReport = primary != null ? partName(new ItemStack(primary)) : (this.integratedCount > 0 ? "Integrated graphics" : "None");
      if (primary != null) {
         for (int slotxx = 5; slotxx <= last; slotxx++) {
            if (inventory.getStackInSlot(slotxx).func_77973_b() == primary && this.linkedCards < primary.linkLimit) {
               this.linkedCards++;
            }
         }

         this.videoBytes = primary.vram;
         this.graphicsBandwidth = primary.bandwidth;
         this.rasterSamples = primary.rasterSamples;
         this.linkLimit = primary.linkLimit;
         this.additionalGpuPercent = primary.additionalPercent;
      } else if (this.integratedCount > 0) {
         this.videoBytes = 4194304;
         this.graphicsBandwidth = 2097152;
         this.rasterSamples = 327680;
         this.linkedCards = this.linkLimit = 1;
         this.additionalGpuPercent = 0;
      }
   }

   void socket370(int fsb, int ratioTenths) {
      this.a = Math.min(maxCoreFuel, Math.round(t4Budget * (fsb / 66.0) * (ratioTenths / 45.0)));
      this.b = 0L;
   }

   IocClock(long system, long uptime, int tierA, int tierB, int multiplier) {
      this(system, uptime, tierA, tierB, multiplier, 16384);
   }

   IocClock(long system, long uptime, int tierA, int tierB, int multiplier, int installedKiB) {
      this.memoryKiB = Math.max(1, Math.min(2097148, installedKiB));
      this.system = system;
      this.uptime = uptime;
      this.a = Math.min(maxCoreFuel, (long)budget(tierA, multiplier));
      this.b = Math.min(maxCoreFuel, (long)budget(tierB, multiplier));
   }

   private static int budget(int tier, int multiplier) {
      return (int)((long)t4Budget * Math.max(1, Math.min(4, tier)) * Math.max(1, Math.min(4, multiplier)) / 8L);
   }

   int coreFor(int lane) {
      return lane % Math.max(1, this.physicalCores);
   }

   static int smtContribution(int threadsPerCore) {
      return threadsPerCore == 4 ? 20 : (threadsPerCore == 2 ? 30 : 0);
   }

   static long sharedFuel(long coreFuel, int threadsPerCore, int occupiedLanes, int runnableJobs) {
      int extra = Math.max(0, Math.min(occupiedLanes, threadsPerCore) - 1);
      return Math.max(1L, coreFuel * (100L + extra * smtContribution(threadsPerCore)) / (100L * Math.max(1, runnableJobs)));
   }

   long taskFuel(int occupiedLanes, int runnableJobs) {
      if (this.catalogSmt >= 0.0) {
         int extra = Math.max(0, Math.min(occupiedLanes, this.threadsPerCore) - 1);
         return Math.max(1L, (long)(this.a * (1.0 + extra * this.catalogSmt / 100.0) / Math.max(1, runnableJobs)));
      } else {
         return sharedFuel(this.a, this.threadsPerCore, occupiedLanes, runnableJobs);
      }
   }

   void setCatalogPackages(ItemStack first, ItemStack second, int clockTenths) {
      Item cpu = first.func_77973_b();
      int packages = second.func_190926_b() ? 1 : 2;
      this.physicalCores = packages * (int)HardwareItems.number(cpu, "Cores", 1.0);
      this.logicalThreads = packages * (int)HardwareItems.number(cpu, "Threads", 1.0);
      this.threadsPerCore = (int)HardwareItems.number(cpu, "Threads/Core", 1.0);
      this.catalogSmt = HardwareItems.number(cpu, "SMT throughput per extra thread (%)", 0.0);
      this.a = Math.max(1L, Math.min(maxCoreFuel, Math.round(t4Budget * (clockTenths / 2904.0) * HardwareItems.number(cpu, "Relative IPC", 1.0))));
      this.b = this.a;
      this.cpuReport = HardwareItems.displayName(first) + " (" + this.logicalThreads + ") @ " + clockFrequency(clockTenths);
   }

   static double relativeIpc(String socket, String model) {
      if ("tiamat_psy_8815y".equals(model)) {
         return 0.53;
      } else if (!"tiamat_psy_7915x".equals(model) && !"timax_psy_7915x".equals(model)) {
         switch (socket) {
            case "A1180":
               return 0.55;
            case "S1":
               return 1.1;
            case "S2":
               return 1.25;
            case "Z201":
               return 1.2;
            default:
               return 1.0;
         }
      } else {
         return 0.42;
      }
   }

   void setPackages(ItemStack first, ItemStack second, int clockTenths) {
      double ipc = 1.0;
      boolean nativeCpu = false;
      this.physicalCores = 0;
      this.logicalThreads = 0;
      this.threadsPerCore = 1;

      for (ItemStack cpu : new ItemStack[]{first, second}) {
         if (!cpu.func_190926_b()) {
            boolean psy = cpu.func_77973_b() == IndustrialOC.PSY;
            boolean smt = cpu.func_77973_b() == IndustrialOC.TIMAX;
            this.physicalCores += psy ? 8 : (smt ? 2 : 1);
            this.logicalThreads = this.logicalThreads + packageThreads(cpu);
            this.threadsPerCore = Math.max(this.threadsPerCore, psy ? 4 : (smt ? 2 : 1));
            if (psy || smt || cpu.func_77973_b() == IndustrialOC.BITMAX) {
               ipc = relativeIpc(smt ? "S2" : "Z101", psy ? "timax_psy_7915x" : "");
               nativeCpu = true;
            }
         }
      }

      if (nativeCpu && clockTenths > 0) {
         this.a = Math.max(1L, Math.min(maxCoreFuel, Math.round(t4Budget * (clockTenths / 2904.0) * ipc)));
         if (this.b > 0L) {
            this.b = this.a;
         }
      }
   }

   void apply(ProcessBuilder pb) {
      FastIo.configure(this, pb);
      Map<String, String> env = pb.environment();
      if (this.logicalThreads > 0 && this.threadsPerCore > 1) {
         String laneFuel = Long.toString(this.taskFuel(this.threadsPerCore, this.threadsPerCore));
         env.put("IOC_THREAD_FUEL", String.join(",", Collections.nCopies(this.logicalThreads, laneFuel)));
      }

      env.put("IOC_MEMORY_KIB", Integer.toString(this.memoryKiB));
      env.put("IOC_WORLD_TICKS", Long.toString(this.system));
      env.put("IOC_UPTIME_TICKS", Long.toString(this.uptime));
      env.put("IOC_FUEL_A", Long.toString(this.a));
      env.put("IOC_FUEL_B", Long.toString(this.b));
      Processor.threadFuel(this, pb);
   }
}
