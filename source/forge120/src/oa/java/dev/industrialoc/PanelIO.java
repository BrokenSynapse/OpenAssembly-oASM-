package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class PanelIO extends FacingHardwareBlock {
   static final PanelIO.Wing FLAT_WING = new PanelIO.Wing(false);
   static final PanelIO.Wing CONSOLE_WING = new PanelIO.Wing(true);
   static final double SLOPE_BASE = 0.13;
   static final double SLOPE_FRONT = 0.49;
   private static final double DIAGONAL = Math.sqrt(0.5);
   final boolean wide;
   final boolean console;
   final String layout;

   PanelIO(String name, boolean wide, boolean console) {
      this(name, wide, console, "mixed");
   }

   PanelIO(String name, boolean wide, boolean console, String layout) {
      this.wide = wide;
      this.console = console;
      this.layout = layout;
      ForgeContent.name(this, name);


      if (!wide) {

      }
   }


   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   public boolean isOpaqueCube(BlockState state) {
      return false;
   }

   public boolean isFullCube(BlockState state) {
      return false;
   }

   public PushReaction getPushReaction(BlockState state) {
      return PushReaction.BLOCK;
   }

   static Direction right(Direction front) {
      return front.getCounterClockWise();
   }

   @Override
   public BlockState getStateForPlacement(Level world, BlockPos pos, Direction side, float x, float y, float z, int meta, LivingEntity placer) {
      BlockState state = super.getStateForPlacement(world, pos, side, x, y, z, meta, placer);
      return !this.console && side.getAxis().isHorizontal() ? state.setValue(FACING, side) : state;
   }

   static AABB housing(Direction front, boolean console) {
      if (console) {
         return new AABB(0.0, 0.0, 0.0, 1.0, 0.79, 1.0);
      } else {
         return switch (front) {
            case NORTH -> new AABB(0.0, 0.0, 0.8125, 1.0, 1.0, 1.0);
            case SOUTH -> new AABB(0.0, 0.0, 0.0, 1.0, 1.0, 0.1875);
            case EAST -> new AABB(0.0, 0.0, 0.0, 0.1875, 1.0, 1.0);
            default -> new AABB(0.8125, 0.0, 0.0, 1.0, 1.0, 1.0);
         };
      }
   }

   public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
      return housing((Direction)state.getValue(FACING), this.console);
   }

   private static BlockHitResult consoleHit(BlockPos pos, Direction front, Vec3 start, Vec3 end) {
      Vec3 a = start.subtract(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
      Vec3 b = end.subtract(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
      Vec3 normal = new Vec3(front.getStepX(), 1.0, front.getStepZ());
      double limit = 0.62;
      double near = a.dot(normal);
      double far = b.dot(normal);
      if (!(near < limit) && !(far > limit) && near != far) {
         Vec3 hit = a.add(b.subtract(a).scale((near - limit) / (near - far)));
         Direction right = right(front);
         double u = 0.5 + hit.x * right.getStepX() + hit.z * right.getStepZ();
         double v = (hit.y - 0.13) / DIAGONAL;
         return u >= 0.0 && u <= 1.0 && v >= 0.0 && v <= 1.0
            ? new BlockHitResult(hit.add(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5), front, pos,false)
            : null;
      } else {
         return null;
      }
   }

   public BlockHitResult collisionRayTrace(BlockState state, Level world, BlockPos pos, Vec3 start, Vec3 end) {
      BlockHitResult hit = this.console ? consoleHit(pos, (Direction)state.getValue(FACING), start, end) : null;
      return hit != null ? hit : getShape(state,world,pos,net.minecraft.world.phys.shapes.CollisionContext.empty()).clip(start,end,pos);
   }

   private BlockState wingState(Direction front, int section) {
      return (this.console ? CONSOLE_WING : FLAT_WING).getStateFromMeta(front.get2DDataValue() | (section > 0 ? 4 : 0));
   }

   public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack item) {
      if (!world.isClientSide && this.wide) {
         Direction front = (Direction)state.getValue(FACING);

         for (int section : new int[]{-1, 1}) {
            BlockPos target = pos.relative(right(front), section);
            if (!world.isEmptyBlock(target) || !world.setBlock(target, this.wingState(front, section), 3)) {
               world.removeBlock(pos,false);
               return;
            }
         }
      }
   }

   public void breakBlock(Level world, BlockPos pos, BlockState state) {
      if (!world.isClientSide) {
         FireWire.broken(world, pos);
      }

      if (!world.isClientSide && this.wide) {
         Direction front = (Direction)state.getValue(FACING);

         for (int section : new int[]{-1, 1}) {
            BlockPos target = pos.relative(right(front), section);
            if (world.hasChunkAt(target) && world.getBlockState(target) == this.wingState(front, section)) {
               world.removeBlock(target,false);
            }
         }
      }

      super.breakBlock(world, pos, state);
   }

   private static boolean click(
      Level world, BlockPos center, Direction front, boolean console, int module, InteractionHand hand, Direction side, float x, float y, float z
   ) {
      if (hand == InteractionHand.MAIN_HAND && side == front && world.getBlockEntity(center) instanceof PanelIO.Port port) {
         Direction var16 = right(front);
         double u = 0.5 + (x - 0.5) * var16.getStepX() + (z - 0.5) * var16.getStepZ();
         double v = console ? (y - 0.13) / DIAGONAL : y;
         return console && Math.abs(y + (x - 0.5) * front.getStepX() + (z - 0.5) * front.getStepZ() - 0.13 - 0.49) > 0.035
            ? false
            : port.click(module, u, v);
      } else {
         return false;
      }
   }

   public boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      return click(world, pos, (Direction)state.getValue(FACING), this.console, this.wide ? 1 : 0, hand, side, x, y, z);
   }

   static final class Item extends BlockItem {
      private final PanelIO panel;

      Item(PanelIO panel) {
         super(panel,new net.minecraft.world.item.Item.Properties());
         this.panel = panel;
         ForgeContent.name(this, ForgeContent.key(panel));
      }

      @Override protected boolean placeBlock(net.minecraft.world.item.context.BlockPlaceContext ctx,BlockState state){
         Level world=ctx.getLevel(); BlockPos pos=ctx.getClickedPos(); Direction side=ctx.getClickedFace();
         Player player=ctx.getPlayer(); ItemStack stack=ctx.getItemInHand();
         if (this.panel.wide) {
            Direction right = PanelIO.right((Direction)state.getValue(FacingHardwareBlock.FACING));

            for (int section : new int[]{-1, 1}) {
               BlockPos other = pos.relative(right, section);
               if (!world.hasChunkAt(other)
                  || !world.getWorldBorder().isWithinBounds(other)
                  || world.isOutsideBuildHeight(other)
                  || !world.isEmptyBlock(other)
                  || !world.mayInteract(player, other)
                  || !player.mayUseItemAt(other, side, stack)) {
                  return false;
               }
            }
         }

         return super.placeBlock(ctx,state)
            && (world.isClientSide || world.getBlockState(pos).getBlock() == this.panel);
      }
   }

   public static final class Port extends ControlPeripheral {
      private static final int HISTORY = 64;
      static final String[] KINDS = new String[]{"button", "lever", "slider", "light"};
      private static final List<PanelIO.Port.Control> SLIDERS = grid(2, 0, 4, 1, 0.09, 0.85, 0.82, 0.179);
      private static final List<PanelIO.Port.Control> MIXED = mixed();
      private static final List<PanelIO.Port.Control> SWITCHES = grid(1, 0, 8, 4, 0.07, 0.84, 0.86, 0.324);
      private static final List<PanelIO.Port.Control> LAMPS = grid(3, 0, 8, 4, 0.07, 0.84, 0.86, 0.324);
      private static final List<String> METHODS = List.of(
         "getLayout",
         "getControl",
         "setLight",
         "getLight",
         "setText",
         "getText",
         "getEventCursor",
         "pollEvent",
         "setControlLabel",
         "getControlLabel",
         "setLayout"
      );
      int modules = 1;
      String layout = "mixed";
      final int[] buttons = new int[8];
      final int[] levers = new int[8];
      final int[] sliders = new int[4];
      final int[] lights = new int[12];
      final String[] texts = new String[]{"", "", ""};
      final String[][] labels = new String[][]{new String[8], new String[8], new String[4], new String[12]};
      private final int[] history = new int[256];
      private long sequence;

      public Port(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(Port.class),bp,state);PanelIO block=(PanelIO)state.getBlock();this.modules=block.wide?3:1;this.layout=block.layout;}

      private static List<PanelIO.Port.Control> grid(int kind, int offset, int count, int columns, double x, double top, double width, double step) {
         List<PanelIO.Port.Control> result = new ArrayList<>(count);
         double column = width / columns;

         for (int i = 0; i < count; i++) {
            result.add(
               new PanelIO.Port.Control(
                  kind, i + offset, x + i % columns * column + 0.013, top - (i / columns + 1) * step + 0.065, column - 0.026, step - 0.074
               )
            );
         }

         return List.copyOf(result);
      }

      private static List<PanelIO.Port.Control> mixed() {
         List<PanelIO.Port.Control> controls = new ArrayList<>(grid(2, 0, 2, 1, 0.09, 0.86, 0.82, 0.145));
         controls.addAll(grid(0, 0, 8, 4, 0.07, 0.56, 0.86, 0.224));
         return List.copyOf(controls);
      }

      List<PanelIO.Port.Control> controls() {
         String var1 = this.layout;

         return switch (var1) {
            case "sliders" -> SLIDERS;
            case "switches" -> SWITCHES;
            case "lights" -> LAMPS;
            default -> MIXED;
         };
      }

      private int count(int kind) {
         if (this.modules == 3) {
            return switch (kind) {
               case 0 -> 6;
               case 1, 2 -> 3;
               default -> 12;
            };
         } else {
            return (int)this.controls().stream().filter(c -> c.kind() == kind).count();
         }
      }

      String label(PanelIO.Port.Control control) {
         String value = this.labels[control.kind()][control.index()];
         return value == null ? "" : value;
      }

      private int kind(Object[] args) {
         String name = text(args, 0, 8, "control type");

         for (int i = 0; i < KINDS.length; i++) {
            if (KINDS[i].equals(name)) {
               return i;
            }
         }

         throw new IllegalArgumentException("Expected button, lever, slider, or light");
      }

      private boolean activate(PanelIO.Port.Control control, double u) {
         if (control.kind() == 3) {
            return false;
         } else if (this.level.isClientSide) {
            return true;
         } else {
            int i = control.index();
            switch (control.kind()) {
               case 0:
                  boolean pressed = this.buttons[i] > 0;
                  this.buttons[i] = 4;
                  if (!pressed) {
                     this.event(0, i, 0, 1);
                  }
                  break;
               case 1:
                  this.levers[i] = this.levers[i] ^ 1;
                  this.event(1, i, this.levers[i] ^ 1, this.levers[i]);
                  break;
               case 2:
                  int value = (int)Math.round((u - control.left()) / control.width() * 15.0);
                  if (value != this.sliders[i]) {
                     int before = this.sliders[i];
                     this.sliders[i] = value;
                     this.event(2, i, before, value);
                  }
            }

            return true;
         }
      }

      private void event(int kind, int index, int previous, int value) {
         int slot = (int)(this.sequence++ % 64L) * 4;
         this.history[slot] = kind;
         this.history[slot + 1] = index;
         this.history[slot + 2] = previous;
         this.history[slot + 3] = value;
         this.changed();
      }

      boolean click(int module, double u, double v) {
         if (module >= this.modules) {
            return false;
         } else if (this.modules == 1) {
            for (PanelIO.Port.Control control : this.controls()) {
               if (control.contains(u, v)) {
                  return this.activate(control, u);
               }
            }

            return false;
         } else if (v >= 0.43 && v <= 0.63 && u >= 0.1 && u <= 0.58) {
            int index = 2 * module + (u < 0.34 ? 0 : 1);
            if (!this.level.isClientSide) {
               boolean pressed = this.buttons[index] > 0;
               this.buttons[index] = 4;
               if (!pressed) {
                  this.event(0, index, 0, 1);
               }
            }

            return true;
         } else if (u >= 0.69 && u <= 0.91 && v >= 0.4 && v <= 0.66) {
            if (!this.level.isClientSide) {
               this.levers[module] = this.levers[module] ^ 1;
               this.event(1, module, this.levers[module] ^ 1, this.levers[module]);
            }

            return true;
         } else if (v >= 0.18 && v <= 0.34 && u >= 0.1 && u <= 0.9) {
            int value = (int)Math.round((u - 0.1) * 15.0 / 0.8);
            if (!this.level.isClientSide && value != this.sliders[module]) {
               int before = this.sliders[module];
               this.sliders[module] = value;
               this.event(2, module, before, value);
            }

            return true;
         } else {
            return false;
         }
      }

      public void tick() {
         if (!this.level.isClientSide) {
            for (int index = 0; index < this.buttons.length; index++) {
               if (this.buttons[index] > 0 && --this.buttons[index] == 0) {
                  this.event(0, index, 1, 0);
               }
            }
         }
      }

      @Override
      public String type() {
         return "panel_io";
      }

      public AABB getRenderBoundingBox() {
         return new AABB(this.worldPosition).inflate(this.modules == 3 ? 1.0 : 0.0, 0.0, this.modules == 3 ? 1.0 : 0.0);
      }

      @Override
      public CompoundTag getUpdateTag() {
         CompoundTag tag = super.getUpdateTag();
         tag.remove("Events");
         return tag;
      }

      @Override
      public Collection<String> methods() {
         return METHODS;
      }

      @Override
      public Object[] call(String method, Object[] args) {
         return switch (method) {
            case "getLayout" -> new Object[]{
               Map.of(
                  "modules",
                  this.modules,
                  "buttons",
                  this.count(0),
                  "levers",
                  this.count(1),
                  "sliders",
                  this.count(2),
                  "lights",
                  this.count(3),
                  "layout",
                  this.layout
               )
            };
            case "getControl" -> {
               int kind = this.kind(args);
               int index = integer(args, 1, 1, this.count(kind), KINDS[kind]) - 1;

               yield new Object[]{switch (kind) {
                  case 0 -> this.buttons[index] > 0 ? 1 : 0;
                  case 1 -> this.levers[index];
                  case 2 -> this.sliders[index];
                  default -> this.lights[index];
               }};
            }
            case "getLight" -> new Object[]{this.lights[integer(args, 0, 1, this.count(3), "light") - 1]};
            case "setLight" -> {
               int index = integer(args, 0, 1, this.count(3), "light") - 1;
               int color = integer(args, 1, 0, 16777215, "RGB color");
               if (this.lights[index] != color) {
                  this.lights[index] = color;
                  this.changed();
               }

               yield new Object[]{color};
            }
            case "getText" -> new Object[]{this.texts[integer(args, 0, 1, this.modules, "module") - 1]};
            case "setText" -> {
               int index = integer(args, 0, 1, this.modules, "module") - 1;
               String value = text(args, 1, 24, "panel text");
               if (!this.texts[index].equals(value)) {
                  this.texts[index] = value;
                  this.changed();
               }

               yield new Object[]{value};
            }
            case "getEventCursor" -> new Object[]{this.sequence};
            case "pollEvent" -> this.poll(args);
            case "getControlLabel", "setControlLabel" -> {
               int kind = this.kind(args);
               int index = integer(args, 1, 1, this.count(kind), KINDS[kind]) - 1;
               if (method.equals("setControlLabel")) {
                  String value = text(args, 2, 16, "control label");
                  if (!value.equals(this.labels[kind][index])) {
                     this.labels[kind][index] = value;
                     this.changed();
                  }
               }

               yield new Object[]{this.labels[kind][index] == null ? "" : this.labels[kind][index]};
            }
            case "setLayout" -> {
               String next = text(args, 0, 8, "layout");
               if (this.modules != 1 || !List.of("sliders", "mixed", "switches", "lights").contains(next)) {
                  throw new IllegalArgumentException("Expected sliders, mixed, switches, or lights on a single-block panel");
               }

               if (!this.layout.equals(next)) {
                  this.layout = next;
                  this.changed();
               }

               yield new Object[]{this.layout};
            }
            default -> throw new IllegalArgumentException("Unknown panel method: " + method);
         };
      }

      private Object[] poll(Object[] args) {
         double supplied = number(args, 0, "event cursor");
         long cursor = (long)supplied;
         if (cursor != supplied || cursor < 0L || cursor > this.sequence) {
            throw new IllegalArgumentException("Invalid event cursor");
         } else if (cursor == this.sequence) {
            return new Object[]{cursor};
         } else {
            long next = Math.max(cursor, this.sequence - 64L) + 1L;
            int slot = (int)((next - 1L) % 64L) * 4;

            String kind = switch (this.history[slot]) {
               case 0 -> "button";
               case 1 -> "lever";
               default -> "slider";
            };
            return new Object[]{next, "panel_changed", kind, this.history[slot + 1] + 1, this.history[slot + 2], this.history[slot + 3], next - cursor - 1L};
         }
      }

      public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag tag) {
         super.saveAdditional(tag);
         tag.putInt("Modules", this.modules);
         tag.putString("Layout", this.layout);
         tag.putIntArray("Buttons", (int[])this.buttons.clone());
         tag.putIntArray("Levers", (int[])this.levers.clone());
         tag.putIntArray("Sliders", (int[])this.sliders.clone());
         tag.putIntArray("Lights", (int[])this.lights.clone());

         for (int i = 0; i < this.modules; i++) {
            tag.putString("Text" + i, this.texts[i]);
         }

         for (int kind = 0; kind < this.labels.length; kind++) {
            for (int i = 0; i < this.labels[kind].length; i++) {
               if (this.labels[kind][i] != null) {
                  tag.putString("Label" + kind + "_" + i, this.labels[kind][i]);
               }
            }
         }

         tag.putLong("Sequence", this.sequence);
         tag.putIntArray("Events", (int[])this.history.clone());
         return tag;
      }

      public void load(CompoundTag tag) {
         super.load(tag);
         this.modules = tag.getInt("Modules") == 3 ? 3 : 1;
         this.layout = tag.contains("Layout") ? tag.getString("Layout") : "mixed";
         restore(tag, "Buttons", this.buttons);
         restore(tag, "Levers", this.levers);
         restore(tag, "Sliders", this.sliders);
         restore(tag, "Lights", this.lights);

         for (int i = 0; i < this.modules; i++) {
            this.texts[i] = tag.getString("Text" + i);
         }

         for (int kind = 0; kind < this.labels.length; kind++) {
            for (int i = 0; i < this.labels[kind].length; i++) {
               this.labels[kind][i] = tag.getString("Label" + kind + "_" + i);
            }
         }

         this.sequence = Math.max(0L, tag.getLong("Sequence"));
         restore(tag, "Events", this.history);
      }

      private static void restore(CompoundTag tag, String key, int[] values) {
         int[] saved = tag.getIntArray(key);
         System.arraycopy(saved, 0, values, 0, Math.min(saved.length, values.length));
      }

      record Control(int kind, int index, double left, double bottom, double width, double height) {
         boolean contains(double u, double v) {
            return u >= this.left && u <= this.left + this.width && v >= this.bottom && v <= this.bottom + this.height;
         }
      }
   }

   static final class Wing extends MachineBlock {
      static final IntegerProperty SECTION = IntegerProperty.create("section", 0, 7);
      final boolean console;

      Wing(boolean console) {
         super();
         this.console = console;

         ForgeContent.name(this, console ? "control_console_wing" : "control_panel_wing");
      }

      private int offset(BlockState state) {
         return (this.getMetaFromState(state) & 4) != 0 ? 1 : -1;
      }

      Direction front(BlockState state) {
         return Direction.from2DDataValue(this.getMetaFromState(state) & 3);
      }

      BlockPos center(BlockPos pos, BlockState state) {
         return pos.relative(PanelIO.right(this.front(state)), -this.offset(state));
      }

      protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
      builder.add(SECTION);
      }

      public int getMetaFromState(BlockState state) {
         return (Integer)state.getValue(SECTION);
      }

      public BlockState getStateFromMeta(int meta) {
         return this.defaultBlockState().setValue(SECTION, meta & 7);
      }

      public boolean isOpaqueCube(BlockState state) {
         return false;
      }

      public boolean isFullCube(BlockState state) {
         return false;
      }

      public PushReaction getPushReaction(BlockState state) {
         return PushReaction.BLOCK;
      }

      public int quantityDropped(Random random) {
         return 0;
      }

      public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
         return PanelIO.housing(this.front(state), this.console);
      }

      public BlockHitResult collisionRayTrace(BlockState state, Level world, BlockPos pos, Vec3 start, Vec3 end) {
         BlockHitResult hit = this.console ? PanelIO.consoleHit(pos, this.front(state), start, end) : null;
         return hit != null ? hit : getShape(state,world,pos,net.minecraft.world.phys.shapes.CollisionContext.empty()).clip(start,end,pos);
      }

      public boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
         return PanelIO.click(world, this.center(pos, state), this.front(state), this.console, this.offset(state) + 1, hand, side, x, y, z);
      }

      public void breakBlock(Level world, BlockPos pos, BlockState state) {
         if (!world.isClientSide) {
            FireWire.broken(world, pos);
            BlockPos center = this.center(pos, state);
            if (world.hasChunkAt(center)) {
               BlockState anchor = world.getBlockState(center);
               if (anchor.getBlock() instanceof PanelIO panel
                  && panel.wide
                  && panel.wingState((Direction)anchor.getValue(FacingHardwareBlock.FACING), this.offset(state)) == state) {
                  world.destroyBlock(center, true);
               }
            }
         }
      }
   }
}
