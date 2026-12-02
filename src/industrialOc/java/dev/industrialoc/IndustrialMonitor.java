package dev.industrialoc;

import li.cil.oc.api.internal.TextBuffer;
import li.cil.oc.api.network.Node;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.tileentity.TileEntity;
import java.util.*;
import net.minecraftforge.items.ItemStackHandler;

public final class IndustrialMonitor extends PoweredHardware implements RackVideo.Receiver,VgaCable.Panel {
    final RackVideo rackVideo=new RackVideo();
    public RackVideo video(){return rackVideo;}
    public BlockPos displayOrigin(){return anchor();}
    static final int WIDTH = 320;
    static final int HEIGHT = 100;
    private final ItemStackHandler inventory = new ItemStackHandler(0);
    private TextBuffer screen;
    private NBTTagCompound savedScreen;
    final PixelDisplay pixels=new PixelDisplay();
    int textScale=1;
    void setConsoleScale(int scale) {
        if (textScale==scale) return;
        textScale=scale;
        onNetworkJoined();
    }
    private boolean initializeViewport;
    private boolean initializeColor;

    TextBuffer screen() {
        if (screen == null && world != null) {
            screen = new IndustrialScreenBuffer(this);
            screen.setMaximumResolution(WIDTH, HEIGHT);
            screen.setAspectRatio(2, 1);
            screen.setEnergyCostPerTick(0.5);
            restoreDisplay();
        }
        return screen;
    }

    private void restoreDisplay() {
        if (savedScreen != null) screen.load(savedScreen);
        screen.setMaximumColorDepth(TextBuffer.ColorDepth.EightBit);
        initializeViewport = !world.isRemote && (savedScreen == null || !savedScreen.getBoolean("IndustrialFullViewportInitialized"));
        // Old monitors advertised eight-bit support but could retain the initial one-bit framebuffer.
        initializeColor = !world.isRemote && (savedScreen == null || !savedScreen.getBoolean("IndustrialColorInitialized"));
    }

    private NBTTagCompound saveDisplay() {
        NBTTagCompound state = new NBTTagCompound();
        screen.save(state);
        state.setBoolean("IndustrialFullViewportInitialized", !initializeViewport);
        state.setBoolean("IndustrialColorInitialized", !initializeColor);
        return state;
    }

    @Override public Node node() { TextBuffer buffer = screen(); return buffer == null ? null : buffer.node(); }
    EnumFacing front() { return world.getBlockState(pos).getValue(FacingHardwareBlock.FACING); }

    boolean keyboard(EnumFacing side) {
        net.minecraft.tileentity.TileEntity tile = world.getTileEntity(pos.offset(side));
        return tile instanceof li.cil.oc.api.network.SidedEnvironment
                && tile.getBlockType().getRegistryName() != null
                && "opencomputers:keyboard".equals(tile.getBlockType().getRegistryName().toString())
                && (world.isRemote
                    ? ((li.cil.oc.api.network.SidedEnvironment) tile).canConnect(side.getOpposite())
                    : ((li.cil.oc.api.network.SidedEnvironment) tile).sidedNode(side.getOpposite()) != null);
    }

    private BlockPos origin;
    int columns = 1, rows = 1;
    private int neighborMask = -1;
    private final Set<Node> keyboardLinks = new HashSet<>();

    EnumFacing right() { return front().rotateYCCW(); }
    private BlockPos anchor() { return origin == null ? pos : origin; }
    boolean isOrigin() { return pos.equals(anchor()); }
    IndustrialMonitor originMonitor() { return panel(anchor()); }

    private IndustrialMonitor panel(BlockPos at) {
        if (!world.isBlockLoaded(at)) return null;
        TileEntity tile = world.getTileEntity(at);
        return tile instanceof IndustrialMonitor && !tile.isInvalid() && world.getBlockState(at).getBlock() == IndustrialOC.MONITOR
                && ((IndustrialMonitor) tile).front() == front() ? (IndustrialMonitor) tile : null;
    }

