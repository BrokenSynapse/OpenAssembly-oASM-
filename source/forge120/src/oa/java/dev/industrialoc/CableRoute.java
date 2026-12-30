package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

final class CableRoute {
   static final CableMesh.P Y = CableMesh.Y;
   static final Map<CableRoute.Key, CableRoute.Cached> paths = new LinkedHashMap<>();
   static final Map<CableRoute.Cell, List<CableRoute.Strand>> occupied = new HashMap<>();
   static WeakReference<Level> current = new WeakReference<>(null);
   static long stamp;
   final List<AABB> boxes;
   final double r;
   static final CableMesh.P[] dirs = new CableMesh.P[]{
      Y, CableMesh.X, CableMesh.X.mul(-1.0), new CableMesh.P(0.0, 0.0, 1.0), new CableMesh.P(0.0, 0.0, -1.0), Y.mul(-1.0)
   };
   static final double[][] KEYS = new double[][]{
      {0.0, 0.024},
      {0.045, 0.044},
      {0.24, 0.044},
      {0.37, 0.05},
      {0.37, 0.154},
      {0.158, 0.22},
      {0.16, 0.285},
      {0.278, 0.298},
      {0.278, 0.394},
      {0.257, 0.49},
      {0.305, 0.61}
   };
   static final double[][] MOUSE = new double[][]{
      {0.0, 0.04}, {-0.075, 0.15}, {-0.07, 0.275}, {0.045, 0.29}, {0.202, 0.082}, {0.246, 0.157}, {0.2, 0.4}, {0.22, 0.56}, {0.22, 0.62}
   };
   static final double[][] OPEN = new double[][]{
      {0.0, 0.045}, {0.14, 0.12}, {0.2, 0.24}, {0.09, 0.31}, {-0.15, 0.22}, {-0.19, 0.36}, {-0.06, 0.48}, {0.0, 0.55}
   };

   static List<AABB> boxes(net.minecraft.world.level.Level level,AABB area) {
      var result=new ArrayList<AABB>();
      for(var shape:level.getBlockCollisions(null,area))result.addAll(shape.toAabbs());
      return result;
   }

   static long shape(List<AABB> var0) {
      long var1 = var0.size();

      for (AABB var4 : var0) {
         var1 = 31L * var1 + Double.hashCode(var4.minX);
         var1 = 31L * var1 + Double.hashCode(var4.minY);
         var1 = 31L * var1 + Double.hashCode(var4.minZ);
         var1 = 31L * var1 + Double.hashCode(var4.maxX);
         var1 = 31L * var1 + Double.hashCode(var4.maxY);
         var1 = 31L * var1 + Double.hashCode(var4.maxZ);
      }

      return var1;
   }

   static double dot(CableMesh.P var0, CableMesh.P var1) {
      return var0.x() * var1.x() + var0.y() * var1.y() + var0.z() * var1.z();
   }

   static CableMesh.P mix(CableMesh.P var0, CableMesh.P var1, double var2) {
      return var0.add(var1.sub(var0).mul(var2));
   }

   static double distance(CableMesh.P var0, CableMesh.P var1, CableMesh.P var2) {
      CableMesh.P var3 = var2.sub(var1);
      return var0.sub(var1.add(var3.mul(Bounds.clamp(dot(var0.sub(var1), var3) / Math.max(1.0E-15, dot(var3, var3)), 0.0, 1.0)))).len();
   }

   static void remember(CableRoute.Key var0, List<CableMesh.P> var1) {
      for (int var2 = 1; var2 < var1.size(); var2++) {
         CableMesh.P var3 = (CableMesh.P)var1.get(var2 - 1);
         CableMesh.P var4 = (CableMesh.P)var1.get(var2);
         CableRoute.Strand var5 = new CableRoute.Strand(var0, var3, var4);
         CableRoute.Cell var6 = CableRoute.Cell.near(
            new CableMesh.P(Math.min(var3.x(), var4.x()) - 0.11, Math.min(var3.y(), var4.y()) - 0.11, Math.min(var3.z(), var4.z()) - 0.11)
         );
         CableRoute.Cell var7 = CableRoute.Cell.near(
            new CableMesh.P(Math.max(var3.x(), var4.x()) + 0.11, Math.max(var3.y(), var4.y()) + 0.11, Math.max(var3.z(), var4.z()) + 0.11)
         );

         for (int var8 = var6.x; var8 <= var7.x; var8++) {
            for (int var9 = var6.y; var9 <= var7.y; var9++) {
               for (int var10 = var6.z; var10 <= var7.z; var10++) {
                  occupied.computeIfAbsent(new CableRoute.Cell(var8, var9, var10), var0x -> new ArrayList<>()).add(var5);
               }
            }
         }
      }
   }

