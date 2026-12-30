package dev.industrialoc;

import net.minecraft.util.math.BlockPos;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.tileentity.TileEntity;

import java.io.IOException;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

final class HybridTasks {
   static final int HOTKEY = 68;
   static final HybridTasks.App PACK = new HybridTasks.App(1, "10 in 1", "ten.wasm", 1024, 262144);
   static final HybridTasks.App DOOM = new HybridTasks.App(2, "DOOM", "doom.wasm", 4096, 1048576);
   static final HybridTasks.App QUAKE = new HybridTasks.App(3, "Quake", "quake.wasm", 20480, 8388608);
   final UUID token = UUID.randomUUID();
   static final App CAMPAIGN = new App(2, "DOOM Campaign", "campaigns.wasm", 32768, 1048576);
   static final App RUST = new App(2, "Legacy of Rust", "campaigns.wasm", 40960, 1048576);
   App app;
   final EntityPlayerMP player;
   final UUID machine;
   final long panel;
   private ClientGrant.Import media;
   private ItemStack storage;
   private boolean diskReady;
   private ClientGrant.Ack ack;
   private int untilRefresh;
   private boolean stopped;
   private boolean park;

   static HybridTasks.App app(int var0) {
      return var0 == PACK.id ? PACK : (var0 == DOOM.id ? DOOM : (var0 == QUAKE.id ? QUAKE : null));
   }

   static HybridTasks.App inserted(RackBlade var0) {
      return var0.bios.medium().func_77973_b() == IndustrialOC.TEN_CD ? PACK : null;
   }

   HybridTasks(HybridTasks.App var1, EntityPlayerMP var2, UUID var3, long var4) {
      this.app = var1;
      this.player = var2;
      this.machine = var3;
      this.panel = var4;
   }

   private static long ram(NBTTagCompound var0) {
      return var0 == null ? 0L : Math.max(0, var0.func_74762_e("RamBytes"));
   }

   private static long video(NBTTagCompound var0) {
      if (var0 != null && var0.func_74764_b("Graphics")) {
         NBTTagCompound var1 = var0.func_74775_l("Graphics");
         return 2L * var1.func_74770_j("Back").length + 4L * var1.func_74759_k("Compute").length + 2048L;
      } else {
         return 0L;
      }
   }

   static long charge(CaseWasm var0, boolean var1) {
      HybridTasks var2 = var0.clientJob;
      if (var2 != null) {
         return var1 ? var2.app.vramBytes : 1024L * var2.app.ramKiB;
      } else {
         return var1 ? video(var0.diskCommitted) + video(var0.suspendedShell) : ram(var0.diskCommitted) + ram(var0.suspendedShell);
      }
   }

   static long used(CaseWasm var0, boolean var1) {
      long var2 = charge(var0, var1);

      for (CaseWasm var5 : var0.jobs.values()) {
         var2 += charge(var5, var1);
      }

      return var2;
   }

   static String check(CaseWasm host, IocClock clock, HybridTasks.App app) {
      long video = used(host, true) + (app == null ? 0 : app.vramBytes);
      if (video > clock.videoBytes) return "Insufficient free video memory. Lower the display resolution or close another task.";
      long required = used(host, false) + (app == null ? 0L : 1024L * app.ramKiB);
      if (required <= 1024L * clock.memoryKiB) return null;
      return "Need " + ((required + 1023L) / 1024L) + " KiB RAM, " + clock.memoryKiB
         + " KiB installed. Close other tasks" + (host.desktop() ? " or run k9 exit." : ".");
   }

   static int lanes(IocClock var0) {
      return Math.max(1, var0.logicalThreads);
   }

   private static int cores(IocClock var0) {
      return Bounds.clamp((long)var0.physicalCores, 1, lanes(var0));
   }

   static int choose(CaseWasm var0, IocClock var1) {
      return choose(var0, lanes(var1), cores(var1));
   }

