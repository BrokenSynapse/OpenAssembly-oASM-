package dev.powertransport.wire;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

final class WireShape {
   final Direction mount;
   final int strand;
   final AABB bounds;
   final int hidden;

   private WireShape(Direction mount, int strand, AABB bounds, int hidden) {
      this.mount = mount;
      this.strand = strand;
      this.bounds = bounds;
      this.hidden = hidden;
   }

   static List<WireShape> of(WireTile tile) {
      List<WireShape> parts = new ArrayList<>();

      for (Direction mount : Direction.values()) {
         int strands = visible(tile, mount);
         if (strands != 0) {
            int bare = tile.bareChannels(mount);

            for (int channel = 0; channel < 17; channel++) {
               if ((strands & 1 << channel) != 0) {
                  int strand = (bare & 1 << channel) != 0 ? 0 : channel;
                  double center = center(strands, channel);
                  double width = width(strands, strand);
                  add(parts, mount, strand, center - width, center - width, center + width, center + width, 0);

                  for (Direction along : Direction.values()) {
                     WireTile.Contact next = tile.connected(mount, channel, along);
                     boolean planarPort = next == null && tile.planePort(mount, along) != null;
                     boolean port = planarPort || next == null && tile.cornerPort(mount, along) != null;
                     if (next != null || port) {
                        boolean inside = !port && next.tile == tile && next.mount != mount;
                        boolean outside = port ? !planarPort : next.tile != tile && next.mount != mount;
                        int nextStrands = port ? strands : visible(next.tile, next.mount);
                        int nextStrand = port ? strand : next.strand(channel);
                        double nextCenter = center(nextStrands, channel);
                        double seam = port ? 0.5 + (center - 0.5) * 0.15 : (center + nextCenter) / 2.0;
                        double seamWidth = port ? Math.min(width, 0.04 / Integer.bitCount(strands)) : Math.min(width, width(nextStrands, nextStrand));
                        boolean positive = along.getAxisDirection() == AxisDirection.POSITIVE;
                        double sign = positive ? 1.0 : -1.0;
                        double start = center + sign * width;
                        double end = positive ? 1.0 : 0.0;
                        if (planarPort) {
                           end += sign * 0.25;
                        }

                        Direction oppositeMount = port ? along : (outside ? next.mount.getOpposite() : next.mount);
                        boolean ownsCorner = port || mount.getAxis().ordinal() < oppositeMount.getAxis().ordinal();
                        if (inside && !ownsCorner) {
                           end -= sign * height(nextStrand);
                        }

                        double step = (start + end) / 2.0;
                        if (!((end - start) * sign <= 0.0)) {
                           arm(parts, mount, along, strand, start, step, center - width, center + width);
                           if (Math.abs(center - seam) > 1.0E-4 || width != seamWidth) {
                              double jog = step + sign * Math.min(0.035, Math.abs(end - step) / 2.0);
                              arm(
                                 parts, mount, along, strand, step, jog, Math.min(center - width, seam - seamWidth), Math.max(center + width, seam + seamWidth)
                              );
                              step = jog;
                           }

                           arm(parts, mount, along, strand, step, end, seam - seamWidth, seam + seamWidth);
                           if (outside && ownsCorner) {
                              arm(parts, mount, along, strand, end, end + sign * height(nextStrand), seam - seamWidth, seam + seamWidth, false);
                           }

                           if (port && !planarPort) {
                              List<WireShape> lead = new ArrayList<>();
                              double edge = mount.getAxisDirection() == AxisDirection.POSITIVE ? 0.0 : 1.0;
                              arm(
                                 lead,
                                 along.getOpposite(),
                                 mount,
                                 strand,
                                 edge,
                                 edge + mount.getAxisDirection().getStep() * 0.25,
                                 seam - seamWidth,
                                 seam + seamWidth
                              );

                              for (WireShape piece : lead) {
                                 parts.add(
                                    new WireShape(
                                       mount,
                                       strand,
                                       piece.bounds.move(BlockPos.ZERO.relative(mount).relative(along)),
                                       piece.hidden
                                    )
                                 );
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return parts;
   }

   private static int visible(WireTile tile, Direction mount) {
      int insulated = tile.mask(mount) & -2;
      int bare = tile.bareChannels(mount);
      if (Integer.bitCount(bare) <= 1) {
         return insulated | bare;
      } else {
         int connected = 0;

         for (int channel = 1; channel < 17; channel++) {
            int bit = 1 << channel;
            if ((bare & bit) != 0) {
               for (Direction along : Direction.values()) {
                  if (tile.connected(mount, channel, along) != null) {
                     connected |= bit;
                     break;
                  }
               }
            }
         }

         return insulated | (connected == 0 ? Integer.lowestOneBit(bare) : connected);
      }
   }

   private static double center(int strands, int strand) {
      int rank = Integer.bitCount(strands & (1 << strand) - 1);
      return (rank + 1.0) / (Integer.bitCount(strands) + 1.0);
   }

   private static double width(int strands, int strand) {
      double width = Math.min(0.09375, 0.36 / (Integer.bitCount(strands) + 1));
      return strand == 0 ? width * 0.62 : width;
   }

   private static double height(int strand) {
      return strand == 0 ? 0.07 : 0.125;
   }

   private static void arm(List<WireShape> parts, Direction mount, Direction along, int strand, double from, double to, double crossLow, double crossHigh) {
      arm(parts, mount, along, strand, from, to, crossLow, crossHigh, true);
   }

   private static void arm(
      List<WireShape> parts, Direction mount, Direction along, int strand, double from, double to, double crossLow, double crossHigh, boolean onSupport
   ) {
      double low = Math.min(from, to);
      double high = Math.max(from, to);
      int hidden = 1 << along.get3DDataValue() | 1 << along.getOpposite().get3DDataValue();
      Axis u = mount.getAxis() == Axis.X ? Axis.Z : Axis.X;
      if (along.getAxis() == u) {
         add(parts, mount, strand, low, crossLow, high, crossHigh, hidden, onSupport);
      } else {
         add(parts, mount, strand, crossLow, low, crossHigh, high, hidden, onSupport);
      }
   }

   private static void add(List<WireShape> parts, Direction mount, int strand, double u0, double v0, double u1, double v1, int hidden) {
      add(parts, mount, strand, u0, v0, u1, v1, hidden, true);
   }

   private static void add(List<WireShape> parts, Direction mount, int strand, double u0, double v0, double u1, double v1, int hidden, boolean onSupport) {
      boolean positive = mount.getAxisDirection() == AxisDirection.POSITIVE;
      double low = positive ? 1.0 - height(strand) : 0.0;
      double high = positive ? 1.0 : height(strand);
      AABB box;
      switch (mount.getAxis()) {
         case X:
            box = new AABB(low, v0, u0, high, v1, u1);
            break;
         case Y:
            box = new AABB(u0, low, v0, u1, high, v1);
            break;
         default:
            box = new AABB(u0, v0, low, u1, v1, high);
      }

      parts.add(new WireShape(mount, strand, box, onSupport ? hidden | 1 << mount.get3DDataValue() : hidden));
   }
}
