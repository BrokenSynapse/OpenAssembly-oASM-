package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

final class RackVideo {
   private static final Map<Level, Set<BlockPos>> INTERACTIVE = new WeakHashMap<>();
   final PixelDisplay pixels = new PixelDisplay();
   private CompoundTag previous;
   private String previousText;
   private int[] appButtons=new int[0];
   private int activeApp;

   static void requestInputFlush(Level world, BlockPos panel) {
      INTERACTIVE.computeIfAbsent(world, key -> new LinkedHashSet<>()).add(VgaCable.origin(world, panel));
   }

   static void flushInput(Level world) {
      Set<BlockPos> panels = INTERACTIVE.remove(world);
      if (panels != null) {
         for (BlockPos pos : panels) {
            if (world.hasChunkAt(pos) && world.getBlockEntity(pos) instanceof RackVideo.Receiver receiver) {
               RackBlade blade = VgaCable.source(world, pos);
               if (blade != null && blade.vm.active() && !blade.bios.open && blade.rack.powered && blade.vm.collectInput()) {
                  blade.markChanged();
               }

               receiver.video().tick(world.getBlockEntity(pos));
            }
         }
      }
   }

   RackVideo() {
      this.pixels.rackSignal = true;
   }

   static RackVideo at(Level world, BlockPos pos) {
      BlockEntity t = world.getBlockEntity(VgaCable.origin(world, pos));
      return t instanceof RackVideo.Receiver ? ((RackVideo.Receiver)t).video() : null;
   }

   void tick(BlockEntity panel) {
      RackBlade b = VgaCable.source(panel.getLevel(), panel.getBlockPos());
      if (b == null) {
         this.pixels.layers.clear();
         this.pixels.publish(panel, null);
         this.previous = null;
         this.previousText = null;
      } else {
         CompoundTag image = !b.bios.open && b.vm.active() ? Screens.image(b.vm, b, panel) : null;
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
         CompoundTag privateInfo=task!=null&&task.clientJob!=null&&image!=null?image.getCompound("GuiText"):null;
         CompoundTag selected=image;
         if(desktop)image=b.vm.localScanout();
         String text = b.bios.open
            ? String.join("\n", b.bios.lines())
            : (image != null && image.getInt("W") > 0 ? "" : (b.vm.active() ? Screens.text(b.vm) : ""));
         int biosBackground = b.bios.background();
         String key = RackInk.key(mode + "\n" + biosBackground + "\n" + text, mode, text, Screens.colors(b.vm, true), Screens.colors(b.vm, false));
         if (image != this.previous || !key.equals(this.previousText) || active!=activeApp || !java.util.Arrays.equals(appButtons,buttons)) {
            activeApp=active;
            appButtons=buttons;
            this.previous = image;
            this.previousText = key;
            CompoundTag state = new CompoundTag();
            if (image != null) {
               for (String k : image.getAllKeys()) {
                  state.put(k, image.get(k));
               }
            }

            CompoundTag info = state.getCompound("GuiText").copy();
            if(desktop){
               info.putBoolean("K9",true);
               if(buttons.length>0)info.putIntArray("K9Apps",buttons);
               if(privateInfo!=null){
                  info.putBoolean("K9Window",true);
                  info.putString("ClientTask",privateInfo.getString("ClientTask"));
               }else if(task!=null&&task.suspendedShell!=null)info.putInt("K9Active",active);
            }
            if (panel.getBlockState().getBlock()==IndustrialOC.CRT && mode.equals("Guest")) {
               CompoundTag setting=panel.getPersistentData().getCompound("OpenAssemblyDisplay");
               int rate=setting.getInt("Hz");
               if((rate&MonitorModes.INTERLACE)!=0 &&
                   (setting.getInt("Mode")==Resolution.pack(state.getInt("W"),state.getInt("H")) || info.contains("ClientTask")))
                  info.putBoolean("Interlaced",true);
            }
            if (info.getBoolean("K9") || info.getBoolean("K9Window")) {
               info.putLong("K9Panel",panel.getBlockPos().asLong());
               info.putUUID("K9Machine",b.id);
            }
            info.putString("RackMode", mode);
            if (mode.equals("BIOS")) {
               info.putInt("BiosBackground", biosBackground);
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
            info.putString("RackRows", tail.toString());
            state.put("GuiText", info);
            this.pixels.publish(panel, state);
         }
         pixels.retainLayers(buttons);
         for(int button:buttons){
            int id=Math.abs(button);
            CaseWasm app=b.vm.jobs.get(id);
            CompoundTag layer=app==task?selected:app.localScanout();
            if(layer==null||layer.getInt("W")==0){
               layer=new CompoundTag();
               CompoundTag textInfo=new CompoundTag();
               String rows=app.displayTerminal();
               textInfo.putString("RackRows",rows);
               RackInk.send(textInfo,mode,rows,app.cellColors(true),app.cellColors(false));
               layer.put("GuiText",textInfo);
            }
            pixels.layer(id).publish(panel,layer);
         }
      }
   }

   interface Receiver {
      RackVideo video();
   }
}