   static CableRoute.Cached get(CableMesh.P var0, CableMesh.P var1, CableMesh.P var2, CableMesh.P var3, double var4, boolean var6) {
      ClientLevel var7 = Minecraft.getInstance().level;
      long var8 = var7 == null ? 0L : var7.getGameTime();
      if (var7 != current.get() || var8 < stamp || paths.size() > 4096 || var8 != stamp && paths.values().stream().anyMatch(var2x -> var8 - var2x.seen > 30L)) {
         paths.clear();
         occupied.clear();
         current = new WeakReference<>(var7);
      }

      stamp = var8;
      CableRoute.Key var10 = new CableRoute.Key(var0, var1, var2, var3, var4, var6);
      CableRoute.Cached var11 = paths.get(var10);
      if (var11 != null) {
         var11.seen = var8;
         if (var8 < var11.check) {
            return var11;
         }

         var11.check = var8 + 30L;
         if (var11.unchanged(var7)) {
            return var11;
         }

         paths.clear();
         occupied.clear();
      }

      var11 = new CableRoute.Cached();
      var11.seen = var8;
      var11.check = var8 + 4L + paths.size() * 7 % 27;
      double var12 = var0.sub(var2).len();
      if (Double.isFinite(var12) && !(var12 > 2010.0)) {
         List var14 = var11.path;
         int var15 = Math.max(1, (int)Math.ceil(var12 / 10.0));
         CableMesh.P var16 = var0;

         for (int var17 = 1; var17 <= var15; var17++) {
            CableMesh.P var18 = mix(var0, var2, (double)var17 / var15);
            if (var17 < var15) {
               var18 = var18.add(Y.mul(-Math.min(2.0, var12 * 0.05) * Math.sin(Math.PI * var17 / var15)));
            }

            AABB var19 = new AABB(
               Math.min(var16.x(), var18.x()) - 2.5,
               Math.min(var16.y(), var18.y()) - 3.0,
               Math.min(var16.z(), var18.z()) - 2.5,
               Math.max(var16.x(), var18.x()) + 2.5,
               Math.max(var16.y(), var18.y()) + 2.5,
               Math.max(var16.z(), var18.z()) + 2.5
            );
            CableRoute var20 = new CableRoute(var7 == null ? List.of() : boxes(var7,var19), var4);
            if (var7 != null) {
               var11.regions.add(new CableRoute.Region(var19, shape(var20.boxes)));
            }

            if (var17 < var15 && var20.blocked(var18, var18)) {
               var18 = var20.free(var18);
            }

            List var21 = var6 && var15 == 1
               ? var20.deskLead(var16, var1, var18, var3)
               : var20.solve(var16, var17 == 1 ? var1 : var18.sub(var16).norm(), var18, var17 == var15 ? var3 : var16.sub(var18).norm(), var15 == 1);
            if (var21.isEmpty()) {
               var14.clear();
               break;
            }

            if (!var14.isEmpty()) {
               var14.remove(var14.size() - 1);
            }

            var14.addAll(var21);
            var16 = var18;
         }

         paths.put(var10, var11);
         if (var14.size() < 2000) {
            remember(var10, var14);
         }

         return var11;
      } else {
         return var11;
      }
   }

   CableRoute(List<AABB> var1, double var2) {
      this.boxes = var1;
      this.r = var2 + 0.002;
   }

