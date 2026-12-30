package dev.industrialoc;



import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Map;

final class SceneDraw extends TriangleShader {
   private final Map<Integer, ByteBuffer> storage;
   private final int[] visible = new int[131072];
   private final boolean[] seen = new boolean[131072];
   private final TriangleShader.V[] verts = new TriangleShader.V[1024];
   private final TriangleShader.V[] seams = new TriangleShader.V[1024];
   private final float[] camera = new float[13];
   private int cursor;
   private int end;
   private int instances;
   private int primitive;
   private int flags;
   private float ox;
   private float oy;
   private float oz;
   private ByteBuffer faces;
   private ByteBuffer planes;
   private ByteBuffer points;
   private ByteBuffer texinfo;
   private ByteBuffer textures;
   private ByteBuffer lights;
   private ByteBuffer edges;
   private ByteBuffer surf;
   private ByteBuffer mesh;
   private int bound = -1;
   private int pose;
   private int index;
   private int vertices;
   private boolean gun;
   private boolean wide;
   private boolean world;
   private int lookupBytes;
   private int fan;
   private TriangleShader.V anchor;
   private TriangleShader.V previous;
   private int anchorClip;
   private int previousClip;

   private static void require(boolean var0) {
      if (!var0) {
         throw new IllegalArgumentException();
      }
   }

   private static ByteBuffer buffer(Map<Integer, ByteBuffer> var0, int var1) {
      ByteBuffer var2 = (ByteBuffer)var0.get(var1);
      require(var2 != null);
      return var2;
   }

   SceneDraw(int var1, int var2, Map<Integer, ByteBuffer> var3) {
      super(new byte[768000], var1, var2, buffer(var3, 0).array());
      this.storage = var3;
      require(this.tables.length == 32768);
   }

   private static int at(int var0, int var1, int var2) {
      require(var0 >= 0 && var0 < var2 / var1);
      return var0 * var1;
   }

   private static int field(ByteBuffer var0, int var1, boolean var2) {
      return var2 ? var0.getInt(var1) : var0.getShort(var1) & 65535;
   }

   void begin(int var1) {
      this.p.clear().limit(var1);
      this.instances = this.p.getInt(0);
      this.flags = this.p.getInt(4);
      require(this.instances >= 0 && this.instances <= 8192);

      for (int var2 = 0; var2 < 13; var2++) {
         this.camera[var2] = this.p.getFloat(168 + 4 * var2);
         require(Float.isFinite(this.camera[var2]));
      }

      int var15 = this.p.getInt(220);
      require(var15 >= 0 && var15 <= 131072);
      int var3 = (var15 + 7) / 8;
      this.p.position(224 + (var3 + 3 & -4));
      Arrays.fill(this.color, (byte)0);
      Arrays.fill(this.depth, 0.0F);
      Arrays.fill(this.seen, false);
      this.bound = -1;
      this.bind(1);
      ByteBuffer var4 = buffer(this.storage, 26);
      ByteBuffer var5 = buffer(this.storage, 27);
      int var6 = this.wide ? 44 : 28;
      int var7 = this.wide ? 4 : 2;
      require(var15 + 1 <= var4.limit() / var6);
      this.cursor = this.end = this.next = this.primitive = this.fan = 0;
      this.world = true;
      this.mesh = null;
      this.ox = this.oy = this.oz = 0.0F;
      int var8 = 0;

      for (int var9 = 0; var9 < var15; var9++) {
         if ((this.p.get(224 + (var9 >> 3)) & 1 << (var9 & 7)) != 0) {
            int var10 = (var9 + 1) * var6 + (this.wide ? 32 : 20);
            int var11 = field(var4, var10, this.wide);
            int var12 = field(var4, var10 + var7, this.wide);
            require(var12 >= 0 && var12 <= 1048576 - var8 && var11 >= 0 && var11 <= var5.limit() / var7 - var12);
            var8 += var12;

            for (int var13 = 0; var13 < var12; var13++) {
               int var14 = field(var5, (var11 + var13) * var7, this.wide);
               if (!this.seen[var14]) {
                  this.seen[var14] = true;
                  this.visible[this.end++] = var14;
               }
            }
         }
      }

      this.lookupBytes = var3 + var8 * var7;
   }

