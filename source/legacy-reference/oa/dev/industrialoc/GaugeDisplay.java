package dev.industrialoc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

final class GaugeDisplay extends FacingHardwareBlock {
   private static final PropertyEnum<GaugeDisplay.Sockets> SOCKETS = PropertyEnum.func_177709_a("sockets", GaugeDisplay.Sockets.class);
   final boolean bar;

   GaugeDisplay(boolean bar) {
      this.bar = bar;
      this.func_180632_j(this.func_176223_P().func_177226_a(SOCKETS, GaugeDisplay.Sockets.PAIR));
      String name = bar ? "bar_gauge" : "analog_gauge";
      this.setRegistryName("industrialoc", name);
      this.func_149663_c("industrialoc." + name);
      this.func_149711_c(2.0F);
      this.func_149647_a(CreativeTabs.field_78028_d);
   }

   public TileEntity func_149915_a(World world, int meta) {
      return new GaugeDisplay.Port(this.bar);
   }

   @Override
   protected BlockStateContainer func_180661_e() {
      return new BlockStateContainer(this, new IProperty[]{FACING, SOCKETS});
   }

   public IBlockState func_176221_a(IBlockState state, IBlockAccess world, BlockPos pos) {
      if (!(world.func_175625_s(pos) instanceof GaugeDisplay.Port gauge)) {
         return state;
      } else {
         GaugeDisplay.Sockets sockets = gauge.func_145831_w() != null && gauge.func_145831_w().field_72995_K ? gauge.renderSockets : gauge.sockets();
         return state.func_177226_a(SOCKETS, sockets);
      }
   }

   static GaugeDisplay.Sockets sockets(IBlockState state) {
      return (GaugeDisplay.Sockets)state.func_177229_b(SOCKETS);
   }

   public EnumBlockRenderType func_149645_b(IBlockState state) {
      return EnumBlockRenderType.MODEL;
   }

   public void func_180663_b(World world, BlockPos pos, IBlockState state) {
      FireWire.broken(world, pos);
      super.func_180663_b(world, pos, state);
   }

   private GaugeDisplay.Group group(World world, BlockPos pos, IBlockState state) {
      EnumFacing right = PanelIO.right((EnumFacing)state.func_177229_b(FACING));
      GaugeDisplay.Group single = new GaugeDisplay.Group(pos, right, 1, 1);
      int limit = this.bar ? 32 : 9;
      ArrayDeque<BlockPos> pending = new ArrayDeque<>();
      HashSet<BlockPos> members = new HashSet<>();
      pending.add(pos);
      members.add(pos);
      int minX = 0;
      int maxX = 0;
      int minY = 0;
      int maxY = 0;
      EnumFacing[] directions = new EnumFacing[]{right, right.func_176734_d(), EnumFacing.UP, EnumFacing.DOWN};

      while (!pending.isEmpty()) {
         BlockPos here = pending.remove();
         int across = (here.func_177958_n() - pos.func_177958_n()) * right.func_82601_c() + (here.func_177952_p() - pos.func_177952_p()) * right.func_82599_e();
         int up = here.func_177956_o() - pos.func_177956_o();
         minX = Math.min(minX, across);
         maxX = Math.max(maxX, across);
         minY = Math.min(minY, up);
         maxY = Math.max(maxY, up);

         for (EnumFacing direction : directions) {
            BlockPos next = here.func_177972_a(direction);
            if (!members.contains(next) && world.func_175667_e(next) && world.func_180495_p(next) == state) {
               if (members.size() >= limit) {
                  return single;
               }

               members.add(next);
               pending.add(next);
            }
         }
      }

      int width = maxX - minX + 1;
      int height = maxY - minY + 1;
      return width * height == members.size() && (this.bar ? width == 1 || height == 1 : width == height)
         ? new GaugeDisplay.Group(pos.func_177967_a(right, minX).func_177981_b(minY), right, width, height)
         : single;
   }

   record Group(BlockPos anchor, EnumFacing right, int width, int height) {
      boolean single() {
         return this.width == 1 && this.height == 1;
      }
   }

