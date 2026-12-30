package dev.industrialoc;


import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import li.cil.oc.api.Network;
import li.cil.oc.api.internal.Keyboard;
import li.cil.oc.api.internal.TextBuffer;
import li.cil.oc.api.internal.TextBuffer.ColorDepth;
import li.cil.oc.api.network.Component;
import li.cil.oc.api.network.Environment;
import li.cil.oc.api.network.Message;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Visibility;
import li.cil.oc.common.blockentity.Screen;

import scala.collection.Iterator;

final class WasmConsole implements Environment {
   private final IndustrialCase computer;
   private static final Map<TextBuffer, WasmConsole> owners = new WeakHashMap<>();
   private Node input;
   private TextBuffer screen;
   private long[][] previousColors = new long[0][];
   private String[] previous = new String[0];
   private int width;
   private int height;
   private int poll;
   private final Map<Player, Set<Integer>> heldKeys = new WeakHashMap<>();
   private boolean previousSetup;
   private String command = "";
   private String response = "";
   private final int[] readings = new int[10];

   WasmConsole(IndustrialCase computer) {
      this.computer = computer;
   }

   public Node node() {
      return this.input;
   }

   public void onConnect(Node node) {
   }

   public void onDisconnect(Node node) {
   }

   void update() {
      if (!this.computer.hasDisplayController()) {
         if (this.screen != null) {
            this.screen.setBackgroundColor(0);
            this.screen.fill(0, 0, this.screen.getViewportWidth(), this.screen.getViewportHeight(), ' ');
            this.release();
         }
      } else {
         Node host = this.computer.node();
         if (host != null && host.network() != null) {
            if (this.input == null) {
               this.input = Network.newNode(this, Visibility.Network).create();
               host.connect(this.input);
            }

            if (this.poll-- <= 0) {
               this.poll = 9;
               if (this.screen != null && !visible(this.screen.node(), host)) {
                  this.release();
               }

               if (this.screen == null) {
                  Node best = null;

                  for (Node n : host.reachableNodes()) {
                     if (n.host() instanceof TextBuffer
                        && visible(n, host)
                        && !owners.containsKey(n.host())
                        && (best == null || n.address().compareTo(best.address()) < 0)) {
                        best = n;
                     }
                  }

                  if (best != null) {
                     this.screen = (TextBuffer)best.host();
                     owners.put(this.screen, this);
                     if (this.screen instanceof IndustrialScreenBuffer && this.screen.getColorDepth() != ColorDepth.EightBit) {
                        this.screen.setColorDepth(ColorDepth.EightBit);
                     }

                     this.screen.setPowerState(true);
                     this.width = 0;
                  }
               }
            }

            if (this.screen != null) {
               this.draw();
            }
         }
      }
   }

   private static boolean visible(Node node, Node host) {
      return node != null && node.address() != null && node.network() == host.network() && node instanceof Component && ((Component)node).canBeSeenFrom(host);
   }

