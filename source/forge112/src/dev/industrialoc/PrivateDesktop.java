package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.common.gameevent.TickEvent.ClientTickEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;



@EventBusSubscriber(modid = "industrialoc", value = Side.CLIENT)
public final class PrivateDesktop {
   private static final Map<String, PrivateDesktop> active = new LinkedHashMap<>();
   private static final LinkedHashMap<PrivateDesktop.Slot, NBTTagCompound> parked = new LinkedHashMap<>();
   private static Object world;
   private static long requested;
   private static long panel;
   private static final int APC_LAUNCH = -1;
   private static int requestedApp;
   private static boolean prepared;
   static K9Icons icons;
   private static String notice;
   private static long noticeUntil;
   private ClientGrant grant;
   private long expires;
   private final ClientWorker worker;
   private int advanceSkill = -1;
   private final PrivateDesktop.Slot slot;
   final GameWindow window;
   private int previousMask;
   private boolean motorRequested;
   private int copyPulse;
   private long lastAccess;

   static void receiveMedia(GameMedia.Result result) {
      PrivateDesktop desktop = active.get(result.token.toString());
      if (desktop != null && desktop.worker.floppy != null) desktop.worker.floppy.receive(result);
   }

   // Report only mechanical activity. All game files and byte offsets stay local.
   private void devices(boolean renewing) {
      int activity = 0;
      PrivateImport copy = worker.importing;
      if (copy != null && copy.request.model() != BootDrive.Model.SSD) {
         int kind = DriveSounds.kind(copy.request.model());
         int events = worker.io.disks[kind - 2].getAndSet(0);
         if (events != 0) {
            activity |= events & 3;
            if ((events & 1020) != 0) activity |= GameMedia.SEEK;
            if ((events >>> 10) >= 65536) activity |= GameMedia.STREAM;
            lastAccess = System.nanoTime();
         }
         if (copy.writing && grant.diskReady && --copyPulse <= 0) {
            activity |= GameMedia.WRITE | GameMedia.STREAM;
            copyPulse = 4;
         }
         if (copy.needsMotor || worker.waitingForDisk || activity != 0
               || lastAccess != 0 && System.nanoTime() - lastAccess < 300_000_000L) activity |= GameMedia.MOTOR;
      }
      boolean motor = (activity & GameMedia.MOTOR) != 0;
      if (renewing || motor != motorRequested || (activity & 15) != 0) {
         motorRequested = motor;
         ClientGrant.Reply response = new ClientGrant.Reply(grant.token, true);
         response.activity = activity;
         RackInteractions.NET.sendToServer(response);
      }
   }

   private static void notifyLocal(Minecraft var0, String var1) {
      notice = var1;
      noticeUntil = System.nanoTime() + 7000000000L;
      var0.field_71439_g.func_146105_b(new TextComponentString(var1), false);
   }

   @SubscribeEvent
   public static void status(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Post var0) {
      String var1 = System.nanoTime() < noticeUntil ? notice : null;
      if (var1 != null || !active.isEmpty()) {
         Minecraft var2 = Minecraft.func_71410_x();
         if (var2.field_71462_r instanceof RackDisplayScreen var3) {
            if (var1 == null) {
               PrivateDesktop var10 = active.get(displayed(var3));
               if (var10 == null || (var1 = var10.worker.loading()) == null) {
                  return;
               }
            }

            FontRenderer var11 = var2.field_71466_p;
            int var5 = var3.field_146294_l;
            var var6 = var11.func_78271_c(var1, Math.max(100, var5 - 24));
            int var7 = var3.field_146295_m - var6.size() * 10 - 16;
            Gui.func_73734_a(6, var7, var5 - 6, var3.field_146295_m - 6, -267709150);

            for (var var9 : var6) {
               var11.func_78276_b(var9,12,var7+5,-6426644);
               var7 += 10;
            }
         }
      }
   }

   private PrivateDesktop(ClientGrant var1, HybridTasks.App var2) {
      this(var1, var2, null);
   }

