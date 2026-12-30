package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent.Register;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.Mod.Instance;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.eventhandler.Event.Result;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.common.gameevent.TickEvent.WorldTickEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.registries.IForgeRegistry;

@Mod(
   modid = "industrialoc",
   name = "OpenAssembly (OAsm)",
   version = "1.0.17",
   acceptedMinecraftVersions = "[1.12.2]",
   dependencies = "after:opencomputers;required-after:powertransportapi@[1.0.0,2.0.0);after:redstoneflux"
)
@EventBusSubscriber(modid = "industrialoc")
public final class IndustrialOC {
   static final String ID = "industrialoc";
   static final boolean HAS_OC = Loader.isModLoaded("opencomputers");
   static final Block CABLE = ((Block)new BusCable().setRegistryName("industrialoc", "bus_cable"))
      .func_149663_c("industrialoc.bus_cable")
      .func_149647_a(CreativeTabs.field_78028_d);
   static final Block SPEAKER = ((Block)new Block(Material.field_151575_d).func_149711_c(1.5F).setRegistryName("industrialoc", "speaker"))
      .func_149663_c("industrialoc.speaker")
      .func_149647_a(CreativeTabs.field_78028_d);
   static final Block ADAPTER = ((Block)new PeripheralAdapterBlock().setRegistryName("industrialoc", "peripheral_adapter"))
      .func_149663_c("industrialoc.peripheral_adapter")
      .func_149711_c(2.0F)
      .func_149647_a(CreativeTabs.field_78028_d);
   static final ServerRack RACK = new SizedRack();
   static final DesktopCaseBlock MIDBOX = new DesktopCaseBlock("midbox", false);
   static final DesktopCaseBlock APOLLYON = new DesktopCaseBlock("ap_unit", true);
   static final SatelliteRelay SIR = new SatelliteRelay();
   static final RedstoneIO REDSTONE_IO = new RedstoneIO();
   static final PanelIO CONTROL_PANEL = new PanelIO("control_panel", false, false);
   static final PanelIO WIDE_CONTROL_PANEL = new PanelIO("wide_control_panel", true, false);
   static final PanelIO CONTROL_CONSOLE = new PanelIO("control_console", false, true);
   static final PanelIO WIDE_CONTROL_CONSOLE = new PanelIO("wide_control_console", true, true);
   static final PanelIO SLIDER_PANEL = new PanelIO("slider_panel", false, false, "sliders");
   static final PanelIO SWITCH_PANEL = new PanelIO("switch_panel", false, false, "switches");
   static final PanelIO SLIDER_CONSOLE = new PanelIO("slider_console", false, true, "sliders");
   static final PanelIO SWITCH_CONSOLE = new PanelIO("switch_console", false, true, "switches");
   static final GaugeDisplay ANALOG_GAUGE = new GaugeDisplay(false);
   static final GaugeDisplay BAR_GAUGE = new GaugeDisplay(true);
   static final Block CASE = (Block)(HAS_OC ? OcPlatform.block(0) : new NativeHardwareBlock(0));
   static final Block GPU_SERVER = HAS_OC ? OcPlatform.block(1) : null;
   static final Block FLOPPY = HAS_OC
      ? ((Block)new DriveBlock().setRegistryName("industrialoc", "floppy_drive"))
         .func_149663_c("industrialoc.floppy_drive")
         .func_149711_c(2.0F)
         .func_149647_a(CreativeTabs.field_78028_d)
      : null;
   static final Block STACK = HAS_OC ? ((Block)new DriveBlock().setRegistryName("industrialoc", "drive_stack")).func_149711_c(2.0F) : null;
   static final Block CDROM = new DriveBlock();
   static final Block MONITOR = (Block)(HAS_OC ? OcPlatform.block(3) : new NativeHardwareBlock(3));
   static final Item Z11 = item("ubermacro_z11");
   static final Item PSY = item("timax_psy_7915x");
   static final Item RACK_BOARD = item("rack_motherboard");
   static final Item S370 = item("socket370_board");
   static final Item BOARD = item("server_motherboard");
   static final Item INSTALL_CD = item("install_cd");
   static final Item BLANK_DISC = item("m_disc");
   static final Item SELENE_CD = item("openos_lts_cd");
   static final Item BD_DISC = item("bd_m_disc");
   static final Item CERBERUS_CD = item("cerberus_cd");
   static final Item BENCHMARK_CD = item("benchmark_cd");
   static final Item STITCH_CD = ((Item)new Item().setRegistryName("industrialoc", "stitch_cd")).func_77655_b("industrialoc.stitch_cd").func_77625_d(1);
   static final Item PYTHON_CD = item("python_cd");
   static final Item BURMESE_CD = item("burmese_cd");
   static final Item DEVKIT_CD = item("devkit_cd");
   static final Item LUA_CD = item("lua_cd");
   static final Item LEGACY_OPENOS_CD = item("openos_cd").func_77637_a(null);
   static final Item EEPROM = ((Item)new AssemblyEeprom().setRegistryName("industrialoc", "assembly_eeprom"))
      .func_77655_b("industrialoc.assembly_eeprom")
      .func_77625_d(1)
      .func_77637_a(CreativeTabs.field_78028_d);
   static final Item BITMAX = item("bitmax_z5");
   static final Item TIMAX = item("timax_s1540");
   static final Item BUFFERED = item("buffered_dimm");
   static final Item BUS = item("industrial_bus");
   static final Item RAM = item("memory_t4");
   static final Item RAM_PLUS = item("memory_t45");
   static final Item DRIVE = drive("drive_t4", 16, BootDrive.Model.BROWN);
   static final Item BROWN32 = drive("brown_32", 32, BootDrive.Model.BROWN);
   static final Item X30K = drive("magtech_x30k",24,BootDrive.Model.X30K);
   static final Item VELOCIREX = drive("velocirex", 12, BootDrive.Model.VELOCIREX);
   static final Item SIMTONGUE = drive("simtongue", 8, BootDrive.Model.SSD);
   static final Item GPU = graphics("graphics_t4", 4194304, 5242880, 1310720, 2, 50);
   static final Item GPU_8800 = graphics("ttx_8800", 786432, 655360, 163840, 3, 65);
   static final Item TITAN = graphics("ttx_titan_b", 12582912, 40894464, 4915200, 1, 0);
   static final Item QUINTO = graphics("ttx_quinto_bg100", 33554432, 81788928, 4669440, 2, 100);
   static final Item TITAN_S = graphics("ttx_titan_s", 12582912, 15728640, 3932160, 4, 75);
   static final Item TORR = computeGraphics("ttx_torr_t30", 25165824, 13369344, 3538944, 4, 80);
   static final Item TORR_B105 = computeGraphics("ttx_torr_b105", 50331648, 146402181, 6045696, 2, 83);
   static final Item VM_MEMORY = ((Item)(new Item() {
      public void func_150895_a(CreativeTabs tab, NonNullList<ItemStack> items) {
      }
   }).func_77655_b("industrialoc.vm_memory").setRegistryName("industrialoc", "vm_memory")).func_77625_d(1);
   @Instance("industrialoc")
   public static IndustrialOC instance;
   static final Block CRT = (Block)(HAS_OC ? new CrtMonitorBlock() : new CrtNativeHardwareBlock());
   static final Item TEN_CD = item("ten_cd");
   static final Item RW_DISC = item("cd_rw_disc");

