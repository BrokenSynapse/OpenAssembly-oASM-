package dev.industrialoc;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.core.BlockPos;

import java.util.List;

final class CableMesh {
   static final CableMesh.P Y = new CableMesh.P(0.0, 1.0, 0.0);
   static final CableMesh.P X = new CableMesh.P(1.0, 0.0, 0.0);
   final BufferBuilder b;
   final int type;
   final int color;
   final double radius;
   final Media media;
   CableMesh.P offset = new CableMesh.P(0.0, 0.0, 0.0);
   boolean wallFirst;

   CableMesh(BufferBuilder var1, int var2) {
      this(var1, var2, null);
   }

   CableMesh(BufferBuilder var1, int var2, Media var3) {
      this.media = var3;
      this.b = var1;
      this.type = var2;
      this.color = var3 != null ? var3.jacket() : (var2 == 0 ? 13419178 : (var2 == 1 ? 3575244 : 8686738));
      double var10001;
      if (var3 != null) {
         switch (var3) {
            case RG11:
            case IEC:
            case DA15:
               var10001 = 0.011;
               break;
            case OPTICAL:
            case AOC:
            case MMF:
            case SMF:
               var10001 = 0.0045;
               break;
            case CAT3:
            case CAT5:
            case TRS:
            case RCA:
            case COMPOSITE:
               var10001 = 0.006;
               break;
            case PS2:
               var10001 = 0.004;
               break;
            default:
               var10001 = 0.008;
         }
      } else {
         var10001 = var2 == 0 ? 0.009 : (var2 == 1 ? 0.007 : 0.006);
      }

      this.radius = var10001;
   }

   static CableMesh.P origin(BlockPos var0) {
      return new CableMesh.P(var0.getX(), var0.getY(), var0.getZ());
   }

   static CableMesh.P end(PatchLinks.End var0) {
      return new CableMesh.P(var0.point.x, var0.point.y, var0.point.z);
   }

   static CableMesh.P normal(CableMesh.P var0) {
      double var1 = var0.x - 0.5;
      double var3 = var0.z - 0.5;
      return Math.abs(var1) > Math.abs(var3) ? X.mul(Math.signum(var1)) : new CableMesh.P(0.0, 0.0, var3 < 0.0 ? -1.0 : 1.0);
   }

   static void rack(BufferBuilder var0, PatchLinks.Link var1, RackTile var2) {
      CableMesh.P var3 = origin(var2.getBlockPos());
      CableMesh.P var4 = end(var1.a);
      CableMesh.P var5 = end(var1.b);
      RackBlade var6 = var2.at(var1.a.bay);
      boolean var7 = var6 != null && !var6.isSwitch() && Backplane.of(var6).vertical;
      CableMesh var8 = new CableMesh(var0, var1.b.bay == -2 ? 0 : 1, var1.lead == null ? null : Media.find(var1.lead));
      var8.offset = var3;
      var8.lead(var4.sub(var3), normal(var4.sub(origin(var1.a.pos))), var7, var5.sub(var3), normal(var5.sub(origin(var1.b.pos))), false);
   }

   static CableMesh.P outside(CableMesh.P var0) {
      double var1 = var0.x - Math.floor(var0.x);
      double var3 = var0.z - Math.floor(var0.z);
      CableMesh.P var5 = normal(new CableMesh.P(var1, 0.0, var3));
      double var6 = Math.min(Math.min(var1, 1.0 - var1), Math.min(var3, 1.0 - var3));
      return var6 < 0.021 ? var5.mul(-1.0) : var5;
   }

   static CableMesh.P direction(CableMesh.P var0, int var1) {
      CableMesh.P var2 = switch (var1 & 7) {
         case 1 -> X;
         case 2 -> X.mul(-1.0);
         case 3 -> new CableMesh.P(0.0, 0.0, 1.0);
         case 4 -> new CableMesh.P(0.0, 0.0, -1.0);
         default -> outside(var0);
      };
      int var3 = var1 >>> 4;
      return var3 != 1 && var3 != 2 ? var2 : var2.mul(Desk.COS).add(Y.cross(var2).mul(var3 == 1 ? Desk.SIN : -Desk.SIN));
   }