   private void bind(int var1) {
      if (var1 != this.bound) {
         require(var1 > 0 && var1 < 512);
         int var2 = var1 * 16;
         this.wide = var1 == 1 && (this.flags & 1) != 0;
         this.planes = buffer(this.storage, var2 + 1);
         this.textures = buffer(this.storage, var2 + 2);
         this.points = buffer(this.storage, var2 + 3);
         this.texinfo = buffer(this.storage, var2 + 6);
         this.faces = buffer(this.storage, var2 + 7);
         this.lights = this.storage.get(var2 + 8);
         this.edges = buffer(this.storage, var2 + 12);
         this.surf = buffer(this.storage, var2 + 13);
         this.bound = var1;
      }
   }

   @Override
   int slice() {
      this.work = 0;
      this.reads = this.lookupBytes;
      this.shaderWork = this.lookupBytes;
      this.lookupBytes = 0;
      int var1 = this.next;

      while (this.work < 1500000 && this.next - var1 < 8192 && this.shaderWork < 1000000L) {
         if (this.cursor == this.end) {
            if (this.instances == 0) {
               require(!this.p.hasRemaining());
               return this.hud();
            }

            this.instances--;
            int var2 = this.p.getInt();
            int var3 = this.p.getInt();
            this.ox = this.p.getFloat();
            this.oy = this.p.getFloat();
            this.oz = this.p.getFloat();
            float var4 = this.p.getFloat();
            int var5 = this.p.getInt();
            int var6 = this.p.getInt();
            this.world = false;
            this.mesh = null;
            require(var2 != 0 && var2 > -512 && var2 < 512);
            if (var2 <= 0) {
               this.setupMesh(-var2, var3, var4, var5 != 0);
            } else {
               this.bind(var2);
               require(var5 >= 0 && var6 >= 0 && var5 <= this.faces.limit() / (this.wide ? 28 : 20) - var6);
               this.cursor = var5;
               this.end = var5 + var6;
            }
         } else {
            if (this.mesh != null) {
               this.meshTriangle(this.cursor);
            } else {
               this.surface(this.world ? this.visible[this.cursor] : this.cursor);
            }

            if (this.fan != 0) {
               return 0;
            }

            this.cursor++;
            require(++this.primitive <= 262144);
         }
      }

      return 0;
   }

   private TriangleShader.V transform(float var1, float var2, float var3, float var4, float var5) {
      float[] var6 = this.camera;
      var1 += this.ox - var6[0];
      var2 += this.oy - var6[1];
      var3 += this.oz - var6[2];
      return new TriangleShader.V(
         (var1 * var6[3] + var2 * var6[4] + var3 * var6[5]) * var6[12],
         -(var1 * var6[6] + var2 * var6[7] + var3 * var6[8]) * var6[12],
         var1 * var6[9] + var2 * var6[10] + var3 * var6[11],
         var4,
         var5
      );
   }

   private int clip(TriangleShader.V var1) {
      float var2 = this.W * 0.5F / this.focal * var1.z();
      float var3 = this.H * 0.5F / this.focal * var1.z();
      return (var1.z() < 1.0F ? 1 : 0) | (var1.x() < -var2 ? 2 : 0) | (var1.x() > var2 ? 4 : 0) | (var1.y() < -var3 ? 8 : 0) | (var1.y() > var3 ? 16 : 0);
   }

