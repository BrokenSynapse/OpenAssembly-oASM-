package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.item.ItemStack;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import net.minecraft.util.math.BlockPos;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import org.apache.logging.log4j.LogManager;

/** Owns the server-side machine and worker lifecycle. A private game runs on its controlling client. */
final class CaseWasm {
   // Keep forked WASM programs off the shell workers without exceeding the
   // configured host limit. A single-worker server necessarily serializes them.
   private static final int APP_THREADS = IocClock.workerThreads > 1 ? Math.max(1,IocClock.workerThreads / 3) : 0;
   private static final ThreadPoolExecutor POOL = workers(IocClock.workerThreads - APP_THREADS, "OpenAssembly WASM");
   private static final ThreadPoolExecutor APPS = APP_THREADS == 0 ? POOL : workers(APP_THREADS, "OpenAssembly app");

   private static ThreadPoolExecutor workers(int size,String name) {
      return new ThreadPoolExecutor(size,size,30L,TimeUnit.SECONDS,new ArrayBlockingQueue<>(16),r -> {
         Thread t = new Thread(r,name);
         t.setDaemon(true);
         return t;
      });
   }

   private static final ScheduledExecutorService WATCHDOG = Executors.newSingleThreadScheduledExecutor(r -> {
      Thread thread = new Thread(r, "OpenAssembly guest deadline");
      thread.setDaemon(true);
      return thread;
   });
   private static final byte[] BOOT = "local n=0 while true do n=n+1 industrial_request(1,1,0,n) end".getBytes(StandardCharsets.US_ASCII);
   private static Path assets;
   private volatile NBTTagCompound committed = new NBTTagCompound();
   private NBTTagCompound smpCommitted = new NBTTagCompound();
   private boolean smp;
   byte[] diskImage = new byte[0];
   NBTTagCompound suspendedShell;
   private byte[] shellImage;
   private int diskCores;
   final LinkedHashMap<Integer, CaseWasm> jobs = new LinkedHashMap<>();
   private final LinkedHashMap<Integer, Integer> completedJobs = new LinkedHashMap<>();
   CaseWasm owner;
   int lane;
   private int parentTask;
   int taskId;
   int nextTask = 1;
   int focused;
   private int diskVersion;
   private int dispatchVersion;
   boolean focusChanged;
   private long slideSerial;
   private int slideDirection;
   private NBTTagCompound slideSource;
   private NBTTagCompound slideOutput;
   private boolean peripheralContinuation;
   private long lastPeripheralTick = Long.MIN_VALUE;
   private static final Map<MinecraftServer, Set<CaseWasm>> PERIPHERAL_FLIGHTS = new WeakHashMap<>();
   private static final Map<MinecraftServer, Set<CaseWasm>> REACTOR_FLIGHTS = new WeakHashMap<>();
   private boolean baseline;
   ItemStack bootMedium = ItemStack.field_190927_a;
   private KeyboardInput pendingInput = new KeyboardInput();
   private UUID checkpointDrive;
   private KeyboardInput liveKeys;
   // Key presses may arrive after an earlier blocking read already completed
   // in this tick. Spend only its leftover CPU budget, with bounded wakeups.
   static final class InputTurns {
      private long tick=Long.MIN_VALUE;
      private int count;
      private IocClock dispatched;
      boolean ready(long now,boolean waiting){
         return now!=tick || waiting && count<5 && dispatched!=null && dispatched.unusedFuel>0;
      }
      void begin(long now,IocClock clock,boolean interactive){
         if(now!=tick){tick=now;count=0;}
         else if(interactive && dispatched!=null)clock.a=Math.min(clock.a,dispatched.unusedFuel);
         dispatched=clock;
         count++;
      }
   }
   private final InputTurns turns = new InputTurns();
   private BlockPos inputPanel;
   private boolean shellInput;

   void panelKey(BlockPos panel, char c, int scan) {
      CaseWasm target=visible();
      target.inputPanel=panel.func_185334_h();
      // Queue the complete tap before starting a worker. Dispatching on the
      // first half can otherwise cost an entire second epoch for the release.
      target.queueKey(c,scan,true);
      target.queueKey(c,scan,false);
      target.wakeForInput();
   }

   void panelPointer(BlockPos panel,int kind,int x,int y,int button) {
      visible().inputPanel=panel.func_185334_h();
      pointer(kind,x,y,button);
   }

   // Publish completed input on the simulation thread, between world ticks.
   private void echo(Future<NBTTagCompound> completed) {
      if (flight != completed || !active || inputPanel == null || !(hardware instanceof RackBlade blade)
            || !blade.rack.powered || blade.bios.open || blade.rack.func_145837_r()) return;
      var world = blade.rack.func_145831_w();
      if (world == null || !world.func_175667_e(inputPanel) || VgaCable.source(world, inputPanel) != blade) return;
      if (collectInput()) {
         blade.markChanged();
         var origin = VgaCable.origin(world, inputPanel);
         if (world.func_175625_s(origin) instanceof RackVideo.Receiver receiver)
            receiver.video().tick(world.func_175625_s(origin));
      }
   }
   private NBTTagCompound routedSource;
   private NBTTagCompound routedOutput;
   NBTTagCompound diskCommitted = new NBTTagCompound();
   private boolean opticalProgram;
   private int worldRestores;
   private Future<NBTTagCompound> flight;
   private Future<CaseWasm.Upgrade> upgrade;
   private ItemStack upgradeDrive;
   private byte[] upgradeSnapshot;
   private MediaView upgradeMedia;
   private int cooldown;
   private boolean retriedTransfer;
   long poweredTicks;
   private final GuestRamPages.Owner memoryOwner = new GuestRamPages.Owner();
   DiskGuest diskWorker = new DiskGuest(this.memoryOwner);
   private boolean selected;
   boolean active;
   private String error = "";
   private final PeripheralAsync async = new PeripheralAsync();
   private final PeripheralBudget peripheralBudget = new PeripheralBudget();
   WasmHost hardware;
   MediaView mountedOptical = MediaView.NONE;
   byte[] floppy = new byte[0];
   MonitorDesk desk;
   int panelTask;
   HybridTasks clientJob;
   HybridTasks.Pending pendingLaunch;
   DriveSounds mechanics;

   static ScheduledFuture<?> deadline(Process child, int seconds) {
      return WATCHDOG.schedule(() -> child.destroyForcibly(), (long)seconds, TimeUnit.SECONDS);
   }