   boolean blocked(CableMesh.P var1, CableMesh.P var2) {
      double var3 = var1.x();
      double var5 = var1.y();
      double var7 = var1.z();
      double var9 = var2.x() - var3;
      double var11 = var2.y() - var5;
      double var13 = var2.z() - var7;

      for (AABB var16 : this.boxes) {
         double var17 = var16.minX - this.r;
         double var19 = var16.maxX + this.r;
         if (!(Math.max(var3, var2.x()) <= var17) && !(Math.min(var3, var2.x()) >= var19)) {
            double var21 = 0.0;
            double var23 = 1.0;
            if (var9 != 0.0) {
               var21 = Math.max(var21, ((var9 > 0.0 ? var17 : var19) - var3) / var9);
               var23 = Math.min(var23, ((var9 > 0.0 ? var19 : var17) - var3) / var9);
            }

            var17 = var16.minY - this.r;
            var19 = var16.maxY + this.r;
            if (!(Math.max(var5, var2.y()) <= var17) && !(Math.min(var5, var2.y()) >= var19)) {
               if (var11 != 0.0) {
                  var21 = Math.max(var21, ((var11 > 0.0 ? var17 : var19) - var5) / var11);
                  var23 = Math.min(var23, ((var11 > 0.0 ? var19 : var17) - var5) / var11);
               }

               if (!(var21 >= var23)) {
                  var17 = var16.minZ - this.r;
                  var19 = var16.maxZ + this.r;
                  if (!(Math.max(var7, var2.z()) <= var17) && !(Math.min(var7, var2.z()) >= var19)) {
                     if (var13 != 0.0) {
                        var21 = Math.max(var21, ((var13 > 0.0 ? var17 : var19) - var7) / var13);
                        var23 = Math.min(var23, ((var13 > 0.0 ? var19 : var17) - var7) / var13);
                     }

                     if (var21 < var23) {
                        return true;
                     }
                  }
               }
            }
         }
      }

      return false;
   }

   CableMesh.P free(CableMesh.P var1) {
      for (int var2 = 1; var2 <= 12; var2++) {
         for (CableMesh.P var6 : dirs) {
            CableMesh.P var7 = var1.add(var6.mul(var2 * 0.25));
            if (!this.blocked(var7, var7)) {
               return var7;
            }
         }
      }

      return var1;
   }

   List<CableMesh.P> around(CableMesh.P var1, CableMesh.P var2) {
      PriorityQueue var3 = new PriorityQueue<>(Comparator.comparingDouble(CableRoute.Step::priority));
      HashMap<Cell,Double> var4 = new HashMap<>();
      CableRoute.Cell var5 = CableRoute.Cell.near(var1);

      for (int var6 = -1; var6 <= 1; var6++) {
         for (int var7 = -1; var7 <= 1; var7++) {
            for (int var8 = -1; var8 <= 1; var8++) {
               CableRoute.Cell var9 = new CableRoute.Cell(var5.x + var6, var5.y + var7, var5.z + var8);
               CableMesh.P var10 = var9.point();
               if (!this.blocked(var1, var10)) {
                  double var11 = var10.sub(var1).len();
                  var4.put(var9, var11);
                  var3.add(new CableRoute.Step(var9, var11, var11 + var10.sub(var2).len(), null));
               }
            }
         }
      }

      for (int var18 = 0; var18 < 2400 && !var3.isEmpty(); var18++) {
         CableRoute.Step var19 = (CableRoute.Step)var3.remove();
         CableRoute.Cell var20 = var19.cell;
         if (!(var19.g > (Double)var4.get(var20))) {
            CableMesh.P var21 = var20.point();
            if (!this.blocked(var21, var2)) {
               LinkedList var23 = new LinkedList();
               var23.add(var2);

               while (var19 != null) {
                  var23.addFirst(var19.cell.point());
                  var19 = var19.parent;
               }

               var23.addFirst(var1);
               ArrayList var25 = new ArrayList();
               var25.add(var1);

               for (int var26 = 1; var26 < var23.size(); var26++) {
                  while (var26 + 1 < var23.size() && !this.blocked((CableMesh.P)var25.get(var25.size()-1), (CableMesh.P)var23.get(var26 + 1))) {
                     var26++;
                  }

                  var25.add((CableMesh.P)var23.get(var26));
               }

               return var25;
            }

            for (CableMesh.P var13 : dirs) {
               CableMesh.P var14 = var21.add(var13.mul(0.25));
               CableRoute.Cell var15 = CableRoute.Cell.near(var14);
               double var16 = var19.g + 0.25;
               if (!(var16 >= var4.getOrDefault(var15, Double.MAX_VALUE)) && !this.blocked(var21, var14)) {
                  var4.put(var15, var16);
                  var3.add(
                     new CableRoute.Step(
                        var15, var16, var16 + var14.sub(var2).len() * 1.12 + 0.12 * Math.max(0.0, var14.y() - Math.min(var1.y(), var2.y())), var19
                     )
                  );
               }
            }
         }
      }

      return List.of();
   }