   static int choose(CaseWasm host,int lanes,int cores) {
      int[] load = new int[lanes];
      for (CaseWasm other : host.jobs.values()) {
         if (other.runnableLane() || other.clientJob != null) load[Math.floorMod(other.lane,lanes)]++;
      }
      return gameLane(load,cores);
   }

   // Reserve logical CPU 0 for the OS even while its keyboard read is parked.
   // Prefer unused physical cores before SMT siblings, then share fairly.
   static int gameLane(int[] load,int cores) {
      if (load.length < 2) return 0;
      int[] physical = new int[cores];
      physical[0] = 1;
      for (int i=0;i<load.length;i++) physical[i%cores]+=load[i];
      int best=1;
      for (int i=2;i<load.length;i++) {
         int busy=physical[i%cores], current=physical[best%cores];
         if (load[i]<load[best] || load[i]==load[best] && busy<current) best=i;
      }
      return best;
   }

   static long fuel(CaseWasm var0, CaseWasm var1, IocClock var2) {
      int var3 = cores(var2);
      int var4 = var1.lane % var3;
      int var5 = 0;
      BitSet var6 = new BitSet();
      if (var4 == 0 && var0.runnableLane()) {
         var6.set(0);
         var5++;
      }

      for (CaseWasm var8 : var0.jobs.values()) {
         if (var8.lane % var3 == var4 && var8.runnableLane()) {
            var6.set(var8.lane);
            var5++;
         }
      }

      return Processor.jobFuel(var2, var6.cardinality(), Math.max(1, var5), var1.lane);
   }

   static CaseWasm attach(CaseWasm var0, IocClock var1, HybridTasks var2) {
      if (var0.active() && var0.diskBoot() && var0.jobs.size() < Math.max(8, lanes(var1)) && check(var0, var1, var2.app) == null) {
         CaseWasm var3 = new CaseWasm();
         var3.clientJob = var2;
         var3.owner = var0;
         var3.active = true;
         var3.lane = choose(var0, var1);
         var3.taskId = var0.nextTask++;
         var3.diskCommitted.func_74778_a("Terminal", var2.app.name + "   /   Private client task\nCtrl+Left or Ctrl+Right to switch tasks.");
         desktopImage(var0, var3);
         var0.jobs.put(var3.taskId, var3);
         var0.focused = var3.taskId;
         var0.focusChanged = true;
         return var3;
      } else {
         return null;
      }
   }

   // The button identifies the title, never a client-supplied task ID.
   static int button(GameLaunch launch) {
      if (launch instanceof DoomLaunch doom) return switch(doom.base()) {
         case "DOOM2" -> 2;
         case "PLUTONIA" -> 4;
         case "TNT" -> 5;
         default -> 1;
      };
      return launch instanceof QuakeLaunch ? 3 : 0;
   }

   private static void desktopImage(CaseWasm host, CaseWasm task) {
      NBTTagCompound image = new NBTTagCompound(), gui = new NBTTagCompound();
      HybridTasks job = task.clientJob;
      if (host.desktop()) {
         NBTTagCompound desktop = host.localScanout();
         if (desktop != null && desktop.func_74762_e("W") > 0) {
            for (String key : desktop.func_150296_c()) {
               if (!key.equals("GuiText")) image.func_74782_a(key, desktop.func_74781_a(key));
            }
            gui.func_74757_a("K9Window", true);
         }
      }
      gui.func_74778_a("ClientTask", job.token.toString());
      image.func_74782_a("GuiText", gui);
      task.diskCommitted.func_74782_a("Graphics", image);
   }

   private int desktopButton(){return media==null?6:button(media.launch());}

   private static boolean owned(CaseWasm task, EntityPlayerMP player, long panel) {
      HybridTasks job = task == null ? null : task.clientJob;
      return job != null && !job.stopped && task.active()
         && job.player == player && job.panel == panel;
   }