   static Future<InstallationCD.Reply> runCD(String media, int recorded, String command, int bays, int selected, byte[] base, boolean occupied, int capacity) {
      return POOL.submit(
         () -> {
            InstallationCD disk = new InstallationCD(media);
            if (!media.isEmpty() && !media.startsWith("ioc-")) {
               return disk.run(command, bays, selected, base, occupied, recorded, capacity);
            } else {
               String cmd = command.trim().toLowerCase(Locale.ROOT);
               if (!cmd.equals("boot") && !cmd.equals("drives")) {
                  if (!cmd.matches("[0-9]{1,2}") && !cmd.matches("[a-d]")) {
                     if (selected >= 0 && (bays & 1 << selected) != 0) {
                        if (media.equals("ioc-python") && cmd.equals("install") && !occupied) {
                           int required = BootDrive.word(disk.read("CATALOG.BIN;1"), 0);
                           if (required > capacity) {
                              return new InstallationCD.Reply(
                                 0,
                                 selected,
                                 "Python needs " + (required + 1023) / 1024 + " KiB; drive " + (selected + 1) + " has " + capacity / 1024 + " KiB.",
                                 null
                              );
                           }
                        }

                        InstallationCD.Reply reply = disk.run(cmd, 1, 0, base, occupied, recorded, capacity);
                        return new InstallationCD.Reply(reply.code, selected, reply.output, reply.writes);
                     } else {
                        return new InstallationCD.Reply(0, -1, "Select a drive number first.", null);
                     }
                  } else {
                     int n = Character.isDigit(cmd.charAt(0)) ? Integer.parseInt(cmd) - 1 : cmd.charAt(0) - 'a';
                     return n >= 0 && n < 31 && (bays & 1 << n) != 0
                        ? new InstallationCD.Reply(0, n, "Drive " + (n + 1) + " selected. Type install or upgrade.", null)
                        : new InstallationCD.Reply(0, selected, "That drive is empty.", null);
                  }
               } else {
                  StringBuilder list = new StringBuilder("Select drive number:");

                  for (int i = 0; i < 31; i++) {
                     if ((bays & 1 << i) != 0) {
                        list.append(" ").append(i + 1);
                     }
                  }

                  if (bays == 0) {
                     list.append(" (no drives)");
                  }

                  return new InstallationCD.Reply(0, selected, list.toString(), null);
               }
            }
         }
      );
   }

   static void flushPeripherals(MinecraftServer server, boolean beforeWorld) {
      Map<MinecraftServer, Set<CaseWasm>> flights = beforeWorld ? REACTOR_FLIGHTS : PERIPHERAL_FLIGHTS;
      Set<CaseWasm> pending = flights.remove(server);
      if (pending != null) {
         long deadline = System.nanoTime() + 6000000L;

         while (!pending.isEmpty() && System.nanoTime() < deadline) {
            boolean progressed = false;
            Iterator<CaseWasm> it = pending.iterator();

            while (it.hasNext() && System.nanoTime() < deadline) {
               CaseWasm vm = it.next();
               if (vm.active && vm.flight != null) {
                  if (vm.flight.isDone()) {
                     if (!vm.collect(beforeWorld)) {
                        if (beforeWorld && vm.flight != null) {
                           REACTOR_FLIGHTS.computeIfAbsent(server, k -> new LinkedHashSet<>()).add(vm);
                        }

                        it.remove();
                     } else {
                        progressed = true;
                        vm.hardware.markChanged();
                        if (vm.active && vm.peripheralContinuation) {
                           vm.dispatch();
                        } else {
                           it.remove();
                        }
                     }
                  }
               } else {
                  it.remove();
               }
            }

            if (!progressed && !pending.isEmpty()) {
               if (beforeWorld) {
                  Thread.yield();
               } else {
                  LockSupport.parkNanos(100000L);
               }
            }
         }

         if (beforeWorld && !pending.isEmpty()) {
            REACTOR_FLIGHTS.computeIfAbsent(server, k -> new LinkedHashSet<>()).addAll(pending);
         }
      }
   }

   CaseWasm root() {
      return this.owner == null ? this : this.owner;
   }

   private CaseWasm visible() {
      return this.jobs.getOrDefault(this.focused, this);
   }

   static int chord(int scan) {
      return MonitorDesk.chord(scan == 203 ? 130 : (scan == 205 ? 131 : (scan == 20 ? 132 : (scan == 46 ? 133 : 0))), scan);
   }

   boolean taskControl(int action) {
      if (this.active && this.diskBoot() && action >= 130 && action <= 133) {
         int previousFocus = this.focused;
         if (action == 132) {
            this.focused = 0;
         } else if (action == 133) {
            if (this.focused == 0) {
               if (this.suspendedShell == null) {
                  return false;
               }

               this.discardFlight();
               this.diskCommitted = this.resumeShell(130);
            } else {
               this.finishJob(this.focused, 130);
            }
         } else {
            List<Integer> ids = new ArrayList<>(this.jobs.keySet());
            Collections.sort(ids);
            ids.add(0, 0);
            this.focused = ids.get(Math.floorMod(ids.indexOf(this.focused) + (action == 131 ? 1 : -1), ids.size()));
         }

         if (this.focused != previousFocus && action != 133) {
            this.slideSerial = System.nanoTime();
            this.slideDirection = action == 130 ? -1 : 1;
         }

         this.focusChanged = true;
         return true;
      } else {
         return false;
      }
   }

   boolean desktopCommand(int id,int command) {
      CaseWasm app=jobs.get(id);
      if(!desktop()||app==null||app.clientJob!=null||app.suspendedShell==null)return false;
      if(command==0 && focused==0)focusDesktopTask(id);
      else if(command==1 && focused==id)focusDesktopTask(0);
      else if(command==2 && focused==id){finishJob(id,130);focusDesktopTask(0);}
      else return false;
      return true;
   }

   void focusDesktopTask(int next) {
      this.pendingLaunch = null;
      this.focused = next;
      this.focusChanged = true;
      this.slideSerial = 0;
      this.slideOutput = this.slideSource = null;
      if (this.desk != null) {
         this.desk.location.put(next,this.desk.input);
         this.desk.front.put(this.desk.input,next);
         this.desk.lastFocus = next;
      }
   }

   private void finishJob(int id, int status) {
      CaseWasm task = this.jobs.remove(id);
      if (task != null) {
         for (CaseWasm job : new ArrayList<>(this.jobs.values())) {
            if (job.parentTask == id) {
               this.finishJob(job.taskId, 130);
            }
         }

         task.active = false;
         task.discardFlight();
         if (this.focused == id) {
            HybridTasks.finishLauncher(this, task, status);
            this.focused = 0;
         }

         this.completedJobs.put(id, status);
         if (this.completedJobs.size() > 128) {
            this.completedJobs.remove(this.completedJobs.keySet().iterator().next());
         }

         this.focusChanged = true;
      }
   }

   private void stopMusic() {
      if (music!=null) {
         if (music.track!=null) music.stop();
         music=null;
      }
   }

   private void clearJobs() {
      stopMusic();
      for (CaseWasm job : this.jobs.values()) {
         job.discardFlight();
      }

      this.jobs.clear();
      this.completedJobs.clear();
      this.focused = 0;
      this.nextTask = 1;
      this.slideSerial = 0L;
      this.slideSource = this.slideOutput = null;
      this.desk = null;
   }