   static void external(BufferBuilder var0, double[] var1, int var2) {
      CableMesh.P var3 = new CableMesh.P(var1[var2], var1[var2 + 1], var1[var2 + 2]);
      CableMesh.P var4 = new CableMesh.P(var1[var2 + 3], var1[var2 + 4], var1[var2 + 5]);
      int var5 = (int)var1[var2 + 6];
      int var6 = var5 >>> 9 & 63;
      int var7 = Ports.unpackDirection(var5, 0);
      int var8 = Ports.unpackDirection(var5, 1);
      CableMesh var9 = new CableMesh(var0, (var5 & 1) == 0 ? 2 : 1, var6 != 0 && var6 <= Media.values().length ? Media.values()[var6 - 1] : null);
      var9.wallFirst = (var5 & 32768) != 0;
      var9.lead(var3, direction(var3, var7), (var7 & 8) != 0, var4, direction(var4, var8), (var8 & 8) != 0);
   }

   void vertex(CableMesh.P var1, int var2, double var3) {
      this.b
         .vertex(var1.x, var1.y, var1.z)
         .color((int)((var2 >> 16) * var3), (int)((var2 >> 8 & 0xFF) * var3), (int)((var2 & 0xFF) * var3), 255)
         .endVertex();
   }

   void quad(CableMesh.P var1, CableMesh.P var2, CableMesh.P var3, CableMesh.P var4, int var5, double var6) {
      this.vertex(var1, var5, var6);
      this.vertex(var2, var5, var6);
      this.vertex(var3, var5, var6);
      this.vertex(var4, var5, var6);
   }

   void box(CableMesh.P var1, CableMesh.P var2, CableMesh.P var3, CableMesh.P var4, double var5, double var7, double var9, double var11, int var13) {
      double var14 = plugScale(var1, var2);
      var5 *= var14;
      var7 *= var14;
      var9 *= var14;
      var11 *= var14;
      CableMesh.P var16 = var3.mul(var5 / 2.0);
      CableMesh.P var17 = var4.mul(var7 / 2.0);
      CableMesh.P var18 = var1.add(var2.mul(var9));
      CableMesh.P var19 = var1.add(var2.mul(var11));
      CableMesh.P[] var20 = new CableMesh.P[]{var16.add(var17), var17.sub(var16), var16.add(var17).mul(-1.0), var16.sub(var17)};

      for (int var21 = 0; var21 < 4; var21++) {
         CableMesh.P var22 = var20[var21];
         CableMesh.P var23 = var20[(var21 + 1) % 4];
         this.quad(var18.add(var22), var18.add(var23), var19.add(var23), var19.add(var22), var13, var21 == 0 ? 1.0 : (var21 == 2 ? 0.49 : 0.72));
      }

      this.quad(var19.add(var20[0]), var19.add(var20[1]), var19.add(var20[2]), var19.add(var20[3]), var13, 0.87);
      this.quad(var18.add(var20[3]), var18.add(var20[2]), var18.add(var20[1]), var18.add(var20[0]), var13, 0.65);
   }

