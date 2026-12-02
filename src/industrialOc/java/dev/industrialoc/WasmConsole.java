package dev.industrialoc;

import li.cil.oc.api.Network;
import li.cil.oc.api.internal.TextBuffer;
import li.cil.oc.api.network.*;
import net.minecraft.entity.player.EntityPlayer;
import java.util.*;

/** Boot console for the WASM case. All peripheral operations run on the server thread. */
final class WasmConsole implements Environment {
    private final IndustrialCase computer;
    private static final Map<TextBuffer, WasmConsole> owners = new WeakHashMap<>();
    private Node input;
    private TextBuffer screen;
    private long[][] previousColors=new long[0][];
    private String[] previous = {};
    private int width, height, poll;
    private final Map<EntityPlayer, Set<Integer>> heldKeys = new WeakHashMap<>();
    private boolean previousSetup;
    private String command = "", response = "";
    private final int[] readings = new int[10];

    WasmConsole(IndustrialCase computer) { this.computer = computer; }
    @Override public Node node() { return input; }
    @Override public void onConnect(Node node) {}
    @Override public void onDisconnect(Node node) {}

    void update() {
        if(!computer.hasDisplayController()){
            if(screen!=null){
                screen.setBackgroundColor(0);
                screen.fill(0,0,screen.getViewportWidth(),screen.getViewportHeight(),' ');
                release();
            }
            return;
        }
        Node host = computer.node();
        if (host == null || host.network() == null) return;
        if (input == null) {
            input = Network.newNode(this, Visibility.Network).create();
            host.connect(input);
        }
        if (poll-- <= 0) {
            poll = 9;
            if (screen != null && !visible(screen.node(), host)) release();
            if (screen == null) {
                Node best = null;
                for (Node n : host.reachableNodes()) {
                    if (!(n.host() instanceof TextBuffer) || !visible(n, host) || owners.containsKey(n.host())) continue;
                    if (best == null || n.address().compareTo(best.address()) < 0) best = n;
                }
                if (best != null) {
                    screen = (TextBuffer)best.host();
                    owners.put(screen, this);
                    if(screen instanceof IndustrialScreenBuffer && screen.getColorDepth()!=TextBuffer.ColorDepth.EightBit)
                        screen.setColorDepth(TextBuffer.ColorDepth.EightBit);
                    screen.setPowerState(true);
                    width = 0;
                }
            }
        }
        if (screen != null) draw();
    }

    private static boolean visible(Node node, Node host) {
        return node != null && node.address() != null && node.network() == host.network()
                && node instanceof Component && ((Component)node).canBeSeenFrom(host);
    }