   double floor(CableMesh.P var1, double var2) {
      double var4 = -Double.MAX_VALUE;

      for (AABB var7 : this.boxes) {
         if (var7.maxY <= var2
            && var7.maxY > var4
            && var1.x() > var7.minX - this.r
            && var1.x() < var7.maxX + this.r
            && var1.z() > var7.minZ - this.r
            && var1.z() < var7.maxZ + this.r) {
            var4 = var7.maxY;
         }
      }

      return var4 + this.r + 1.0E-4;
   }

   CableMesh.P cross(CableMesh.P var1) {
      var var2 = occupied.get(CableRoute.Cell.near(var1));
      if (var2 == null) {
         return var1;
      } else {
         double var3 = 0.0;

         for (CableRoute.Strand var6 : var2) {
            double var7 = this.r + var6.key.r + 0.005;
            double var9 = distance(var1, var6.a, var6.b);
            if (var9 < 0.1 && Math.abs(var6.b.y() - var6.a.y()) < 0.8 * var6.b.sub(var6.a).len()) {
               double var11 = Math.min(1.0, var9 / 0.1);
               var3 = Math.max(var3, var7 * (1.0 - var11 * var11) * (1.0 - var11 * var11));
            }
         }

         return var1.add(Y.mul(var3));
      }
   }

   ArrayList<CableMesh.P> tighten(ArrayList<CableMesh.P> var1) {
      ArrayList var2 = new ArrayList();
      var2.add((CableMesh.P)var1.get(0));
      int var3 = 1;

      while (var3 < var1.size() - 1) {
         CableMesh.P var4 = (CableMesh.P)var1.get(var3);
         var2.add(var4);
         int var5 = var3 + 1;
         double var6 = 0.0;

         for (int var8 = var3 + 1; var8 < var1.size() - 1; var8++) {
            var6 += ((CableMesh.P)var1.get(var8)).sub((CableMesh.P)var1.get(var8 - 1)).len();
            if (var6 > 3.0 && var8 > var3 + 2) {
               break;
            }

            double var9 = var4.sub((CableMesh.P)var1.get(var8)).len();
            if (var6 > 1.015 * var9 + 0.001 && !this.blocked(var4, (CableMesh.P)var1.get(var8))) {
               var5 = var8;
            }
         }

         var3 = var5;
      }

      var2.add((CableMesh.P)var1.get(var1.size()-1));

      for (int var14 = 0; var14 < 4; var14++) {
         for (int var16 = 2; var16 < var2.size() - 2; var16++) {
            CableMesh.P var19 = (CableMesh.P)var2.get(var16 - 1);
            CableMesh.P var22 = (CableMesh.P)var2.get(var16);
            CableMesh.P var7 = (CableMesh.P)var2.get(var16 + 1);
            double var27 = var19.sub(var22).len() / Math.max(1.0E-8, var19.sub(var22).len() + var7.sub(var22).len());

            for (double var10 = 0.8; var10 > 0.015; var10 *= 0.5) {
               CableMesh.P var12 = mix(var22, mix(var19, var7, var27), var10);
               if (!this.blocked(var19, var12) && !this.blocked(var12, var7)) {
                  var2.set(var16, var12);
                  break;
               }
            }
         }
      }

      ArrayList var15 = new ArrayList();
      var15.add((CableMesh.P)var2.get(0));

      for (int var17 = 1; var17 < var2.size(); var17++) {
         CableMesh.P var20 = (CableMesh.P)var2.get(var17 - 1);
         CableMesh.P var23 = (CableMesh.P)var2.get(var17);
         int var25 = Math.max(1, (int)Math.ceil(var23.sub(var20).len() / 0.045));

         for (int var28 = 1; var28 < var25; var28++) {
            var15.add(mix(var20, var23, (double)var28 / var25));
         }

         var15.add(var23);
      }

      for (int var18 = 0; var18 < 18; var18++) {
         for (int var21 = 2; var21 < var15.size() - 2; var21++) {
            int var24 = var18 % 2 == 0 ? var21 : var15.size() - 1 - var21;
            CableMesh.P var26 = (CableMesh.P)var15.get(var24 - 1);
            CableMesh.P var29 = (CableMesh.P)var15.get(var24 + 1);
            CableMesh.P var30 = (CableMesh.P)var15.get(var24);
            CableMesh.P var31 = mix(var26, var29, 0.5);
            if (!(var30.sub(var31).len() < 2.0E-4)) {
               for (double var11 = 0.85; var11 > 0.05; var11 *= 0.5) {
                  CableMesh.P var13 = mix(var30, var31, var11);
                  if (!this.blocked(var26, var13) && !this.blocked(var13, var29)) {
                     var15.set(var24, var13);
                     break;
                  }
               }
            }
         }
      }

      return var15;
   }