   // Minimize by returning focus to the real running desktop. Keep the worker,
   // game state and reservation alive. Ignore stale clicks and foreign jobs.
   static boolean focus(CaseWasm host, EntityPlayerMP player, long panel, int from, int to) {
      if (!host.desktop() || host.pendingLaunch != null && host.pendingLaunch.media != null) return false;
      CaseWasm current = host.jobs.get(host.focused);
      if (from == 0 ? host.focused != 0 : !owned(current,player,panel)
         || current.clientJob.desktopButton() != from) return false;
      int next = 0;
      if (to != 0) {
         for (CaseWasm task : host.jobs.values()) {
            if (owned(task,player,panel) && task.clientJob.desktopButton() == to) {
               next = task.taskId;
               desktopImage(host,task);
               break;
            }
         }
         if (next == 0) return false;
      }
      if (next == host.focused) return false;
      host.focusDesktopTask(next);
      return true;
   }

   static boolean keyboard(CaseWasm var0, RackBlade var1, RackDisplayKey var2, EntityPlayerMP var3) {
      if (!Screens.input(var0, var1, var2.panel)) {
         return false;
      } else {
         CaseWasm var4 = var0.jobs.get(var0.focused);
         if (var2.setup && var2.key == 68) {
            String var5 = launch(var0, var1, var3, var2.panel.func_177986_g(), inserted(var1), null);
            if (var5 != null) {
               var3.func_146105_b(new TextComponentString("OASM   " + var5), true);
            }

            return false;
         } else if (var4 != null && var4.clientJob != null) {
            return var2.setup && CaseWasm.chord(var2.key) != 0 && (var2.key != 46 || var3 == var4.clientJob.player);
         } else {
            if ((var2.key == 28 || var2.key == 156) && var0.diskBoot()) {
               var0.pendingLaunch = new HybridTasks.Pending(var0.focused, var3, var2.panel.func_177986_g(), System.nanoTime(), null);
            }

            return true;
         }
      }
   }

   static void foregroundFork(CaseWasm var0) {
      CaseWasm var1 = var0.owner == null ? var0 : var0.owner;
      HybridTasks.Pending var2 = var1.pendingLaunch;
      if (var2 != null && var2.media == null && var2.task == var0.taskId) {
         var1.pendingLaunch = new HybridTasks.Pending(var1.focused, var2.player, var2.panel, var2.time, null);
      }
   }

   // K9 forks its shell for an external command. Transfer the pending request
   // back to K9 only when that exact foreground launcher exits successfully.
   // Checking resources earlier charges the entire inherited WASM heap twice.
   static void finishLauncher(CaseWasm host, CaseWasm child, int status) {
      Pending request = host.pendingLaunch;
      if (request == null || request.media == null || request.task != child.taskId) return;
      if (status == 0 && request.valid(host) && host.desktop() && child.diskImage == host.diskImage) {
         host.pendingLaunch = new Pending(0, request.player, request.panel, request.time, request.media, request.disk);
      } else host.pendingLaunch = null;
   }

   static boolean secondary(byte[] var0, CaseWasm var1, NBTTagCompound var2, byte[] var3) throws IOException {
      CaseWasm var4 = var1.owner == null ? var1 : var1.owner;
      HybridTasks.Pending var5 = var4.pendingLaunch;
      if (var5 != null && var5.media == null && var5.valid(var4) && var4.jobs.getOrDefault(var4.focused, var4) == var1) {
         var4.pendingLaunch = null;
         HybridTasks.App var6 = LocalGames.isDoomLauncher(var0) ? DOOM : (LocalGames.isQuakeLauncher(var0) ? QUAKE : null);
         if (var6 != null) {
            GameLaunch var7;
            try {
               var7 = GameLaunch.parse(var6, var3);
            } catch (IllegalArgumentException var16) {
               if (var5.player != null) {
                  var5.player.func_146105_b(new TextComponentString(var16.getMessage()), false);
               }

               var2.func_74768_a("Reply", -1);
               return true;
            }

            BootDrive.Model var8 = BootDrive.Model.SSD;
            int var9 = 1;
            long var10 = var5.panel;
            ItemStack var17 = AppDrive.storage(var1);
            if (var1.hardware instanceof RackBlade var12) {
               if (var17 != null && NetBoot.soundDisk(var17).func_77973_b() instanceof BootDrive var14) {
                  var8 = var14.driveModel;
                  var9 = Bounds.clamp((long)StripedDrive.lanes(NetBoot.soundDisk(var17)), 1, 32);
                  TileEntity var18 = NetBoot.soundSource(var17, var12.rack);
                  if (var18 != null) {
                     var10 = var18.func_174877_v().func_177986_g();
                  }
               }
            }

            var4.pendingLaunch = new HybridTasks.Pending(var5.task, var5.player, var5.panel, var5.time, new ClientGrant.Import(var7, var8, var9, var10), var17);
            var2.func_74768_a("Reply", 0);
            return true;
         }
      }

      return DiskGuest.secondary(var0);
   }