   @SubscribeEvent
   public static void flushConsoleInput(WorldTickEvent event) {
      if (HAS_OC && event.phase == Phase.END && !event.world.field_72995_K) {
         OcPlatform.flush(event.world);
      }
   }

   static boolean isDisc(Item disc) {
      return disc == CERBERUS_CD
         || disc == BENCHMARK_CD
         || disc == RW_DISC
         || disc == TEN_CD
         || disc == PYTHON_CD
         || disc == BURMESE_CD
         || disc == BD_DISC
         || disc == DEVKIT_CD
         || disc == BLANK_DISC
         || disc == INSTALL_CD
         || disc == LUA_CD
         || disc == SELENE_CD
         || disc == LEGACY_OPENOS_CD;
   }

   static String media(ItemStack stack) {
      if (stack.func_77973_b() == TEN_CD) {
         return "ioc-ten";
      } else if (stack.func_77973_b() == PYTHON_CD) {
         return "ioc-python";
      } else if (stack.func_77973_b() == BURMESE_CD) {
         return "ioc-burmese";
      } else if (stack.func_77973_b() == CERBERUS_CD) {
         return "ioc-cerberus";
      } else if (stack.func_77973_b() == BENCHMARK_CD) {
         return "ioc-benchmark";
      } else if (stack.func_77973_b() == SELENE_CD) {
         return "ioc-selene";
      } else if (stack.func_77973_b() == DEVKIT_CD) {
         return "ioc-devkit";
      } else if (stack.func_77973_b() == LUA_CD) {
         return "ioc-lua551";
      } else if (stack.func_77973_b() == LEGACY_OPENOS_CD) {
         return "openos";
      } else {
         return stack.func_77942_o() ? stack.func_77978_p().func_74779_i("IndustrialMedia") : "";
      }
   }