   List<CableMesh.P> deskLead(CableMesh.P var1, CableMesh.P var2, CableMesh.P var3, CableMesh.P var4) {
      CableMesh.P var5 = Y.cross(var2);
      CableMesh.P var6 = new CableMesh.P(var1.x() - Math.floor(var1.x()) - 0.5, 0.0, var1.z() - Math.floor(var1.z()) - 0.5);
      double var7 = dot(var6, var5);
      boolean var9 = dot(var6, var2) < 0.0;
      boolean var10 = var9 && Math.abs(var7) > 0.34;
      double var11 = Math.copySign(1.0, var9 ? var7 : dot(var3.sub(var1), var5));
      double[][] var13 = var9 ? (var10 ? MOUSE : KEYS) : OPEN;
      CableMesh.P var14 = var1.add(var5.mul(var11 * 0.40375 - var7)).sub(var2.mul(0.14));
      boolean var15 = var13 == KEYS && this.blocked(var14, var14);
      double var16 = Math.max(var1.y() - 0.035, this.floor(var1, var1.y()));

      for (int var18 = 0; var18 < (var13 == KEYS ? 2 : 1); var15 = !var15) {
         for (double var22 : new double[]{1.0, 0.82, 0.63, 0.48}) {
            ArrayList var24 = new ArrayList();
            var24.add(var1);

            for (double[] var28 : var13) {
               double var29 = var28[0];
               if (var9) {
                  double var31 = var10 ? 0.122 : 0.266;
                  if (var29 > var31) {
                     var29 = var31 + (var29 - var31) * var22;
                  } else if (var10 && var29 < 0.0) {
                     var29 *= var22;
                  }
               } else {
                  var29 *= var22;
               }

               double var38 = var28[1] * (var9 ? 1.0 : var22);
               if (var15 && var29 > 0.0) {
                  var29 = -var29 - (var29 > 0.05 ? 2.0 * Math.abs(var7) : 0.0);
               }

               CableMesh.P var33 = var1.add(var5.mul(var29 * var11)).add(var2.mul(var38));
               double var34 = var1.y() + (var16 - var1.y()) * Math.min(1.0, Math.hypot(var29, var38) / 0.15);
               var33 = new CableMesh.P(var33.x(), Math.max(var34, this.floor(var33, var1.y())), var33.z());
               if (this.blocked((CableMesh.P)var24.get(var24.size()-1), var33)) {
                  break;
               }

               var24.add(var33);
            }

            if (var24.size() == var13.length + 1) {
               CableMesh.P var36 = (CableMesh.P)var24.get(var24.size()-1);
               ArrayList var37 = this.span(var36, var2, var3, var4, true);
               if (!var37.isEmpty()) {
                  var24.addAll(var37.subList(1, var37.size()));
                  return this.finish(var24);
               }
            }
         }

         var18++;
      }

      return this.solve(var1, var2, var3, var4, true);
   }