   private static String launch(CaseWasm var0, RackBlade var1, EntityPlayerMP var2, long var3, HybridTasks.App var5, ClientGrant.Import var6) {
      return launch(var0, var1, var2, var3, var5, var6, var6 == null ? ItemStack.field_190927_a : AppDrive.storage(var0));
   }

   private static String launch(CaseWasm var0, RackBlade var1, EntityPlayerMP var2, long var3, HybridTasks.App var5, ClientGrant.Import var6, ItemStack storage) {
      if (var0.diskBoot() && !var1.bios.open && var1.rack.powered) {
         if (var5 == null) {
            return "Insert the 10 in 1 Game Pack";
         } else {
            for (CaseWasm var8 : var0.jobs.values()) {
               HybridTasks var9 = var8.clientJob;
               if (var9 != null && var9.app.id() == var5.id() && var9.player == var2) {
                  if (var6 != null && var9.media != null) {
                     int target = button(var6.launch());
                     if (target != button(var9.media.launch())) continue;
                     if (var9.media.launch().equals(var6.launch()) && focus(var0,var2,var3,0,target)) return null;
                  }
                  return "Game already running. Use Ctrl+Left or Ctrl+Right";
               }
            }

            IocClock var11 = var1.clock(var0.poweredTicks);
            String var12 = check(var0, var11, var5);
            if (var12 != null) {
               return var12;
            } else {
               HybridTasks var13 = new HybridTasks(var5, var2, var1.id, var3);
               var13.media = var6;
               var13.storage = storage;
               if (var13.connected() && var2.field_70170_p == var1.rack.func_145831_w() && var13.inReach(var1)) {
                  var13.ack = ClientGrant.reserve(var2, var13.token);
                  if (var13.ack == null) {
                     return "Close a private task before opening another";
                  } else {
                     CaseWasm var10 = attach(var0, var11, var13);
                     if (var10 == null) {
                        ClientGrant.release(var2, var13.token);
                        return "No free task slots";
                     } else {
                        var13.send(var10, var1, var11, 1);
                        var1.markChanged();
                        return null;
                     }
                  }
               } else {
                  return "Open the connected monitor and try again";
               }
            }
         }
      } else {
         return "Boot the computer first";
      }
   }

   private boolean connected() {
      NetHandlerPlayServer var1 = this.player.field_71135_a;
      return var1 != null && var1.field_147371_a.func_150724_d() && this.player.func_70089_S();
   }

   private boolean inReach(RackBlade var1) {
      World var2 = this.player.field_70170_p;
      BlockPos var3 = BlockPos.func_177969_a(this.panel);
      return this.player.func_174831_c(var3) <= 64.0 && var2.func_175667_e(var3) && VgaCable.source(var2, var3) == var1;
   }

   static void shareGpu(CaseWasm var0, IocClock var1) {
      int var2 = 0;

      for (CaseWasm var4 : var0.jobs.values()) {
         if (var4.clientJob != null && var4.active()) {
            var2++;
         }
      }

      if (var2 != 0 && var1.videoBytes > 0) {
         int var5 = var1.graphicsBandwidth > 0 ? var1.graphicsBandwidth : var1.videoBytes;
         int var6 = var1.rasterSamples > 0 ? var1.rasterSamples : var5 / 4;
         var1.graphicsBandwidth = Math.max(1, var5 / (var2 + 1));
         var1.rasterSamples = Math.max(1, var6 / (var2 + 1));
      }
   }