   private PrivateDesktop(ClientGrant var1, HybridTasks.App var2, PrivateDesktop previous) {
      Minecraft var3 = Minecraft.func_71410_x();
      ServerData var4 = var3.func_147104_D();
      ClientGrant.Import var5 = var1.media == null ? new ClientGrant.Import(DoomLaunch.DEFAULT, BootDrive.Model.SSD, 1, var1.panel) : var1.media;
      this.slot = new PrivateDesktop.Slot(var4 == null ? null : var4.field_78845_b, var3.field_71439_g.func_110124_au(), var1.machine, var1.app, var5.launch());
      this.window = previous == null ? new GameWindow() : previous.window;
      NBTTagCompound resume = parked.remove(this.slot);
      this.worker = new ClientWorker(var2 == HybridTasks.DOOM ? var5.launch().app() : var2, previous == null ? resume : null);
      if (previous != null) this.worker.startSkill = previous.advanceSkill;
      if (var2 != HybridTasks.PACK) {
         this.worker.floppy = new GameMedia.Client();
         this.worker.importing = new PrivateImport(InstallationCD.mediaFolder(), this.slot.player, this.slot.machine, var5);
      }

      this.renew(var1);
   }

   private void renew(ClientGrant var1) {
      this.grant = var1;
      this.expires = System.nanoTime() + 5000000000L;
      this.worker.input(var1.ports);
      this.worker.io.arrayCold = !var1.diskReady;
      devices(true);
   }

   private static void reply(ClientGrant var0, boolean var1) {
      RackInteractions.NET.sendToServer(new ClientGrant.Reply(var0.token, var1));
   }

   private static void receive(ClientGrant var0) {
      if (var0.op == ClientGrant.FAILED) {
         Minecraft client = Minecraft.func_71410_x();
         PrivateDesktop continuing = active.get(var0.token.toString());
         if (continuing != null && continuing.advanceSkill >= 0 && continuing.grant.machine.equals(var0.machine)
               && continuing.grant.panel == var0.panel && continuing.grant.app == var0.app) {
            active.remove(var0.token.toString());
            notifyLocal(client, var0.reason);
            return;
         }
         if (requested != 0L && panel == var0.panel && client.field_71462_r instanceof RackDisplayScreen screen
            && screen.panel.func_177986_g() == panel && System.nanoTime() - requested <= ClientGrant.EXPIRY) {
            requested = 0L;
            notifyLocal(client, var0.reason);
         }
         return;
      }
      String var1 = var0.token.toString();
      PrivateDesktop var2 = active.get(var1);
      if (var2 != null) {
         if (!var2.grant.machine.equals(var0.machine) || var2.grant.app != var0.app || var2.grant.panel != var0.panel) {
            return;
         }

         if (var0.op == 1 && var2.advanceSkill >= 0 && var0.media != null &&
               var2.slot.game instanceof DoomLaunch game && var0.media.launch().equals(game.next())) {
            PrivateDesktop next = new PrivateDesktop(var0, HybridTasks.DOOM, var2);
            active.put(var1, next);
            return;
         }
         if (var0.op == 3) {
            active.remove(var1);
            var2.worker.close();
         }

         if (var0.op == 4) {
            active.remove(var1);
            var2.park();
         }

         if (var0.op == 2) {
            var2.renew(var0);
         }
      } else if (var0.op == 1) {
         HybridTasks.App var3 = HybridTasks.app(var0.app);
         if (var3 == null
            || (var3 == HybridTasks.PACK ? requestedApp != var0.app : requestedApp != -1)
            || var3 == HybridTasks.QUAKE && var0.media == null
            || requested == 0L
            || System.nanoTime() - requested > 5000000000L
            || var3 != HybridTasks.PACK && (!(Minecraft.func_71410_x().field_71462_r instanceof RackDisplayScreen var4) || var4.panel.func_177986_g() != panel)
            || panel != var0.panel
            || active.size() >= 4) {
            reply(var0, false);
            return;
         }

         requested = 0L;
         active.put(var1, new PrivateDesktop(var0, var3));
      }
   }

   private void park() {
      NBTTagCompound var1 = this.worker.close();
      if (var1.func_74764_b("Image")) {
         parked.put(this.slot, var1);

         while (parked.size() > 4) {
            parked.remove(parked.keySet().iterator().next());
         }
      }
   }

