package dev.industrialoc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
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
      this.setRegistryName("industrialoc", name);
      this.func_149663_c("industrialoc." + name);
      this.func_149711_c(2.0F);
      if (!wide) {
         this.func_149647_a(CreativeTabs.field_78028_d);
      }
   }

   public TileEntity func_149915_a(World world, int meta) {
      return new PanelIO.Port(this.wide ? 3 : 1, this.layout);
   }

   public EnumBlockRenderType func_149645_b(IBlockState state) {
      return EnumBlockRenderType.MODEL;
   }

   public boolean func_149662_c(IBlockState state) {
      return false;
   }

   public boolean func_149686_d(IBlockState state) {
      return false;
   }

   public EnumPushReaction func_149656_h(IBlockState state) {
      return EnumPushReaction.BLOCK;
   }

   static EnumFacing right(EnumFacing front) {
      return front.func_176735_f();
   }

   @Override
   public IBlockState func_180642_a(World world, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer) {
      IBlockState state = super.func_180642_a(world, pos, side, x, y, z, meta, placer);
      return !this.console && side.func_176740_k().func_176722_c() ? state.func_177226_a(FACING, side) : state;
   }

   static AxisAlignedBB housing(EnumFacing front, boolean console) {
      if (console) {
         return new AxisAlignedBB(0.0, 0.0, 0.0, 1.0, 0.79, 1.0);
      } else {
         return switch (front) {
            case NORTH -> new AxisAlignedBB(0.0, 0.0, 0.8125, 1.0, 1.0, 1.0);
            case SOUTH -> new AxisAlignedBB(0.0, 0.0, 0.0, 1.0, 1.0, 0.1875);
            case EAST -> new AxisAlignedBB(0.0, 0.0, 0.0, 0.1875, 1.0, 1.0);
            default -> new AxisAlignedBB(0.8125, 0.0, 0.0, 1.0, 1.0, 1.0);
         };
      }
   }

   public AxisAlignedBB func_185496_a(IBlockState state, IBlockAccess world, BlockPos pos) {
      return housing((EnumFacing)state.func_177229_b(FACING), this.console);
   }

   private static RayTraceResult consoleHit(BlockPos pos, EnumFacing front, Vec3d start, Vec3d end) {
      Vec3d a = start.func_178786_a(pos.func_177958_n() + 0.5, pos.func_177956_o(), pos.func_177952_p() + 0.5);
      Vec3d b = end.func_178786_a(pos.func_177958_n() + 0.5, pos.func_177956_o(), pos.func_177952_p() + 0.5);
      Vec3d normal = new Vec3d(front.func_82601_c(), 1.0, front.func_82599_e());
      double limit = 0.62;
      double near = a.func_72430_b(normal);
      double far = b.func_72430_b(normal);
      if (!(near < limit) && !(far > limit) && near != far) {
         Vec3d hit = a.func_178787_e(b.func_178788_d(a).func_186678_a((near - limit) / (near - far)));
         EnumFacing right = right(front);
         double u = 0.5 + hit.field_72450_a * right.func_82601_c() + hit.field_72449_c * right.func_82599_e();
         double v = (hit.field_72448_b - 0.13) / DIAGONAL;
         return u >= 0.0 && u <= 1.0 && v >= 0.0 && v <= 1.0
            ? new RayTraceResult(hit.func_72441_c(pos.func_177958_n() + 0.5, pos.func_177956_o(), pos.func_177952_p() + 0.5), front, pos)
            : null;
      } else {
         return null;
      }
   }

   public RayTraceResult func_180636_a(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
      RayTraceResult hit = this.console ? consoleHit(pos, (EnumFacing)state.func_177229_b(FACING), start, end) : null;
      return hit != null ? hit : super.func_180636_a(state, world, pos, start, end);
   }

   private IBlockState wingState(EnumFacing front, int section) {
      return (this.console ? CONSOLE_WING : FLAT_WING).func_176203_a(front.func_176736_b() | (section > 0 ? 4 : 0));
   }

   public void func_180633_a(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack item) {
      if (!world.field_72995_K && this.wide) {
         EnumFacing front = (EnumFacing)state.func_177229_b(FACING);

         for (int section : new int[]{-1, 1}) {
            BlockPos target = pos.func_177967_a(right(front), section);
            if (!world.func_175623_d(target) || !world.func_180501_a(target, this.wingState(front, section), 3)) {
               world.func_175698_g(pos);
               return;
            }
         }
      }
   }

   public void func_180663_b(World world, BlockPos pos, IBlockState state) {
      if (!world.field_72995_K) {
         FireWire.broken(world, pos);
      }

      if (!world.field_72995_K && this.wide) {
         EnumFacing front = (EnumFacing)state.func_177229_b(FACING);

         for (int section : new int[]{-1, 1}) {
            BlockPos target = pos.func_177967_a(right(front), section);
            if (world.func_175667_e(target) && world.func_180495_p(target) == this.wingState(front, section)) {
               world.func_175698_g(target);
            }
         }
      }

      super.func_180663_b(world, pos, state);
   }

   private static boolean click(
      World world, BlockPos center, EnumFacing front, boolean console, int module, EnumHand hand, EnumFacing side, float x, float y, float z
   ) {
      if (hand == EnumHand.MAIN_HAND && side == front && world.func_175625_s(center) instanceof PanelIO.Port port) {
         EnumFacing var16 = right(front);
         double u = 0.5 + (x - 0.5) * var16.func_82601_c() + (z - 0.5) * var16.func_82599_e();
         double v = console ? (y - 0.13) / DIAGONAL : y;
         return console && Math.abs(y + (x - 0.5) * front.func_82601_c() + (z - 0.5) * front.func_82599_e() - 0.13 - 0.49) > 0.035
            ? false
            : port.click(module, u, v);
      } else {
         return false;
      }
   }

   public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      return click(world, pos, (EnumFacing)state.func_177229_b(FACING), this.console, this.wide ? 1 : 0, hand, side, x, y, z);
   }

   static final class Item extends ItemBlock {
      private final PanelIO panel;

      Item(PanelIO panel) {
         super(panel);
         this.panel = panel;
         this.setRegistryName(panel.getRegistryName());
      }

      public boolean placeBlockAt(
         ItemStack stack, EntityPlayer player, World world, BlockPos pos, EnumFacing side, float x, float y, float z, IBlockState state
      ) {
         if (this.panel.wide) {
            EnumFacing right = PanelIO.right((EnumFacing)state.func_177229_b(FacingHardwareBlock.FACING));

            for (int section : new int[]{-1, 1}) {
               BlockPos other = pos.func_177967_a(right, section);
               if (!world.func_175667_e(other)
                  || !world.func_175723_af().func_177746_a(other)
                  || world.func_189509_E(other)
                  || !world.func_175623_d(other)
                  || !world.func_175660_a(player, other)
                  || !player.func_175151_a(other, side, stack)) {
                  return false;
               }
            }
         }

         return super.placeBlockAt(stack, player, world, pos, side, x, y, z, state)
            && (world.field_72995_K || world.func_180495_p(pos).func_177230_c() == this.panel);
      }
   }

   public static final class Port extends ControlPeripheral implements ITickable {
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

      public Port() {
      }

      Port(int modules, String layout) {
         this.modules = modules;
         this.layout = layout;
      }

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
         } else if (this.field_145850_b.field_72995_K) {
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
            if (!this.field_145850_b.field_72995_K) {
               boolean pressed = this.buttons[index] > 0;
               this.buttons[index] = 4;
               if (!pressed) {
                  this.event(0, index, 0, 1);
               }
            }

            return true;
         } else if (u >= 0.69 && u <= 0.91 && v >= 0.4 && v <= 0.66) {
            if (!this.field_145850_b.field_72995_K) {
               this.levers[module] = this.levers[module] ^ 1;
               this.event(1, module, this.levers[module] ^ 1, this.levers[module]);
            }

            return true;
         } else if (v >= 0.18 && v <= 0.34 && u >= 0.1 && u <= 0.9) {
            int value = (int)Math.round((u - 0.1) * 15.0 / 0.8);
            if (!this.field_145850_b.field_72995_K && value != this.sliders[module]) {
               int before = this.sliders[module];
               this.sliders[module] = value;
               this.event(2, module, before, value);
            }

            return true;
         } else {
            return false;
         }
      }

      public void func_73660_a() {
         if (!this.field_145850_b.field_72995_K) {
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

      public AxisAlignedBB getRenderBoundingBox() {
         return new AxisAlignedBB(this.field_174879_c).func_72314_b(this.modules == 3 ? 1.0 : 0.0, 0.0, this.modules == 3 ? 1.0 : 0.0);
      }

      @Override
      public NBTTagCompound func_189517_E_() {
         NBTTagCompound tag = super.func_189517_E_();
         tag.func_82580_o("Events");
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

      public NBTTagCompound func_189515_b(NBTTagCompound tag) {
         super.func_189515_b(tag);
         tag.func_74768_a("Modules", this.modules);
         tag.func_74778_a("Layout", this.layout);
         tag.func_74783_a("Buttons", (int[])this.buttons.clone());
         tag.func_74783_a("Levers", (int[])this.levers.clone());
         tag.func_74783_a("Sliders", (int[])this.sliders.clone());
         tag.func_74783_a("Lights", (int[])this.lights.clone());

         for (int i = 0; i < this.modules; i++) {
            tag.func_74778_a("Text" + i, this.texts[i]);
         }

         for (int kind = 0; kind < this.labels.length; kind++) {
            for (int i = 0; i < this.labels[kind].length; i++) {
               if (this.labels[kind][i] != null) {
                  tag.func_74778_a("Label" + kind + "_" + i, this.labels[kind][i]);
               }
            }
         }

         tag.func_74772_a("Sequence", this.sequence);
         tag.func_74783_a("Events", (int[])this.history.clone());
         return tag;
      }

      public void func_145839_a(NBTTagCompound tag) {
         super.func_145839_a(tag);
         this.modules = tag.func_74762_e("Modules") == 3 ? 3 : 1;
         this.layout = tag.func_74764_b("Layout") ? tag.func_74779_i("Layout") : "mixed";
         restore(tag, "Buttons", this.buttons);
         restore(tag, "Levers", this.levers);
         restore(tag, "Sliders", this.sliders);
         restore(tag, "Lights", this.lights);

         for (int i = 0; i < this.modules; i++) {
            this.texts[i] = tag.func_74779_i("Text" + i);
         }

         for (int kind = 0; kind < this.labels.length; kind++) {
            for (int i = 0; i < this.labels[kind].length; i++) {
               this.labels[kind][i] = tag.func_74779_i("Label" + kind + "_" + i);
            }
         }

         this.sequence = Math.max(0L, tag.func_74763_f("Sequence"));
         restore(tag, "Events", this.history);
      }

      private static void restore(NBTTagCompound tag, String key, int[] values) {
         int[] saved = tag.func_74759_k(key);
         System.arraycopy(saved, 0, values, 0, Math.min(saved.length, values.length));
      }

      record Control(int kind, int index, double left, double bottom, double width, double height) {
         boolean contains(double u, double v) {
            return u >= this.left && u <= this.left + this.width && v >= this.bottom && v <= this.bottom + this.height;
         }
      }
   }

   static final class Wing extends Block {
      static final PropertyInteger SECTION = PropertyInteger.func_177719_a("section", 0, 7);
      final boolean console;

      Wing(boolean console) {
         super(Material.field_151573_f);
         this.console = console;
         this.func_149711_c(2.0F);
         this.setRegistryName("industrialoc", console ? "control_console_wing" : "control_panel_wing");
      }

      private int offset(IBlockState state) {
         return (this.func_176201_c(state) & 4) != 0 ? 1 : -1;
      }

      EnumFacing front(IBlockState state) {
         return EnumFacing.func_176731_b(this.func_176201_c(state) & 3);
      }

      BlockPos center(BlockPos pos, IBlockState state) {
         return pos.func_177967_a(PanelIO.right(this.front(state)), -this.offset(state));
      }

      protected BlockStateContainer func_180661_e() {
         return new BlockStateContainer(this, new IProperty[]{SECTION});
      }

      public int func_176201_c(IBlockState state) {
         return (Integer)state.func_177229_b(SECTION);
      }

      public IBlockState func_176203_a(int meta) {
         return this.func_176223_P().func_177226_a(SECTION, meta & 7);
      }

      public boolean func_149662_c(IBlockState state) {
         return false;
      }

      public boolean func_149686_d(IBlockState state) {
         return false;
      }

      public EnumPushReaction func_149656_h(IBlockState state) {
         return EnumPushReaction.BLOCK;
      }

      public int func_149745_a(Random random) {
         return 0;
      }

      public AxisAlignedBB func_185496_a(IBlockState state, IBlockAccess world, BlockPos pos) {
         return PanelIO.housing(this.front(state), this.console);
      }

      public RayTraceResult func_180636_a(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
         RayTraceResult hit = this.console ? PanelIO.consoleHit(pos, this.front(state), start, end) : null;
         return hit != null ? hit : super.func_180636_a(state, world, pos, start, end);
      }

      public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
         return PanelIO.click(world, this.center(pos, state), this.front(state), this.console, this.offset(state) + 1, hand, side, x, y, z);
      }

      public void func_180663_b(World world, BlockPos pos, IBlockState state) {
         if (!world.field_72995_K) {
            FireWire.broken(world, pos);
            BlockPos center = this.center(pos, state);
            if (world.func_175667_e(center)) {
               IBlockState anchor = world.func_180495_p(center);
               if (anchor.func_177230_c() instanceof PanelIO panel
                  && panel.wide
                  && panel.wingState((EnumFacing)anchor.func_177229_b(FacingHardwareBlock.FACING), this.offset(state)) == state) {
                  world.func_175655_b(center, true);
               }
            }
         }
      }
   }
}
