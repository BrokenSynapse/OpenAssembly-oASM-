package dev.industrialoc;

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
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraftforge.items.ItemStackHandler;

public final class IndustrialMonitor extends PoweredHardware implements RackVideo.Receiver, VgaCable.Panel {
   final RackVideo rackVideo = new RackVideo();
   static final int WIDTH = 320;
   static final int HEIGHT = 100;
   private final ItemStackHandler inventory = new ItemStackHandler(0);
   private TextBuffer screen;
   private NBTTagCompound savedScreen;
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
      if (this.screen == null && this.field_145850_b != null) {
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
         this.screen.load(this.savedScreen);
      }

      this.screen.setMaximumColorDepth(ColorDepth.EightBit);
      this.initializeViewport = !this.field_145850_b.field_72995_K
         && (this.savedScreen == null || !this.savedScreen.func_74767_n("IndustrialFullViewportInitialized"));
      this.initializeColor = !this.field_145850_b.field_72995_K && (this.savedScreen == null || !this.savedScreen.func_74767_n("IndustrialColorInitialized"));
   }

   private NBTTagCompound saveDisplay() {
      NBTTagCompound state = new NBTTagCompound();
      this.screen.save(state);
      state.func_74757_a("IndustrialFullViewportInitialized", !this.initializeViewport);
      state.func_74757_a("IndustrialColorInitialized", !this.initializeColor);
      return state;
   }

   public Node node() {
      TextBuffer buffer = this.screen();
      return buffer == null ? null : buffer.node();
   }

   EnumFacing front() {
      return (EnumFacing)this.field_145850_b.func_180495_p(this.field_174879_c).func_177229_b(FacingHardwareBlock.FACING);
   }

   boolean keyboard(EnumFacing side) {
      TileEntity tile = this.field_145850_b.func_175625_s(this.field_174879_c.func_177972_a(side));
      return tile instanceof SidedEnvironment
         && tile.func_145838_q().getRegistryName() != null
         && "opencomputers:keyboard".equals(tile.func_145838_q().getRegistryName().toString())
         && (
            this.field_145850_b.field_72995_K
               ? ((SidedEnvironment)tile).canConnect(side.func_176734_d())
               : ((SidedEnvironment)tile).sidedNode(side.func_176734_d()) != null
         );
   }

   EnumFacing right() {
      return this.front().func_176735_f();
   }

   private BlockPos anchor() {
      return this.origin == null ? this.field_174879_c : this.origin;
   }

   boolean isOrigin() {
      return this.field_174879_c.equals(this.anchor());
   }

   IndustrialMonitor originMonitor() {
      return this.panel(this.anchor());
   }

   private IndustrialMonitor panel(BlockPos at) {
      if (this.func_145838_q() == IndustrialOC.CRT) {
         return this.field_174879_c.equals(at) ? this : null;
      } else if (!this.field_145850_b.func_175667_e(at)) {
         return null;
      } else {
         TileEntity tile = this.field_145850_b.func_175625_s(at);
         return tile instanceof IndustrialMonitor
               && !tile.func_145837_r()
               && this.field_145850_b.func_180495_p(at).func_177230_c() == IndustrialOC.MONITOR
               && ((IndustrialMonitor)tile).front() == this.front()
            ? (IndustrialMonitor)tile
            : null;
      }
   }

   private int surroundings() {
      int mask = 0;

      for (EnumFacing side : new EnumFacing[]{this.right(), this.right().func_176734_d(), EnumFacing.UP, EnumFacing.DOWN}) {
         if (this.panel(this.field_174879_c.func_177972_a(side)) != null) {
            mask |= 1 << side.ordinal();
         }
      }

      return mask;
   }

   private void regroup() {
      EnumFacing right = this.right();
      Comparator<BlockPos> order = Comparator.<BlockPos>comparingInt(Vec3i::func_177956_o)
         .thenComparingInt(p -> p.func_177958_n() * right.func_176730_m().func_177958_n() + p.func_177952_p() * right.func_176730_m().func_177952_p());
      SortedSet<BlockPos> remaining = new TreeSet<>(order);
      ArrayDeque<BlockPos> queue = new ArrayDeque<>();
      queue.add(this.field_174879_c);

      while (!queue.isEmpty()) {
         BlockPos p = queue.remove();
         if (remaining.add(p)) {
            for (EnumFacing side : new EnumFacing[]{right, right.func_176734_d(), EnumFacing.UP, EnumFacing.DOWN}) {
               BlockPos next = p.func_177972_a(side);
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

         while (w < maxW && remaining.contains(base.func_177967_a(right, w))) {
            w++;
         }

         while (h < maxH) {
            int x = 0;

            while (x < w && remaining.contains(base.func_177981_b(h).func_177967_a(right, x))) {
               x++;
            }

            if (x != w) {
               break;
            }

            h++;
         }

         for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
               BlockPos at = base.func_177981_b(y).func_177967_a(right, x);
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
            IndustrialMonitor member = this.panel(this.anchor().func_177981_b(y).func_177967_a(this.right(), x));
            if (member != null) {
               for (EnumFacing side : EnumFacing.values()) {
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
               IndustrialMonitor member = this.panel(this.field_174879_c.func_177981_b(y).func_177967_a(this.right(), x));
               if (member != null && member != this) {
                  for (EnumFacing side : EnumFacing.values()) {
                     BlockPos at = member.field_174879_c.func_177972_a(side);
                     if (!(this.field_174879_c.func_177951_i(at) <= 1.0) && member.keyboard(side)) {
                        SidedEnvironment kb = (SidedEnvironment)this.field_145850_b.func_175625_s(at);
                        wanted.add(kb.sidedNode(side.func_176734_d()));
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

   public AxisAlignedBB getRenderBoundingBox() {
      return this.field_145850_b != null && (this.columns != 1 || this.rows != 1)
         ? new AxisAlignedBB(this.field_174879_c)
            .func_111270_a(
               new AxisAlignedBB(
                  this.isOrigin() ? this.field_174879_c.func_177981_b(this.rows - 1).func_177967_a(this.right(), this.columns - 1) : this.field_174879_c
               )
            )
         : new AxisAlignedBB(this.field_174879_c);
   }

   @Override
   public Node sidedNode(EnumFacing side) {
      return side == this.front() && !this.keyboard(side) ? null : this.node();
   }

   @Override
   public boolean canConnect(EnumFacing side) {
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
         this.func_70296_d();
      }

      if (this.initializeColor && this.screen.node().address() != null) {
         this.screen.setColorDepth(ColorDepth.EightBit);
         this.initializeColor = false;
         this.func_70296_d();
      }

      if (this.neighborMask < 0 || this.field_145850_b.func_82737_E() % 10L == 0L) {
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
   public NBTTagCompound func_189515_b(NBTTagCompound tag) {
      super.func_189515_b(tag);
      if (this.screen != null) {
         tag.func_74782_a("Screen", this.saveDisplay());
      } else if (this.savedScreen != null) {
         tag.func_74782_a("Screen", this.savedScreen);
      }

      return tag;
   }

   @Override
   public void func_145839_a(NBTTagCompound tag) {
      super.func_145839_a(tag);
      this.savedScreen = tag.func_150297_b("Screen", 10) ? tag.func_74775_l("Screen") : null;
      if (this.screen != null && this.savedScreen != null) {
         this.restoreDisplay();
      }
   }

   public SPacketUpdateTileEntity func_189518_D_() {
      return new SPacketUpdateTileEntity(this.field_174879_c, 0, this.func_189517_E_());
   }

   public void onDataPacket(NetworkManager network, SPacketUpdateTileEntity packet) {
      if (packet.func_148857_g().func_74767_n("RackSignal")) {
         this.rackVideo.pixels.receive(packet.func_148857_g());
      } else if (packet.func_148857_g().func_74767_n("PixelPatch")) {
         this.pixels.receive(packet.func_148857_g());
      } else {
         this.handleUpdateTag(packet.func_148857_g());
      }
   }

   @Override
   void onNetworkJoined() {
      IBlockState state = this.field_145850_b.func_180495_p(this.field_174879_c);
      this.field_145850_b.func_184138_a(this.field_174879_c, state, state, 2);
   }

   public void handleUpdateTag(NBTTagCompound tag) {
      CrtDesk.receive(this, tag);
      super.handleUpdateTag(tag);
      this.rackVideo.pixels.receive(tag.func_74775_l("RackVideo"));
      this.pixels.receive(tag.func_74775_l("Scanout"));
      this.textScale = Math.max(1, Math.min(4, tag.func_74762_e("TextScale")));
      BlockPos nextOrigin = WorldPosition.load(tag, "WallOrigin");
      boolean moved = !nextOrigin.equals(this.origin);
      this.origin = nextOrigin;
      if (moved && this.field_145850_b != null && this.field_145850_b.field_72995_K) {
         this.field_145850_b.func_175704_b(this.field_174879_c, this.field_174879_c);
      }

      this.columns = Math.max(1, tag.func_74762_e("WallWidth"));
      this.rows = Math.max(1, tag.func_74762_e("WallHeight"));
   }

   public NBTTagCompound func_189517_E_() {
      NBTTagCompound tag = this.func_189515_b(new NBTTagCompound());
      tag.func_74782_a("RackVideo", this.rackVideo.pixels.packet());
      tag.func_74782_a("Scanout", this.pixels.packet());
      tag.func_74768_a("TextScale", this.textScale);
      WorldPosition.save(tag, "WallOrigin", this.anchor());
      tag.func_74768_a("WallWidth", this.columns);
      tag.func_74768_a("WallHeight", this.rows);
      return CrtDesk.update(tag, this);
   }
}