   public static final class Port extends ControlPeripheral implements ITickable {
      private static final List<String> DIAL_METHODS = List.of(
         "setRange",
         "setValue",
         "setReading",
         "setLabel",
         "setColor",
         "getReading",
         "getLayout",
         "setSweep",
         "setAngles",
         "setNeedleColor",
         "setTextColor",
         "setTickColor",
         "getStyle",
         "clear"
      );
      private static final List<String> BAR_METHODS = List.of(
         "setRange",
         "setValue",
         "setReading",
         "setLabel",
         "setColor",
         "getReading",
         "getLayout",
         "setOrientation",
         "setBarColor",
         "setTextColor",
         "setTickColor",
         "getStyle",
         "clear"
      );
      boolean bar;
      boolean vertical;
      boolean configured;
      boolean startRight;
      double min;
      double max = 100.0;
      double value;
      String label = "";
      String unit = "";
      int color = 6610361;
      int textColor = 15988471;
      int tickColor = 12897488;
      double startDegrees = 90.0;
      double finishDegrees = 270.0;
      private double pointer;
      private long pointerTime;
      private double labelMin = Double.NaN;
      private double labelMax = Double.NaN;
      private double labelValue = Double.NaN;
      private final String[] scaleLabels = new String[6];
      private String valueLabel;
      private GaugeDisplay.Group cachedGroup;
      private long groupTick = Long.MIN_VALUE;
      private volatile GaugeDisplay.Sockets renderSockets = GaugeDisplay.Sockets.NONE;

      public Port() {
      }

      Port(boolean bar) {
         this.bar = bar;
      }

      @Override
      public String type() {
         return this.bar ? "bar_gauge" : "analog_gauge";
      }

      @Override
      public Collection<String> methods() {
         return this.bar ? BAR_METHODS : DIAL_METHODS;
      }

      GaugeDisplay.Group group() {
         if (this.field_145850_b == null) {
            return new GaugeDisplay.Group(this.field_174879_c, EnumFacing.EAST, 1, 1);
         } else {
            long tick = this.field_145850_b.func_82737_E();
            if (this.cachedGroup == null || tick != this.groupTick) {
               IBlockState state = this.field_145850_b.func_180495_p(this.field_174879_c);
               this.cachedGroup = state.func_177230_c() instanceof GaugeDisplay block
                  ? block.group(this.field_145850_b, this.field_174879_c, state)
                  : new GaugeDisplay.Group(this.field_174879_c, EnumFacing.EAST, 1, 1);
               this.groupTick = tick;
               if (!this.cachedGroup.single()) {
                  for (int x = 0; x < this.cachedGroup.width(); x++) {
                     for (int y = 0; y < this.cachedGroup.height(); y++) {
                        BlockPos member = this.cachedGroup.anchor().func_177967_a(this.cachedGroup.right(), x).func_177981_b(y);
                        if (!member.equals(this.field_174879_c) && this.field_145850_b.func_175625_s(member) instanceof GaugeDisplay.Port gauge) {
                           gauge.cachedGroup = this.cachedGroup;
                           gauge.groupTick = tick;
                        }
                     }
                  }
               }
            }

            return this.cachedGroup;
         }
      }

      boolean isVertical() {
         GaugeDisplay.Group group = this.group();
         return group.single() ? this.vertical : group.height() > 1;
      }