   private void taskRequest(NBTTagCompound next) {
      int op = next.func_74762_e("TaskOp");
      int arg = next.func_74762_e("TaskArg");
      next.func_82580_o("TaskOp");
      next.func_82580_o("TaskArg");
      CaseWasm host = this.root();
      int reply = -1;
      int preference = next.func_74762_e("TaskLane");
      next.func_82580_o("TaskLane");
      IocClock sample = this.hardware != null && op == 44 ? this.hardware.clock(this.poweredTicks) : null;
      int lanes = sample != null && sample.logicalThreads > 0 ? sample.logicalThreads : Math.max(1, this.diskCores);
      if (op == 44 && preference >= 0 && preference <= lanes && host.jobs.size() < Math.max(8, lanes)) {
         CaseWasm child = new CaseWasm();
         child.owner = host;
         child.diskWorker = new DiskGuest(host.memoryOwner);
         child.taskId = host.nextTask++;
         child.parentTask = this.taskId;
         if (preference > 0) {
            child.lane = preference - 1;
         } else {
            int cores = sample != null && sample.physicalCores > 0 ? Math.min(lanes, sample.physicalCores) : lanes;
            child.lane = HybridTasks.choose(host,lanes,cores);
         }

         child.selected = this.selected;
         child.smp = this.smp;
         child.baseline = this.baseline;
         child.active = true;
         child.diskCores = this.diskCores;
         child.diskImage = this.diskImage;
         child.bootMedium = this.bootMedium;
         child.checkpointDrive = this.checkpointDrive;
         child.hardware = this.hardware;
         child.poweredTicks = this.poweredTicks;
         child.diskCommitted = next.func_74737_b();
         child.diskCommitted.func_74768_a("Reply", 0);
         host.jobs.put(child.taskId, child);
         if (arg != 0 && host.focused == this.taskId) {
            host.focused = child.taskId;
            HybridTasks.foregroundFork(this);
         }

         host.focusChanged = true;
         reply = child.taskId;
      } else if (op == 45 && this.owner != null) {
         next.func_74757_a("Halted", true);
         next.func_74768_a("Exit", arg);
         reply = 0;
      } else if (op == 46) {
         reply = host.jobs.containsKey(arg) ? 0 : (host.completedJobs.containsKey(arg) ? 1 : -1);
      } else if (op == 47 && host.completedJobs.containsKey(arg)) {
         reply = host.completedJobs.remove(arg);
      }

      next.func_74768_a("Reply", reply);
   }

   void bindDrive(ItemStack drive) {
      this.bindDrive(drive, 0);
   }

   boolean bindDrive(ItemStack drive, int entry) {
      if (!this.diskBoot()) {
         this.bootMedium = drive;
         return true;
      } else {
         UUID id = BootDrive.identity(drive);
         if (this.checkpointDrive != null && !this.checkpointDrive.equals(id)) {
            boolean running = this.active;
            this.discardFlight();

            try {
               this.coldBootDisk(BootDrive.read(drive, entry), this.diskCores);
               this.active = running;
            } catch (IOException var6) {
               this.active = false;
               this.error = var6.getMessage();
               return false;
            }
         }

         this.bootMedium = drive;
         this.checkpointDrive = id;
         return true;
      }
   }

   boolean baseline() {
      return this.diskBoot() && this.baseline;
   }

   void key(char c, int scan, boolean down) {
      CaseWasm target=visible();
      if(target.queueKey(c,scan,down))target.wakeForInput();
   }

   private boolean queueKey(char c,int scan,boolean down) {
      if(clientJob!=null || pendingInput.length()>=8192 || scan<0 || scan>255)return false;
      char fallback = !down
         ? 0
         : (
            scan != 28 && scan != 156
               ? (scan == 14 ? 8 : (scan == 15 ? 9 : (scan == 200 ? 16 : (scan == 208 ? 14 : (scan == 203 ? 2 : (scan == 205 ? 6 : c))))))
               : 10
         );
      char guestChar = scan == 14 ? 8 : (scan == 15 ? 9 : (scan != 28 && scan != 156 ? c : 13));
      int code = 1073741824 | (down ? 0 : 536870912) | scan << 16 | guestChar;
      if (down) shellInput = true;
      this.pendingInput.appendEvent(fallback, code);
      if (this.liveKeys != null) {
         this.liveKeys.appendEvent(fallback, code);
      }

      return true;
   }

   private byte[] checkedDesktop;
   private boolean bundledDesktop;

   boolean desktop() {
      if (suspendedShell == null) {
         checkedDesktop = null;
         return false;
      }
      if (checkedDesktop != diskImage) {
         checkedDesktop = diskImage;
         bundledDesktop = K9Package.matches(diskImage);
      }
      return bundledDesktop;
   }

   boolean playerFocused(){return RecordTracks.player(visible());}

   boolean desktopFocused() {
      return visible().desktop();
   }

   void pointer(int kind, int x, int y, int button) {
      if (this.clientJob == null) {
         if (this.focused != 0) {
            this.visible().pointer(kind, x, y, button);
         } else if (this.pendingInput.length() < 8192) {
            int code = kind >= 4 ? 0x20000000 | button << 24 | (x & 3072) << 12 | (y & 1024) << 15 | (kind - 4) << 20 | (y & 1023) << 10 | (x & 1023)
               : 0x10000000 | button << 18 | kind << 16 | y << 7 | x;
            this.pendingInput.appendEvent('\u0000', code);
            if (this.liveKeys != null) {
               this.liveKeys.appendEvent('\u0000', code);
            }

            this.wakeForInput();
         }
      }
   }

   void input(char c) {
      if (this.clientJob == null) {
         if (this.focused != 0) {
            this.visible().input(c);
         } else {
            if (this.pendingInput.length() < 8192) {
               shellInput = true;
               this.pendingInput.append(String.valueOf(c), false);
               if (this.liveKeys != null) {
                  this.liveKeys.append(String.valueOf(c), false);
               }

               this.wakeForInput();
            }
         }
      }
   }

   boolean paste(String text) {
      if (this.focused != 0) {
         return this.visible().paste(text);
      } else {
         text = text.replace("\r\n", "\n").replace('\r', '\n');
         if (text.length() > 8192 - this.pendingInput.length()) {
            return false;
         } else {
            shellInput = true;
            this.pendingInput.append(text, true);
            if (this.liveKeys != null) {
               this.liveKeys.append(text, true);
            }

            this.wakeForInput();
            return true;
         }
      }
   }

   private void wakeForInput() {
      this.cooldown = 0;
      if (this.hardware != null && this.active && this.baseline()) {
         this.hardware.requestInputFlush();
      }

      if (active && baseline()) {
         if (collect() && hardware!=null) hardware.markChanged();
         dispatchInput();
      }
   }

   private void dispatchInput() {
      if (!active || flight!=null || pendingInput.length()==0 || !baseline())return;
      boolean foreground=inputPanel!=null && root().visible()==this && (suspendedShell==null || desktop());
      if (turns.ready(poweredTicks,foreground && diskCommitted.func_74767_n("WaitingForKey")))
         dispatch(true);
   }

   NBTTagCompound scanout() {
      NBTTagCompound image = this.visible().localScanout();
      if (this.slideSerial != 0L && this.active) {
         if (image == this.slideSource && this.slideOutput != null && this.slideOutput.func_74763_f("SlideSerial") == this.slideSerial) {
            return this.slideOutput;
         } else {
            NBTTagCompound output = new NBTTagCompound();
            if (image != null) {
               for (String key : image.func_150296_c()) {
                  output.func_74782_a(key, image.func_74781_a(key));
               }
            }

            NBTTagCompound view = output.func_74775_l("GuiText").func_74737_b();
            view.func_74772_a("SlideSerial", this.slideSerial);
            view.func_74768_a("SlideDirection", this.slideDirection);
            view.func_74768_a("WindowId", this.focused);
            output.func_74782_a("GuiText", view);
            this.slideSource = image;
            this.slideOutput = output;
            return output;
         }
      } else {
         return image;
      }
   }