   @SubscribeEvent
   public static void tick(ClientTickEvent var0) {
      if (var0.phase == Phase.END) {
         if (!prepared) {
            prepared = true;
            PlayerAssets.prepare(InstallationCD.mediaFolder());
            icons = new K9Icons(InstallationCD.mediaFolder().resolve("icons"));
         }

         Minecraft var1 = Minecraft.func_71410_x();
         if (var1.field_71441_e != world) {
            

            for (PrivateDesktop var3 : active.values()) {
               var3.park();
            }

            active.clear();
            requested = 0L;
            notice = null;
            world = var1.field_71441_e;
            ClientGrant.inbox.clear();
         }

         if (world != null && var1.field_71439_g != null) {
            for (int var7 = 0; var7 < 32; var7++) {
               ClientGrant var9 = ClientGrant.inbox.poll();
               if (var9 == null) {
                  break;
               }

               receive(var9);
            }

            Iterator var8 = active.values().iterator();

            while (var8.hasNext()) {
               PrivateDesktop var10 = (PrivateDesktop)var8.next();
               if (System.nanoTime() >= var10.expires) {
                  var8.remove();
                  var10.park();
               } else if (var10.advanceSkill >= 0) {
                  continue;
               } else if (!var10.worker.finished && var10.worker.failure == null) {
                  short var4 = 0;
                  if (var10.grant.app == 1
                     && var1.field_71462_r instanceof RackDisplayScreen var5
                     && active.get(displayed(var5)) == var10
                     && org.lwjgl.opengl.Display.isActive()
                     && (var10.grant.ports & 1) != 0
                     && !control()) {
                     if (org.lwjgl.input.Keyboard.isKeyDown(203)) {
                        var4 |= 16;
                     }

                     if (org.lwjgl.input.Keyboard.isKeyDown(205)) {
                        var4 |= 32;
                     }

                     if (org.lwjgl.input.Keyboard.isKeyDown(200)) {
                        var4 |= 512;
                     }

                     if (org.lwjgl.input.Keyboard.isKeyDown(208)) {
                        var4 |= 1024;
                     }
                  }

                  if (var4 != var10.previousMask) {
                     var10.worker.controls(var4);
                     var10.previousMask = var4;
                  }

                  if (!var10.worker.audio.pending.isEmpty()) {
                     PrivateEffects.play(var1, var10.worker, var10.grant.speakers);
                  }

                  if (var10.worker.floppy != null) {
                     var10.worker.floppy.tick(var10.grant.token);
                     var10.devices(false);
                  }

                  var10.worker.submit(var10.grant);
               } else {
                  if (var10.slot.game instanceof DoomLaunch game && game.next() != null && var10.worker.continuation() >= 0) {
                     var10.advanceSkill = var10.worker.continuation();
                     var10.worker.close();
                     ClientGrant.Reply response = new ClientGrant.Reply(var10.grant.token, false);
                     response.activity = 1;
                     RackInteractions.NET.sendToServer(response);
                     continue;
                  }
                  var8.remove();
                  var10.worker.close();
                  reply(var10.grant, false);
                  if (var10.worker.failure != null) {
                     notifyLocal(var1, "OASM private task stopped. " + var10.worker.failure.getMessage());
                  }
               }
            }
         }
      }
   }

   private static boolean control() {
      return org.lwjgl.input.Keyboard.isKeyDown(29) || org.lwjgl.input.Keyboard.isKeyDown(157);
   }

   private static String displayed(RackDisplayScreen var0) {
      Minecraft var1 = Minecraft.func_71410_x();
      if (var1.field_71441_e != null && var1.field_71439_g != null && !(var1.field_71439_g.func_174831_c(var0.panel) > 64.0)) {
         RackVideo var2 = RackVideo.at(var1.field_71441_e, var0.panel);
         return var2 == null ? null : var2.pixels.guiText.func_74779_i("ClientTask");
      } else {
         return null;
      }
   }

   static void requestLaunch(RackDisplayScreen screen) {
      notice = null;
      requestedApp = APC_LAUNCH;
      requested = System.nanoTime();
      panel = screen.panel.func_177986_g();
   }

   private static PrivateDesktop windowTask(RackDisplayScreen screen) {
      RackVideo video = RackVideo.at(Minecraft.func_71410_x().field_71441_e,screen.panel);
      return video != null && video.pixels.guiText.func_74767_n("K9Window")
         ? active.get(video.pixels.guiText.func_74779_i("ClientTask")) : null;
   }

   static boolean windowKey(RackDisplayScreen screen,int code) {
      if(code!=68 && code!=88)return false; // F10 / F12
      PrivateDesktop task=windowTask(screen);
      if(task==null)return false;
      if(!org.lwjgl.input.Keyboard.isRepeatEvent()){
         if(code==68)task.window.toggle();
         else task.window.release();
         GameInput.close(screen);
      }
      return true;
   }