      GaugeDisplay.Sockets sockets() {
         GaugeDisplay.Group group = this.group();
         BlockPos origin = group.anchor();
         EnumFacing right = group.right();
         int across = (this.field_174879_c.func_177958_n() - origin.func_177958_n()) * right.func_82601_c()
            + (this.field_174879_c.func_177952_p() - origin.func_177952_p()) * right.func_82599_e();
         int row = this.field_174879_c.func_177956_o() - origin.func_177956_o();
         int middleRow = (group.height() - 1) / 2;
         if (row != middleRow) {
            return GaugeDisplay.Sockets.NONE;
         } else {
            boolean high = group.height() % 2 == 0;
            int rightColumn = group.width() / 2;
            if (group.width() % 2 == 1) {
               return across != rightColumn ? GaugeDisplay.Sockets.NONE : (high ? GaugeDisplay.Sockets.PAIR_HIGH : GaugeDisplay.Sockets.PAIR);
            } else if (across == rightColumn) {
               return high ? GaugeDisplay.Sockets.FIRST_HIGH : GaugeDisplay.Sockets.FIRST;
            } else if (across == rightColumn - 1) {
               return high ? GaugeDisplay.Sockets.SECOND_HIGH : GaugeDisplay.Sockets.SECOND;
            } else {
               return GaugeDisplay.Sockets.NONE;
            }
         }
      }

      public void func_73660_a() {
         if (this.field_145850_b.field_72995_K) {
            GaugeDisplay.Sockets sockets = this.sockets();
            if (sockets != this.renderSockets) {
               this.renderSockets = sockets;
               this.field_145850_b.func_175704_b(this.field_174879_c, this.field_174879_c);
            }
         }
      }

      public AxisAlignedBB getRenderBoundingBox() {
         GaugeDisplay.Group group = this.group();
         BlockPos end = group.anchor().func_177967_a(group.right(), group.width() - 1).func_177981_b(group.height() - 1);
         return new AxisAlignedBB(group.anchor()).func_111270_a(new AxisAlignedBB(end)).func_186662_g(0.01);
      }

      double fraction() {
         if (this.value <= this.min) {
            return 0.0;
         } else if (this.value >= this.max) {
            return 1.0;
         } else {
            double span = this.max - this.min;
            return Double.isFinite(span) ? (this.value - this.min) / span : (this.value / 2.0 - this.min / 2.0) / (this.max / 2.0 - this.min / 2.0);
         }
      }

      double pointerFraction() {
         double target = this.fraction();
         long now = System.nanoTime();
         if (this.pointerTime == 0L) {
            this.pointer = target;
         } else {
            double elapsed = Math.max(0.0, (now - this.pointerTime) / 1.0E9);
            this.pointer = this.pointer + (target - this.pointer) * (1.0 - Math.exp(-18.0 * elapsed));
         }

         this.pointerTime = now;
         return this.pointer;
      }

      static String formatNumber(double number) {
         double abs = Math.abs(number);
         return !(abs >= 1000000.0) && (!(abs > 0.0) || !(abs < 0.01))
            ? BigDecimal.valueOf(number).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            : String.format(Locale.ROOT, "%.2e", number);
      }

      String scaleLabel(int index) {
         if (this.labelMin != this.min || this.labelMax != this.max) {
            this.labelMin = this.min;
            this.labelMax = this.max;
            this.scaleLabels[0] = formatNumber(this.min);
            this.scaleLabels[5] = formatNumber(this.max);

            for (int i = 1; i < 5; i++) {
               double f = i / 5.0;
               this.scaleLabels[i] = formatNumber(this.min * (1.0 - f) + this.max * f);
            }
         }

         return this.scaleLabels[index];
      }

      String valueLabel() {
         if (this.labelValue != this.value) {
            this.labelValue = this.value;
            this.valueLabel = formatNumber(this.value);
         }

         return this.valueLabel;
      }

