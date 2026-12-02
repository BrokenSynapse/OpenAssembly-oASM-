package dev.industrialoc;

import net.minecraft.block.state.IBlockState;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.IBlockAccess;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

final class GaugeDisplay extends FacingHardwareBlock {
    private static final PropertyEnum<Sockets> SOCKETS = PropertyEnum.create("sockets", Sockets.class);
    final boolean bar;

    enum Sockets implements IStringSerializable {
        NONE("none", false, false, false),
        PAIR("pair", true, true, false),
        FIRST("first", true, false, false),
        SECOND("second", false, true, false),
        PAIR_HIGH("pair_high", true, true, true),
        FIRST_HIGH("first_high", true, false, true),
        SECOND_HIGH("second_high", false, true, true);

        final String name;
        final boolean first, second, high;
        Sockets(String name, boolean first, boolean second, boolean high) {
            this.name = name; this.first = first; this.second = second; this.high = high;
        }
        @Override public String getName() { return name; }
        double height() { return high ? .925 : .5; }
        double offset(boolean firstPort) {
            if (first && second) return firstPort ? .35 : .65;
            return firstPort ? .85 : .15;
        }
    }

    GaugeDisplay(boolean bar) {
        this.bar = bar;
        setDefaultState(getDefaultState().withProperty(SOCKETS, Sockets.PAIR));
        String name = bar ? "bar_gauge" : "analog_gauge";
        setRegistryName(IndustrialOC.ID, name);
        setUnlocalizedName(IndustrialOC.ID + "." + name);
        setHardness(2);
        setCreativeTab(CreativeTabs.REDSTONE);
    }