    private void draw() {
        int scale=1;
        if (screen instanceof IndustrialScreenBuffer) {
            IndustrialScreenBuffer panel=(IndustrialScreenBuffer)screen;
            IndustrialMonitor graphicsPanel=(IndustrialMonitor)panel.host();
            graphicsPanel.pixels.publish(graphicsPanel,computer.setupOpen() || computer.opticalBoot()?null:computer.wasm.scanout());
            scale=computer.setupOpen() || computer.posting()?computer.biosScale:computer.consoleScale;
            if (panel.getViewportWidth()!=panel.data().width() || panel.getViewportHeight()!=panel.data().height())
                panel.setViewport(panel.data().width(),panel.data().height());
            if(computer.setupOpen()){
                int fit=Math.min(panel.getViewportWidth()/BiosSetup.WIDTH,panel.getViewportHeight()/BiosSetup.HEIGHT);
                scale=Math.max(1,Math.min(scale,fit));
            }
            ((IndustrialMonitor)panel.host()).setConsoleScale(scale);
        }
        int w=screen.getViewportWidth()/scale, h=screen.getViewportHeight()/scale;
        if (w < 1 || h < 1) return;
        boolean setupPalette=computer.setupOpen() && !computer.opticalBoot();
        if (w != width || h != height || previousSetup != setupPalette) {
            previousSetup = setupPalette;
            if (previousSetup) screen.setPowerState(true);
            width = w;
            height = h;
            screen.setBackgroundColor(previousSetup ? BiosSetup.BLUE : 0);
            screen.setForegroundColor(0xffffff);
            screen.fill(0, 0, w, h, ' ');
            previous = new String[0];
        }
        computer.wasm.monitorReadings(readings);
        boolean smp = computer.wasm.smp();
        String[] lines = {
            computer.wasm.diskBoot() ? computer.bootName() + " / " + computer.wasm.diskCores() + " CPU(s)" : "OpenAssembly / WASM " + (smp ? "SMP" : "Lua"),
            computer.wasm.active() ? "Running" : "Paused",
            smp ? "CPU A jobs issued: " + number(MonitorMenu.ISSUED) : "Slice: " + number(MonitorMenu.ISSUED),
            (smp ? "CPU B jobs completed: " : "Committed counter: ") + number(MonitorMenu.COMPLETED),
            smp ? "Shared RAM result: " + number(MonitorMenu.RESULT) : "",
            smp ? "Mnemosyne restores: " + number(MonitorMenu.RESTORES) : "",
            "", "Ctrl+1: BIOS setup   Commands: help, status, pause, resume", response, "> " + command + "_"
        };
        int[] rowStarts=null;
        if (computer.wasm.baseline() || computer.wasm.diskBoot() && !computer.wasm.terminal().isEmpty()) {
            String[] guest=computer.wasm.displayTerminal().split("\\n",-1);
            List<String> wrapped=new ArrayList<>();
            List<Integer> offsets=new ArrayList<>();
            int rawRow=0;
            for(String row:guest) {
                for(int start=0;start<row.length();start+=w) {wrapped.add(row.substring(start,Math.min(start+w,row.length())));offsets.add(rawRow*80+start); }
                if(row.isEmpty()) {wrapped.add("");offsets.add(-1);}
                rawRow++;
            }
            int shown=Math.min(wrapped.size(),Math.max(0,h-1));
            lines=new String[shown+1];
            rowStarts=new int[shown+1];Arrays.fill(rowStarts,-1);
            for(int i=0;i<shown;i++){int at=wrapped.size()-shown+i;lines[i]=wrapped.get(at);rowStarts[i]=offsets.get(at);}
            lines[shown]=computer.wasm.active()?"":computer.wasm.stopReason();
        }
        if (computer.opticalBoot()) lines = computer.cdRows(command);
        else if (computer.setupOpen()) lines = computer.biosRows();
        else if (computer.posting()) lines = new String[]{"OpenAssembly system BIOS / POST", "Ctrl+1: BIOS setup"};
        else if (computer.controllerRunning()) lines = new String[]{"OpenAssembly / EEPROM controller", "Running   Ctrl+1: BIOS setup"};
        boolean guestStyle=rowStarts!=null && !computer.opticalBoot() && !computer.setupOpen() && !computer.posting() && !computer.controllerRunning();
        int[] fg=computer.wasm.cellColors(true),bg=computer.wasm.cellColors(false);
        int baseBg=previousSetup?BiosSetup.BLUE:0;
        screen.setBackgroundColor(baseBg);
        if(Math.min(h,previous.length)>lines.length)screen.fill(0,lines.length,w,Math.min(h,previous.length)-lines.length,' ');
        long[][] colors=new long[Math.min(h,lines.length)][];
        for(int y=0;y<colors.length;y++){
            String line=lines[y];if(line.length()>w)line=line.substring(0,w);
            lines[y]=line;String old=y<previous.length?previous[y]:"";
            long[] prior=y<previousColors.length?previousColors[y]:null;
            colors[y]=new long[line.length()];
            int start=guestStyle?rowStarts[y]:-1;
            for(int x=0;x<line.length();x++){
                int cell=start+x;
                colors[y][x]=setupPalette?BiosSetup.color(line,y,x):start>=0 && cell<fg.length && cell<bg.length?
                    ((long)fg[cell]<<24)|bg[cell]:((long)0xffffff<<24)|baseBg;
            }
            if(old.length()>line.length()){screen.setBackgroundColor(baseBg);screen.fill(line.length(),y,old.length()-line.length(),1,' ');}
            for(int x=0;x<line.length();){
                long color=colors[y][x];
                if(x<old.length() && prior!=null && x<prior.length && old.charAt(x)==line.charAt(x) && prior[x]==color){x++;continue;}
                int end=x+1;
                while(end<line.length() && colors[y][end]==color &&
                      !(end<old.length() && prior!=null && end<prior.length && old.charAt(end)==line.charAt(end) && prior[end]==color))end++;
                screen.setForegroundColor((int)(color>>>24));screen.setBackgroundColor((int)color&0xffffff);
                screen.set(x,y,line.substring(x,end),false);x=end;
            }
        }
        previousColors=colors;
        previous = lines;
    }
    private String number(int field) { return Integer.toUnsignedString(readings[field]); }