      @Override
      public Object[] call(String method, Object[] args) {
         switch (method) {
            case "setRange":
               this.range(number(args, 0, "minimum"), number(args, 1, "maximum"), this.value);
               break;
            case "setValue":
               double nextValue = number(args, 0, "reading");
               if (nextValue != this.value) {
                  this.value = nextValue;
                  this.changed();
               }
               break;
            case "setReading":
               this.range(number(args, 0, "minimum"), number(args, 1, "maximum"), number(args, 2, "reading"));
               break;
            case "setLabel":
               String title = text(args, 0, 24, "label");
               String suffix = text(args, 1, 8, "unit");
               if (!title.equals(this.label) || !suffix.equals(this.unit)) {
                  this.label = title;
                  this.unit = suffix;
                  this.changed();
               }
               break;
            case "setColor":
            case "setNeedleColor":
            case "setBarColor":
               if (method.equals("setNeedleColor") && this.bar || method.equals("setBarColor") && !this.bar) {
                  throw new IllegalArgumentException("Color method does not match this gauge");
               }

               int rgb = integer(args, 0, 0, 16777215, "RGB color");
               if (this.color != rgb) {
                  this.color = rgb;
                  this.changed();
               }
               break;
            case "setTextColor":
               int textRGB = integer(args, 0, 0, 16777215, "RGB color");
               if (this.textColor != textRGB) {
                  this.textColor = textRGB;
                  this.changed();
               }
               break;
            case "setTickColor":
               int tickRGB = integer(args, 0, 0, 16777215, "RGB color");
               if (this.tickColor != tickRGB) {
                  this.tickColor = tickRGB;
                  this.changed();
               }
               break;
            case "setOrientation":
               if (!this.bar) {
                  throw new IllegalArgumentException("Only bar gauges have an orientation");
               }

               String direction = text(args, 0, 10, "orientation");
               if (!direction.equals("vertical") && !direction.equals("horizontal")) {
                  throw new IllegalArgumentException("Expected vertical or horizontal");
               }

               boolean next = direction.equals("vertical");
               if (this.vertical != next) {
                  this.vertical = next;
                  this.changed();
               }
               break;
            case "setSweep":
               if (this.bar) {
                  throw new IllegalArgumentException("Only analog gauges have a sweep");
               }

               String start = text(args, 0, 5, "zero position");
               if (!start.equals("left") && !start.equals("right")) {
                  throw new IllegalArgumentException("Expected left or right");
               }

               boolean reverse = start.equals("right");
               this.angles(reverse ? 270.0 : 90.0, reverse ? 90.0 : 270.0);
               break;
            case "setAngles":
               if (this.bar) {
                  throw new IllegalArgumentException("Only analog gauges have a sweep");
               }

               this.angles(number(args, 0, "start degrees"), number(args, 1, "finish degrees"));
               break;
            case "getStyle":
               return new Object[]{
                  Map.of(
                     "color",
                     this.color,
                     "textColor",
                     this.textColor,
                     "tickColor",
                     this.tickColor,
                     "startDegrees",
                     this.startDegrees,
                     "finishDegrees",
                     this.finishDegrees
                  )
               };
            case "clear":
               if (this.configured || this.value != 0.0) {
                  this.configured = false;
                  this.value = 0.0;
                  this.pointerTime = 0L;
                  this.changed();
               }
               break;
            case "getLayout":
               GaugeDisplay.Group layout = this.group();
               return new Object[]{Map.of("width", layout.width(), "height", layout.height())};
            case "getReading":
               return new Object[]{
                  Map.of(
                     "min",
                     this.min,
                     "max",
                     this.max,
                     "value",
                     this.value,
                     "fraction",
                     this.fraction(),
                     "label",
                     this.label,
                     "unit",
                     this.unit,
                     "color",
                     this.color,
                     "configured",
                     this.configured,
                     "start",
                     this.startRight ? "right" : (this.startDegrees == 90.0 ? "left" : "custom"),
                     "orientation",
                     this.bar ? (this.isVertical() ? "vertical" : "horizontal") : "dial"
                  )
               };
            default:
               throw new IllegalArgumentException("Unknown gauge method: " + method);
         }

         return new Object[]{true};
      }

      private void angles(double start, double finish) {
         double span = finish - start;
         if (span != 0.0 && !(Math.abs(span) > 360.0)) {
            double normalized = (start % 360.0 + 360.0) % 360.0;
            if (this.startDegrees != normalized || this.finishDegrees != normalized + span) {
               this.startDegrees = normalized;
               this.finishDegrees = normalized + span;
               this.startRight = this.startDegrees == 270.0;
               this.changed();
            }
         } else {
            throw new IllegalArgumentException("Gauge sweep must cover more than 0 and at most 360 degrees");
         }
      }