    @Override public TileEntity createNewTileEntity(World world, int meta) { return new Port(bar); }
    @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, SOCKETS); }
    @Override public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        if (world.getTileEntity(pos) instanceof Port gauge) {
            Sockets sockets = gauge.getWorld() != null && gauge.getWorld().isRemote ? gauge.renderSockets : gauge.sockets();
            return state.withProperty(SOCKETS, sockets);
        }
        return state;
    }
    static Sockets sockets(IBlockState state) { return state.getValue(SOCKETS); }
    @Override public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }
    @Override public void breakBlock(World world, BlockPos pos, IBlockState state) {
        FireWire.broken(world, pos);
        super.breakBlock(world, pos, state);
    }

    record Group(BlockPos anchor, EnumFacing right, int width, int height) {
        boolean single() { return width == 1 && height == 1; }
    }

    private Group group(World world, BlockPos pos, IBlockState state) {
        EnumFacing right = PanelIO.right(state.getValue(FACING));
        Group single = new Group(pos, right, 1, 1);
        int limit = bar ? 32 : 9;
        var pending = new ArrayDeque<BlockPos>();
        var members = new HashSet<BlockPos>();
        pending.add(pos);
        members.add(pos);
        int minX = 0, maxX = 0, minY = 0, maxY = 0;
        EnumFacing[] directions = {right, right.getOpposite(), EnumFacing.UP, EnumFacing.DOWN};
        while (!pending.isEmpty()) {
            BlockPos here = pending.remove();
            int across = (here.getX() - pos.getX()) * right.getFrontOffsetX()
                       + (here.getZ() - pos.getZ()) * right.getFrontOffsetZ();
            int up = here.getY() - pos.getY();
            minX = Math.min(minX, across); maxX = Math.max(maxX, across);
            minY = Math.min(minY, up); maxY = Math.max(maxY, up);
            for (EnumFacing direction : directions) {
                BlockPos next = here.offset(direction);
                if (members.contains(next) || !world.isBlockLoaded(next) || world.getBlockState(next) != state) continue;
                if (members.size() >= limit) return single;
                members.add(next);
                pending.add(next);
            }
        }
        int width = maxX - minX + 1, height = maxY - minY + 1;
        if (width * height != members.size() || (bar ? width != 1 && height != 1 : width != height)) return single;
        return new Group(pos.offset(right, minX).up(minY), right, width, height);
    }

    public static final class Port extends ControlPeripheral implements ITickable {
        private static final List<String> DIAL_METHODS = List.of("setRange", "setValue", "setReading", "setLabel", "setColor",
                "getReading", "getLayout", "setSweep", "setAngles", "setNeedleColor", "setTextColor",
                "setTickColor", "getStyle", "clear");
        private static final List<String> BAR_METHODS = List.of("setRange", "setValue", "setReading", "setLabel", "setColor",
                "getReading", "getLayout", "setOrientation", "setBarColor", "setTextColor", "setTickColor",
                "getStyle", "clear");
        boolean bar, vertical, configured, startRight;
        double min, max = 100, value;
        String label = "", unit = "";
        int color = 0x64DDB9;
        int textColor = 0xF3F6F7, tickColor = 0xC4CCD0;
        double startDegrees = 90, finishDegrees = 270;
        private double pointer;
        private long pointerTime;
        private double labelMin = Double.NaN, labelMax = Double.NaN, labelValue = Double.NaN;
        private final String[] scaleLabels = new String[6];
        private String valueLabel;
        private Group cachedGroup;
        private long groupTick = Long.MIN_VALUE;
        private volatile Sockets renderSockets = Sockets.NONE;

        public Port() {}
        Port(boolean bar) { this.bar = bar; }

        @Override public String type() { return bar ? "bar_gauge" : "analog_gauge"; }
        @Override public Collection<String> methods() { return bar ? BAR_METHODS : DIAL_METHODS; }

        Group group() {
            if (world == null) return new Group(pos, EnumFacing.EAST, 1, 1);
            long tick = world.getTotalWorldTime();
            if (cachedGroup == null || tick != groupTick) {
                IBlockState state = world.getBlockState(pos);
                cachedGroup = state.getBlock() instanceof GaugeDisplay block
                        ? block.group(world, pos, state) : new Group(pos, EnumFacing.EAST, 1, 1);
                groupTick = tick;
                if (!cachedGroup.single()) {
                    for (int x = 0; x < cachedGroup.width(); x++) {
                        for (int y = 0; y < cachedGroup.height(); y++) {
                            BlockPos member = cachedGroup.anchor().offset(cachedGroup.right(), x).up(y);
                            if (!member.equals(pos) && world.getTileEntity(member) instanceof Port gauge) {
                                gauge.cachedGroup = cachedGroup;
                                gauge.groupTick = tick;
                            }
                        }
                    }
                }
            }
            return cachedGroup;
        }

        boolean isVertical() {
            Group group = group();
            return group.single() ? vertical : group.height() > 1;
        }

        Sockets sockets() {
            Group group = group();
            BlockPos origin = group.anchor();
            EnumFacing right = group.right();
            int across = (pos.getX() - origin.getX()) * right.getFrontOffsetX()
                       + (pos.getZ() - origin.getZ()) * right.getFrontOffsetZ();
            int row = pos.getY() - origin.getY();
            int middleRow = (group.height() - 1) / 2;
            if (row != middleRow) return Sockets.NONE;
            boolean high = group.height() % 2 == 0;
            int rightColumn = group.width() / 2;
            if (group.width() % 2 == 1)
                return across != rightColumn ? Sockets.NONE : high ? Sockets.PAIR_HIGH : Sockets.PAIR;
            if (across == rightColumn) return high ? Sockets.FIRST_HIGH : Sockets.FIRST;
            if (across == rightColumn - 1) return high ? Sockets.SECOND_HIGH : Sockets.SECOND;
            return Sockets.NONE;
        }

        @Override public void update() {
            if (!world.isRemote) return;
            Sockets sockets = sockets();
            if (sockets != renderSockets) {
                renderSockets = sockets;
                world.markBlockRangeForRenderUpdate(pos, pos);
            }
        }

        @Override public AxisAlignedBB getRenderBoundingBox() {
            Group group = group();
            BlockPos end = group.anchor().offset(group.right(), group.width() - 1).up(group.height() - 1);
            return new AxisAlignedBB(group.anchor()).union(new AxisAlignedBB(end)).grow(.01);
        }

        double fraction() {
            if (value <= min) return 0;
            if (value >= max) return 1;
            double span = max - min;
            return Double.isFinite(span) ? (value - min) / span : (value / 2 - min / 2) / (max / 2 - min / 2);
        }

        double pointerFraction() {
            double target = fraction();
            long now = System.nanoTime();
            if (pointerTime == 0) pointer = target;
            else {
                double elapsed = Math.max(0, (now - pointerTime) / 1e9);
                pointer += (target - pointer) * (1 - Math.exp(-18 * elapsed));
            }
            pointerTime = now;
            return pointer;
        }

        static String formatNumber(double number) {
            double abs = Math.abs(number);
            if (abs >= 1_000_000 || (abs > 0 && abs < .01))
                return String.format(java.util.Locale.ROOT, "%.2e", number);
            return java.math.BigDecimal.valueOf(number).setScale(2, java.math.RoundingMode.HALF_UP)
                    .stripTrailingZeros().toPlainString();
        }

        String scaleLabel(int index) {
            if (labelMin != min || labelMax != max) {
                labelMin = min; labelMax = max;
                scaleLabels[0] = formatNumber(min);
                scaleLabels[5] = formatNumber(max);
                for (int i = 1; i < 5; i++) {
                    double f = i / 5.0;
                    scaleLabels[i] = formatNumber(min * (1 - f) + max * f);
                }
            }
            return scaleLabels[index];
        }

        String valueLabel() {
            if (labelValue != value) {
                labelValue = value;
                valueLabel = formatNumber(value);
            }
            return valueLabel;
        }

        @Override public Object[] call(String method, Object[] args) {
            switch (method) {
                case "setRange":
                    range(number(args, 0, "minimum"), number(args, 1, "maximum"), value);
                    break;
                case "setValue":
                    double nextValue = number(args, 0, "reading");
                    if (nextValue != value) { value = nextValue; changed(); }
                    break;
                case "setReading":
                    range(number(args, 0, "minimum"), number(args, 1, "maximum"), number(args, 2, "reading"));
                    break;
                case "setLabel":
                    String title = text(args, 0, 24, "label");
                    String suffix = text(args, 1, 8, "unit");
                    if (!title.equals(label) || !suffix.equals(unit)) {
                        label = title; unit = suffix; changed();
                    }
                    break;
                case "setColor", "setNeedleColor", "setBarColor":
                    if (method.equals("setNeedleColor") && bar || method.equals("setBarColor") && !bar)
                        throw new IllegalArgumentException("Color method does not match this gauge");
                    int rgb = integer(args, 0, 0, 0xFFFFFF, "RGB color");
                    if (color != rgb) { color = rgb; changed(); }
                    break;
                case "setTextColor":
                    int textRGB = integer(args, 0, 0, 0xFFFFFF, "RGB color");
                    if (textColor != textRGB) { textColor = textRGB; changed(); }
                    break;
                case "setTickColor":
                    int tickRGB = integer(args, 0, 0, 0xFFFFFF, "RGB color");
                    if (tickColor != tickRGB) { tickColor = tickRGB; changed(); }
                    break;
                case "setOrientation":
                    if (!bar) throw new IllegalArgumentException("Only bar gauges have an orientation");
                    String direction = text(args, 0, 10, "orientation");
                    if (!direction.equals("vertical") && !direction.equals("horizontal"))
                        throw new IllegalArgumentException("Expected vertical or horizontal");
                    boolean next = direction.equals("vertical");
                    if (vertical != next) { vertical = next; changed(); }
                    break;
                case "setSweep":
                    if (bar) throw new IllegalArgumentException("Only analog gauges have a sweep");
                    String start = text(args, 0, 5, "zero position");
                    if (!start.equals("left") && !start.equals("right"))
                        throw new IllegalArgumentException("Expected left or right");
                    boolean reverse = start.equals("right");
                    angles(reverse ? 270 : 90, reverse ? 90 : 270);
                    break;
                case "setAngles":
                    if (bar) throw new IllegalArgumentException("Only analog gauges have a sweep");
                    angles(number(args, 0, "start degrees"), number(args, 1, "finish degrees"));
                    break;
                case "getStyle":
                    return new Object[]{Map.of("color", color, "textColor", textColor, "tickColor", tickColor,
                            "startDegrees", startDegrees, "finishDegrees", finishDegrees)};
                case "clear":
                    if (configured || value != 0) { configured = false; value = 0; pointerTime = 0; changed(); }
                    break;
                case "getLayout":
                    Group layout = group();
                    return new Object[]{Map.of("width", layout.width(), "height", layout.height())};
                case "getReading":
                    return new Object[]{Map.of("min", min, "max", max, "value", value, "fraction", fraction(),
                            "label", label, "unit", unit, "color", color,
                            "configured", configured, "start", startRight ? "right" : startDegrees == 90 ? "left" : "custom",
                            "orientation", bar ? (isVertical() ? "vertical" : "horizontal") : "dial")};
                default:
                    throw new IllegalArgumentException("Unknown gauge method: " + method);
            }
            return new Object[]{true};
        }

        private void angles(double start, double finish) {
            double span = finish - start;
            if (span == 0 || Math.abs(span) > 360)
                throw new IllegalArgumentException("Gauge sweep must cover more than 0 and at most 360 degrees");
            double normalized = ((start % 360) + 360) % 360;
            if (startDegrees != normalized || finishDegrees != normalized + span) {
                startDegrees = normalized;
                finishDegrees = normalized + span;
                startRight = startDegrees == 270;
                changed();
            }
        }

        private void range(double lower, double upper, double reading) {
            if (lower >= upper) throw new IllegalArgumentException("Minimum must be below maximum");
            if (!configured || lower != min || upper != max || reading != value) {
                min = lower; max = upper; value = reading; configured = true; changed();
            }
        }

        @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setBoolean("Bar", bar);
            tag.setBoolean("Vertical", vertical);
            tag.setBoolean("Configured", configured);
            tag.setBoolean("StartRight", startRight);
            tag.setDouble("StartDegrees", startDegrees);
            tag.setDouble("FinishDegrees", finishDegrees);
            tag.setDouble("Minimum", min); tag.setDouble("Maximum", max); tag.setDouble("Reading", value);
            tag.setString("Label", label); tag.setString("Unit", unit); tag.setInteger("Color", color);
            tag.setInteger("TextColor", textColor); tag.setInteger("TickColor", tickColor);
            return tag;
        }

        @Override public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            bar = tag.getBoolean("Bar");
            vertical = tag.getBoolean("Vertical");
            configured = tag.hasKey("Configured") ? tag.getBoolean("Configured")
                    : tag.hasKey("Maximum") && (tag.getDouble("Minimum") != 0 || tag.getDouble("Maximum") != 100
                    || tag.getDouble("Reading") != 0 || !tag.getString("Label").isEmpty());
            startRight = tag.getBoolean("StartRight");
            startDegrees = tag.hasKey("StartDegrees") ? tag.getDouble("StartDegrees") : startRight ? 270 : 90;
            finishDegrees = tag.hasKey("FinishDegrees") ? tag.getDouble("FinishDegrees") : startRight ? 90 : 270;
            min = tag.getDouble("Minimum");
            max = tag.hasKey("Maximum") ? tag.getDouble("Maximum") : 100;
            value = tag.getDouble("Reading");
            label = tag.getString("Label");
            unit = tag.getString("Unit");
            color = tag.hasKey("Color") ? tag.getInteger("Color") : 0x64DDB9;
            textColor = tag.hasKey("TextColor") ? tag.getInteger("TextColor") : 0xF3F6F7;
            tickColor = tag.hasKey("TickColor") ? tag.getInteger("TickColor") : 0xC4CCD0;
        }
    }
}
