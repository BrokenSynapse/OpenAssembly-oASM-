package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class GaugeDisplay extends FacingHardwareBlock {
   private static final EnumProperty<GaugeDisplay.Sockets> SOCKETS = EnumProperty.create("sockets", GaugeDisplay.Sockets.class);
   final boolean bar;

   GaugeDisplay(boolean bar) {
      this.bar = bar;
      this.registerDefaultState(this.defaultBlockState().setValue(SOCKETS, GaugeDisplay.Sockets.PAIR));
      String name = bar ? "bar_gauge" : "analog_gauge";
      ForgeContent.name(this, name);



   }


   @Override
   protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(FACING, SOCKETS);
   }

   public BlockState getActualState(BlockState state, BlockGetter world, BlockPos pos) {
      if (!(world.getBlockEntity(pos) instanceof GaugeDisplay.Port gauge)) {
         return state;
      } else {
         GaugeDisplay.Sockets sockets = gauge.getLevel() != null && gauge.getLevel().isClientSide ? gauge.renderSockets : gauge.sockets();
         return state.setValue(SOCKETS, sockets);
      }
   }

   static GaugeDisplay.Sockets sockets(BlockState state) {
      return (GaugeDisplay.Sockets)state.getValue(SOCKETS);
   }

   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   public void breakBlock(Level world, BlockPos pos, BlockState state) {
      FireWire.broken(world, pos);
      super.breakBlock(world, pos, state);
   }

   private GaugeDisplay.Group group(Level world, BlockPos pos, BlockState state) {
      Direction right = PanelIO.right((Direction)state.getValue(FACING));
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
      Direction[] directions = new Direction[]{right, right.getOpposite(), Direction.UP, Direction.DOWN};

      while (!pending.isEmpty()) {
         BlockPos here = pending.remove();
         int across = (here.getX() - pos.getX()) * right.getStepX() + (here.getZ() - pos.getZ()) * right.getStepZ();
         int up = here.getY() - pos.getY();
         minX = Math.min(minX, across);
         maxX = Math.max(maxX, across);
         minY = Math.min(minY, up);
         maxY = Math.max(maxY, up);

         for (Direction direction : directions) {
            BlockPos next = here.relative(direction);
            if (!members.contains(next) && world.hasChunkAt(next) && world.getBlockState(next) == state) {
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
         ? new GaugeDisplay.Group(pos.relative(right, minX).above(minY), right, width, height)
         : single;
   }

   record Group(BlockPos anchor, Direction right, int width, int height) {
      boolean single() {
         return this.width == 1 && this.height == 1;
      }
   }

   public static final class Port extends ControlPeripheral {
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

      public Port(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(Port.class),bp,state);this.bar=((GaugeDisplay)state.getBlock()).bar;}

      @Override
      public String type() {
         return this.bar ? "bar_gauge" : "analog_gauge";
      }

      @Override
      public Collection<String> methods() {
         return this.bar ? BAR_METHODS : DIAL_METHODS;
      }

      GaugeDisplay.Group group() {
         if (this.level == null) {
            return new GaugeDisplay.Group(this.worldPosition, Direction.EAST, 1, 1);
         } else {
            long tick = this.level.getGameTime();
            if (this.cachedGroup == null || tick != this.groupTick) {
               BlockState state = this.level.getBlockState(this.worldPosition);
               this.cachedGroup = state.getBlock() instanceof GaugeDisplay block
                  ? block.group(this.level, this.worldPosition, state)
                  : new GaugeDisplay.Group(this.worldPosition, Direction.EAST, 1, 1);
               this.groupTick = tick;
               if (!this.cachedGroup.single()) {
                  for (int x = 0; x < this.cachedGroup.width(); x++) {
                     for (int y = 0; y < this.cachedGroup.height(); y++) {
                        BlockPos member = this.cachedGroup.anchor().relative(this.cachedGroup.right(), x).above(y);
                        if (!member.equals(this.worldPosition) && this.level.getBlockEntity(member) instanceof GaugeDisplay.Port gauge) {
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
         Direction right = group.right();
         int across = (this.worldPosition.getX() - origin.getX()) * right.getStepX()
            + (this.worldPosition.getZ() - origin.getZ()) * right.getStepZ();
         int row = this.worldPosition.getY() - origin.getY();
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

      public void tick() {
         if (!level.isClientSide && level.getGameTime() % 10 == 0 && getBlockState().getBlock() instanceof GaugeDisplay display) {
            BlockState state = getBlockState();
            BlockState next = display.getActualState(state, level, worldPosition);
            if (state != next) level.setBlock(worldPosition, next, 2);
         }
         if (this.level.isClientSide) {
            GaugeDisplay.Sockets sockets = this.sockets();
            if (sockets != this.renderSockets) {
               this.renderSockets = sockets;
               this.level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);
            }
         }
      }

      public AABB getRenderBoundingBox() {
         GaugeDisplay.Group group = this.group();
         BlockPos end = group.anchor().relative(group.right(), group.width() - 1).above(group.height() - 1);
         return new AABB(group.anchor()).minmax(new AABB(end)).inflate(0.01);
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

      public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag tag) {
         super.saveAdditional(tag);
         tag.putBoolean("Bar", this.bar);
         tag.putBoolean("Vertical", this.vertical);
         tag.putBoolean("Configured", this.configured);
         tag.putBoolean("StartRight", this.startRight);
         tag.putDouble("StartDegrees", this.startDegrees);
         tag.putDouble("FinishDegrees", this.finishDegrees);
         tag.putDouble("Minimum", this.min);
         tag.putDouble("Maximum", this.max);
         tag.putDouble("Reading", this.value);
         tag.putString("Label", this.label);
         tag.putString("Unit", this.unit);
         tag.putInt("Color", this.color);
         tag.putInt("TextColor", this.textColor);
         tag.putInt("TickColor", this.tickColor);
         return tag;
      }

      public void load(CompoundTag tag) {
         super.load(tag);
         this.bar = tag.getBoolean("Bar");
         this.vertical = tag.getBoolean("Vertical");
         this.configured = tag.contains("Configured")
            ? tag.getBoolean("Configured")
            : tag.contains("Maximum")
               && (
                  tag.getDouble("Minimum") != 0.0
                     || tag.getDouble("Maximum") != 100.0
                     || tag.getDouble("Reading") != 0.0
                     || !tag.getString("Label").isEmpty()
               );
         this.startRight = tag.getBoolean("StartRight");
         this.startDegrees = tag.contains("StartDegrees") ? tag.getDouble("StartDegrees") : (this.startRight ? 270.0 : 90.0);
         this.finishDegrees = tag.contains("FinishDegrees") ? tag.getDouble("FinishDegrees") : (this.startRight ? 90.0 : 270.0);
         this.min = tag.getDouble("Minimum");
         this.max = tag.contains("Maximum") ? tag.getDouble("Maximum") : 100.0;
         this.value = tag.getDouble("Reading");
         this.label = tag.getString("Label");
         this.unit = tag.getString("Unit");
         this.color = tag.contains("Color") ? tag.getInt("Color") : 6610361;
         this.textColor = tag.contains("TextColor") ? tag.getInt("TextColor") : 15988471;
         this.tickColor = tag.contains("TickColor") ? tag.getInt("TickColor") : 12897488;
      }
   }

   static enum Sockets implements StringRepresentable {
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

      public String getSerializedName() {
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