   List<CableMesh.P> solve(CableMesh.P var1, CableMesh.P var2, CableMesh.P var3, CableMesh.P var4, boolean var5) {
      return this.finish(this.span(var1, var2, var3, var4, var5));
   }

   ArrayList<CableMesh.P> span(CableMesh.P var1, CableMesh.P var2, CableMesh.P var3, CableMesh.P var4, boolean var5) {
      double var6 = var1.sub(var3).len();
      if (!this.blocked(var1, var1) && !this.blocked(var3, var3)) {
         int var8 = Math.max(20, (int)Math.ceil(var6 / 0.053));
         double var9 = Math.min(0.5, 0.13 + var6 * 0.12);
         double var11 = Math.hypot(var1.x() - var3.x(), var1.z() - var3.z());
         double var13 = var5 ? Math.min(2.2, Math.min(var6 * 0.48, 0.1 + var11 * 0.32)) : 0.1;
         double var15 = Math.min(var1.y(), var3.y());
         ArrayList var17 = new ArrayList();
         var17.add(var1);
         CableMesh.P var18 = var1.add(var2.mul(var9));
         CableMesh.P var19 = var3.add(var4.mul(var9));

         for (int var20 = 1; var20 < var8; var20++) {
            double var21 = (double)var20 / var8;
            double var23 = 1.0 - var21;
            CableMesh.P var25 = var1.mul(var23 * var23 * var23)
               .add(var18.mul(3.0 * var23 * var23 * var21))
               .add(var19.mul(3.0 * var23 * var21 * var21))
               .add(var3.mul(var21 * var21 * var21));
            double var26 = this.floor(var25, var15);
            double var28 = Math.max(var26, var25.y() - 16.0 * var13 * var21 * var21 * var23 * var23);
            if (!var5 && var26 > var15 - 2.5) {
               var28 = var26;
            }

            var25 = new CableMesh.P(var25.x(), var28, var25.z());
            if (!this.blocked(var25, var25)) {
               var17.add(var25);
            }
         }

         var17.add(var3);
         ArrayList var30 = new ArrayList();
         var30.add(var1);

         for (int var31 = 1; var31 < var17.size(); var31++) {
            CableMesh.P var22 = (CableMesh.P)var30.get(var30.size()-1);
            CableMesh.P var35 = (CableMesh.P)var17.get(var31);
            if (this.blocked(var22, var35)) {
               List var24 = this.around(var22, var35);
               if (var24.isEmpty()) {
                  return new ArrayList<>();
               }

               var30.addAll(var24.subList(1, var24.size()));
            } else {
               var30.add(var35);
            }
         }

         boolean var32 = var17.size() != var8 + 1 || var30.size() != var17.size();

         for (int var33 = 1; !var32 && var33 < var30.size(); var33++) {
            var32 = ((CableMesh.P)var30.get(var33)).sub((CableMesh.P)var30.get(var33 - 1)).len() > 0.16;
         }

         if (var32) {
            double var34 = Math.min(0.065, var6 * 0.09);
            CableMesh.P var36 = var1.add(var2.mul(var34));
            CableMesh.P var38 = var3.add(var4.mul(var34));
            if (!this.blocked(var1, var36) && !this.blocked(var36, (CableMesh.P)var30.get(1))) {
               var30.add(1, var36);
            }

            if (!this.blocked(var3, var38) && !this.blocked(var38, (CableMesh.P)var30.get(var30.size() - 2))) {
               var30.add(var30.size() - 1, var38);
            }

            var30 = this.tighten(var30);
         }

         return var30;
      } else {
         return new ArrayList<>();
      }
   }