   private void surface(int var1) {
      int var2 = this.wide ? 4 : 2;
      int var3 = this.wide ? 28 : 20;
      int var4 = at(var1, var3, this.faces.limit());
      int var5 = at(field(this.faces, var4, this.wide), 20, this.planes.limit());
      this.reads += var3 + 20;
      this.shaderWork += 16L;
      float var6 = (this.camera[0] - this.ox) * this.planes.getFloat(var5)
         + (this.camera[1] - this.oy) * this.planes.getFloat(var5 + 4)
         + (this.camera[2] - this.oz) * this.planes.getFloat(var5 + 8);
      if (var6 < this.planes.getFloat(var5 + 12) == (field(this.faces, var4 + var2, this.wide) != 0)) {
         int var7 = this.faces.getInt(var4 + 2 * var2);
         int var8 = field(this.faces, var4 + 2 * var2 + 4, this.wide);
         int var9 = at(field(this.faces, var4 + 3 * var2 + 4, this.wide), 40, this.texinfo.limit());
         require(var8 >= 0 && var8 <= 1024 && var7 >= 0 && var7 <= this.surf.limit() / 4 - var8);
         int var10 = this.texinfo.getInt(var9 + 32);
         if (var10 >= 0 && var10 < this.textures.getInt(0)) {
            int var11 = this.textures.getInt(4 + at(var10, 4, this.textures.limit() - 4));
            if (var11 >= 0) {
               require(var11 <= this.textures.limit() - 40);
               int var12 = this.textures.getInt(var11 + 16);
               int var13 = this.textures.getInt(var11 + 20);
               int var14 = this.textures.getInt(var11 + 24);
               if (var12 != 0 && var13 != 0 && var14 != 0) {
                  require(var12 > 0 && var13 > 0 && var12 <= 16384 && var13 <= 16384 && var14 > 0 && var14 <= this.textures.limit() - var11);
                  int var15 = var11 + var14;
                  int var16 = (this.flags & 2) != 0 ? 64 : var12;
                  int var17 = (this.flags & 2) != 0 ? 64 : var13;
                  require(var15 <= this.textures.limit() - var16 * var17);
                  int var18 = this.faces.getInt(var4 + var3 - 4);
                  require(var18 < 0 || this.lights != null);
                  int var19 = var18 < 0 ? 0 : Bounds.clamp((long)(42 - (this.lights.get(var18) & 255) / 3), 0, 40) << 8;
                  this.reads += 80;

                  for (int var20 = this.fan; var20 < var8; var20++) {
                     if (this.work >= 1500000) {
                        this.fan = var20;
                        return;
                     }

                     this.reads += 16 + 2 * var2;
                     this.shaderWork += 48L;
                     int var21 = this.surf.getInt(4 * (var7 + var20));
                     int var22 = at(Math.abs(var21), var2 * 2, this.edges.limit()) + (var21 < 0 ? var2 : 0);
                     int var23 = at(field(this.edges, var22, this.wide), 12, this.points.limit());
                     float var24 = this.points.getFloat(var23);
                     float var25 = this.points.getFloat(var23 + 4);
                     float var26 = this.points.getFloat(var23 + 8);
                     float var27 = var24 * this.texinfo.getFloat(var9)
                        + var25 * this.texinfo.getFloat(var9 + 4)
                        + var26 * this.texinfo.getFloat(var9 + 8)
                        + this.texinfo.getFloat(var9 + 12);
                     float var28 = var24 * this.texinfo.getFloat(var9 + 16)
                        + var25 * this.texinfo.getFloat(var9 + 20)
                        + var26 * this.texinfo.getFloat(var9 + 24)
                        + this.texinfo.getFloat(var9 + 28);
                     TriangleShader.V var29 = this.transform(var24, var25, var26, var27 * 64.0F / var12, var28 * 64.0F / var13);
                     int var30 = this.clip(var29);
                     if (var20 == 0) {
                        this.anchor = var29;
                        this.anchorClip = var30;
                     }

                     if (var20 >= 2 && (var30 & this.anchorClip & this.previousClip) == 0) {
                        this.textureWidth = var16;
                        this.textureHeight = var17;
                        this.emit(this.anchor, this.previous, var29, var19, this.textures.array(), var15);
                        this.next++;
                     }

                     this.previous = var29;
                     this.previousClip = var30;
                  }

                  this.fan = 0;
               }
            }
         }
      }
   }