      private void range(double lower, double upper, double reading) {
         if (lower >= upper) {
            throw new IllegalArgumentException("Minimum must be below maximum");
         } else {
            if (!this.configured || lower != this.min || upper != this.max || reading != this.value) {
               this.min = lower;
               this.max = upper;
               this.value = reading;
               this.configured = true;
               this.changed();
            }
         }
      }

      public NBTTagCompound func_189515_b(NBTTagCompound tag) {
         super.func_189515_b(tag);
         tag.func_74757_a("Bar", this.bar);
         tag.func_74757_a("Vertical", this.vertical);
         tag.func_74757_a("Configured", this.configured);
         tag.func_74757_a("StartRight", this.startRight);
         tag.func_74780_a("StartDegrees", this.startDegrees);
         tag.func_74780_a("FinishDegrees", this.finishDegrees);
         tag.func_74780_a("Minimum", this.min);
         tag.func_74780_a("Maximum", this.max);
         tag.func_74780_a("Reading", this.value);
         tag.func_74778_a("Label", this.label);
         tag.func_74778_a("Unit", this.unit);
         tag.func_74768_a("Color", this.color);
         tag.func_74768_a("TextColor", this.textColor);
         tag.func_74768_a("TickColor", this.tickColor);
         return tag;
      }

      public void func_145839_a(NBTTagCompound tag) {
         super.func_145839_a(tag);
         this.bar = tag.func_74767_n("Bar");
         this.vertical = tag.func_74767_n("Vertical");
         this.configured = tag.func_74764_b("Configured")
            ? tag.func_74767_n("Configured")
            : tag.func_74764_b("Maximum")
               && (
                  tag.func_74769_h("Minimum") != 0.0
                     || tag.func_74769_h("Maximum") != 100.0
                     || tag.func_74769_h("Reading") != 0.0
                     || !tag.func_74779_i("Label").isEmpty()
               );
         this.startRight = tag.func_74767_n("StartRight");
         this.startDegrees = tag.func_74764_b("StartDegrees") ? tag.func_74769_h("StartDegrees") : (this.startRight ? 270.0 : 90.0);
         this.finishDegrees = tag.func_74764_b("FinishDegrees") ? tag.func_74769_h("FinishDegrees") : (this.startRight ? 90.0 : 270.0);
         this.min = tag.func_74769_h("Minimum");
         this.max = tag.func_74764_b("Maximum") ? tag.func_74769_h("Maximum") : 100.0;
         this.value = tag.func_74769_h("Reading");
         this.label = tag.func_74779_i("Label");
         this.unit = tag.func_74779_i("Unit");
         this.color = tag.func_74764_b("Color") ? tag.func_74762_e("Color") : 6610361;
         this.textColor = tag.func_74764_b("TextColor") ? tag.func_74762_e("TextColor") : 15988471;
         this.tickColor = tag.func_74764_b("TickColor") ? tag.func_74762_e("TickColor") : 12897488;
      }
   }

   static enum Sockets implements IStringSerializable {
      NONE("none", false, false, false),
      PAIR("pair", true, true, false),
      FIRST("first", true, false, false),
      SECOND("second", false, true, false),
      PAIR_HIGH("pair_high", true, true, true),
      FIRST_HIGH("first_high", true, false, true),
      SECOND_HIGH("second_high", false, true, true);

      final String name;
      final boolean first;
      final boolean second;
      final boolean high;

      private Sockets(String name, boolean first, boolean second, boolean high) {
         this.name = name;
         this.first = first;
         this.second = second;
         this.high = high;
      }

      public String func_176610_l() {
         return this.name;
      }

      double height() {
         return this.high ? 0.925 : 0.5;
      }

      double offset(boolean firstPort) {
         if (this.first && this.second) {
            return firstPort ? 0.35 : 0.65;
         } else {
            return firstPort ? 0.85 : 0.15;
         }
      }
   }
}