    @Override public void onMessage(Message msg) {
        if (screen == null || !"computer.checked_signal".equals(msg.name())
                || !(msg.source().host() instanceof li.cil.oc.api.internal.Keyboard)) return;
        boolean attached = msg.source().isNeighborOf(screen.node());
        if (!attached && screen instanceof li.cil.oc.common.component.TextBuffer) {
            Object host = ((li.cil.oc.common.component.TextBuffer)screen).host();
            if (host instanceof li.cil.oc.common.tileentity.Screen) {
                scala.collection.Iterator<li.cil.oc.common.tileentity.Screen> it =
                        ((li.cil.oc.common.tileentity.Screen)host).screens().iterator();
                while (!attached && it.hasNext()) attached = msg.source().isNeighborOf(it.next().node());
            }
        }
        if (!attached) return;
        Object[] args = msg.data();
        if (args.length<3 || !(args[0] instanceof EntityPlayer)
                || !computer.machine().canInteract(((EntityPlayer)args[0]).getName())) return;
        if ("clipboard".equals(args[1]) && args[2] instanceof String) {
            if (computer.setupOpen() || computer.posting() || computer.controllerRunning()) return;
            String text=(String)args[2];
            if (computer.wasm.diskBoot() && !computer.opticalBoot()) {
                if (!computer.wasm.paste(text)) ((EntityPlayer)args[0]).sendStatusMessage(
                        new net.minecraft.util.text.TextComponentString("Input queue full. Paste a smaller portion."),true);
            } else {
                String line=text.split("[\r\n]",2)[0];
                command+=line.substring(0,Math.min(32-command.length(),line.length()));
            }
            return;
        }
        if (args.length<4 || !(args[2] instanceof Character) || !(args[3] instanceof Number)) return;
        char c = (Character)args[2];
        int key = ((Number)args[3]).intValue();
        EntityPlayer player=(EntityPlayer)args[0];
        // OC forwards LWJGL scan codes. Track both Ctrl keys and suppress chord repeats.
        boolean ctrlKey=key==29 || key==157;
        boolean number=key>=2 && key<=4;
        Set<Integer> held=heldKeys.get(player);
        boolean guestKeys=computer.wasm.diskBoot() && !computer.opticalBoot() && !computer.setupOpen() && !computer.posting() && !computer.controllerRunning();
        if ("key_up".equals(args[1])) {
            if(guestKeys && !((number||CaseWasm.chord(key)!=0) && held!=null && held.contains(key)))computer.wasm.key(c,key,false);
            if (held!=null) {
                held.remove(key);
                if (held.isEmpty()) heldKeys.remove(player);
            }
            return;
        }
        if (!"key_down".equals(args[1])) return;
        if (ctrlKey) {
            if(guestKeys)computer.wasm.key(c,key,true);
            heldKeys.computeIfAbsent(player, ignored -> new HashSet<>()).add(key);
            return;
        }
        if(guestKeys && CaseWasm.chord(key)!=0 && held!=null && (held.contains(29)||held.contains(157))){
            if(held.contains(key))return;
            if(computer.wasm.taskControl(CaseWasm.chord(key))){held.add(key);return;}
        }
        if (number && held!=null && (held.contains(key) || held.contains(29) || held.contains(157))) {
            if (held.add(key)) {
                if (key==2) { computer.setup(); command=response=""; }
                else if (screen instanceof IndustrialScreenBuffer) computer.changeConsoleScale(key==4?1:-1);
            }
            return;
        }
        if (computer.setupOpen()) { computer.biosKey(key); return; }
        if (computer.controllerRunning() || computer.posting()) return;
        if(guestKeys) {
            if(held!=null && (held.contains(29) || held.contains(157))){
                if(key==32)c=4;
                if(key==33)c=6;
            }
            computer.wasm.key(c,key,true);return;
        }
        if (key == 28 || key == 156) {
            String name = command.trim().toLowerCase(Locale.ROOT);
            command = "";
            if (computer.opticalBoot()) { computer.cdCommand(name); return; }
            if ("bios".equals(name)) { computer.setup(); return; }
            if ("pause".equals(name) && computer.wasm.active() || "resume".equals(name) && !computer.wasm.active())
                response = computer.toggle();
            else if ("status".equals(name) || "pause".equals(name) || "resume".equals(name))
                response = computer.wasm.active() ? "Case running" : "Case paused";
            else response = "help".equals(name) ? "pause stops execution; resume continues it." : "Enter help for commands.";
        } else if (key == 14 && !command.isEmpty()) command = command.substring(0, command.length()-1);
        else if (c >= 32 && c < 127 && command.length() < 32) command += c;
    }

    private void release() {
        heldKeys.clear();
        if (screen != null) {
            owners.remove(screen);
            if(screen instanceof IndustrialScreenBuffer){IndustrialMonitor panel=(IndustrialMonitor)((IndustrialScreenBuffer)screen).host();panel.pixels.publish(panel,null);}
            if (screen instanceof IndustrialScreenBuffer)
                ((IndustrialMonitor)((IndustrialScreenBuffer)screen).host()).setConsoleScale(1);
        }
        screen = null;
        previous = new String[0];
        command = "";
        response = "";
    }
    void powerOff() {
        if(screen!=null)screen.setPowerState(false);
        detach();
    }
    void detach() {
        release();
        if (input != null) { input.remove(); input = null; }
        poll = 0;
    }
}

