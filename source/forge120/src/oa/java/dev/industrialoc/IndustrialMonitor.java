package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import li.cil.oc.api.API;
import li.cil.oc.api.internal.TextBuffer;
import li.cil.oc.api.internal.TextBuffer.ColorDepth;
import li.cil.oc.api.network.Component;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.SidedEnvironment;
import li.cil.oc.api.network.Visibility;

public final class IndustrialMonitor extends PoweredHardware implements RackVideo.Receiver, VgaCable.Panel {
   public IndustrialMonitor(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(IndustrialMonitor.class),bp,state);}
   final RackVideo rackVideo = new RackVideo();
   static final int WIDTH = 320;
   static final int HEIGHT = 100;
   private final ItemStackHandler inventory = new ItemStackHandler(0);
   private TextBuffer screen;
   private CompoundTag savedScreen;
   final PixelDisplay pixels = new PixelDisplay();
   int textScale = 1;
   private boolean initializeViewport;
   private boolean initializeColor;
   private BlockPos origin;
   int columns = 1;
   int rows = 1;
   private int neighborMask = -1;
   private final Set<Node> keyboardLinks = new HashSet<>();

   @Override
   public RackVideo video() {
      return this.rackVideo;
   }

   @Override
   public BlockPos displayOrigin() {
      return this.anchor();
   }

   void setConsoleScale(int scale) {
      if (this.textScale != scale) {
         this.textScale = scale;
         this.onNetworkJoined();
      }
   }

   TextBuffer screen() {
      if (this.screen == null && this.level != null) {
         this.screen = new IndustrialScreenBuffer(this);
         this.screen.setMaximumResolution(320, 100);
         this.screen.setAspectRatio(2.0, 1.0);
         this.screen.setEnergyCostPerTick(0.5);
         this.restoreDisplay();
      }

      return this.screen;
   }

   private void restoreDisplay() {
      if (this.savedScreen != null) {
         this.screen.loadData(this.savedScreen);
      }

      this.screen.setMaximumColorDepth(ColorDepth.EightBit);
      this.initializeViewport = !this.level.isClientSide
         && (this.savedScreen == null || !this.savedScreen.getBoolean("IndustrialFullViewportInitialized"));
      this.initializeColor = !this.level.isClientSide && (this.savedScreen == null || !this.savedScreen.getBoolean("IndustrialColorInitialized"));
   }

   private CompoundTag saveDisplay() {
      CompoundTag state = new CompoundTag();
      this.screen.saveData(state);
      state.putBoolean("IndustrialFullViewportInitialized", !this.initializeViewport);
      state.putBoolean("IndustrialColorInitialized", !this.initializeColor);
      return state;
   }

   public Node node() {
      TextBuffer buffer = this.screen();
      return buffer == null ? null : buffer.node();
   }

   Direction front() {
      return this.getBlockState().getValue(FacingHardwareBlock.FACING);
   }

   boolean keyboard(Direction side) {
      BlockEntity tile = this.level.getBlockEntity(this.worldPosition.relative(side));
      return tile instanceof SidedEnvironment
         && ForgeContent.key(tile.getBlockState().getBlock()) != null
         && "opencomputers:keyboard".equals(ForgeContent.key(tile.getBlockState().getBlock()).toString())
         && (
            this.level.isClientSide
               ? ((SidedEnvironment)tile).canConnect(side.getOpposite())
               : ((SidedEnvironment)tile).sidedNode(side.getOpposite()) != null
         );
   }

   Direction right() {
      return this.front().getCounterClockWise();
   }

   private BlockPos anchor() {
      return this.origin == null ? this.worldPosition : this.origin;
   }

   boolean isOrigin() {
      return this.worldPosition.equals(this.anchor());
   }

   IndustrialMonitor originMonitor() {
      return this.panel(this.anchor());
   }

   private IndustrialMonitor panel(BlockPos at) {
      if (this.getBlockState().getBlock() == IndustrialOC.CRT) {
         return this.worldPosition.equals(at) ? this : null;
      } else if (!this.level.hasChunkAt(at)) {
         return null;
      } else {
         BlockEntity tile = this.level.getBlockEntity(at);
         return tile instanceof IndustrialMonitor
               && !tile.isRemoved()
               && this.level.getBlockState(at).getBlock() == IndustrialOC.MONITOR
               && ((IndustrialMonitor)tile).front() == this.front()
            ? (IndustrialMonitor)tile
            : null;
      }
   }

   private int surroundings() {
      int mask = 0;

      for (Direction side : new Direction[]{this.right(), this.right().getOpposite(), Direction.UP, Direction.DOWN}) {
         if (this.panel(this.worldPosition.relative(side)) != null) {
            mask |= 1 << side.ordinal();
         }
      }

      return mask;
   }

   private void regroup() {
      Direction right = this.right();
      Comparator<BlockPos> order = Comparator.<BlockPos>comparingInt(Vec3i::getY)
         .thenComparingInt(p -> p.getX() * right.getNormal().getX() + p.getZ() * right.getNormal().getZ());
      SortedSet<BlockPos> remaining = new TreeSet<>(order);
      ArrayDeque<BlockPos> queue = new ArrayDeque<>();
      queue.add(this.worldPosition);

      while (!queue.isEmpty()) {
         BlockPos p = queue.remove();
         if (remaining.add(p)) {
            for (Direction side : new Direction[]{right, right.getOpposite(), Direction.UP, Direction.DOWN}) {
               BlockPos next = p.relative(side);
               if (!remaining.contains(next) && this.panel(next) != null) {
                  queue.add(next);
               }
            }
         }
      }

      int maxW = Math.max(1, API.config.getInt("misc.maxScreenWidth"));
      int maxH = Math.max(1, API.config.getInt("misc.maxScreenHeight"));

      while (!remaining.isEmpty()) {
         BlockPos base = remaining.first();
         int w = 1;
         int h = 1;

         while (w < maxW && remaining.contains(base.relative(right, w))) {
            w++;
         }

         while (h < maxH) {
            int x = 0;

            while (x < w && remaining.contains(base.above(h).relative(right, x))) {
               x++;
            }

            if (x != w) {
               break;
            }

            h++;
         }

         for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
               BlockPos at = base.above(y).relative(right, x);
               remaining.remove(at);
               IndustrialMonitor member = this.panel(at);
               member.neighborMask = member.surroundings();
               member.setWall(base, w, h);
            }
         }
      }
   }

   private void setWall(BlockPos base, int w, int h) {
      if (!base.equals(this.origin) || this.columns != w || this.rows != h) {
         this.origin = base;
         this.columns = w;
         this.rows = h;
         if (level != null && !level.isClientSide && getBlockState().hasProperty(MonitorBlock.INPUT)
               && getBlockState().getValue(MonitorBlock.INPUT) != isOrigin()) {
            level.setBlock(worldPosition, getBlockState().setValue(MonitorBlock.INPUT, isOrigin()), 2);
         }
         TextBuffer buffer = this.screen();
         if (buffer != null) {
            ((Component)buffer.node()).setVisibility(this.isOrigin() ? Visibility.Network : Visibility.None);
            buffer.setAspectRatio(this.isOrigin() ? w : 1.0, this.isOrigin() ? h : 1.0);
            buffer.setEnergyCostPerTick(this.isOrigin() ? 0.5 * w * h : 0.0);
         }

         this.onNetworkJoined();
      }
   }

   boolean hasKeyboard() {
      for (int y = 0; y < this.rows; y++) {
         for (int x = 0; x < this.columns; x++) {
            IndustrialMonitor member = this.panel(this.anchor().above(y).relative(this.right(), x));
            if (member != null) {
               for (Direction side : Direction.values()) {
                  if (member.keyboard(side)) {
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   private void updateKeyboardLinks() {
      Set<Node> wanted = new HashSet<>();
      if (this.isOrigin() && this.columns * this.rows > 1) {
         for (int y = 0; y < this.rows; y++) {
            for (int x = 0; x < this.columns; x++) {
               IndustrialMonitor member = this.panel(this.worldPosition.above(y).relative(this.right(), x));
               if (member != null && member != this) {
                  for (Direction side : Direction.values()) {
                     BlockPos at = member.worldPosition.relative(side);
                     if (!(this.worldPosition.distSqr(at) <= 1.0) && member.keyboard(side)) {
                        SidedEnvironment kb = (SidedEnvironment)this.level.getBlockEntity(at);
                        wanted.add(kb.sidedNode(side.getOpposite()));
                     }
                  }
               }
            }
         }
      }

      for (Node old : this.keyboardLinks) {
         if (!wanted.contains(old)) {
            this.node().disconnect(old);
         }
      }

      for (Node kb : wanted) {
         if (!this.keyboardLinks.contains(kb)) {
            this.node().connect(kb);
         }
      }

      this.keyboardLinks.clear();
      this.keyboardLinks.addAll(wanted);
   }

   public AABB getRenderBoundingBox() {
      return this.level != null && (this.columns != 1 || this.rows != 1)
         ? new AABB(this.worldPosition)
            .minmax(
               new AABB(
                  this.isOrigin() ? this.worldPosition.above(this.rows - 1).relative(this.right(), this.columns - 1) : this.worldPosition
               )
            )
         : new AABB(this.worldPosition);
   }

   @Override
   public Node sidedNode(Direction side) {
      return side == this.front() && !this.keyboard(side) ? null : this.node();
   }

   @Override
   public boolean canConnect(Direction side) {
      return side != this.front() || this.keyboard(side);
   }

   @Override
   void updateClient() {
      TextBuffer buffer = this.screen();
      if (buffer != null && buffer.canUpdate()) {
         buffer.update();
      }
   }

   @Override
   ItemStackHandler inventory() {
      return this.inventory;
   }

   @Override
   boolean accepts(int slot, ItemStack stack) {
      return false;
   }

   @Override
   void updateHardware() {
      if (this.isOrigin()) {
         this.rackVideo.tick(this);
      }

      if (this.initializeViewport && this.screen.node().address() != null) {
         this.screen.setResolution(320, 100);
         this.screen.setViewport(320, 100);
         this.initializeViewport = false;
         this.setChanged();
      }

      if (this.initializeColor && this.screen.node().address() != null) {
         this.screen.setColorDepth(ColorDepth.EightBit);
         this.initializeColor = false;
         this.setChanged();
      }

      if (this.neighborMask < 0 || this.level.getGameTime() % 10L == 0L) {
         if (this.surroundings() != this.neighborMask) {
            this.regroup();
         }

         this.updateKeyboardLinks();
      }

      if (this.screen != null && this.screen.canUpdate()) {
         this.screen.update();
      }
   }

   @Override
   void disconnectHardware() {
      if (this.screen != null) {
         this.savedScreen = this.saveDisplay();
         if (this.screen.node() != null) {
            this.screen.node().remove();
         }

         this.screen = null;
      }
   }

   @Override
   public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag tag) {
      super.writeData(tag);
      if (this.screen != null) {
         tag.put("Screen", this.saveDisplay());
      } else if (this.savedScreen != null) {
         tag.put("Screen", this.savedScreen);
      }

      return tag;
   }

   @Override
   public void load(CompoundTag tag) {
      super.load(tag);
      this.savedScreen = tag.contains("Screen", 10) ? tag.getCompound("Screen") : null;
      if (this.screen != null && this.savedScreen != null) {
         this.restoreDisplay();
      }
   }

   public ClientboundBlockEntityDataPacket getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public void onDataPacket(Connection network, ClientboundBlockEntityDataPacket packet) {
      if (packet.getTag().getBoolean("RackSignal")) {
         this.rackVideo.pixels.receive(packet.getTag());
      } else if (packet.getTag().getBoolean("PixelPatch")) {
         this.pixels.receive(packet.getTag());
      } else {
         this.handleUpdateTag(packet.getTag());
      }
   }

   @Override
   void onNetworkJoined() {
      BlockState state = this.level.getBlockState(this.worldPosition);
      this.level.sendBlockUpdated(this.worldPosition, state, state, 2);
   }

   public void handleUpdateTag(CompoundTag tag) {
      CrtDesk.receive(this, tag);
      super.handleUpdateTag(tag);
      this.rackVideo.pixels.receive(tag.getCompound("RackVideo"));
      this.pixels.receive(tag.getCompound("Scanout"));
      this.textScale = Math.max(1, Math.min(4, tag.getInt("TextScale")));
      BlockPos nextOrigin = WorldPosition.load(tag, "WallOrigin");
      boolean moved = !nextOrigin.equals(this.origin);
      this.origin = nextOrigin;
      if (moved && this.level != null && this.level.isClientSide) {
         this.level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);
      }

      this.columns = Math.max(1, tag.getInt("WallWidth"));
      this.rows = Math.max(1, tag.getInt("WallHeight"));
   }

   public CompoundTag getUpdateTag() {
      CompoundTag tag = this.writeData(new CompoundTag());
      tag.put("RackVideo", this.rackVideo.pixels.packet());
      tag.put("Scanout", this.pixels.packet());
      tag.putInt("TextScale", this.textScale);
      WorldPosition.save(tag, "WallOrigin", this.anchor());
      tag.putInt("WallWidth", this.columns);
      tag.putInt("WallHeight", this.rows);
      return CrtDesk.update(tag, this);
   }
}