   List<CableMesh.P> finish(ArrayList<CableMesh.P> var1) {
      if (var1.size() < 2) {
         return var1;
      } else {
         CableMesh.P var2 = (CableMesh.P)var1.get(0);
         CableMesh.P var3 = (CableMesh.P)var1.get(var1.size()-1);

         for (int var4 = 0; var4 < 2; var4++) {
            ArrayList var5 = new ArrayList();
            var5.add(var2);

            for (int var6 = 1; var6 < var1.size() - 1; var6++) {
               CableMesh.P var7 = (CableMesh.P)var1.get(var6);
               CableMesh.P var8 = (CableMesh.P)var1.get(var6 + 1);
               CableMesh.P var9 = mix(var7, (CableMesh.P)var5.get(var5.size()-1), 0.32);
               CableMesh.P var10 = mix(var7, var8, 0.32);
               if (var7.sub(var9).len() + var7.sub(var10).len() > 0.008 && !this.blocked(var9, var10)) {
                  var5.add(var9);
                  var5.add(var10);
               } else {
                  var5.add(var7);
               }
            }

            var5.add(var3);
            var1 = var5;
         }

         ArrayList var12 = new ArrayList();
         var12.add(var2);

         for (int var13 = 1; var13 < var1.size(); var13++) {
            CableMesh.P var15 = (CableMesh.P)var1.get(var13 - 1);
            CableMesh.P var17 = (CableMesh.P)var1.get(var13);
            int var19 = Math.max(1, (int)Math.ceil(var17.sub(var15).len() / 0.032));

            for (int var21 = 1; var21 <= var19; var21++) {
               CableMesh.P var23 = mix(var15, var17, (double)var21 / var19);
               CableMesh.P var11 = var13 == var1.size() - 1 && var21 == var19 ? var3 : this.cross(var23);
               if (!var11.equals(var23) && (this.blocked((CableMesh.P)var12.get(var12.size()-1), var11) || this.blocked(var11, var17))) {
                  var11 = var23;
               }

               if (((CableMesh.P)var12.get(var12.size()-1)).sub(var11).len() > 1.0E-7) {
                  var12.add(var11);
               }
            }
         }

         if (var12.size() < 4) {
            return var12;
         } else {
            ArrayList var14 = new ArrayList();
            var14.add((CableMesh.P)var12.get(0));

            for (int var16 = 1; var16 < var12.size() - 1; var16++) {
               CableMesh.P var18 = (CableMesh.P)var14.get(var14.size()-1);
               CableMesh.P var20 = (CableMesh.P)var12.get(var16);
               CableMesh.P var22 = (CableMesh.P)var12.get(var16 + 1);
               if (var22.sub(var18).len() > 0.16 || distance(var20, var18, var22) > 3.5E-4 || this.blocked(var18, var22)) {
                  var14.add(var20);
               }
            }

            var14.add((CableMesh.P)var12.get(var12.size()-1));
            return var14;
         }
      }
   }

   static final class Cached {
      final List<CableMesh.P> path = new ArrayList<>();
      final List<CableRoute.Region> regions = new ArrayList<>();
      long seen;
      long check;
      CableMesh.P origin;
      CableMesh.P[][] rings;

      boolean unchanged(Level var1) {
         for (CableRoute.Region var3 : this.regions) {
            if (var3.shape != CableRoute.shape(boxes(var1,var3.area))) {
               return false;
            }
         }

         return true;
      }
   }

   record Cell(int x, int y, int z) {
      CableMesh.P point() {
         return new CableMesh.P(this.x * 0.25, this.y * 0.25, this.z * 0.25);
      }

      static CableRoute.Cell near(CableMesh.P var0) {
         return new CableRoute.Cell((int)Math.round(4.0 * var0.x()), (int)Math.round(4.0 * var0.y()), (int)Math.round(4.0 * var0.z()));
      }
   }

   record Key(CableMesh.P a, CableMesh.P na, CableMesh.P b, CableMesh.P nb, double r, boolean input) {
   }

   record Region(AABB area, long shape) {
   }

   record Step(CableRoute.Cell cell, double g, double priority, CableRoute.Step parent) {
   }

   record Strand(CableRoute.Key key, CableMesh.P a, CableMesh.P b) {
   }
}