   static double plugScale(CableMesh.P var0, CableMesh.P var1) {
      if (Math.abs(Math.min(Math.abs(var1.x), Math.abs(var1.z)) - Desk.SIN) < 1.0E-5) {
         return 0.72;
      } else {
         double var2 = Math.abs(var1.x) > 0.5 ? var0.x : var0.z;
         double var4 = Math.abs(var2 - Math.floor(var2) - 0.5);
         if (Math.abs(var4 - 0.49187500000000006) < 1.0E-5) {
            return 0.625;
         } else if (!(Math.abs(var4 - 0.14250000000000002) < 1.0E-5)
            && !(Math.abs(var4 - 0.16593750000000002) < 1.0E-5)
            && !(Math.abs(var4 - Desk.floppyWidth(1) / 2.0 - 0.001875) < 1.0E-5)
            && !(Math.abs(var4 - Desk.floppyWidth(2) / 2.0 - 0.001875) < 1.0E-5)) {
            return !(Math.abs(var4 - 0.3225) < 1.0E-5) && !(Math.abs(var4 - 0.321875) < 1.0E-5) ? 1.0 : 0.625;
         } else {
            return 0.625;
         }
      }
   }

   void sleeve(CableMesh.P var1, CableMesh.P var2, CableMesh.P var3, CableMesh.P var4, int var5, double var6, double var8, double var10, int var12) {
      double var13 = plugScale(var1, var2);
      CableMesh.P var15 = var1.add(var2.mul(var8 * var13));
      CableMesh.P var16 = var1.add(var2.mul(var10 * var13));
      CableMesh.P var17 = var3.mul(var6 * var13);

      for (int var18 = 1; var18 <= var5; var18++) {
         double var19 = (Math.PI * 2) * var18 / var5;
         CableMesh.P var21 = var3.mul(var6 * var13 * Math.cos(var19)).add(var4.mul(var6 * var13 * Math.sin(var19)));
         this.quad(var15.add(var17), var15.add(var21), var16.add(var21), var16.add(var17), var12, 0.73 + 0.24 * Math.sin(var19));
         this.quad(var16, var16.add(var17), var16.add(var21), var16, var12, 0.71);
         this.quad(var15, var15.add(var21), var15.add(var17), var15, var12, 0.61);
         var17 = var21;
      }
   }

