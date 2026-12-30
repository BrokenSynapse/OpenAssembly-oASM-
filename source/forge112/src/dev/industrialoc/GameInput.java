package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;



public final class GameInput {
   private static GameInput.Sink owner;
   private static int previous;
   private static int dx;
   private static int dy;
   private static int connected;
   private static long sent;
   private static long motionSent;
   private static LiveScanout local;
   private static boolean grabbed;
   private static final int[] scans = new int[]{17, 31, 30, 32, 203, 205, 42, 33, 18, 200, 208, 54, 29, 57};

   static void close(GameInput.Sink var0) {
      if (owner == var0) {
         owner = null;
         if (grabbed) {
            org.lwjgl.input.Mouse.setGrabbed(false);
         }

         grabbed = false;
         previous = 0;
         dx = 0;
         dy = 0;
         if (local != null) {
            local.controls.release();
            local = null;
         } else {
            var0.gameKey('\u0000', 255);
         }
      }
   }

   static void frame(GameInput.Sink var0, RackVideo var1) {
      PixelDisplay controls=var1==null?null:AppWindows.controls(var1.pixels);
      LiveScanout var2 = var1 != null && var1.pixels.guiText.func_74764_b("ClientTask") ? PrivateDesktop.input(var1) : null;
      if (var1 != null && (var2 != null || controls.guiText.func_74767_n("GameInput")) && org.lwjgl.opengl.Display.isActive()) {
         EntityPlayerSP var3 = Minecraft.func_71410_x().field_71439_g;
         if (var0 instanceof RackDisplayScreen var4 && var3 != null && !(var3.func_174831_c(var4.panel) > 64.0)) {
            if (var2 == null) {
               var2 = LiveScanout.lookup(controls.guiText);
            }

            int var5 = var2 != null ? var2.controls.ports : controls.guiText.func_74762_e("Ps2Inputs");
            if (var5 == 0) {
               close(var0);
            } else {
               if (owner != var0 || local != var2 || var5 != connected) {
                  if (owner != null) {
                     close(owner);
                  }

                  connected = var5;
                  owner = var0;
                  grabbed = (var5 & 2) != 0 && !org.lwjgl.input.Mouse.isGrabbed();
                  if (grabbed) {
                     org.lwjgl.input.Mouse.setGrabbed(true);
                  }

                  org.lwjgl.input.Mouse.getDX();
                  org.lwjgl.input.Mouse.getDY();
                  previous = -1;
                  local = var2;
               }

               int var6 = 0;
               if ((var5 & 1) != 0) {
                  for (int var7 = 0; var7 < scans.length; var7++) {
                     if (org.lwjgl.input.Keyboard.isKeyDown(scans[var7])) {
                        var6 |= 1 << var7;
                     }
                  }
               }

               if ((var5 & 2) != 0 && org.lwjgl.input.Mouse.isButtonDown(0)) {
                  var6 |= 32768;
               }

               if ((var5 & 2) != 0 && org.lwjgl.input.Mouse.isButtonDown(1)) {
                  var6 |= 16384;
               }

               long var12 = System.nanoTime();
               int var9 = (var5 & 2) == 0 ? 0 : org.lwjgl.input.Mouse.getDX();
               int var10 = (var5 & 2) == 0 ? 0 : org.lwjgl.input.Mouse.getDY();
               boolean var11 = previous != var6 || var12 - sent >= 200000000L;
               if (local != null) {
                  local.controls.sample(var9, var10, var6, var11);
                  if (var11) {
                     previous = var6;
                     sent = var12;
                  }
               } else {
                  dx += var9;
                  dy += var10;
                  if (var11) {
                     var0.gameKey((char)var6, 255);
                     previous = var6;
                     sent = var12;
                  }

                  if (var12 - motionSent >= 40000000L) {
                     if (dx != 0 || dy != 0) {
                        motionSent = var12;
                     }

                     if (dy != 0) {
                        var0.gameKey((char)Bounds.clamp((long)dy, -2048, 2048), 253);
                        dy = 0;
                     }

                     if (dx != 0) {
                        var0.gameKey((char)Bounds.clamp((long)dx, -2048, 2048), 254);
                        dx = 0;
                     }
                  }
               }
            }
         } else {
            close(var0);
         }
      } else {
         close(var0);
      }
   }

   public interface Sink {
      void gameKey(char var1, int var2);
   }
}