   private int desktopButton(){return grant.app==1?6:HybridTasks.button(slot.game());}

   static int buttons(PixelDisplay p) {
      if (active.isEmpty() || !p.guiText.func_186855_b("K9Machine")) return 0;
      long panelId=p.guiText.func_74763_f("K9Panel");
      UUID machineId=p.guiText.func_186857_a("K9Machine");
      int buttons=0;
      for(var entry:active.entrySet()){
         PrivateDesktop task=entry.getValue();
         if(task.grant.panel!=panelId || !task.grant.machine.equals(machineId))continue;
         int id=task.desktopButton();
         buttons|=1<<id;
         if(entry.getKey().equals(p.guiText.func_74779_i("ClientTask")))buttons|=id<<8;
      }
      return buttons;
   }

   static void focus(RackDisplayScreen screen,int current,int target) {
      GameInput.close(screen);
      RackInteractions.NET.sendToServer(new RackDisplayPointer(screen.panel,RackDisplayPointer.K9_FOCUS,current,target,0));
   }

   static PrivateDesktop game(PixelDisplay p,int button) {
      if(!p.guiText.func_186855_b("K9Machine"))return null;
      for(PrivateDesktop task:active.values()){
         if(task.grant.panel==p.guiText.func_74763_f("K9Panel")
             && task.grant.machine.equals(p.guiText.func_186857_a("K9Machine"))
             && task.desktopButton()==button)return task;
      }
      return null;
   }

   boolean acceptsPointer(){return (grant.ports&2)!=0;}

   void closeWindow(RackDisplayScreen screen){
      GameInput.close(screen);
      active.remove(grant.token.toString());
      worker.close();
      reply(grant,false);
   }

   void drawWindow(PixelDisplay desktop,boolean focused){
      PixelDisplay game=worker.view(desktop);
      String title=switch(desktopButton()) {
         case 2 -> "DOOM II";
         case 3 -> "Quake";
         case 4 -> "Plutonia";
         case 5 -> "TNT: Evilution";
         case 6 -> "10 in 1";
         default -> "DOOM";
      };
      if (slot.game() instanceof DoomLaunch doom && doom.campaign() != null) {
         title = switch (doom.campaign()) {
            case DTWID -> "DOOM the Way id Did";
            case NERVE -> "No Rest for the Living";
            case SIGIL -> "SIGIL";
            case SIGIL2 -> "SIGIL II";
            case RUST -> "Legacy of Rust";
         };
      }
      window.draw(game==desktop?null:game,title,desktopButton(),focused);
   }

   static boolean key(RackDisplayScreen var0, char var1, int var2) {
      if (var2 != 1 || !org.lwjgl.input.Keyboard.isKeyDown(42) && !org.lwjgl.input.Keyboard.isKeyDown(54)) {
         if (control()) {
            if (var2 == 68) {
               if (org.lwjgl.input.Keyboard.isRepeatEvent()) {
                  return true;
               }

               notice = null;
               requestedApp = 1;
               requested = System.nanoTime();
               panel = var0.panel.func_177986_g();
               return false;
            }

            if (CaseWasm.chord(var2) != 0) {
               return false;
            }
         }

         String var3 = displayed(var0);
         if (var3 != null && !var3.isEmpty()) {
            PrivateDesktop var4 = active.get(var3);
            if (var4 != null && (var4.grant.ports & 1) != 0) {
               var4.worker.key(var1, var2);
            }

            return true;
         } else {
            if ((var2 == 28 || var2 == 156) && !org.lwjgl.input.Keyboard.isRepeatEvent()) {
               requestLaunch(var0);
            }

            return false;
         }
      } else {
         return false;
      }
   }

   static PixelDisplay view(PixelDisplay var0) {
      if (var0 == null) {
         return null;
      } else {
         PrivateDesktop var1 = active.get(var0.guiText.func_74779_i("ClientTask"));
         return var1 == null ? var0 : var1.worker.view(var0);
      }
   }

   static LiveScanout input(RackVideo var0) {
      PrivateDesktop var1 = active.get(var0.pixels.guiText.func_74779_i("ClientTask"));
      return var1 == null || (var0.pixels.guiText.func_74767_n("K9Window") && !var1.window.captured)
         ? null : var1.worker.input(var1.grant.ports);
   }

   record Slot(String server, UUID player, UUID machine, int app, GameLaunch game) {
   }
}