   CableMesh.P plug(CableMesh.P var1, CableMesh.P var2, boolean var3, boolean var4) {
      CableMesh.P var5 = var3 ? Y : Y.cross(var2);
      CableMesh.P var6 = var2.cross(var5);
      SocketSize var7 = SocketSize.values()[this.type];
      double var8 = var7.w + 0.004;
      double var10 = var7.h + 0.003;
      double var12 = plugScale(var1, var2);
      int var14 = 12502993;
      int var15 = 2567477;
      if (this.media == Media.PS2) {
         if (var3) {
            this.sleeve(var1, var2, var5, var6, 8, 0.011, -0.008, 0.013, var15);
            this.sleeve(var1, var2, var5, var6, 8, 0.007, 0.013, 0.025, this.color);
            return var1.add(var2.mul(0.025));
         }

         this.sleeve(var1, var2, var5, var6, 12, 0.016, -0.012, 0.014, var14);
         this.sleeve(var1, var2, var5, var6, 12, 0.019, 0.008, 0.058, var15);

         for (int var16 = 0; var16 < 3; var16++) {
            this.sleeve(var1, var2, var5, var6, 12, 0.02, 0.015 + 0.013 * var16, 0.02 + 0.013 * var16, 4804699);
         }

         this.sleeve(var1, var2, var5, var6, 10, 0.014, 0.058, 0.068, this.color);
      } else if (this.media == Media.IEC) {
         if (var4) {
            this.sleeve(var1, var2, var5, var6, 10, 0.074, -0.01, 0.066, var15);
         } else {
            this.box(var1, var2, var5, var6, 0.088, 0.055, -0.018, 0.067, var15);
            this.box(var1, var2, var5, var6, 0.065, 0.066, -0.018, 0.067, var15);
         }

         for (int var21 = 0; var21 < 3; var21++) {
            this.box(var1, var2, var5, var6, var4 ? 0.139 : 0.092, var4 ? 0.108 : 0.058, 0.015 + var21 * 0.013, 0.019 + var21 * 0.013, 4410198);
         }
      } else if (this.media != null && this.media.plug.equals("QSFP")) {
         this.box(var1, var2, var5, var6, 0.059, 0.03, -0.014, 0.04, var14);
         this.box(var1, var2, var5, var6, 0.054, 0.026, 0.04, 0.067, var15);

         for (int var24 = 0; var24 < 4; var24++) {
            this.box(var1, var2, var5, var6, 0.061, 0.032, 0.008 + var24 * 0.007, 0.011 + var24 * 0.007, 7833236);
         }

         for (int var31 : new int[]{-1, 1}) {
            this.box(var1.add(var5.mul(var31 * 0.024 * var12)), var2, var5, var6, 0.006, 0.013, 0.034, 0.096, this.media.band());
            if (this.media == Media.SMF) {
               this.box(var1.add(var5.mul(var31 * 0.009 * var12)), var2, var5, var6, 0.016, 0.02, 0.047, 0.083, 3373261);
            }
         }

         this.box(var1, var2, var5, var6, 0.054, 0.013, 0.093, 0.1, this.media.band());
         if (this.media == Media.MMF) {
            this.box(var1, var2, var5, var6, 0.041, 0.024, 0.045, 0.077, this.media.band());
         }
      } else {
         label212: {
            if (this.media != null) {
               switch (this.media) {
                  case RG11:
                  case TRS:
                  case RCA:
                  case COMPOSITE:
                  case SVIDEO:
                     boolean var23 = this.media == Media.RG11;
                     double var27 = this.media == Media.SVIDEO ? 0.022 : (this.media == Media.TRS ? 0.016 : 0.018);
                     this.sleeve(var1, var2, var5, var6, var23 ? 6 : 10, var27 + 0.002, -0.012, 0.022, this.media == Media.TRS ? 14069355 : var14);
                     this.sleeve(var1, var2, var5, var6, 10, var27, 0.022, 0.067, !var23 && this.media != Media.TRS ? var15 : 8818325);
                     this.sleeve(var1, var2, var5, var6, 10, var27 + 0.001, 0.029, 0.041, this.media.band());
                     this.sleeve(var1, var2, var5, var6, 10, var27 + 0.001, 0.055, 0.06, var23 ? var14 : this.media.band());
                     break label212;
                  case IEC:
                  case DA15:
                  case OPTICAL:
                  case AOC:
                  case MMF:
                  case SMF:
                  case CAT3:
                  case CAT5:
                  case PS2:
               }
            }

            if (this.media == Media.OPTICAL) {
               this.box(var1, var2, var5, var6, 0.036, 0.034, -0.012, 0.063, var15);
               this.box(var1, var2, var5, var6, 0.026, 0.04, 0.003, 0.053, 5331303);
               this.box(var1, var2, var5, var6, 0.039, 0.036, 0.045, 0.051, this.media.band());
            } else {
               boolean var22 = this.media == Media.DA15 || this.media == null && this.type == 0;
               if (this.media == Media.DA15) {
                  var8 = 0.103;
                  var10 = 0.038;
               }

               this.box(var1, var2, var5, var6, var8, var10, -0.017, 0.014, var14);
               this.box(var1, var2, var5, var6, var8 * 0.98, var10, 0.012, 0.067, var22 ? (this.media == null ? 3230355 : this.color) : this.color);
               if (var22) {
                  for (int var20 : new int[]{-1, 1}) {
                     this.box(var1.add(var5.mul(var20 * var8 * 0.39 * var12)), var2, var5, var6, 0.014, 0.023, 0.067, 0.082, var14);
                  }
               }

               if (!var22 && this.type == 1) {
                  this.box(var1.add(var6.mul(var10 * 0.51 * var12)), var2, var5, var6, 0.018, 0.004, 0.005, 0.055, 12445183);
               }
            }
         }
      }

      for (int var26 = 0; var26 < 4; var26++) {
         double var29 = this.radius * (3.25 - 0.27 * var26);
         this.box(var1, var2, var5, var6, var29, var29, 0.067 + 0.011 * var26, 0.078 + 0.011 * var26, var26 % 2 == 0 ? 3422528 : this.color);
      }

      return var1.add(var2.mul(0.108 * plugScale(var1, var2)));
   }