   private void send(CaseWasm var1, RackBlade var2, IocClock var3, int var4) {
      this.untilRefresh = 10;
      shareGpu(var1.owner, var3);
      PixelGpu var5 = new PixelGpu(
         new NBTTagCompound(),
         var3.videoBytes,
         var3.gpuPercent,
         var3.gpuMemoryPercent,
         var3.linkedCards,
         var3.linkLimit,
         var3.additionalGpuPercent,
         var3.graphicsBandwidth,
         var3.rasterSamples
      );
      ClientGrant var6 = new ClientGrant(
         this.token, this.machine, this.panel, this.app.id, var4, Ps2.devices(var2), fuel(var1.owner, var1, var3), var5.acceleratorBytes, var5.rasterRemaining
      );
      var6.diskReady = this.diskReady;
      if (this.app == QUAKE) {
         Screens.configure(var1.owner, var3);
         var6.video = this.app.vramBytes;
         // The private engine currently accepts at most 1280x960. Offer its
         // highest native mode on larger desktops instead of its 320 fallback.
         var6.mode = MonitorModes.gameMode(var3.osMode);
         var6.cards = Bounds.clamp((long)var3.linkedCards, 1, 32);
         var6.limit = Bounds.clamp((long)var3.linkLimit, 1, 32);
         var6.extraGpu = Bounds.clamp((long)var3.additionalGpuPercent, 0, 100);
      }

      if (this.app != PACK) {
         var6.speakers = List.copyOf(GameAudio.outputs(var2.rack.func_145831_w(), var2));
      }

      if (var4 == 1) {
         var6.media = this.media;
      }

      RackInteractions.NET.sendTo(var6, this.player);
   }

   static boolean tick(CaseWasm var0) {
      HybridTasks var1 = var0.clientJob;
      if (!var1.stopped
         && var1.ack != null
         && !var1.ack.ended
         && System.nanoTime() - var1.ack.last < 5000000000L
         && var0.hardware instanceof RackBlade var2
         && var2.rack.powered
         && var1.machine.equals(var2.id)
         && var1.connected()
         && var1.player.field_70170_p == var2.rack.func_145831_w()) {
         if (var1.media != null) {
            if (var1.ack.advance) {
               var1.ack.advance = false;
               ClientGrant.Import prior = var1.media;
               DoomLaunch next = prior.launch() instanceof DoomLaunch game ? game.next() : null;
               if (next == null || !var1.inReach(var2)) return true;
               IocClock clock = var2.clock(var0.owner.poweredTicks);
               var1.app = next.app();
               String error = check(var0.owner, clock, null);
               if (error != null) {
                  ClientGrant.failed(var1.player, var2.id, var1.panel, var1.app, error, var1.token);
                  return true;
               }
               var1.media = new ClientGrant.Import(next, prior.model(), prior.lanes(), prior.position());
               var1.send(var0, var2, clock, 1);
               return false;
            }
            ItemStack disk = NetBoot.soundDisk(var1.storage);
            TileEntity source = NetBoot.soundSource(var1.storage, var2.rack);
            boolean ready = DriveSounds.spinning(source, disk);
            if (var1.ack.motor || var1.ack.activity != 0) {
               ready = DriveSounds.arrayReady(source, disk);
               if (ready && var1.ack.activity != 0 && disk.func_77973_b() instanceof BootDrive drive) {
                  int kind = DriveSounds.kind(drive.driveModel);
                  if (kind >= 0) DriveSounds.enqueue(source, kind, GameMedia.head(var1.ack.activity));
                  var1.ack.activity = 0;
               }
            }
            if (var1.diskReady != ready) {
               var1.diskReady = ready;
               var1.untilRefresh = 0;
            }
            if (var1.ack.floppy.complete() && var1.inReach(var2)) {
               GameMedia.answer(var1.ack.floppy, var1.token, var1.app, var0.owner, var1.player);
            }
         }
         if (--var1.untilRefresh > 0) {
            return false;
         }

         IocClock var4 = var2.clock(var0.owner.poweredTicks);
         var1.park = !var1.inReach(var2) || check(var0.owner, var4, null) != null;
         if (!var1.park && (var1.app != PACK || inserted(var2) == var1.app)) {
            var1.send(var0, var2, var4, 2);
            return false;
         }
      }

      var0.active = false;
      return true;
   }

