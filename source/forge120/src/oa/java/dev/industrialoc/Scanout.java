package dev.industrialoc;



import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

final class Scanout {
   private static final int TEX = 3553;
   private static final int BGRA = 32993;
   private static final int REV = 33639;
   private final int name = GL11.glGenTextures();
   private int w;
   private int h;
   private int[] rgb;
   private IntBuffer full;
   private static final int[] unpackFields = new int[]{3312, 3314, 3315, 3316, 3317};
   private final int[] old = new int[unpackFields.length];

   static Scanout resize(Scanout var0, int var1, int var2) {
      if (var0 == null) {
         var0 = new Scanout();
      }

      if (var0.name == 0) {
         throw new IllegalStateException("No monitor texture allocated");
      } else {
         var0.w = var1;
         var0.h = var2;
         var0.rgb = null;
         var0.unpack();

         try {
            GL11.glTexImage2D(3553, 0, 32856, var1, var2, 0, 32993, 33639, (IntBuffer)null);
         } finally {
            var0.restoreUnpack();
         }

         return var0;
      }
   }

   void bind() {
      MonitorState.scanout(this.name);
   }

   void filter(boolean var1, boolean var2) {
      bindForUpload();
      try {
         int var3 = var1 ? 9729 : 9728;
         GL11.glTexParameteri(3553, 10241, var3);
         GL11.glTexParameteri(3553, 10240, var3);
         GL11.glTexParameteri(3553, 10242, 33071);
         GL11.glTexParameteri(3553, 10243, 33071);
      } finally {
         restoreBinding();
      }
   }

   int[] pixels() {
      if (this.rgb == null) {
         this.rgb = new int[this.w * this.h];
      }

      return this.rgb;
   }

   void upload() {
      int var1 = this.w * this.h;
      if (this.full == null || this.full.capacity() < var1) {
         this.full = ByteBuffer.allocateDirect(var1 * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
      }

      this.full.clear().put(this.pixels()).flip();
      this.rows(3553, 0, 0, 0, this.w, this.h, 32993, 33639, this.full);
   }

   void rows(int var1, int var2, int var3, int var4, int var5, int var6, int var7, int var8, IntBuffer var9) {
      if (var3 == 0 && var4 >= 0 && var5 == this.w && var6 >= 1 && var6 <= this.h - var4 && var9.remaining() >= var5 * var6) {
         this.unpack();

         try {
            GL11.glTexSubImage2D(3553, 0, 0, var4, var5, var6, 32993, 33639, var9);
         } finally {
            this.restoreUnpack();
         }
      } else {
         throw new IllegalArgumentException("Invalid monitor row range");
      }
   }

   // Upload to the monitor texture only. The previous pass may have left
   // a lightmap or another sampler active, especially in a modded renderer.
   private int previousUnit, previousTexture;

   private void bindForUpload() {
      previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
      RenderSystem.activeTexture(GL13.GL_TEXTURE0);
      previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
      RenderSystem.bindTexture(name);
   }

   private void restoreBinding() {
      RenderSystem.bindTexture(previousTexture);
      RenderSystem.activeTexture(previousUnit);
   }

   private void unpack() {
      bindForUpload();
      for (int var1 = 0; var1 < this.old.length; var1++) {
         this.old[var1] = GL11.glGetInteger(unpackFields[var1]);
         int var2 = var1 == 4 ? 4 : 0;
         if (this.old[var1] != var2) {
            GL11.glPixelStorei(unpackFields[var1], var2);
         }
      }
   }

   private void restoreUnpack() {
      for (int var1 = 0; var1 < this.old.length; var1++) {
         if (this.old[var1] != (var1 == 4 ? 4 : 0)) {
            GL11.glPixelStorei(unpackFields[var1], this.old[var1]);
         }
      }
      restoreBinding();
   }
}