   private static Item drive(String id, int mib, BootDrive.Model driveModel) {
      return ((Item)new BootDrive(mib, driveModel).setRegistryName("industrialoc", id))
         .func_77655_b("industrialoc." + id)
         .func_77625_d(1)
         .func_77637_a(CreativeTabs.field_78028_d);
   }

   private static Item computeGraphics(String id, int bytes, int bandwidth, int rasterSamples, int linkLimit, int additionalPercent) {
      GraphicsCard card = (GraphicsCard)graphics(id, bytes, bandwidth, rasterSamples, linkLimit, additionalPercent);
      card.displayOutput = false;
      return card;
   }

   private static Item graphics(String name, int bytes, int bandwidth, int rasterSamples, int limit, int additionalPercent) {
      return ((Item)new GraphicsCard(bytes, bandwidth, rasterSamples, limit, additionalPercent).setRegistryName("industrialoc", name))
         .func_77655_b("industrialoc." + name)
         .func_77625_d(1)
         .func_77637_a(CreativeTabs.field_78028_d);
   }

   private static Item item(String name) {
      Item hardware = (Item)(!name.equals("ubermacro_z11")
            && !name.equals("timax_psy_7915x")
            && !name.equals("rack_motherboard")
            && !name.equals("server_motherboard")
            && !name.equals("bitmax_z5")
            && !name.equals("timax_s1540")
            && !name.equals("socket370_board")
         ? new Item()
         : new SiliconPart());
      return ((Item)hardware.setRegistryName("industrialoc", name))
         .func_77655_b("industrialoc." + name)
         .func_77625_d(1)
         .func_77637_a(CreativeTabs.field_78028_d);
   }

   @EventHandler
   public void initialize(FMLPreInitializationEvent event) {
      ClientGrant.register();
      Outlet.init();
      GameRegistry.registerTileEntity(RackTile.class, new ResourceLocation("industrialoc", "server_rack"));
      GameRegistry.registerTileEntity(RackPowerTap.class, new ResourceLocation("industrialoc", "rack_power_tap"));
      GameRegistry.registerTileEntity(SatelliteRelay.Port.class, new ResourceLocation("industrialoc", "satellite_relay"));
      GameRegistry.registerTileEntity(RedstoneIO.Port.class, new ResourceLocation("industrialoc", "redstone_io"));
      GameRegistry.registerTileEntity(PanelIO.Port.class, new ResourceLocation("industrialoc", "panel_io"));
      GameRegistry.registerTileEntity(GaugeDisplay.Port.class, new ResourceLocation("industrialoc", "gauge_display"));
      RackInteractions.NET.registerMessage(RackDisplayKey.Handler.class, RackDisplayKey.class, 2, Side.SERVER);
      RackInteractions.NET.registerMessage(RackBiosFrame.Handler.class, RackBiosFrame.class, 1, Side.CLIENT);
      RackInteractions.NET.registerMessage(RackInteractions.Handler.class, RackInteractions.Aim.class, 0, Side.SERVER);
      MinecraftForge.EVENT_BUS.register(RackInteractions.class);
      RackInteractions.NET.registerMessage(FireWireSpans.Handler.class, FireWireSpans.class, 3, Side.CLIENT);
      MinecraftForge.EVENT_BUS.register(FireWireSpans.class);
      RackInteractions.NET.registerMessage(RackDisplayPointer.Handler.class, RackDisplayPointer.class, 4, Side.SERVER);
      AudioWire.init();
      IocClock.configure(ProfilePaths.configure(event.getSuggestedConfigurationFile()));
      if (HAS_OC) {
         OcPlatform.init(this);
      } else {
         NativeHardwareBlock.init(this);
      }

      if (event.getSide().isClient()) {
         try {
            Class<?> client = Class.forName(HAS_OC ? "dev.industrialoc.IndustrialClient" : "dev.industrialoc.NativeClient");
            MinecraftForge.EVENT_BUS.register(client);
            MinecraftForge.EVENT_BUS.register(Class.forName("dev.industrialoc.DiscPresentation"));
            MinecraftForge.EVENT_BUS.register(Class.forName("dev.industrialoc.FireWireRenderer"));
            MinecraftForge.EVENT_BUS.register(Class.forName("dev.industrialoc.ClientRecordDeck"));
         } catch (ClassNotFoundException var3) {
            throw new IllegalStateException(var3);
         }
      }
   }