   static void stop(CaseWasm var0) {
      HybridTasks var1 = var0.clientJob;
      if (var1 != null && !var1.stopped) {
         var1.stopped = true;
         var0.active = false;
         if (var1.ack != null) {
            ClientGrant.release(var1.player, var1.token);
            if (!var1.ack.ended && var1.connected()) {
               RackInteractions.NET.sendTo(new ClientGrant(var1.token, var1.machine, var1.panel, var1.app.id, var1.park ? 4 : 3, 0, 0L, 0, 0), var1.player);
            }
         }
      }
   }

   static void afterTick(CaseWasm var0) {
      if (var0.owner == null) {
         if (!var0.active()) {
            detach(var0);
         } else {
            HybridTasks.Pending var1 = var0.pendingLaunch;
            if (var1 != null) {
               if (!var1.valid(var0)) {
                  var0.pendingLaunch = null;
               } else if (var1.media != null) {
                  CaseWasm launcher = var0.jobs.get(var1.task);
                  if (launcher != null && launcher.diskImage == var0.diskImage && var0.desktop()) return;
                  if (var0.hardware instanceof RackBlade var2) {
                     String var4 = launch(var0, var2, var1.player, var1.panel, var1.media.launch().app(), var1.media, var1.disk);
                     var0.pendingLaunch = null;
                     if (var4 != null) {
                        ClientGrant.failed(var1.player, var2.id, var1.panel, var1.media.launch().app(), var4);
                     }
                  }
               }
            }
         }
      }
   }

   static void detach(CaseWasm var0) {
      if (var0.owner == null) {
         var0.pendingLaunch = null;
         Iterator var1 = var0.jobs.values().iterator();

         while (var1.hasNext()) {
            CaseWasm var2 = (CaseWasm)var1.next();
            if (var2.clientJob != null) {
               stop(var2);
               var1.remove();
               if (var0.focused == var2.taskId) {
                  var0.focused = 0;
                  var0.focusChanged = true;
               }
            }
         }
      }
   }

   static void filterSave(CaseWasm var0, NBTTagCompound var1) {
      if (var0.owner == null) {
         NBTTagCompound var2 = var1.func_74775_l("NativeJobs");

         for (CaseWasm var4 : var0.jobs.values()) {
            if (var4.clientJob != null) {
               var2.func_82580_o(Integer.toString(var4.taskId));
               if (var4.taskId == var0.focused) {
                  var1.func_74768_a("FocusedJob", 0);
               }
            }
         }

         if (var0.desk != null) {
            int[] var7 = var1.func_74759_k("MonitorTasks");
            byte var8 = 0;

            for (int var5 = 0; var5 + 2 < var7.length; var5 += 3) {
               CaseWasm var6 = var0.jobs.get(var7[var5]);
               if (var7[var5] == 0 || var6 != null && var6.clientJob == null) {
                  System.arraycopy(var7, var5, var7, var8, 3);
                  var8 += 3;
               }
            }

            if (var8 < var7.length) {
               var1.func_74783_a("MonitorTasks", Arrays.copyOf(var7, var8));
            }
         }
      }
   }

   record App(int id, String name, String module, int ramKiB, int vramBytes) {
   }

   record Pending(int task, EntityPlayerMP player, long panel, long time, ClientGrant.Import media, ItemStack disk) {
      Pending(int task, EntityPlayerMP player, long panel, long time, ClientGrant.Import media) {
         this(task, player, panel, time, media, null);
      }
      boolean valid(CaseWasm var1) {
         return this.task == var1.focused && System.nanoTime() - this.time < 5000000000L;
      }
   }
}
