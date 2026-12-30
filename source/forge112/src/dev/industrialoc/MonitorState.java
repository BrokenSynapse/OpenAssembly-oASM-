package dev.industrialoc;

import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

final class MonitorState {
   static boolean crt, interlaced;
   static void pushMatrix(){GlStateManager.func_179094_E();}
   static void popMatrix(){GlStateManager.func_179121_F();}
   static void translate(double x,double y,double z){GlStateManager.func_179137_b(x,y,z);}
   static void scale(double x,double y,double z){GlStateManager.func_179139_a(x,y,z);}
   static void rotate(float a,float x,float y,float z){GlStateManager.func_179114_b(a,x,y,z);}
   // FontRenderer draws synchronously under the current legacy GL transform.
   static void queueText(String t,int x,int y,int c){net.minecraft.client.Minecraft.func_71410_x().field_71466_p.func_78276_b(t,x,y,c);}
   static void flushText(){}
   private static boolean monitorDrawn;
   private static int reports;
   private final boolean previous;
   private final int lightmap;
   private final boolean lightEnabled;
   private final int clientUnit;
   private final int unit;
   private final boolean lighting;
   private final boolean cull;
   private final boolean alpha;
   private final boolean blend;
   private final boolean depthWrite;
   private final int src;
   private final int dst;
   private final int srcA;
   private final int dstA;
   private final int texture;
   private final boolean textured;
   private final int matrixMode;

   static void terrain(int var0) {
      if (var0 == 0 && monitorDrawn) {
         monitorDrawn = false;
         if (GL11.glGetInteger(35725) == 0) {
            int var1 = GL11.glGetInteger(34016);
            int var2 = GL11.glGetInteger(34017);
            GL13.glClientActiveTexture(33984);
            select(33986);
            boolean var3 = GL11.glIsEnabled(3553);
            enableTexture(false);
            int var4 = 0;

            for (int var5 = 1; var5 >= 0; var5--) {
               select(33984 + var5);
               GlStateManager.func_179144_i(GL11.glGetInteger(32873));
               enableTexture(var5 == 0 || GL11.glIsEnabled(3553));

               for (int var6 = 0; var6 < 4; var6++) {
                  int var7 = 3168 + var6;
                  if (GL11.glIsEnabled(var7)) {
                     GL11.glDisable(var7);
                     var4 |= 1 << var5 * 4 + var6;
                  }
               }

               GL11.glTexEnvi(8960, 8704, 8448);
            }

            GL11.glMatrixMode(5890);
            GL11.glLoadIdentity();
            GL11.glMatrixMode(5888);
            if ((var1 != 33984 || var2 != 33984 || var3 || var4 != 0) && reports++ < 6) {
               System.out
                  .println(
                     "[OAsm] Terrain texture repair: active=" + (var1 - 33984) + ", client=" + (var2 - 33984) + ", overlay=" + var3 + ", generated=" + var4
                  );
            }
         }
      }
   }

   static double screen(Object var0, Object var1) {
      crt = var0 == var1;
      return crt ? 0.06542969F : 0.0;
   }

   static void tubeTransform() {
      if (crt) {
         float var0 = 0.625F;
         GlStateManager.func_179109_b(0.0F, (var0 - 1.0F) * 0.5654297F, 0.17F);
         GlStateManager.func_179152_a(var0, var0, var0);
      }
   }

   static double fit(double var0, int var2) {
      return crt ? Math.min(0.0014973958333333334, 8.625 / (16 * Math.max(1, var2))) : var0;
   }

   static void select(int var0) {
      GlStateManager.func_179138_g(var0);
      GL13.glActiveTexture(var0);
   }

   static void scanout(int var0) {
      monitorDrawn = true;
      bind(var0);
   }

   static void bind(int var0) {
      select(33984);
      GlStateManager.func_179144_i(var0);
      GL11.glBindTexture(3553, var0);
   }

