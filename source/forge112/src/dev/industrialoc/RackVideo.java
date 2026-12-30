package dev.industrialoc;

import net.minecraft.util.math.BlockPos;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.tileentity.TileEntity;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

final class RackVideo {
   private static final Map<World, Set<BlockPos>> INTERACTIVE = new WeakHashMap<>();
   final PixelDisplay pixels = new PixelDisplay();
   private NBTTagCompound previous;
   private String previousText;
   private int[] appButtons=new int[0];
   private int activeApp;

   static void requestInputFlush(World world, BlockPos panel) {
      INTERACTIVE.computeIfAbsent(world, key -> new LinkedHashSet<>()).add(VgaCable.origin(world, panel));
   }

   static void flushInput(World world) {
      Set<BlockPos> panels = INTERACTIVE.remove(world);
      if (panels != null) {
         for (BlockPos pos : panels) {
            if (world.func_175667_e(pos) && world.func_175625_s(pos) instanceof RackVideo.Receiver receiver) {
               RackBlade blade = VgaCable.source(world, pos);
               if (blade != null && blade.vm.active() && !blade.bios.open && blade.rack.powered && blade.vm.collectInput()) {
                  blade.markChanged();
               }

               receiver.video().tick(world.func_175625_s(pos));
            }
         }
      }
   }

   RackVideo() {
      this.pixels.rackSignal = true;
   }

   static RackVideo at(World world, BlockPos pos) {
      TileEntity t = world.func_175625_s(VgaCable.origin(world, pos));
      return t instanceof RackVideo.Receiver ? ((RackVideo.Receiver)t).video() : null;
   }

   void tick(TileEntity panel) {
      RackBlade b = VgaCable.source(panel.func_145831_w(), panel.func_174877_v());
      if (b == null) {
         this.pixels.layers.clear();
         this.pixels.publish(panel, null);
         this.previous = null;
         this.previousText = null;
      } else {
         NBTTagCompound image = !b.bios.open && b.vm.active() ? Screens.image(b.vm, b, panel) : null;
         String mode = b.bios.open ? (b.bios.optical ? "Media" : "BIOS") : (b.vm.active() ? "Guest" : "Off");
         // A fork owns only its client area. Keep the real desktop as the
         // monitor signal even during startup, text mode and mode changes.
         boolean desktop=mode.equals("Guest") && b.vm.desktop() && b.vm.panelTask>=0;
         CaseWasm task=desktop?b.vm.jobs.get(b.vm.panelTask):null;
         int[] buttons=desktop?b.vm.jobs.values().stream()
             .filter(app->app.clientJob==null && app.suspendedShell!=null)
             .mapToInt(app->RecordTracks.player(app)?-app.taskId:app.taskId).toArray():new int[0];
         // Keep one stable scanout per process, irrespective of focus.
         // Client games only contribute their grant token, never private pixels.
         int active=task==null?0:task.taskId;
         NBTTagCompound privateInfo=task!=null&&task.clientJob!=null&&image!=null?image.func_74775_l("GuiText"):null;
         NBTTagCompound selected=image;
         if(desktop)image=b.vm.localScanout();
         String text = b.bios.open
            ? String.join("\n", b.bios.lines())
            : (image != null && image.func_74762_e("W") > 0 ? "" : (b.vm.active() ? Screens.text(b.vm) : ""));
         int biosBackground = b.bios.background();
         String key = RackInk.key(mode + "\n" + biosBackground + "\n" + text, mode, text, Screens.colors(b.vm, true), Screens.colors(b.vm, false));
         if (image != this.previous || !key.equals(this.previousText) || active!=activeApp || !java.util.Arrays.equals(appButtons,buttons)) {
            activeApp=active;
            appButtons=buttons;
            this.previous = image;
            this.previousText = key;
            NBTTagCompound state = new NBTTagCompound();
            if (image != null) {
               for (String k : image.func_150296_c()) {
                  state.func_74782_a(k, image.func_74781_a(k));
               }
            }

            NBTTagCompound info = state.func_74775_l("GuiText").func_74737_b();
            if(desktop){
               info.func_74757_a("K9",true);
               if(buttons.length>0)info.func_74783_a("K9Apps",buttons);
               if(privateInfo!=null){
                  info.func_74757_a("K9Window",true);
                  info.func_74778_a("ClientTask",privateInfo.func_74779_i("ClientTask"));
               }else if(task!=null&&task.suspendedShell!=null)info.func_74768_a("K9Active",active);
            }
            if (panel.func_145838_q()==IndustrialOC.CRT && mode.equals("Guest")) {
               NBTTagCompound setting=panel.getTileData().func_74775_l("OpenAssemblyDisplay");
               int rate=setting.func_74762_e("Hz");
               if((rate&MonitorModes.INTERLACE)!=0 &&
                   (setting.func_74762_e("Mode")==Resolution.pack(state.func_74762_e("W"),state.func_74762_e("H")) || info.func_74764_b("ClientTask")))
                  info.func_74757_a("Interlaced",true);
            }
            if (info.func_74767_n("K9") || info.func_74767_n("K9Window")) {
               info.func_74772_a("K9Panel",panel.func_174877_v().func_177986_g());
               info.func_186854_a("K9Machine",b.id);
            }
            info.func_74778_a("RackMode", mode);
            if (mode.equals("BIOS")) {
               info.func_74768_a("BiosBackground", biosBackground);
            }

            String[] lines = text.split("\n", -1);
            StringBuilder tail = new StringBuilder();

            for (int i = Math.max(0, lines.length - 25); i < lines.length; i++) {
               if (tail.length() > 0) {
                  tail.append('\n');
               }

               tail.append(lines[i], 0, Math.min(80, lines[i].length()));
            }

            RackInk.send(info, mode, text, Screens.colors(b.vm, true), Screens.colors(b.vm, false));
            info.func_74778_a("RackRows", tail.toString());
            state.func_74782_a("GuiText", info);
            this.pixels.publish(panel, state);
         }
         pixels.retainLayers(buttons);
         for(int button:buttons){
            int id=Math.abs(button);
            CaseWasm app=b.vm.jobs.get(id);
            NBTTagCompound layer=app==task?selected:app.localScanout();
            if(layer==null||layer.func_74762_e("W")==0){
               layer=new NBTTagCompound();
               NBTTagCompound textInfo=new NBTTagCompound();
               String rows=app.displayTerminal();
               textInfo.func_74778_a("RackRows",rows);
               RackInk.send(textInfo,mode,rows,app.cellColors(true),app.cellColors(false));
               layer.func_74782_a("GuiText",textInfo);
            }
            pixels.layer(id).publish(panel,layer);
         }
      }
   }

   interface Receiver {
      RackVideo video();
   }
}