   void lead(CableMesh.P var1, CableMesh.P var2, boolean var3, CableMesh.P var4, CableMesh.P var5, boolean var6) {
      if (this.media == Media.PS2 && var6 && !var3) {
         this.lead(var4, var5, var6, var1, var2, var3);
      } else {
         CableMesh.P var7 = this.plug(var1, var2, var3, this.wallFirst);
         CableMesh.P var8 = this.plug(var4, var5, var6, !this.wallFirst);
         CableRoute.Cached var9 = CableRoute.get(var7.add(this.offset), var2, var8.add(this.offset), var5, this.radius, this.media == Media.PS2 && var3);
         List var10 = var9.path;
         if (var10.size() <= 256 && !this.offset.equals(var9.origin)) {
            var9.origin = this.offset;
            var9.rings = new CableMesh.P[var10.size()][];
         }

         CableMesh.P[] var11 = null;
         CableMesh.P var12 = Y.cross(var2);

         for (int var13 = 0; var13 < var10.size(); var13++) {
            CableMesh.P var14 = ((CableMesh.P)var10.get(var13)).sub(this.offset);
            CableMesh.P[] var15 = var9.rings == null ? null : var9.rings[var13];
            if (var15 == null) {
               CableMesh.P var16 = var13 == 0
                  ? var2
                  : (var13 == var10.size() - 1 ? var5.mul(-1.0) : ((CableMesh.P)var10.get(var13 + 1)).sub((CableMesh.P)var10.get(var13 - 1)).norm());
               if (var16.len() < 1.0E-6) {
                  continue;
               }

               CableMesh.P var17 = var16.cross(var12);
               if (var17.len() < 1.0E-5) {
                  var17 = var16.cross(Math.abs(var16.y) < 0.9 ? Y : X);
               }

               var17 = var17.norm();
               var12 = var17.cross(var16).norm();
               var15 = new CableMesh.P[8];

               for (int var18 = 0; var18 < 8; var18++) {
                  double var19 = var18 * Math.PI / 4.0;
                  var15[var18] = var14.add(var12.mul(this.radius * Math.cos(var19))).add(var17.mul(this.radius * Math.sin(var19)));
               }

               if (var9.rings != null) {
                  var9.rings[var13] = var15;
               }
            }

            if (var11 != null) {
               for (int var21 = 0; var21 < 8; var21++) {
                  int var23 = (var21 + 1) % 8;
                  double var24 = 0.74 + 0.24 * (var15[var21].y + var15[var23].y - 2.0 * var14.y) / (2.0 * this.radius);
                  this.quad(var11[var21], var11[var23], var15[var23], var15[var21], this.color, var24);
               }
            }

            var11 = var15;
         }
      }
   }

   record P(double x, double y, double z) {
      CableMesh.P add(CableMesh.P var1) {
         return new CableMesh.P(this.x + var1.x, this.y + var1.y, this.z + var1.z);
      }

      CableMesh.P mul(double var1) {
         return new CableMesh.P(this.x * var1, this.y * var1, this.z * var1);
      }

      CableMesh.P sub(CableMesh.P var1) {
         return this.add(var1.mul(-1.0));
      }

      CableMesh.P cross(CableMesh.P var1) {
         return new CableMesh.P(this.y * var1.z - this.z * var1.y, this.z * var1.x - this.x * var1.z, this.x * var1.y - this.y * var1.x);
      }

      double len() {
         return Math.sqrt(this.x * this.x + this.y * this.y + this.z * this.z);
      }

      CableMesh.P norm() {
         return this.mul(1.0 / Math.max(1.0E-10, this.len()));
      }
   }
}