    private int surroundings() {
        int mask = 0;
        for (EnumFacing side : new EnumFacing[]{right(), right().getOpposite(), EnumFacing.UP, EnumFacing.DOWN})
            if (panel(pos.offset(side)) != null) mask |= 1 << side.ordinal();
        return mask;
    }

    private void regroup() {
        EnumFacing right = right();
        Comparator<BlockPos> order = Comparator.comparingInt(BlockPos::getY)
                .thenComparingInt(p -> p.getX() * right.getDirectionVec().getX() + p.getZ() * right.getDirectionVec().getZ());
        SortedSet<BlockPos> remaining = new TreeSet<>(order);
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(pos);
        while (!queue.isEmpty()) {
            BlockPos p = queue.remove();
            if (!remaining.add(p)) continue;
            for (EnumFacing side : new EnumFacing[]{right, right.getOpposite(), EnumFacing.UP, EnumFacing.DOWN}) {
                BlockPos next = p.offset(side);
                if (!remaining.contains(next) && panel(next) != null) queue.add(next);
            }
        }
        int maxW = Math.max(1, li.cil.oc.api.API.config.getInt("misc.maxScreenWidth"));
        int maxH = Math.max(1, li.cil.oc.api.API.config.getInt("misc.maxScreenHeight"));
        while (!remaining.isEmpty()) {
            BlockPos base = remaining.first();
            int w = 1, h = 1;
            while (w < maxW && remaining.contains(base.offset(right, w))) w++;
            while (h < maxH) {
                int x = 0;
                while (x < w && remaining.contains(base.up(h).offset(right, x))) x++;
                if (x != w) break;
                h++;
            }
            for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) {
                BlockPos at = base.up(y).offset(right, x);
                remaining.remove(at);
                IndustrialMonitor member = panel(at);
                member.neighborMask = member.surroundings();
                member.setWall(base, w, h);
            }
        }
    }

    private void setWall(BlockPos base, int w, int h) {
        if (base.equals(origin) && columns == w && rows == h) return;
        origin = base;
        columns = w;
        rows = h;
        TextBuffer buffer = screen();
        if (buffer != null) {
            ((li.cil.oc.api.network.Component) buffer.node()).setVisibility(isOrigin()
                    ? li.cil.oc.api.network.Visibility.Network : li.cil.oc.api.network.Visibility.None);
            buffer.setAspectRatio(isOrigin() ? w : 1, isOrigin() ? h : 1);
            buffer.setEnergyCostPerTick(isOrigin() ? 0.5 * w * h : 0);
        }
        onNetworkJoined();
    }

    boolean hasKeyboard() {
        for (int y = 0; y < rows; y++) for (int x = 0; x < columns; x++) {
            IndustrialMonitor member = panel(anchor().up(y).offset(right(), x));
            if (member != null) for (EnumFacing side : EnumFacing.values()) if (member.keyboard(side)) return true;
        }
        return false;
    }

    private void updateKeyboardLinks() {
        Set<Node> wanted = new HashSet<>();
        if (isOrigin() && columns * rows > 1) {
            for (int y = 0; y < rows; y++) for (int x = 0; x < columns; x++) {
                IndustrialMonitor member = panel(pos.up(y).offset(right(), x));
                if (member == null || member == this) continue;
                for (EnumFacing side : EnumFacing.values()) {
                    BlockPos at = member.pos.offset(side);
                    if (pos.distanceSq(at) <= 1 || !member.keyboard(side)) continue;
                    li.cil.oc.api.network.SidedEnvironment kb = (li.cil.oc.api.network.SidedEnvironment)world.getTileEntity(at);
                    wanted.add(kb.sidedNode(side.getOpposite()));
                }
            }
        }
        for (Node old : keyboardLinks) if (!wanted.contains(old)) node().disconnect(old);
        for (Node kb : wanted) if (!keyboardLinks.contains(kb)) node().connect(kb);
        keyboardLinks.clear();
        keyboardLinks.addAll(wanted);
    }

    @Override public AxisAlignedBB getRenderBoundingBox() {
        if (world == null || columns == 1 && rows == 1) return new AxisAlignedBB(pos);
        return new AxisAlignedBB(pos).union(new AxisAlignedBB(isOrigin() ? pos.up(rows-1).offset(right(), columns-1) : pos));
    }

    @Override public Node sidedNode(EnumFacing side) { return side != front() || keyboard(side) ? node() : null; }
    @Override public boolean canConnect(EnumFacing side) { return side != front() || keyboard(side); }
    @Override void updateClient() {
        TextBuffer buffer = screen();
        if (buffer != null && buffer.canUpdate()) buffer.update();
    }
    @Override ItemStackHandler inventory() { return inventory; }
    @Override boolean accepts(int slot, net.minecraft.item.ItemStack stack) { return false; }
    @Override void updateHardware() {
        if(isOrigin())rackVideo.tick(this);
        if (initializeViewport && screen.node().address() != null) {
            screen.setResolution(WIDTH, HEIGHT);
            screen.setViewport(WIDTH, HEIGHT);
            initializeViewport = false;
            markDirty();
        }
        if (initializeColor && screen.node().address() != null) {
            screen.setColorDepth(TextBuffer.ColorDepth.EightBit);
            initializeColor = false;
            markDirty();
        }
        if (neighborMask < 0 || world.getTotalWorldTime() % 10 == 0) {
            if (surroundings() != neighborMask) regroup();
            updateKeyboardLinks();
        }
        if (screen != null && screen.canUpdate()) screen.update(); }
    @Override void disconnectHardware() {
        if (screen != null) {
            savedScreen = saveDisplay();
            if (screen.node() != null) screen.node().remove();
            screen = null;
        }
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (screen != null) {
            tag.setTag("Screen", saveDisplay());
        } else if (savedScreen != null) tag.setTag("Screen", savedScreen);
        return tag;
    }

    @Override public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        savedScreen = tag.hasKey("Screen", 10) ? tag.getCompoundTag("Screen") : null;
        if (screen != null && savedScreen != null) restoreDisplay();
    }

    @Override public net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() {
        return new net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }
    @Override public void onDataPacket(net.minecraft.network.NetworkManager network,
            net.minecraft.network.play.server.SPacketUpdateTileEntity packet) {
        if(packet.getNbtCompound().getBoolean("RackSignal"))rackVideo.pixels.receive(packet.getNbtCompound());else if(packet.getNbtCompound().getBoolean("PixelPatch"))pixels.receive(packet.getNbtCompound());else handleUpdateTag(packet.getNbtCompound());
    }
    @Override void onNetworkJoined() {
        net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 2);
    }
    @Override public void handleUpdateTag(NBTTagCompound tag) {
        super.handleUpdateTag(tag);rackVideo.pixels.receive(tag.getCompoundTag("RackVideo"));pixels.receive(tag.getCompoundTag("Scanout"));
        textScale=Math.max(1,Math.min(4,tag.getInteger("TextScale")));
        BlockPos nextOrigin = WorldPosition.load(tag,"WallOrigin");
        boolean moved = !nextOrigin.equals(origin);
        origin = nextOrigin;
        if(moved && world!=null && world.isRemote) world.markBlockRangeForRenderUpdate(pos,pos);
        columns = Math.max(1, tag.getInteger("WallWidth"));
        rows = Math.max(1, tag.getInteger("WallHeight"));
    }
    @Override public NBTTagCompound getUpdateTag() {
        NBTTagCompound tag = writeToNBT(new NBTTagCompound());
        tag.setTag("RackVideo",rackVideo.pixels.packet());tag.setTag("Scanout",pixels.packet());tag.setInteger("TextScale",textScale);
        WorldPosition.save(tag,"WallOrigin",anchor());
        tag.setInteger("WallWidth", columns);
        tag.setInteger("WallHeight", rows);
        return tag;
    }
}