   private void setupMesh(int var1, int var2, float var3, boolean var4) {
      this.mesh = buffer(this.storage, 8192 + var1);
      int var5 = this.mesh.getInt(52);
      int var6 = this.mesh.getInt(56);
      this.vertices = this.mesh.getInt(60);
      this.end = this.mesh.getInt(64);
      this.cursor = 0;
      require(var5 > 0 && var6 > 0 && this.vertices > 0 && this.vertices <= 1024 && var2 == this.vertices && this.end >= 0 && this.end <= 4096);
      this.index = 4180 + 12 * var2;
      require(this.mesh.limit() == this.index + 16 * this.end);
      this.pose = this.p.position();
      this.p.position(this.pose + 4 * var2);
      this.gun = var4;
      float var7 = (float)Math.cos(var3 * (float) (Math.PI / 180.0));
      float var8 = (float)Math.sin(var3 * (float) (Math.PI / 180.0));
      this.reads += 84 + var2 * 16;
      this.shaderWork += 40L * var2;

      for (int var9 = 0; var9 < var2; var9++) {
         int var10 = this.pose + 4 * var9;
         int var11 = 4180 + 12 * var9;
         float var12 = (this.p.get(var10) & 255) * this.mesh.getFloat(8) + this.mesh.getFloat(20);
         float var13 = (this.p.get(var10 + 1) & 255) * this.mesh.getFloat(12) + this.mesh.getFloat(24);
         float var14 = (this.p.get(var10 + 2) & 255) * this.mesh.getFloat(16) + this.mesh.getFloat(28);
         float var15 = this.mesh.getInt(var11 + 4) * 64.0F / var5;
         float var16 = this.mesh.getInt(var11 + 8) * 64.0F / var6;
         TriangleShader.V var17 = this.verts[var9] = this.gun
            ? new TriangleShader.V(-var13, -var14 + 1.0F, var12, var15, var16)
            : this.transform(var12 * var7 - var13 * var8, var12 * var8 + var13 * var7, var14, var15, var16);
         this.seams[var9] = this.mesh.getInt(var11) == 0 ? var17 : new TriangleShader.V(var17.x(), var17.y(), var17.z(), var15 + 32.0F, var16);
      }
   }

   private int delta(int var1, int var2) {
      return (this.p.get(var1) & 0xFF) - (this.p.get(var2) & 0xFF);
   }

   private void meshTriangle(int var1) {
      int var2 = this.index + 16 * var1;
      TriangleShader.V[] var3 = this.mesh.getInt(var2) == 0 ? this.seams : this.verts;
      int var4 = this.mesh.getInt(var2 + 4);
      int var5 = this.mesh.getInt(var2 + 8);
      int var6 = this.mesh.getInt(var2 + 12);
      require((var4 | var5 | var6) >= 0 && var4 < this.vertices && var5 < this.vertices && var6 < this.vertices);
      TriangleShader.V var7 = var3[var4];
      TriangleShader.V var8 = var3[var5];
      TriangleShader.V var9 = var3[var6];
      this.reads += 16;
      this.shaderWork += 12L;
      if ((this.clip(var7) & this.clip(var8) & this.clip(var9)) == 0) {
         var4 = this.pose + 4 * var4;
         var5 = this.pose + 4 * var5;
         var6 = this.pose + 4 * var6;
         int var10 = this.delta(var5, var4);
         int var11 = this.delta(var5 + 1, var4 + 1);
         int var12 = this.delta(var5 + 2, var4 + 2);
         int var13 = this.delta(var6, var4);
         int var14 = this.delta(var6 + 1, var4 + 1);
         int var15 = this.delta(var6 + 2, var4 + 2);
         float var16 = var11 * var15 - var12 * var14;
         float var17 = var12 * var13 - var10 * var15;
         float var18 = var10 * var14 - var11 * var13;
         float var19 = (float)Math.sqrt(var16 * var16 + var17 * var17 + var18 * var18);
         int var20 = var19 > 0.0F ? 15 + (int)((var18 * 10.0F + var17 * 5.0F) / var19) : 15;
         this.textureWidth = this.textureHeight = 64;
         this.emit(var7, var8, var9, (this.gun ? 65536 : 0) | var20 << 8, this.mesh.array(), 84);
         this.next++;
      }
   }
}