   NBTTagCompound localScanout() {
      if (this.active && this.diskCommitted.func_74764_b("Graphics")) {
         NBTTagCompound g = this.diskCommitted.func_74775_l("Graphics");
         if (!g.func_74764_b("OutputRoute")) {
            this.routedSource = this.routedOutput = null;
            return g;
         } else if (g == this.routedSource) {
            return this.routedOutput;
         } else if (g.func_74762_e("OutputRoute") == 0) {
            return null;
         } else {
            NBTTagCompound display = new NBTTagCompound();

            for (String field : new String[]{"W", "H", "F", "Seq", "GuiText"}) {
               if (g.func_74764_b(field)) {
                  display.func_74782_a(field, g.func_74781_a(field));
               }
            }

            String page = g.func_74764_b("Front") ? "Front" : "Back";
            String palette = g.func_74764_b("VisiblePalette") ? "VisiblePalette" : "Palette";
            if (g.func_74764_b(page)) {
               display.func_74782_a("Front", g.func_74781_a(page));
            }

            if (g.func_74764_b(palette)) {
               display.func_74782_a("VisiblePalette", g.func_74781_a(palette));
            }

            this.routedSource = g;
            this.routedOutput = display;
            return display;
         }
      } else {
         return null;
      }
   }

   int[] cellColors(boolean foreground) {
      return this.focused != 0 ? this.visible().cellColors(foreground) : this.diskCommitted.func_74759_k(foreground ? "CellFG" : "CellBG");
   }

   String terminal() {
      return this.terminal(false);
   }

   String displayTerminal() {
      return this.terminal(true);
   }

   private String terminal(boolean caret) {
      if (this.focused != 0) {
         return this.visible().terminal(caret);
      } else {
         String stream = this.diskCommitted.func_74779_i("Terminal");
         String screen = this.diskCommitted.func_74779_i("TextCells");
         int tail = this.diskCommitted.func_74762_e("SerialCaret");
         if (caret && tail > 0) {
            int at = Math.max(0, stream.length() - tail + 1);
            stream = stream.substring(0, at) + "▏" + stream.substring(at);
         }

         int cell = this.diskCommitted.func_74762_e("ScreenCaret") - 1;
         if (caret && cell >= 0 && cell < screen.length()) {
            screen = RackInk.caret(screen.substring(0, cell) + "▏" + screen.substring(cell + 1), screen, cell, this.diskCommitted);
         }

         int width = this.diskCommitted.func_74762_e("TextColumns") == 120 ? 120 : 80;
         if (screen.length() != width * (width == 120 ? 36 : 25)) {
            return stream;
         } else {
            int[] bg = this.cellColors(false);
            StringBuilder rows = new StringBuilder();

            for (int pos = 0; pos < screen.length(); pos += width) {
               int end = pos + width;

               while (end > pos && screen.charAt(end - 1) == ' ' && (!caret || bg.length != screen.length() || bg[end - 1] == 0)) {
                  end--;
               }

               rows.append(screen, pos, end).append('\n');
            }

            while (rows.length() > 0 && rows.charAt(rows.length() - 1) == '\n') {
               rows.setLength(rows.length() - 1);
            }

            return rows.append(stream).toString();
         }
      }
   }

   String stopReason() {
      return this.error.isEmpty() ? "Guest stopped: " + this.exitCode() : "Guest fault: " + this.error;
   }

   int exitCode() {
      return this.diskCommitted.func_74762_e("Exit");
   }

   boolean diskBoot() {
      return this.diskCores > 0;
   }

   int diskCores() {
      return this.diskCores;
   }

   void coldBootOptical(byte[] image, int cores) throws IOException {
      this.coldBootDisk(image, cores);
      this.opticalProgram = true;
      this.diskCommitted.func_74757_a("OpticalBootPending", true);
   }

   boolean takeDiskBootRequest() {
      if (this.opticalProgram && !this.active && this.diskCommitted.func_74767_n("Halted") && this.exitCode() == 82) {
         this.opticalProgram = false;
         return true;
      } else {
         return false;
      }
   }

   void coldBootDisk(byte[] image, int cores) throws IOException {
      this.clearJobs();
      this.opticalProgram = false;
      this.suspendedShell = null;
      this.shellImage = null;
      this.baseline = !DiskGuest.secondary(image);
      this.discardFlight();
      this.checkpointDrive = null;
      this.poweredTicks = 0L;
      this.lastPeripheralTick = Long.MIN_VALUE;
      this.pendingInput = new KeyboardInput();
      this.diskImage = (byte[])image.clone();
      this.diskCores = cores;
      this.diskCommitted = new NBTTagCompound();
      this.selected = this.smp = true;
   }

   private NBTTagCompound group() {
      return this.diskBoot() ? this.diskCommitted : this.smpCommitted;
   }

   private void beginUpgrade() {
      if (this.owner == null
         && this.suspendedShell == null
         && this.jobs.isEmpty()
         && this.baseline
         && !this.opticalProgram
         && this.mountedOptical.present
         && BootDrive.occupied(this.bootMedium)) {
         byte[] disc = this.mountedOptical.bytes;
         byte[] snapshot = BootDrive.blocks(this.bootMedium);
         int capacity = BootDrive.capacity(this.bootMedium);

         try {
            this.upgrade = POOL.submit(() -> {
               for (String os : List.of("ioc-cerberus")) {
                  if (Arrays.equals(disc, InstallationCD.imageBytes(os))) {
                     byte[] updated = new InstallationCD(os).upgrade(snapshot, -1, capacity);
                     byte[] boot = BootDrive.readImage(updated, 0, capacity);
                     if (DiskGuest.secondary(boot)) {
                        throw new IOException("Invalid upgraded boot image");
                     }

                     return new CaseWasm.Upgrade(updated, boot);
                  }
               }

               return null;
            });
            this.upgradeDrive = this.bootMedium;
            this.upgradeSnapshot = snapshot;
            this.upgradeMedia = this.mountedOptical;
         } catch (RejectedExecutionException var5) {
         }
      }
   }

   private boolean finishUpgrade() {
      if (this.upgrade != null && InstallIo.ready(this.upgrade, this, this.upgradeDrive, this.upgradeSnapshot)) {
         Future<CaseWasm.Upgrade> completed = this.upgrade;
         this.upgrade = null;
         ItemStack drive = this.upgradeDrive;
         byte[] snapshot = this.upgradeSnapshot;
         MediaView disc = this.upgradeMedia;
         this.upgradeDrive = null;
         this.upgradeSnapshot = null;
         this.upgradeMedia = null;

         try {
            CaseWasm.Upgrade result = completed.get();
            if (result != null
               && this.bootMedium == drive
               && this.hardware != null
               && this.hardware.mountMedia() == disc
               && Arrays.equals(snapshot, BootDrive.blocks(drive))) {
               BootDrive.commit(drive, result.blocks());
               this.diskVersion++;
               this.coldBootDisk(result.boot(), this.diskCores);
               this.bindDrive(drive);
               return true;
            } else {
               return false;
            }
         } catch (ExecutionException | IOException var6) {
            return false;
         } catch (InterruptedException var7) {
            Thread.currentThread().interrupt();
            return false;
         }
      } else {
         return false;
      }
   }

   static synchronized Path assets() throws IOException {
      if (assets != null) {
         return assets;
      } else if (System.getProperty("os.name").startsWith("Windows") && System.getProperty("os.arch").equals("amd64")) {
         Path dir = Files.createTempDirectory("industrialoc-runtime");
         dir.toFile().deleteOnExit();

         for (String name : new String[]{"industrial-worker.exe", "industrial-smp.exe", "smp.wasm"}) {
            Path path = dir.resolve(name);

            try (InputStream in = CaseWasm.class.getResourceAsStream("/assets/industrialoc/wasm/" + name)) {
               if (in == null) {
                  throw new IOException("Missing " + name);
               }

               Files.copy(in, path);
            }

            path.toFile().deleteOnExit();
         }

         assets = dir;
         return dir;
      } else {
         throw new IOException("This worker requires Windows x64");
      }
   }