   private void draw() {
      int scale = 1;
      if (this.screen instanceof IndustrialScreenBuffer panel) {
         IndustrialMonitor graphicsPanel = (IndustrialMonitor)panel.host();
         graphicsPanel.pixels.publish(graphicsPanel, !this.computer.setupOpen() && !this.computer.opticalBoot() ? this.computer.wasm.scanout() : null);
         scale = !this.computer.setupOpen() && !this.computer.posting() ? this.computer.consoleScale : this.computer.biosScale;
         if (panel.getViewportWidth() != panel.data().width() || panel.getViewportHeight() != panel.data().height()) {
            panel.setViewport(panel.data().width(), panel.data().height());
         }

         if (this.computer.setupOpen()) {
            int fit = Math.min(panel.getViewportWidth() / 80, panel.getViewportHeight() / 25);
            scale = Math.max(1, Math.min(scale, fit));
         }

         ((IndustrialMonitor)panel.host()).setConsoleScale(scale);
      }

      int w = this.screen.getViewportWidth() / scale;
      int h = this.screen.getViewportHeight() / scale;
      if (w >= 1 && h >= 1) {
         boolean setupPalette = this.computer.setupOpen() && !this.computer.opticalBoot();
         if (w != this.width || h != this.height || this.previousSetup != setupPalette) {
            this.previousSetup = setupPalette;
            if (this.previousSetup) {
               this.screen.setPowerState(true);
            }

            this.width = w;
            this.height = h;
            this.screen.setBackgroundColor(this.previousSetup ? 5493 : 0);
            this.screen.setForegroundColor(16777215);
            this.screen.fill(0, 0, w, h, ' ');
            this.previous = new String[0];
         }

         this.computer.wasm.monitorReadings(this.readings);
         boolean smp = this.computer.wasm.smp();
         String[] lines = new String[]{
            this.computer.wasm.diskBoot()
               ? this.computer.bootName() + " / " + this.computer.wasm.diskCores() + " CPU(s)"
               : "OpenAssembly / WASM " + (smp ? "SMP" : "Lua"),
            this.computer.wasm.active() ? "Running" : "Paused",
            smp ? "CPU A jobs issued: " + this.number(6) : "Slice: " + this.number(6),
            (smp ? "CPU B jobs completed: " : "Committed counter: ") + this.number(7),
            smp ? "Shared RAM result: " + this.number(8) : "",
            smp ? "Mnemosyne restores: " + this.number(9) : "",
            "",
            "Ctrl+1: BIOS setup   Commands: help, status, pause, resume",
            this.response,
            "> " + this.command + "_"
         };
         int[] rowStarts = null;
         if (this.computer.wasm.baseline() || this.computer.wasm.diskBoot() && !this.computer.wasm.terminal().isEmpty()) {
            String[] guest = this.computer.wasm.displayTerminal().split("\\n", -1);
            List<String> wrapped = new ArrayList<>();
            List<Integer> offsets = new ArrayList<>();
            int rawRow = 0;

            for (String row : guest) {
               for (int start = 0; start < row.length(); start += w) {
                  wrapped.add(row.substring(start, Math.min(start + w, row.length())));
                  offsets.add(rawRow * 80 + start);
               }

               if (row.isEmpty()) {
                  wrapped.add("");
                  offsets.add(-1);
               }

               rawRow++;
            }

            int shown = Math.min(wrapped.size(), Math.max(0, h - 1));
            lines = new String[shown + 1];
            rowStarts = new int[shown + 1];
            Arrays.fill(rowStarts, -1);

            for (int i = 0; i < shown; i++) {
               int at = wrapped.size() - shown + i;
               lines[i] = wrapped.get(at);
               rowStarts[i] = offsets.get(at);
            }

            lines[shown] = this.computer.wasm.active() ? "" : this.computer.wasm.stopReason();
         }

         if (this.computer.opticalBoot()) {
            lines = this.computer.cdRows(this.command);
         } else if (this.computer.setupOpen()) {
            lines = this.computer.biosRows();
         } else if (this.computer.posting()) {
            lines = new String[]{"OpenAssembly system BIOS / POST", "Ctrl+1: BIOS setup"};
         } else if (this.computer.controllerRunning()) {
            lines = new String[]{"OpenAssembly / EEPROM controller", "Running   Ctrl+1: BIOS setup"};
         }

         boolean guestStyle = rowStarts != null
            && !this.computer.opticalBoot()
            && !this.computer.setupOpen()
            && !this.computer.posting()
            && !this.computer.controllerRunning();
         int[] fg = this.computer.wasm.cellColors(true);
         int[] bg = this.computer.wasm.cellColors(false);
         int baseBg = this.previousSetup ? 5493 : 0;
         this.screen.setBackgroundColor(baseBg);
         if (Math.min(h, this.previous.length) > lines.length) {
            this.screen.fill(0, lines.length, w, Math.min(h, this.previous.length) - lines.length, ' ');
         }

         long[][] colors = new long[Math.min(h, lines.length)][];

         for (int y = 0; y < colors.length; y++) {
            String line = lines[y];
            if (line.length() > w) {
               line = line.substring(0, w);
            }

            lines[y] = line;
            String old = y < this.previous.length ? this.previous[y] : "";
            long[] prior = y < this.previousColors.length ? this.previousColors[y] : null;
            colors[y] = new long[line.length()];
            int start = guestStyle ? rowStarts[y] : -1;

            for (int x = 0; x < line.length(); x++) {
               int cell = start + x;
               colors[y][x] = setupPalette
                  ? BiosSetup.color(line, y, x)
                  : (start >= 0 && cell < fg.length && cell < bg.length ? (long)fg[cell] << 24 | bg[cell] : 281474959933440L | baseBg);
            }

            if (old.length() > line.length()) {
               this.screen.setBackgroundColor(baseBg);
               this.screen.fill(line.length(), y, old.length() - line.length(), 1, ' ');
            }

            int x = 0;

            while (x < line.length()) {
               long color = colors[y][x];
               if (x < old.length() && prior != null && x < prior.length && old.charAt(x) == line.charAt(x) && prior[x] == color) {
                  x++;
               } else {
                  int end = x + 1;

                  while (
                     end < line.length()
                        && colors[y][end] == color
                        && (end >= old.length() || prior == null || end >= prior.length || old.charAt(end) != line.charAt(end) || prior[end] != color)
                  ) {
                     end++;
                  }

                  this.screen.setForegroundColor((int)(color >>> 24));
                  this.screen.setBackgroundColor((int)color & 16777215);
                  this.screen.set(x, y, line.substring(x, end), false);
                  x = end;
               }
            }
         }

         this.previousColors = colors;
         this.previous = lines;
      }
   }