   @EventHandler
   public void registerCompanion(FMLInitializationEvent event) {
      if (HAS_OC) {
         OcPlatform.companion();
      }
   }

   @SubscribeEvent
   public static void allowPhysicalReset(RightClickBlock event) {
      if (event.getEntityPlayer().func_70093_af()
         && event.getItemStack().func_77973_b() == Items.field_151121_aF
         && event.getWorld().func_180495_p(event.getPos()).func_177230_c() == CDROM
         && event.getUseBlock() != Result.DENY) {
         event.setUseBlock(Result.ALLOW);
      }

      if (event.getEntityPlayer().func_70093_af()
         && event.getItemStack().func_77973_b() == Items.field_151137_ax
         && event.getWorld().func_180495_p(event.getPos()).func_177230_c() == CASE
         && event.getUseBlock() != Result.DENY) {
         event.setUseBlock(Result.ALLOW);
      }
   }

   @SubscribeEvent
   public static void blocks(Register<Block> event) {
      Outlet.blocks(event);
      if (HAS_OC) {
         event.getRegistry().registerAll(new Block[]{FLOPPY, STACK});
      }

      event.getRegistry()
         .registerAll(new Block[]{ADAPTER, CABLE, SPEAKER, RACK, MIDBOX, APOLLYON, SIR, SatelliteRelay.PART, SatelliteRelay.MAST_PART, REDSTONE_IO});
      event.getRegistry()
         .registerAll(
            new Block[]{
               CONTROL_PANEL,
               WIDE_CONTROL_PANEL,
               CONTROL_CONSOLE,
               WIDE_CONTROL_CONSOLE,
               SLIDER_PANEL,
               SWITCH_PANEL,
               SLIDER_CONSOLE,
               SWITCH_CONSOLE,
               PanelIO.FLAT_WING,
               PanelIO.CONSOLE_WING,
               ANALOG_GAUGE,
               BAR_GAUGE
            }
         );
      event.getRegistry()
         .register(
            ((Block)CDROM.setRegistryName("industrialoc", "cdrom"))
               .func_149663_c("industrialoc.cdrom")
               .func_149711_c(2.0F)
               .func_149647_a(CreativeTabs.field_78028_d)
         );
      event.getRegistry()
         .register(((Block)CASE.setRegistryName("industrialoc", "case")).func_149663_c("industrialoc.case").func_149647_a(CreativeTabs.field_78028_d));
      if (HAS_OC) {
         event.getRegistry()
            .register(
               ((Block)GPU_SERVER.setRegistryName("industrialoc", "gpu_server"))
                  .func_149663_c("industrialoc.gpu_server")
                  .func_149647_a(CreativeTabs.field_78028_d)
            );
      }

      event.getRegistry()
         .register(
            ((Block)MONITOR.setRegistryName("industrialoc", "monitor"))
               .func_149663_c("industrialoc.monitor")
               .func_149711_c(2.0F)
               .func_149647_a(CreativeTabs.field_78028_d)
         );
      event.getRegistry()
         .register(
            ((Block)CRT.setRegistryName("industrialoc", "crt_monitor"))
               .func_149663_c("industrialoc.crt_monitor")
               .func_149711_c(2.0F)
               .func_149647_a(CreativeTabs.field_78028_d)
         );
   }