   private static NBTTagCompound epoch(NBTTagCompound old) throws Exception {
      Path dir = assets();
      Path external = InstallationCD.mediaFolder().resolve("lua-ioc.wasm");
      if (!Files.isRegularFile(external)) throw new IOException("This legacy diagnostic requires an external runtime");
      Path image = Files.createTempFile("industrialoc-core", ".vm");
      Process p = null;

      NBTTagCompound var31;
      try {
         ProcessBuilder builder = new ProcessBuilder(
            dir.resolve("industrial-worker.exe").toString(), external.toString(), "0", image.toString()
         );
         if (old.func_74764_b("Image")) {
            Files.write(image, old.func_74770_j("Image"));
            builder.command().add(image.toString());
         }

         p = builder.redirectErrorStream(true).start();

         try (
            BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.US_ASCII));
            PrintWriter out = new PrintWriter(p.getOutputStream(), true);
         ) {
            int tick = old.func_74762_e("Tick");
            int reply = old.func_74762_e("Reply");
            int count = old.func_74762_e("Count");
            int total = old.func_74762_e("Total");

            for (int slice = 0; slice < 20; slice++) {
               out.println("STEP " + Integer.toUnsignedString(++tick) + " 1 " + Integer.toUnsignedString(reply));
               String line = in.readLine();
               if (line == null || !line.startsWith("PAUSED ")) {
                  throw new IOException("Worker: " + line);
               }

               String[] fields = line.split(" ");
               if (!fields[1].equals("0")) {
                  int dev = Integer.parseInt(fields[2]);
                  int op = Integer.parseInt(fields[3]);
                  int addr = Integer.parseUnsignedInt(fields[4]);
                  int arg = Integer.parseUnsignedInt(fields[5]);
                  if (dev == 3 && op == 0) {
                     reply = BOOT.length;
                  } else if (dev == 3 && op == 1 && addr >= 0 && addr < BOOT.length) {
                     reply = 0;

                     for (int i = 0; i < 4 && addr + i < BOOT.length; i++) {
                        reply |= (BOOT[addr + i] & 255) << 8 * i;
                     }
                  } else {
                     if (dev != 1 || op != 1 || addr != 0) {
                        throw new IOException("Unsupported diagnostic hardware request");
                     }

                     if (arg != count + 1) {
                        throw new IOException("Guest continuation counter mismatch");
                     }

                     count = arg;
                     reply = total;
                     total += arg;
                  }
               }
            }

            out.println("SAVE");
            if (!"SAVED".equals(in.readLine())) {
               throw new IOException("Mnemosyne save failed");
            }

            NBTTagCompound next = new NBTTagCompound();
            next.func_74768_a("Tick", tick);
            next.func_74768_a("Count", count);
            next.func_74768_a("Total", total);
            next.func_74768_a("Reply", reply);
            next.func_74773_a("Image", Files.readAllBytes(image));
            var31 = next;
         }
      } finally {
         if (p != null) {
            p.destroyForcibly();
            p.waitFor();
         }

         Files.deleteIfExists(image);
      }

      return var31;
   }

   private static NBTTagCompound smpEpoch(
      NBTTagCompound old,
      byte[] disk,
      int sockets,
      byte[] blocks,
      String keys,
      byte[] floppy,
      boolean writable,
      MediaView optical,
      IocClock clock,
      GuestRamPages.Owner memoryOwner
   ) throws Exception {
      Path dir = assets();
      Path image = Files.createTempFile("industrialoc-smp", ".vm");
      Path module = null;
      Process process = null;
      ScheduledFuture<?> timer = null;

      try {
         if (sockets > 0) {
            module = Files.createTempFile("industrialoc-os", ".wasm");
            Files.write(module, disk);
         }

         ProcessBuilder command = new ProcessBuilder(
            dir.resolve("industrial-smp.exe").toString(), (module == null ? dir.resolve("smp.wasm") : module).toString(), image.toString()
         );
         command.environment().put("IOC_CHECKPOINT_PIPE", "1");
         command.environment().put("IOC_CHECKPOINT_PAGES", "1");
         command.environment().remove("IOC_PAGE_BASE");
         if (old.func_74764_b("RamPages")) {
            command.environment().put("IOC_PAGE_BASE", "1");
         }

         if (sockets > 0) {
            clock.apply(command);
         }

         if (sockets > 0) {
            command.environment().put("INDUSTRIALOC_DISK_CORES", Integer.toString(sockets));
         } else {
            command.environment().remove("INDUSTRIALOC_DISK_CORES");
         }

         if (old.func_74764_b("Image")) {
            CheckpointWire.writeGroup(old, image);
            command.command().add(image.toString());
         }

         process = command.redirectErrorStream(true).start();
         timer = deadline(process, 10);

         try (
            PrintWriter out = new PrintWriter(process.getOutputStream(), true);
            CheckpointWire in = new CheckpointWire(process.getInputStream(), memoryOwner);
         ) {
            GuestBus bus = new GuestBus(old, blocks, sockets, keys, floppy, writable, optical);
            bus.attachGpu(old, clock);
            NBTTagCompound next = new NBTTagCompound();
            String line = in.readLine();

            while (line != null && line.startsWith("IO ")) {
               String[] io = line.split(" ");
               if (io.length == 7 && io[2].equals("13") && io[3].equals("7")) {
                  int n = Integer.parseUnsignedInt(io[5]);
                  int reply = bus.gpu.accepts(n) && io[6].length() == n * 2 ? bus.gpu.upload(HexFormat.of().parseHex(io[6])) : 0;
                  out.println("REPLY " + reply);
                  line = in.readLine();
               } else {
                  if (io.length != 6) {
                     throw new IOException("Invalid CPU device request");
                  }

                  int reply = bus.request(
                     Integer.parseInt(io[1]),
                     Integer.parseUnsignedInt(io[2]),
                     Integer.parseUnsignedInt(io[3]),
                     Integer.parseUnsignedInt(io[4]),
                     Integer.parseUnsignedInt(io[5])
                  );
                  out.println("REPLY " + Integer.toUnsignedString(reply));
                  line = in.readLine();
               }
            }

            in.readImage(line, old, next);
            line = in.readLine();
            if (line != null && line.startsWith("HALT ")) {
               next.func_74757_a("Halted", true);
               next.func_74768_a("Exit", Integer.parseUnsignedInt(line.substring(5)));
               line = in.readLine();
            }

            if (process.waitFor() == 0 && line != null && line.startsWith("SMP ")) {
               String[] fields = line.split(" ");
               int tick = Integer.parseUnsignedInt(fields[1]);
               int completed = Integer.parseUnsignedInt(fields[2]);
               int result = Integer.parseUnsignedInt(fields[3]);
               if (tick == old.func_74762_e("Tick") + 20 && (sockets != 0 || completed == tick - 1 && result == completed * 3)) {
                  bus.save(next);
                  next.func_74768_a("Tick", tick);
                  next.func_74768_a("Completed", completed);
                  next.func_74768_a("Result", result);
                  return next;
               } else {
                  throw new IOException("Group checkpoint failed sequence check");
               }
            } else {
               throw new IOException("SMP worker: " + line);
            }
         }
      } finally {
         if (timer != null) {
            timer.cancel(false);
         }

         if (process != null) {
            process.destroyForcibly();
            process.waitFor();
         }

         if (module != null) {
            Files.deleteIfExists(module);
         }

         Files.deleteIfExists(image);
      }
   }

   void selectBoot(int mode) {
      this.diskCores = 0;
      this.selected = true;
      this.smp = mode == 2;
   }

   boolean smp() {
      return this.selected && this.smp;
   }

   void monitorReadings(int[] values) {
      values[6] = (this.smp ? this.group() : this.committed).func_74762_e("Tick");
      values[7] = this.smp ? this.group().func_74762_e("Completed") : this.committed.func_74762_e("Count");
      values[8] = this.group().func_74762_e("Result");
      values[9] = this.worldRestores;
   }

   boolean selected() {
      return this.selected;
   }

   boolean active() {
      return this.active;
   }

   String select() {
      if (this.active) {
         return "Power down before switching architecture.";
      } else {
         this.diskCores = 0;
         if (!this.selected) {
            this.selected = true;
            this.smp = false;
         } else if (!this.smp) {
            this.smp = true;
         } else {
            this.selected = false;
            this.smp = false;
         }

         return this.selected ? (this.smp ? "WASM two-core diagnostic selected" : "WASM Lua diagnostic selected") : "OpenComputers selected";
      }
   }

   String power() {
      if (!this.active && !this.error.isEmpty()) {
         this.error = "";
      }

      if (this.active) {
         this.detach();
         this.active = false;
      } else {
         this.active = true;
      }

      return this.status();
   }

   String status() {
      if (!this.selected) {
         return "OpenComputers";
      } else {
         return this.smp
            ? "WASM SMP "
               + (this.active ? "running" : "paused")
               + " | A issued "
               + Integer.toUnsignedString(this.group().func_74762_e("Tick"))
               + " | B completed "
               + Integer.toUnsignedString(this.group().func_74762_e("Completed"))
               + " | shared result "
               + Integer.toUnsignedString(this.group().func_74762_e("Result"))
               + " | NBT restores "
               + this.worldRestores
               + (this.error.isEmpty() ? "" : " (" + this.error + ")")
            : "WASM "
               + (this.active ? "running" : "paused")
               + ", committed counter "
               + this.committed.func_74762_e("Count")
               + ", slice "
               + this.committed.func_74762_e("Tick")
               + (this.error.isEmpty() ? "" : " (" + this.error + ")");
      }
   }

   boolean collectInput() {
      if (focused!=0) return visible().collectInput();
      if (pendingInput.length()==0 || !collect()) return false;
      if (diskCommitted.func_74767_n("WaitingForKey"))dispatchInput();
      return true;
   }

   private boolean collect() {
      return this.collect(false);
   }

   private boolean collect(boolean beforeWorld) {
      if (this.flight != null && this.flight.isDone() && (this.hardware == null || this.hardware.onSimulationThread())) {
         this.peripheralContinuation = false;

         try {
            if (this.diskBoot()) {
               NBTTagCompound next = this.flight.get();
               if (!DriveSounds.prepared(next, this)) {
                  return false;
               }

               if (next.func_74764_b("Writes") && this.dispatchVersion != this.root().diskVersion) {
                  this.diskWorker.retire();
                  this.diskWorker = new DiskGuest(this.root().memoryOwner);
                  this.liveKeys = null;
                  this.flight = null;
                  return false;
               }

               if (this.hardware != null) {
                  MinecraftServer server = this.hardware.simulationServer();
                  if (server != null
                     && !beforeWorld
                     && (
                        PeripheralCalls.reactorPhase(next.func_74770_j("PeripheralCall0"))
                           || PeripheralCalls.reactorPhase(next.func_74770_j("PeripheralCall1"))
                     )) {
                     REACTOR_FLIGHTS.computeIfAbsent(server, k -> new LinkedHashSet<>()).add(this);
                     return false;
                  }

                  if (!this.root().peripheralBudget.reserve(server, next)) {
                     return false;
                  }
               }

               if (next.func_74764_b("MediaCommand")) {
                  int command = next.func_74762_e("MediaCommand");
                  byte[] data = next.func_74770_j("MediaData");
                  int var10000;
                  if (this.hardware == null) {
                     var10000 = -1;
                  } else {
                     var10000 = this.hardware.commitMedia(this.mountedOptical, command, data);
                     DriveSounds.committed(var10000, this, command);
                  }

                  int result = var10000;
                  next.func_74768_a("MediaStatus", result);
                  next.func_82580_o("MediaCommand");
                  next.func_82580_o("MediaData");
               }

               if (next.func_74764_b("Writes")) {
                  BootDrive.commit(AppDrive.storage(this), next.func_74770_j("Writes"));
                  this.root().diskVersion++;
                  next.func_82580_o("Writes");
               }

               this.async.startEpoch(this.diskCommitted.func_74775_l("PeripheralAsync"));

               for (int core = 0; core < 2; core++) {
                  String key = "PeripheralCall" + core;
                  if (next.func_74764_b(key)) {
                     this.peripheralContinuation = true;
                     this.lastPeripheralTick = this.poweredTicks;
                     byte[] result = PeripheralCalls.execute(
                        next.func_74770_j(key), () -> this.hardware == null ? Collections.emptyMap() : this.hardware.discover(), this.async
                     );
                     next.func_82580_o(key);
                     next.func_74773_a("PeripheralResult" + core, result);
                  }
               }

               next.func_74782_a("PeripheralAsync", this.async.checkpoint());
               this.pendingInput.consume(Math.min(this.pendingInput.length(), next.func_74762_e("Consumed")));
               if (next.func_74764_b("SetDisplay")) {
                  boolean applied = MonitorModes.apply(this,next.func_74762_e("SetDisplay"),next.func_74762_e("SetRefresh"));
                  next.func_82580_o("SetDisplay");
                  next.func_82580_o("SetRefresh");
                  next.func_74768_a("Reply", applied ? 1 : 0);
               }
               if (next.func_74767_n("OsUpgrade")) {
                  next.func_82580_o("OsUpgrade");
                  next.func_74768_a("Reply", 0);
                  this.beginUpgrade();
               }

               if (next.func_74764_b("TaskOp")) {
                  this.taskRequest(next);
               }

               if (next.func_74764_b("SpawnOffset") || next.func_74764_b("SpawnImage")) {
                  byte[] child = next.func_74770_j("SpawnImage");
                  byte[] programArgs = next.func_74770_j("SpawnArgs");
                  next.func_82580_o("SpawnArgs");
                  if (next.func_74764_b("SpawnOffset")) {
                     int at = next.func_74762_e("SpawnOffset");
                     int length = next.func_74762_e("SpawnLength");
                     byte[] blocks = BootDrive.blocks(AppDrive.storage(this));
                     if (at >= 0 && length >= 8 && length <= 1048576 && at <= blocks.length - length) {
                        child = Arrays.copyOfRange(blocks, at, at + length);
                     }
                  }

                  next.func_82580_o("SpawnOffset");
                  next.func_82580_o("SpawnLength");
                  next.func_82580_o("SpawnImage");
                  if (this.suspendedShell == null && child.length >= 8 && child.length <= 1048576) {
                     try {
                        if (!HybridTasks.secondary(child, this, next, programArgs)) {
                           this.suspendedShell = next;
                           this.shellImage = this.diskImage;
                           this.diskImage = child;
                           next = new NBTTagCompound();
                           if (programArgs.length > 0) {
                              next.func_74773_a("ProgramArgs", programArgs);
                           }
                        }
                     } catch (IOException var8) {
                        next.func_74768_a("Reply", -1);
                     }
                  }
               } else if (next.func_74767_n("Halted")) {
                  if (this.suspendedShell == null) {
                     this.active = false;
                     if (this.owner == null) {
                        this.clearJobs();
                     }
                  } else {
                     next = this.resumeShell(next.func_74762_e("Exit"));
                  }
               }

               if (this.baseline && next.func_74767_n("WaitingForKey") && this.pendingInput.length() == 0) {
                  this.cooldown = next.func_74764_b("TextCells") ? 2 : 12;
               }

               this.diskCommitted = AppDrive.advance(this, next);
               if (shellInput && next.func_74767_n("WaitingForKey")) {
                  shellInput = false;
                  if (suspendedShell == null && active && hardware instanceof RackBlade blade)
                     AppDrive.shellActivity(this, blade, next);
               }
            } else if (this.smp) {
               this.smpCommitted = this.flight.get();
            } else {
               this.committed = this.flight.get();
            }

            this.retriedTransfer = false;
         } catch (Exception var9) {
            if (!this.retriedTransfer && var9.getCause() instanceof CheckpointWire.InterruptedFrame) {
               this.retriedTransfer = true;
               LogManager.getLogger("industrialoc").warn("Retrying incomplete checkpoint from committed epoch", var9.getCause());
            } else {
               if (this.suspendedShell != null) {
                  try{this.diskCommitted = AppDrive.advance(this, this.resumeShell(-1));}catch(java.io.IOException io){this.active=false;this.error=io.toString();var9.addSuppressed(io);}
               } else {
                  this.active = false;
                  this.error = String.valueOf(var9.getCause());
               }

               LogManager.getLogger("industrialoc").error("Case WASM failed", var9);
            }
         }

         this.liveKeys = null;
         this.flight = null;
         return true;
      } else {
         return false;
      }
   }

   private NBTTagCompound resumeShell(int exit) {
      NBTTagCompound parent = this.suspendedShell;
      parent.func_74768_a("Reply", exit);
      this.diskImage = this.shellImage;
      this.checkedDesktop = null;
      this.suspendedShell = null;
      this.shellImage = null;
      return parent;
   }

   RecordTracks.Playback music;

   boolean tick() {
      if(music!=null)music.tick(this);
      DriveSounds.pump(this);
      if (this.clientJob != null) {
         return HybridTasks.tick(this);
      } else {
         if (this.active && this.diskBoot()) {
            this.poweredTicks++;
         }

         boolean changed = this.collect();
         if (this.finishUpgrade()) {
            changed = true;
         }

         if (this.active && this.flight == null && --this.cooldown <= 0) {
            this.dispatch();
         }

         if (this.active
            && this.flight != null
            && this.hardware != null
            && this.lastPeripheralTick != Long.MIN_VALUE
            && this.poweredTicks - this.lastPeripheralTick <= 2L) {
            MinecraftServer server = this.hardware.simulationServer();
            if (server != null) {
               PERIPHERAL_FLIGHTS.computeIfAbsent(server, k -> new LinkedHashSet<>()).add(this);
            }
         }

         if (this.owner == null && this.active) {
            for (CaseWasm job : new ArrayList<>(this.jobs.values())) {
               job.hardware = this.hardware;
               job.bootMedium = this.bootMedium;
               job.floppy = this.floppy;
               boolean updated = job.tick();
               if (this.focused == job.taskId && updated) {
                  changed = true;
               }

               if (!job.active) {
                  this.finishJob(job.taskId, job.error.isEmpty() ? job.exitCode() : -1);
               }
            }

            if (this.focusChanged) {
               changed = true;
               this.focusChanged = false;
            }
         }

         HybridTasks.afterTick(this);
         return changed;
      }
   }

   boolean runnableLane() {
      return this.active && (!this.diskCommitted.func_74767_n("WaitingForKey") || this.pendingInput.length() != 0);
   }

   private void dispatch(){dispatch(false);}

   private void dispatch(boolean interactive) {
      if (DriveSounds.canDispatch(this)) {
         if (this.clientJob == null) {
            if (this.upgrade == null) {
               this.dispatchVersion = this.root().diskVersion;
               boolean twoCores = this.smp;
               NBTTagCompound baseline = twoCores ? this.group() : this.committed;
               int sockets = this.diskCores;
               byte[] os = this.diskImage;
               boolean generic = this.baseline();
               DiskGuest runner = this.diskWorker;
               byte[] blocks = this.diskBoot() && AppDrive.storage(this).func_77973_b() instanceof BootDrive ? BootDrive.blocks(AppDrive.storage(this)) : null;
               IocClock clock = this.hardware == null ? new IocClock(this.poweredTicks, this.poweredTicks, 4, 4, 2) : this.hardware.clock(this.poweredTicks);
               CaseWasm owner = this.root();
               if (!owner.jobs.isEmpty()) {
                  int cores = clock.physicalCores > 0 ? clock.physicalCores : Math.max(1, sockets);
                  int core = this.lane % cores;
                  int sharing = 1;
                  BitSet occupied = new BitSet();
                  occupied.set(this.lane);
                  if (this != owner && core == 0 && owner.runnableLane()) {
                     occupied.set(0);
                     sharing++;
                  }

                  for (CaseWasm job : owner.jobs.values()) {
                     if (job != this && job.lane % cores == core && job.runnableLane()) {
                        occupied.set(job.lane);
                        sharing++;
                     }
                  }

                  clock.a = Processor.jobFuel(clock, occupied.cardinality(), sharing, this.lane);
               }

               clock.diskCapacity = BootDrive.capacity(AppDrive.storage(this));
               if (StripedDrive.get(AppDrive.storage(this)) == null) {
                  boolean var10001 = true;
               } else {
                  byte var22 = 2;
               }

               clock.diskLanes = AppDrive.configure(clock, AppDrive.storage(this), this);
               if (AppDrive.storage(this).func_77973_b() instanceof BootDrive) {
                  clock.driveModel = ((BootDrive)AppDrive.storage(this).func_77973_b()).driveModel;
               }

               String keys = generic ? "" : this.pendingInput.toString();
               MediaView optical = this.hardware == null ? MediaView.NONE : this.hardware.mountMedia();
               byte[] medium = this.floppy;
               boolean writable = this.hardware != null && this.hardware.floppyWritable();
               this.mountedOptical = optical;
               KeyboardInput epochKeys = generic ? this.pendingInput.copy() : null;

               try {
                  MinecraftServer server = generic && hardware != null ? hardware.simulationServer() : null;
                  FutureTask<NBTTagCompound> task = new FutureTask<>(
                     () -> generic
                        ? runner.epoch(baseline, os, blocks, sockets, epochKeys, medium, writable, optical, clock)
                        : (twoCores ? smpEpoch(baseline, os, sockets, blocks, keys, medium, writable, optical, clock, owner.memoryOwner) : epoch(baseline))
                  ) {
                     @Override protected void done() {
                        if (!isCancelled() && server != null && epochKeys.length() > 0)
                           server.func_152344_a(() -> echo(this));
                     }
                  };
                  turns.begin(poweredTicks,clock,interactive);
                  (this.owner == null ? POOL : APPS).execute(task);
                  this.flight = task;
                  this.liveKeys = epochKeys;
               } catch (RejectedExecutionException var16) {
               }

               if (generic && this.hardware != null && this.pendingInput.length() > 0) {
                  this.hardware.requestInputFlush();
               }

               this.cooldown = this.diskBoot() ? 1 : 20;
            }
         }
      }
   }

   void detach() {
      HybridTasks.detach(this);
      this.collect();
      stopMusic();

      for (CaseWasm job : new ArrayList<>(this.jobs.values())) {
         job.detach();
      }

      this.discardFlight();
   }

   private void discardFlight() {
      HybridTasks.stop(this);
      if (this.upgrade != null) {
         this.upgrade.cancel(false);
      }

      this.upgrade = null;
      this.upgradeDrive = null;
      this.upgradeSnapshot = null;
      this.upgradeMedia = null;
      this.async.detach();
      this.diskWorker.retire();
      this.diskWorker = new DiskGuest(this.root().memoryOwner);
      if (this.flight != null) {
         this.flight.cancel(false);
      }

      this.liveKeys = null;
      this.flight = null;
   }

   void save(NBTTagCompound tag) {
      this.collect();

      for (CaseWasm job : new ArrayList<>(this.jobs.values())) {
         job.collect();
      }

      this.saveCommitted(tag);
   }

   private void saveCommitted(NBTTagCompound tag) {
      if (this.diskBoot()) {
         if (this.checkpointDrive != null) {
            tag.func_186854_a("CheckpointDrive", this.checkpointDrive);
         }

         tag.func_74757_a("OpticalProgram", this.opticalProgram);
         tag.func_74757_a("DiskBaseline", this.baseline);
         tag.func_74778_a("DiskInput", this.pendingInput.toString());
         tag.func_74783_a("KeyboardEvents", this.pendingInput.eventData());
         tag.func_74773_a("PasteFlags", this.pendingInput.flags());
         tag.func_74773_a("PasteStarts", this.pendingInput.boundaries());
         tag.func_74772_a("PoweredTicks", this.poweredTicks);
         tag.func_74768_a("DiskCores", this.diskCores);
         if (this.suspendedShell != null) {
            tag.func_74782_a("SuspendedShell", GuestRamPages.forWorldSave(this.suspendedShell));
            tag.func_74773_a("ShellImage", this.shellImage);
         } else {
            tag.func_82580_o("SuspendedShell");
            tag.func_82580_o("ShellImage");
         }

         tag.func_74773_a("DiskImage", this.diskImage);
         tag.func_74782_a("DiskCheckpoint", GuestRamPages.forWorldSave(this.diskCommitted));
      }

      if (this.owner == null) {
         NBTTagCompound tasks = new NBTTagCompound();

         for (CaseWasm job : this.jobs.values()) {
            NBTTagCompound state = new NBTTagCompound();
            job.saveCommitted(state);
            if (job.diskImage == this.diskImage) {
               state.func_82580_o("DiskImage");
               state.func_74757_a("UseMainImage", true);
            }

            tasks.func_74782_a(Integer.toString(job.taskId), state);
         }

         tag.func_74782_a("NativeJobs", tasks);
         tag.func_74768_a("FocusedJob", this.focused);
         tag.func_74768_a("NextJob", this.nextTask);
         NBTTagCompound results = new NBTTagCompound();

         for (Entry<Integer, Integer> e : this.completedJobs.entrySet()) {
            results.func_74768_a(e.getKey().toString(), e.getValue());
         }

         tag.func_74782_a("JobResults", results);
      }

      tag.func_74768_a("TaskLaneIndex", this.lane);
      tag.func_74768_a("ParentTask", this.parentTask);
      tag.func_74757_a("WasmSmp", this.smp);
      tag.func_74768_a("WasmRestores", this.worldRestores);
      if (this.smpCommitted.func_74764_b("Image")) {
         tag.func_74782_a("MnemosyneSMP1", GuestRamPages.forWorldSave(this.smpCommitted));
      }

      tag.func_74757_a("WasmSelected", this.selected);
      tag.func_74757_a("WasmActive", this.active);
      if (this.committed.func_74764_b("Image")) {
         tag.func_74782_a("MnemosyneV1", GuestRamPages.forWorldSave(this.committed));
      }

      Screens.save(this, tag);
   }

   void load(NBTTagCompound tag) {
      this.detach();
      this.clearJobs();
      this.checkpointDrive = tag.func_186855_b("CheckpointDrive") ? tag.func_186857_a("CheckpointDrive") : null;
      this.opticalProgram = tag.func_74767_n("OpticalProgram");
      this.baseline = tag.func_74767_n("DiskBaseline");
      this.pendingInput = new KeyboardInput(
         tag.func_74779_i("DiskInput"), tag.func_74770_j("PasteFlags"), tag.func_74770_j("PasteStarts"), tag.func_74759_k("KeyboardEvents")
      );
      this.diskCores = tag.func_74762_e("DiskCores");
      GuestRamPages.Owner pages = this.root().memoryOwner;
      this.suspendedShell = tag.func_74764_b("SuspendedShell") ? GuestRamPages.fromWorldSave(pages, tag.func_74775_l("SuspendedShell")) : null;
      this.shellImage = this.suspendedShell != null ? tag.func_74770_j("ShellImage") : null;
      this.diskImage = tag.func_74770_j("DiskImage");
      this.diskCommitted = GuestRamPages.fromWorldSave(pages, tag.func_74775_l("DiskCheckpoint"));
      this.poweredTicks = tag.func_74764_b("PoweredTicks")
         ? tag.func_74763_f("PoweredTicks")
         : Integer.toUnsignedLong(this.diskCommitted.func_74762_e("Tick")) / 40L;
      this.lane = tag.func_74762_e("TaskLaneIndex");
      this.parentTask = tag.func_74762_e("ParentTask");
      this.smp = tag.func_74767_n("WasmSmp");
      this.smpCommitted = GuestRamPages.fromWorldSave(pages, tag.func_74775_l("MnemosyneSMP1"));
      this.worldRestores = tag.func_74762_e("WasmRestores");
      if (this.smp && this.group().func_74764_b("Image")) {
         this.worldRestores++;
      }

      this.selected = tag.func_74767_n("WasmSelected");
      this.active = this.selected && tag.func_74767_n("WasmActive");
      this.committed = GuestRamPages.fromWorldSave(pages, tag.func_74775_l("MnemosyneV1"));
      if (this.owner == null) {
         this.nextTask = Math.max(1, tag.func_74762_e("NextJob"));
         NBTTagCompound tasks = tag.func_74775_l("NativeJobs");

         for (String key : new TreeSet<>(tasks.func_150296_c())) {
            CaseWasm job = new CaseWasm();
            job.owner = this;
            job.taskId = Integer.parseInt(key);
            NBTTagCompound state = tasks.func_74775_l(key);
            job.load(state);
            if (state.func_74767_n("UseMainImage")) {
               job.diskImage = this.diskImage;
            }

            this.jobs.put(job.taskId, job);
         }

         int view = tag.func_74762_e("FocusedJob");
         this.focused = this.jobs.containsKey(view) ? view : 0;
         NBTTagCompound results = tag.func_74775_l("JobResults");

         for (String key : results.func_150296_c()) {
            this.completedJobs.put(Integer.parseInt(key), results.func_74762_e(key));
         }
      }

      Screens.load(this, tag);
   }

   private record Upgrade(byte[] blocks, byte[] boot) implements InstallIo.Image {
   }
}