   private String number(int field) {
      return Integer.toUnsignedString(this.readings[field]);
   }

   public void onMessage(Message msg) {
      if (Ps2.keyboard(this.computer)) {
         if (this.screen != null && "computer.checked_signal".equals(msg.name()) && msg.source().host() instanceof Keyboard) {
            boolean attached = msg.source().isNeighborOf(this.screen.node());
            if (!attached && this.screen instanceof li.cil.oc.common.component.TextBuffer) {
               Object host = ((li.cil.oc.common.component.TextBuffer)this.screen).host();
               if (host instanceof Screen) {
                  Iterator<Screen> it = ((Screen)host).screens().iterator();

                  while (!attached && it.hasNext()) {
                     attached = msg.source().isNeighborOf(((Screen)it.next()).node());
                  }
               }
            }

            if (attached) {
               Object[] args = msg.data();
               if (args.length >= 3 && args[0] instanceof Player && this.computer.machine().canInteract(((Player)args[0]).getScoreboardName())) {
                  if ("clipboard".equals(args[1]) && args[2] instanceof String) {
                     if (!this.computer.setupOpen() && !this.computer.posting() && !this.computer.controllerRunning()) {
                        String text = (String)args[2];
                        if (!this.computer.wasm.diskBoot() || this.computer.opticalBoot()) {
                           String line = text.split("[\r\n]", 2)[0];
                           this.command = this.command + line.substring(0, Math.min(32 - this.command.length(), line.length()));
                        } else if (!this.computer.wasm.paste(text)) {
                           ((Player)args[0]).displayClientMessage(net.minecraft.network.chat.Component.literal("Input queue full. Paste a smaller portion."), true);
                        }
                     }
                  } else if (args.length >= 4 && args[2] instanceof Character && args[3] instanceof Number) {
                     char c = (Character)args[2];
                     int key = ((Number)args[3]).intValue();
                     Player player = (Player)args[0];
                     boolean ctrlKey = key == 29 || key == 157;
                     boolean number = key >= 2 && key <= 4;
                     Set<Integer> held = this.heldKeys.get(player);
                     boolean guestKeys = this.computer.wasm.diskBoot()
                        && !this.computer.opticalBoot()
                        && !this.computer.setupOpen()
                        && !this.computer.posting()
                        && !this.computer.controllerRunning();
                     if ("key_up".equals(args[1])) {
                        if (guestKeys && (!number && CaseWasm.chord(key) == 0 || held == null || !held.contains(key))) {
                           this.computer.wasm.key(c, key, false);
                        }

                        if (held != null) {
                           held.remove(key);
                           if (held.isEmpty()) {
                              this.heldKeys.remove(player);
                           }
                        }
                     } else if ("key_down".equals(args[1])) {
                        if (ctrlKey) {
                           if (guestKeys) {
                              this.computer.wasm.key(c, key, true);
                           }

                           this.heldKeys.computeIfAbsent(player, ignored -> new HashSet<>()).add(key);
                        } else {
                           if (guestKeys && CaseWasm.chord(key) != 0 && held != null && (held.contains(29) || held.contains(157))) {
                              if (held.contains(key)) {
                                 return;
                              }

                              if (this.computer.wasm.taskControl(CaseWasm.chord(key))) {
                                 held.add(key);
                                 return;
                              }
                           }

                           if (!number || held == null || !held.contains(key) && !held.contains(29) && !held.contains(157)) {
                              if (this.computer.setupOpen()) {
                                 this.computer.biosKey(key);
                              } else if (!this.computer.controllerRunning() && !this.computer.posting()) {
                                 if (guestKeys) {
                                    if (held != null && (held.contains(29) || held.contains(157))) {
                                       if (key == 32) {
                                          c = 4;
                                       }

                                       if (key == 33) {
                                          c = 6;
                                       }
                                    }

                                    this.computer.wasm.key(c, key, true);
                                 } else {
                                    if (key == 28 || key == 156) {
                                       String name = this.command.trim().toLowerCase(Locale.ROOT);
                                       this.command = "";
                                       if (this.computer.opticalBoot()) {
                                          this.computer.cdCommand(name);
                                          return;
                                       }

                                       if ("bios".equals(name)) {
                                          this.computer.setup();
                                          return;
                                       }

                                       if ((!"pause".equals(name) || !this.computer.wasm.active()) && (!"resume".equals(name) || this.computer.wasm.active())) {
                                          if (!"status".equals(name) && !"pause".equals(name) && !"resume".equals(name)) {
                                             this.response = "help".equals(name) ? "pause stops execution; resume continues it." : "Enter help for commands.";
                                          } else {
                                             this.response = this.computer.wasm.active() ? "Case running" : "Case paused";
                                          }
                                       } else {
                                          this.response = this.computer.toggle();
                                       }
                                    } else if (key == 14 && !this.command.isEmpty()) {
                                       this.command = this.command.substring(0, this.command.length() - 1);
                                    } else if (c >= ' ' && c < 127 && this.command.length() < 32) {
                                       this.command = this.command + c;
                                    }
                                 }
                              }
                           } else {
                              if (held.add(key)) {
                                 if (key == 2) {
                                    this.computer.setup();
                                    this.command = this.response = "";
                                 } else if (this.screen instanceof IndustrialScreenBuffer) {
                                    this.computer.changeConsoleScale(key == 4 ? 1 : -1);
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void release() {
      this.heldKeys.clear();
      if (this.screen != null) {
         owners.remove(this.screen);
         if (this.screen instanceof IndustrialScreenBuffer) {
            IndustrialMonitor panel = (IndustrialMonitor)((IndustrialScreenBuffer)this.screen).host();
            panel.pixels.publish(panel, null);
         }

         if (this.screen instanceof IndustrialScreenBuffer) {
            ((IndustrialMonitor)((IndustrialScreenBuffer)this.screen).host()).setConsoleScale(1);
         }
      }

      this.screen = null;
      this.previous = new String[0];
      this.command = "";
      this.response = "";
   }

   void powerOff() {
      if (this.screen != null) {
         this.screen.setPowerState(false);
      }

      this.detach();
   }

   void detach() {
      this.release();
      if (this.input != null) {
         this.input.remove();
         this.input = null;
      }

      this.poll = 0;
   }
}