   @SubscribeEvent
   public static void items(Register<Item> event) {
      Outlet.items(event);
      IForgeRegistry var10000 = event.getRegistry();
      Item[] var10001 = new Item[]{
         new SatelliteRelayItem(SIR),
         (Item)new ItemBlock(RACK).setRegistryName(RACK.getRegistryName()),
         ServerRack.ONE,
         ServerRack.TWO,
         ServerRack.FOUR,
         ServerRack.SWITCH,
         ServerRack.PATCH,
         ServerRack.VGA,
         ServerRack.PERIPHERAL,
         CERBERUS_CD,
         BENCHMARK_CD,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         null,
         RW_DISC
      };
      var10001[29] = TEN_CD;
      var10001[11] = PYTHON_CD;
      var10001[12] = BURMESE_CD;
      var10001[13] = STITCH_CD;
      var10001[14] = BD_DISC;
      var10001[15] = DEVKIT_CD;
      var10001[16] = BLANK_DISC;
      var10001[17] = INSTALL_CD;
      var10001[18] = LUA_CD;
      var10001[19] = SELENE_CD;
      var10001[20] = LEGACY_OPENOS_CD;
      var10001[21] = VM_MEMORY;
      var10001[22] = (Item)new ItemBlock(CABLE).setRegistryName(CABLE.getRegistryName());
      var10001[23] = (Item)new ItemBlock(SPEAKER).setRegistryName(SPEAKER.getRegistryName());
      var10001[24] = (Item)new ItemBlock(ADAPTER).setRegistryName(ADAPTER.getRegistryName());
      var10001[25] = (Item)new ItemBlock(CDROM).setRegistryName(CDROM.getRegistryName());
      var10001[26] = (Item)new ItemBlock(CASE).setRegistryName(CASE.getRegistryName());
      var10001[27] = (Item)new ItemBlock(MONITOR).setRegistryName(MONITOR.getRegistryName());
      var10001[28] = (Item)new ItemBlock(CRT).setRegistryName(CRT.getRegistryName());
      var10000.registerAll(var10001);
      if (HAS_OC) {
         event.getRegistry().register((Item)new ItemBlock(FLOPPY).setRegistryName(FLOPPY.getRegistryName()));
      }

      if (HAS_OC) {
         event.getRegistry().register((Item)new ItemBlock(GPU_SERVER).setRegistryName(GPU_SERVER.getRegistryName()));
      }

      event.getRegistry().register((Item)new ItemBlock(REDSTONE_IO).setRegistryName(REDSTONE_IO.getRegistryName()));
      event.getRegistry()
         .registerAll(
            new Item[]{
               new PanelIO.Item(CONTROL_PANEL),
               new PanelIO.Item(WIDE_CONTROL_PANEL),
               new PanelIO.Item(CONTROL_CONSOLE),
               new PanelIO.Item(WIDE_CONTROL_CONSOLE),
               new PanelIO.Item(SLIDER_PANEL),
               new PanelIO.Item(SWITCH_PANEL),
               new PanelIO.Item(SLIDER_CONSOLE),
               new PanelIO.Item(SWITCH_CONSOLE),
               (Item)new ItemBlock(ANALOG_GAUGE).setRegistryName(ANALOG_GAUGE.getRegistryName()),
               (Item)new ItemBlock(BAR_GAUGE).setRegistryName(BAR_GAUGE.getRegistryName())
            }
         );
      HardwareItems.register(event.getRegistry());
   }

   static Block panelBlock(Block var0) {
      return var0 == CRT ? MONITOR : var0;
   }
}