   static void enableTexture(boolean var0) {
      if (var0) {
         GlStateManager.func_179098_w();
         GL11.glEnable(3553);
      } else {
         GlStateManager.func_179090_x();
         GL11.glDisable(3553);
      }
   }

   static void image(int var0, int var1, float var2, float var3, int var4, int var5, int var6, int var7, float var8, float var9) {
      GL11.glBegin(7);

      try {
         GL11.glTexCoord2f(var2 / var8, (var3 + var5) / var9);
         GL11.glVertex2i(var0, var1 + var7);
         GL11.glTexCoord2f((var2 + var4) / var8, (var3 + var5) / var9);
         GL11.glVertex2i(var0 + var6, var1 + var7);
         GL11.glTexCoord2f((var2 + var4) / var8, var3 / var9);
         GL11.glVertex2i(var0 + var6, var1);
         GL11.glTexCoord2f(var2 / var8, var3 / var9);
         GL11.glVertex2i(var0, var1);
      } finally {
         GL11.glEnd();
      }
   }

   static void panel(int var0, int var1, int var2, int var3, int var4) {
      GlStateManager.func_179090_x();
      GlStateManager.func_179131_c((var4 >>> 16 & 0xFF) / 255.0F, (var4 >>> 8 & 0xFF) / 255.0F, (var4 & 0xFF) / 255.0F, 1.0F);
      GL11.glBegin(7);

      try {
         GL11.glVertex2i(var0, var3);
         GL11.glVertex2i(var2, var3);
         GL11.glVertex2i(var2, var1);
         GL11.glVertex2i(var0, var1);
      } finally {
         GL11.glEnd();
         GlStateManager.func_179098_w();
      }
   }

   MonitorState() {
      this.previous = crt;
      this.clientUnit = GL11.glGetInteger(34017);
      this.unit = GL11.glGetInteger(34016);
      this.lighting = GL11.glIsEnabled(2896);
      this.cull = GL11.glIsEnabled(2884);
      this.alpha = GL11.glIsEnabled(3008);
      this.blend = GL11.glIsEnabled(3042);
      this.depthWrite = GL11.glGetBoolean(2930);
      this.src = GL11.glGetInteger(32969);
      this.dst = GL11.glGetInteger(32968);
      this.srcA = GL11.glGetInteger(32971);
      this.dstA = GL11.glGetInteger(32970);
      this.matrixMode = GL11.glGetInteger(2976);
      GL13.glClientActiveTexture(33984);
      GL11.glPushAttrib(1);
      GL11.glMatrixMode(5888);
      select(33985);
      this.lightmap = GL11.glGetInteger(32873);
      this.lightEnabled = GL11.glIsEnabled(3553);
      enableTexture(false);
      select(33984);
      this.texture = GL11.glGetInteger(32873);
      this.textured = GL11.glIsEnabled(3553);
      enableTexture(true);
   }

   void restore() {
      GL13.glClientActiveTexture(this.clientUnit);
      GL11.glMatrixMode(this.matrixMode);
      bind(this.texture);
      enableTexture(this.textured);
      select(33985);
      GlStateManager.func_179144_i(this.lightmap);
      GL11.glBindTexture(3553, this.lightmap);
      enableTexture(this.lightEnabled);
      crt = this.previous;
      select(this.unit);
      GlStateManager.func_179120_a(this.src, this.dst, this.srcA, this.dstA);
      if (this.blend) {
         GlStateManager.func_179147_l();
      } else {
         GlStateManager.func_179084_k();
      }

      if (this.alpha) {
         GlStateManager.func_179141_d();
      } else {
         GlStateManager.func_179118_c();
      }

      if (this.lighting) {
         GlStateManager.func_179145_e();
      } else {
         GlStateManager.func_179140_f();
      }

      if (this.cull) {
         GlStateManager.func_179089_o();
      } else {
         GlStateManager.func_179129_p();
      }

      GlStateManager.func_179132_a(this.depthWrite);
      GL11.glPopAttrib();
      GlStateManager.func_179117_G();
   }
}
