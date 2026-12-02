package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.Collection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class PanelIO extends FacingHardwareBlock {
    static final Wing FLAT_WING = new Wing(false);
    static final Wing CONSOLE_WING = new Wing(true);
    static final double SLOPE_BASE = .13, SLOPE_FRONT = .49;
    private static final double DIAGONAL = Math.sqrt(.5);
    final boolean wide, console;
    final String layout;

    PanelIO(String name, boolean wide, boolean console) {
        this(name, wide, console, "mixed");
    }

    PanelIO(String name, boolean wide, boolean console, String layout) {
        this.wide = wide;
        this.console = console;
        this.layout = layout;
        setRegistryName(IndustrialOC.ID, name);
        setUnlocalizedName(IndustrialOC.ID + "." + name);
        setHardness(2);
        if (!wide) setCreativeTab(CreativeTabs.REDSTONE);
    }

    @Override public TileEntity createNewTileEntity(World world, int meta) { return new Port(wide ? 3 : 1, layout); }
    @Override public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }
    @Override public boolean isOpaqueCube(IBlockState state) { return false; }
    @Override public boolean isFullCube(IBlockState state) { return false; }
    @Override public EnumPushReaction getMobilityFlag(IBlockState state) { return EnumPushReaction.BLOCK; }

    static EnumFacing right(EnumFacing front) { return front.rotateYCCW(); }

    @Override public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float x, float y,
                                                       float z, int meta, EntityLivingBase placer) {
        var state = super.getStateForPlacement(world, pos, side, x, y, z, meta, placer);
        return !console && side.getAxis().isHorizontal() ? state.withProperty(FACING, side) : state;
    }

    static AxisAlignedBB housing(EnumFacing front, boolean console) {
        if (console) return new AxisAlignedBB(0, 0, 0, 1, .79, 1);
        return switch (front) {
            case NORTH -> new AxisAlignedBB(0, 0, .8125, 1, 1, 1);
            case SOUTH -> new AxisAlignedBB(0, 0, 0, 1, 1, .1875);
            case EAST -> new AxisAlignedBB(0, 0, 0, .1875, 1, 1);
            default -> new AxisAlignedBB(.8125, 0, 0, 1, 1, 1);
        };
    }

    @Override public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return housing(state.getValue(FACING), console);
    }

    private static RayTraceResult consoleHit(BlockPos pos, EnumFacing front, Vec3d start, Vec3d end) {
        Vec3d a = start.subtract(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        Vec3d b = end.subtract(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        Vec3d normal = new Vec3d(front.getFrontOffsetX(), 1, front.getFrontOffsetZ());
        double limit = SLOPE_BASE + SLOPE_FRONT;
        double near = a.dotProduct(normal), far = b.dotProduct(normal);
        if (near < limit || far > limit || near == far) return null;
        Vec3d hit = a.add(b.subtract(a).scale((near - limit) / (near - far)));
        EnumFacing right = right(front);
        double u = .5 + hit.x * right.getFrontOffsetX() + hit.z * right.getFrontOffsetZ();
        double v = (hit.y - SLOPE_BASE) / DIAGONAL;
        return u >= 0 && u <= 1 && v >= 0 && v <= 1
                ? new RayTraceResult(hit.addVector(pos.getX() + .5, pos.getY(), pos.getZ() + .5), front, pos) : null;
    }

    @Override public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
        RayTraceResult hit = console ? consoleHit(pos, state.getValue(FACING), start, end) : null;
        return hit != null ? hit : super.collisionRayTrace(state, world, pos, start, end);
    }

    private IBlockState wingState(EnumFacing front, int section) {
        return (console ? CONSOLE_WING : FLAT_WING).getStateFromMeta(front.getHorizontalIndex() | (section > 0 ? 4 : 0));
    }

    @Override public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack item) {
        if (world.isRemote || !wide) return;
        EnumFacing front = state.getValue(FACING);
        for (int section : new int[]{-1, 1}) {
            BlockPos target = pos.offset(right(front), section);
            if (!world.isAirBlock(target) || !world.setBlockState(target, wingState(front, section), 3)) {
                world.setBlockToAir(pos);
                return;
            }
        }
    }

    @Override public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) FireWire.broken(world, pos);
        if (!world.isRemote && wide) {
            EnumFacing front = state.getValue(FACING);
            for (int section : new int[]{-1, 1}) {
                BlockPos target = pos.offset(right(front), section);
                if (world.isBlockLoaded(target) && world.getBlockState(target) == wingState(front, section))
                    world.setBlockToAir(target);
            }
        }
        super.breakBlock(world, pos, state);
    }

    private static boolean click(World world, BlockPos center, EnumFacing front, boolean console, int module,
                                 EnumHand hand, EnumFacing side, float x, float y, float z) {
        if (hand != EnumHand.MAIN_HAND || side != front || !(world.getTileEntity(center) instanceof Port port)) return false;
        EnumFacing right = right(front);
        double u = .5 + (x - .5) * right.getFrontOffsetX() + (z - .5) * right.getFrontOffsetZ();
        double v = console ? (y - SLOPE_BASE) / DIAGONAL : y;
        if (console && Math.abs(y + (x - .5) * front.getFrontOffsetX() + (z - .5) * front.getFrontOffsetZ()
                - SLOPE_BASE - SLOPE_FRONT) > .035) return false;
        return port.click(module, u, v);
    }

    @Override public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                              EnumHand hand, EnumFacing side, float x, float y, float z) {
        return click(world, pos, state.getValue(FACING), console, wide ? 1 : 0, hand, side, x, y, z);
    }

    static final class Item extends ItemBlock {
        private final PanelIO panel;
        Item(PanelIO panel) { super(panel); this.panel = panel; setRegistryName(panel.getRegistryName()); }
        @Override public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, BlockPos pos,
                                             EnumFacing side, float x, float y, float z, IBlockState state) {
            if (panel.wide) {
                EnumFacing right = right(state.getValue(FACING));
                for (int section : new int[]{-1, 1}) {
                    BlockPos other = pos.offset(right, section);
                    if (!world.isBlockLoaded(other) || !world.getWorldBorder().contains(other)
                            || world.isOutsideBuildHeight(other) || !world.isAirBlock(other)
                            || !world.isBlockModifiable(player, other) || !player.canPlayerEdit(other, side, stack)) return false;
                }
            }
            return super.placeBlockAt(stack, player, world, pos, side, x, y, z, state)
                    && (world.isRemote || world.getBlockState(pos).getBlock() == panel);
        }
    }

    static final class Wing extends Block {
        static final PropertyInteger SECTION = PropertyInteger.create("section", 0, 7);
        final boolean console;
        Wing(boolean console) {
            super(Material.IRON);
            this.console = console;
            setHardness(2);
            setRegistryName(IndustrialOC.ID, console ? "control_console_wing" : "control_panel_wing");
        }
        private int offset(IBlockState state) { return (getMetaFromState(state) & 4) != 0 ? 1 : -1; }
        EnumFacing front(IBlockState state) { return EnumFacing.getHorizontal(getMetaFromState(state) & 3); }
        BlockPos center(BlockPos pos, IBlockState state) { return pos.offset(right(front(state)), -offset(state)); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, SECTION); }
        @Override public int getMetaFromState(IBlockState state) { return state.getValue(SECTION); }
        @Override public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(SECTION, meta & 7); }
        @Override public boolean isOpaqueCube(IBlockState state) { return false; }
        @Override public boolean isFullCube(IBlockState state) { return false; }
        @Override public EnumPushReaction getMobilityFlag(IBlockState state) { return EnumPushReaction.BLOCK; }
        @Override public int quantityDropped(java.util.Random random) { return 0; }
        @Override public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return housing(front(state), console);
        }
        @Override public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
            RayTraceResult hit = console ? consoleHit(pos, front(state), start, end) : null;
            return hit != null ? hit : super.collisionRayTrace(state, world, pos, start, end);
        }
        @Override public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                                  EnumHand hand, EnumFacing side, float x, float y, float z) {
            return click(world, center(pos, state), front(state), console, offset(state) + 1, hand, side, x, y, z);
        }
        @Override public void breakBlock(World world, BlockPos pos, IBlockState state) {
            if (world.isRemote) return;
            FireWire.broken(world, pos);
            BlockPos center = center(pos, state);
            if (!world.isBlockLoaded(center)) return;
            IBlockState anchor = world.getBlockState(center);
            if (anchor.getBlock() instanceof PanelIO panel && panel.wide
                    && panel.wingState(anchor.getValue(FACING), offset(state)) == state) world.destroyBlock(center, true);
        }
    }

    public static final class Port extends ControlPeripheral implements ITickable {
        record Control(int kind, int index, double left, double bottom, double width, double height) {
            boolean contains(double u, double v) {
                return u >= left && u <= left + width && v >= bottom && v <= bottom + height;
            }
        }
        private static final int HISTORY = 64;
        static final String[] KINDS = {"button", "lever", "slider", "light"};
        private static final List<Control> SLIDERS = grid(2, 0, 4, 1, .09, .85, .82, .179);
        private static final List<Control> MIXED = mixed();
        private static final List<Control> SWITCHES = grid(1, 0, 8, 4, .07, .84, .86, .324);
        private static final List<Control> LAMPS = grid(3, 0, 8, 4, .07, .84, .86, .324);
        private static final List<String> METHODS = List.of("getLayout", "getControl", "setLight", "getLight",
                "setText", "getText", "getEventCursor", "pollEvent", "setControlLabel", "getControlLabel", "setLayout");
        int modules = 1;
        String layout = "mixed";
        final int[] buttons = new int[8], levers = new int[8], sliders = new int[4], lights = new int[12];
        final String[] texts = {"", "", ""};
        final String[][] labels = {new String[8],new String[8],new String[4],new String[12]};
        private final int[] history = new int[HISTORY * 4];
        private long sequence;

        public Port() {}
        Port(int modules, String layout) { this.modules = modules; this.layout = layout; }

        private static List<Control> grid(int kind, int offset, int count, int columns, double x, double top, double width, double step) {
            List<Control> result = new ArrayList<>(count);
            double column = width / columns;
            for (int i = 0; i < count; i++) result.add(new Control(kind, i + offset,
                    x + i % columns * column + .013, top - (i / columns + 1) * step + .065, column - .026, step - .074));
            return List.copyOf(result);
        }

        private static List<Control> mixed() {
            List<Control> controls = new ArrayList<>(grid(2, 0, 2, 1, .09, .86, .82, .145));
            controls.addAll(grid(0, 0, 8, 4, .07, .56, .86, .224));
            return List.copyOf(controls);
        }

        List<Control> controls() {
            return switch (layout) {
                case "sliders" -> SLIDERS;
                case "switches" -> SWITCHES;
                case "lights" -> LAMPS;
                default -> MIXED;
            };
        }

        private int count(int kind) {
            if (modules == 3) return switch (kind) { case 0 -> 6; case 1, 2 -> 3; default -> 12; };
            return (int) controls().stream().filter(c -> c.kind() == kind).count();
        }

        String label(Control control) {
            String value = labels[control.kind()][control.index()];
            return value == null ? "" : value;
        }

        private int kind(Object[] args) {
            String name = text(args, 0, 8, "control type");
            for (int i = 0; i < KINDS.length; i++) if (KINDS[i].equals(name)) return i;
            throw new IllegalArgumentException("Expected button, lever, slider, or light");
        }

        private boolean activate(Control control, double u) {
            if (control.kind() == 3) return false;
            if (world.isRemote) return true;
            int i = control.index();
            switch (control.kind()) {
                case 0 -> {
                    boolean pressed = buttons[i] > 0;
                    buttons[i] = 4;
                    if (!pressed) event(0, i, 0, 1);
                }
                case 1 -> {
                    levers[i] ^= 1;
                    event(1, i, levers[i] ^ 1, levers[i]);
                }
                case 2 -> {
                    int value = (int) Math.round((u - control.left()) / control.width() * 15);
                    if (value != sliders[i]) {
                        int before = sliders[i];
                        sliders[i] = value;
                        event(2, i, before, value);
                    }
                }
            }
            return true;
        }

        private void event(int kind, int index, int previous, int value) {
            int slot = (int) (sequence++ % HISTORY) * 4;
            history[slot] = kind; history[slot + 1] = index; history[slot + 2] = previous; history[slot + 3] = value;
            changed();
        }

        boolean click(int module, double u, double v) {
            if (module >= modules) return false;
            if (modules == 1) {
                for (Control control : controls()) if (control.contains(u, v)) return activate(control, u);
                return false;
            }
            if (v >= .43 && v <= .63 && u >= .1 && u <= .58) {
                int index = 2 * module + (u < .34 ? 0 : 1);
                if (!world.isRemote) {
                    boolean pressed = buttons[index] > 0;
                    buttons[index] = 4;
                    if (!pressed) event(0, index, 0, 1);
                }
                return true;
            }
            if (u >= .69 && u <= .91 && v >= .4 && v <= .66) {
                if (!world.isRemote) {
                    levers[module] ^= 1;
                    event(1, module, levers[module] ^ 1, levers[module]);
                }
                return true;
            }
            if (v >= .18 && v <= .34 && u >= .1 && u <= .9) {
                int value = (int) Math.round((u - .1) * 15 / .8);
                if (!world.isRemote && value != sliders[module]) {
                    int before = sliders[module];
                    sliders[module] = value;
                    event(2, module, before, value);
                }
                return true;
            }
            return false;
        }

        @Override public void update() {
            if (world.isRemote) return;
            for (int index = 0; index < buttons.length; index++) {
                if (buttons[index] > 0 && --buttons[index] == 0) event(0, index, 1, 0);
            }
        }

        @Override public String type() { return "panel_io"; }
        @Override public AxisAlignedBB getRenderBoundingBox() {
            return new AxisAlignedBB(pos).grow(modules == 3 ? 1 : 0, 0, modules == 3 ? 1 : 0);
        }
        @Override public NBTTagCompound getUpdateTag() {
            NBTTagCompound tag = super.getUpdateTag();
            tag.removeTag("Events");
            return tag;
        }
        @Override public Collection<String> methods() { return METHODS; }
        @Override public Object[] call(String method, Object[] args) {
            return switch (method) {
                case "getLayout" -> new Object[]{Map.of("modules", modules, "buttons", count(0),
                        "levers", count(1), "sliders", count(2), "lights", count(3), "layout", layout)};
                case "getControl" -> {
                    int kind = kind(args), index = integer(args, 1, 1, count(kind), KINDS[kind]) - 1;
                    yield new Object[]{switch (kind) {
                        case 0 -> buttons[index] > 0 ? 1 : 0;
                        case 1 -> levers[index];
                        case 2 -> sliders[index];
                        default -> lights[index];
                    }};
                }
                case "getLight" -> new Object[]{lights[integer(args, 0, 1, count(3), "light") - 1]};
                case "setLight" -> {
                    int index = integer(args, 0, 1, count(3), "light") - 1;
                    int color = integer(args, 1, 0, 0xFFFFFF, "RGB color");
                    if (lights[index] != color) { lights[index] = color; changed(); }
                    yield new Object[]{color};
                }
                case "getText" -> new Object[]{texts[integer(args, 0, 1, modules, "module") - 1]};
                case "setText" -> {
                    int index = integer(args, 0, 1, modules, "module") - 1;
                    String value = text(args, 1, 24, "panel text");
                    if (!texts[index].equals(value)) { texts[index] = value; changed(); }
                    yield new Object[]{value};
                }
                case "getEventCursor" -> new Object[]{sequence};
                case "pollEvent" -> poll(args);
                case "getControlLabel", "setControlLabel" -> {
                    int kind = kind(args), index = integer(args, 1, 1, count(kind), KINDS[kind]) - 1;
                    if (method.equals("setControlLabel")) {
                        String value = text(args, 2, 16, "control label");
                        if (!value.equals(labels[kind][index])) { labels[kind][index] = value; changed(); }
                    }
                    yield new Object[]{labels[kind][index] == null ? "" : labels[kind][index]};
                }
                case "setLayout" -> {
                    String next = text(args, 0, 8, "layout");
                    if (modules != 1 || !List.of("sliders", "mixed", "switches", "lights").contains(next))
                        throw new IllegalArgumentException("Expected sliders, mixed, switches, or lights on a single-block panel");
                    if (!layout.equals(next)) { layout = next; changed(); }
                    yield new Object[]{layout};
                }
                default -> throw new IllegalArgumentException("Unknown panel method: " + method);
            };
        }

        private Object[] poll(Object[] args) {
            double supplied = number(args, 0, "event cursor");
            long cursor = (long) supplied;
            if (cursor != supplied || cursor < 0 || cursor > sequence) throw new IllegalArgumentException("Invalid event cursor");
            if (cursor == sequence) return new Object[]{cursor};
            long next = Math.max(cursor, sequence - HISTORY) + 1;
            int slot = (int) ((next - 1) % HISTORY) * 4;
            String kind = switch (history[slot]) { case 0 -> "button"; case 1 -> "lever"; default -> "slider"; };
            return new Object[]{next, "panel_changed", kind, history[slot + 1] + 1,
                    history[slot + 2], history[slot + 3], next - cursor - 1};
        }

        @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("Modules", modules);
            tag.setString("Layout", layout);
            tag.setIntArray("Buttons", buttons.clone());
            tag.setIntArray("Levers", levers.clone());
            tag.setIntArray("Sliders", sliders.clone());
            tag.setIntArray("Lights", lights.clone());
            for (int i = 0; i < modules; i++) tag.setString("Text" + i, texts[i]);
            for (int kind = 0; kind < labels.length; kind++) {
                for (int i = 0; i < labels[kind].length; i++) {
                    if (labels[kind][i] != null) tag.setString("Label" + kind + "_" + i, labels[kind][i]);
                }
            }
            tag.setLong("Sequence", sequence);
            tag.setIntArray("Events", history.clone());
            return tag;
        }

        @Override public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            modules = tag.getInteger("Modules") == 3 ? 3 : 1;
            layout = tag.hasKey("Layout") ? tag.getString("Layout") : "mixed";
            restore(tag, "Buttons", buttons);
            restore(tag, "Levers", levers);
            restore(tag, "Sliders", sliders);
            restore(tag, "Lights", lights);
            for (int i = 0; i < modules; i++) texts[i] = tag.getString("Text" + i);
            for (int kind = 0; kind < labels.length; kind++) {
                for (int i = 0; i < labels[kind].length; i++) labels[kind][i] = tag.getString("Label" + kind + "_" + i);
            }
            sequence = Math.max(0, tag.getLong("Sequence"));
            restore(tag, "Events", history);
        }

        private static void restore(NBTTagCompound tag, String key, int[] values) {
            int[] saved = tag.getIntArray(key);
            System.arraycopy(saved, 0, values, 0, Math.min(saved.length, values.length));
        }
    }
}
