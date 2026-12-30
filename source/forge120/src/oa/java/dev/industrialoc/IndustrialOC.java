package dev.industrialoc;

import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;

import net.minecraftforge.event.TickEvent.LevelTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.eventbus.api.Event.Result;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;







@Mod("industrialoc")
@EventBusSubscriber(modid = "industrialoc")
public final class IndustrialOC {
   static final String ID = "industrialoc";
   static final boolean HAS_OC = ModList.get().isLoaded("opencomputers");
   static Block CABLE;
   static Block SPEAKER;
   static Block ADAPTER;
   static ServerRack RACK;
   static DesktopCaseBlock MIDBOX;
   static DesktopCaseBlock APOLLYON;
   static SatelliteRelay SIR;
   static RedstoneIO REDSTONE_IO;
   static PanelIO CONTROL_PANEL;
   static PanelIO WIDE_CONTROL_PANEL;
   static PanelIO CONTROL_CONSOLE;
   static PanelIO WIDE_CONTROL_CONSOLE;
   static PanelIO SLIDER_PANEL;
   static PanelIO SWITCH_PANEL;
   static PanelIO SLIDER_CONSOLE;
   static PanelIO SWITCH_CONSOLE;
   static GaugeDisplay ANALOG_GAUGE;
   static GaugeDisplay BAR_GAUGE;
   static Block CASE;
   static Block GPU_SERVER;
   static Block FLOPPY;
   static Block STACK;
   static Block CDROM;
   static Block MONITOR;
   static Item Z11;
   static Item PSY;
   static Item RACK_BOARD;
   static Item S370;
   static Item BOARD;
   static Item INSTALL_CD;
   static Item BLANK_DISC;
   static Item SELENE_CD;
   static Item BD_DISC;
   static Item CERBERUS_CD;
   static Item BENCHMARK_CD;
   static Item STITCH_CD;
   static Item PYTHON_CD;
   static Item BURMESE_CD;
   static Item DEVKIT_CD;
   static Item LUA_CD;
   static Item LEGACY_OPENOS_CD;
   static Item EEPROM;
   static Item BITMAX;
   static Item TIMAX;
   static Item BUFFERED;
   static Item BUS;
   static Item RAM;
   static Item RAM_PLUS;
   static Item DRIVE;
   static Item BROWN32;
   static Item VELOCIREX;
   static Item X30K;
   static Item SIMTONGUE;
   static Item GPU;
   static Item GPU_8800;
   static Item TITAN;
   static Item QUINTO;
   static Item TITAN_S;
   static Item TORR;
   static Item TORR_B105;
   static Item VM_MEMORY;

   public static IndustrialOC instance;
   static Block CRT;
   static Item TEN_CD;
   static Item RW_DISC;

   @SubscribeEvent
   public static void flushConsoleInput(LevelTickEvent event) {
      if (HAS_OC && event.phase == Phase.END && !event.level.isClientSide) {
         OcPlatform.flush(event.level);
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
      if (stack.getItem() == TEN_CD) {
         return "ioc-ten";
      } else if (stack.getItem() == PYTHON_CD) {
         return "ioc-python";
      } else if (stack.getItem() == BURMESE_CD) {
         return "ioc-burmese";
      } else if (stack.getItem() == CERBERUS_CD) {
         return "ioc-cerberus";
      } else if (stack.getItem() == BENCHMARK_CD) {
         return "ioc-benchmark";
      } else if (stack.getItem() == SELENE_CD) {
         return "ioc-selene";
      } else if (stack.getItem() == DEVKIT_CD) {
         return "ioc-devkit";
      } else if (stack.getItem() == LUA_CD) {
         return "ioc-lua551";
      } else if (stack.getItem() == LEGACY_OPENOS_CD) {
         return "openos";
      } else {
         return stack.hasTag() ? stack.getTag().getString("IndustrialMedia") : "";
      }
   }

   private static Item drive(String id, int mib, BootDrive.Model driveModel) {
      return ((Item)ForgeContent.name(new BootDrive(mib, driveModel),id));
   }

   private static Item computeGraphics(String id, int bytes, int bandwidth, int rasterSamples, int linkLimit, int additionalPercent) {
      GraphicsCard card = (GraphicsCard)graphics(id, bytes, bandwidth, rasterSamples, linkLimit, additionalPercent);
      card.displayOutput = false;
      return card;
   }

   private static Item graphics(String name, int bytes, int bandwidth, int rasterSamples, int limit, int additionalPercent) {
      return ((Item)ForgeContent.name(new GraphicsCard(bytes, bandwidth, rasterSamples, limit, additionalPercent),name));
   }

   private static Item item(String name) {
      Item hardware = (Item)(!name.equals("ubermacro_z11")
            && !name.equals("timax_psy_7915x")
            && !name.equals("rack_motherboard")
            && !name.equals("server_motherboard")
            && !name.equals("bitmax_z5")
            && !name.equals("timax_s1540")
            && !name.equals("socket370_board")
         ? new PartItem()
         : new SiliconPart());
      return ((Item)ForgeContent.name(hardware,name));
   }

   public IndustrialOC() {
      instance=this;
      var bus=net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus();
      bus.addListener(ForgeContent::register);
      bus.addListener(this::registerCompanion);
      ClientGrant.register();







      RackInteractions.NET.registerMessage(new RackDisplayKey.Handler(), RackDisplayKey.class, RackDisplayKey::new, 2, Dist.DEDICATED_SERVER);
      RackInteractions.NET.registerMessage(new RackBiosFrame.Handler(), RackBiosFrame.class, RackBiosFrame::new, 1, Dist.CLIENT);
      RackInteractions.NET.registerMessage(new RackInteractions.Handler(), RackInteractions.Aim.class, RackInteractions.Aim::new, 0, Dist.DEDICATED_SERVER);
      MinecraftForge.EVENT_BUS.register(RackInteractions.class);
      RackInteractions.NET.registerMessage(new FireWireSpans.Handler(), FireWireSpans.class, FireWireSpans::new, 3, Dist.CLIENT);
      MinecraftForge.EVENT_BUS.register(FireWireSpans.class);
      RackInteractions.NET.registerMessage(new RackDisplayPointer.Handler(), RackDisplayPointer.class, RackDisplayPointer::new, 4, Dist.DEDICATED_SERVER);
      AudioWire.init();
      IocClock.configure(ProfilePaths.configure(net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve("OpenAssembly.cfg").toFile()));
      if (HAS_OC) {
         
      } else {
         NativeHardwareBlock.init(this);
      }

      if (net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient()) {
         try {
            Class<?> client = Class.forName(HAS_OC ? "dev.industrialoc.IndustrialClient" : "dev.industrialoc.NativeClient");
            MinecraftForge.EVENT_BUS.register(client);
            
            MinecraftForge.EVENT_BUS.register(Class.forName("dev.industrialoc.FireWireRenderer"));
            MinecraftForge.EVENT_BUS.register(Class.forName("dev.industrialoc.ClientRecordDeck"));
         } catch (ClassNotFoundException var3) {
            throw new IllegalStateException(var3);
         }
      }
   }

   public void registerCompanion(net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent event) {
      if (HAS_OC) {
         event.enqueueWork(()->{Outlet.init();OcPlatform.init(this);OcPlatform.companion();});
      }
   }

   @SubscribeEvent
   public static void allowPhysicalReset(RightClickBlock event) {
      if (event.getEntity().isShiftKeyDown()
         && event.getItemStack().getItem() == Items.PAPER
         && event.getLevel().getBlockState(event.getPos()).getBlock() == CDROM
         && event.getUseBlock() != Result.DENY) {
         event.setUseBlock(Result.ALLOW);
      }

      if (event.getEntity().isShiftKeyDown()
         && event.getItemStack().getItem() == Items.REDSTONE
         && event.getLevel().getBlockState(event.getPos()).getBlock() == CASE
         && event.getUseBlock() != Result.DENY) {
         event.setUseBlock(Result.ALLOW);
      }
   }

   public static void blocks(ForgeContent.Entries<Block> event) {
      CABLE = ((Block)ForgeContent.name(new BusCable(),"bus_cable"));
      SPEAKER = ((Block)ForgeContent.name(new Block(Block.Properties.of().strength(1.5f)), "speaker"));
      ADAPTER = ((Block)ForgeContent.name(new PeripheralAdapterBlock(),"peripheral_adapter"));
      RACK = new SizedRack();
      MIDBOX = new DesktopCaseBlock("midbox", false);
      APOLLYON = new DesktopCaseBlock("ap_unit", true);
      SIR = new SatelliteRelay();
      REDSTONE_IO = new RedstoneIO();
      CONTROL_PANEL = new PanelIO("control_panel", false, false);
      WIDE_CONTROL_PANEL = new PanelIO("wide_control_panel", true, false);
      CONTROL_CONSOLE = new PanelIO("control_console", false, true);
      WIDE_CONTROL_CONSOLE = new PanelIO("wide_control_console", true, true);
      SLIDER_PANEL = new PanelIO("slider_panel", false, false, "sliders");
      SWITCH_PANEL = new PanelIO("switch_panel", false, false, "switches");
      SLIDER_CONSOLE = new PanelIO("slider_console", false, true, "sliders");
      SWITCH_CONSOLE = new PanelIO("switch_console", false, true, "switches");
      ANALOG_GAUGE = new GaugeDisplay(false);
      BAR_GAUGE = new GaugeDisplay(true);
      CASE = (Block)(HAS_OC ? OcPlatform.block(0) : new NativeHardwareBlock(0));
      GPU_SERVER = HAS_OC ? OcPlatform.block(1) : null;
      FLOPPY = HAS_OC
      ? ((Block)ForgeContent.name(new DriveBlock(),"floppy_drive"))
      : null;
      STACK = HAS_OC ? ((Block)ForgeContent.name(new DriveBlock(),"drive_stack")) : null;
      CDROM = new DriveBlock();
      MONITOR = (Block)(HAS_OC ? OcPlatform.block(3) : new NativeHardwareBlock(3));
      CRT = (Block)(HAS_OC ? new CrtMonitorBlock() : new CrtNativeHardwareBlock());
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
            ((Block)ForgeContent.name(CDROM,"cdrom"))
         );
      event.getRegistry()
         .register(((Block)ForgeContent.name(CASE,"case")));
      if (HAS_OC) {
         event.getRegistry()
            .register(
               ((Block)ForgeContent.name(GPU_SERVER,"gpu_server"))
            );
      }

      event.getRegistry()
         .register(
            ((Block)ForgeContent.name(MONITOR,"monitor"))
         );
      event.getRegistry()
         .register(
            ((Block)ForgeContent.name(CRT,"crt_monitor"))
         );
   }

   public static void items(ForgeContent.Entries<Item> event) {
      Z11 = item("ubermacro_z11");
      PSY = item("timax_psy_7915x");
      RACK_BOARD = item("rack_motherboard");
      S370 = item("socket370_board");
      BOARD = item("server_motherboard");
      INSTALL_CD = item("install_cd");
      BLANK_DISC = item("m_disc");
      SELENE_CD = item("openos_lts_cd");
      BD_DISC = item("bd_m_disc");
      CERBERUS_CD = item("cerberus_cd");
      BENCHMARK_CD = item("benchmark_cd");
      STITCH_CD = ((Item)ForgeContent.name(new PartItem(),"stitch_cd"));
      PYTHON_CD = item("python_cd");
      BURMESE_CD = item("burmese_cd");
      DEVKIT_CD = item("devkit_cd");
      LUA_CD = item("lua_cd");
      LEGACY_OPENOS_CD = item("openos_cd");
      EEPROM = ((Item)ForgeContent.name(new AssemblyEeprom(),"assembly_eeprom"));
      BITMAX = item("bitmax_z5");
      TIMAX = item("timax_s1540");
      BUFFERED = item("buffered_dimm");
      BUS = item("industrial_bus");
      RAM = item("memory_t4");
      RAM_PLUS = item("memory_t45");
      DRIVE = drive("drive_t4", 16, BootDrive.Model.BROWN);
      BROWN32 = drive("brown_32", 32, BootDrive.Model.BROWN);
      VELOCIREX = drive("velocirex", 12, BootDrive.Model.VELOCIREX);
      X30K = drive("magtech_x30k", 24, BootDrive.Model.X30K);
      SIMTONGUE = drive("simtongue", 8, BootDrive.Model.SSD);
      GPU = graphics("graphics_t4", 4194304, 5242880, 1310720, 2, 50);
      GPU_8800 = graphics("ttx_8800", 786432, 655360, 163840, 3, 65);
      TITAN = graphics("ttx_titan_b", 12582912, 40894464, 4915200, 1, 0);
      QUINTO = graphics("ttx_quinto_bg100", 33554432, 81788928, 4669440, 2, 100);
      TITAN_S = graphics("ttx_titan_s", 12582912, 15728640, 3932160, 4, 75);
      TORR = computeGraphics("ttx_torr_t30", 25165824, 13369344, 3538944, 4, 80);
      TORR_B105 = computeGraphics("ttx_torr_b105", 50331648, 146402181, 6045696, 2, 83);
      VM_MEMORY = ForgeContent.name(new PartItem(),"vm_memory");
      TEN_CD = item("ten_cd");
      RW_DISC = item("cd_rw_disc");
      ServerRack.modules();FloppyMedia.disks();
      Outlet.items(event);
      ForgeContent.Entries var10000 = event.getRegistry();
      Item[] var10001 = new Item[]{
         new SatelliteRelayItem(SIR),
         (Item)ForgeContent.blockItem(RACK),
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
      var10001[22] = (Item)ForgeContent.blockItem(CABLE);
      var10001[23] = (Item)ForgeContent.blockItem(SPEAKER);
      var10001[24] = (Item)ForgeContent.blockItem(ADAPTER);
      var10001[25] = (Item)ForgeContent.blockItem(CDROM);
      var10001[26] = (Item)ForgeContent.blockItem(CASE);
      var10001[27] = (Item)ForgeContent.blockItem(MONITOR);
      var10001[28] = (Item)ForgeContent.blockItem(CRT);
      var10000.registerAll(var10001);
      if (HAS_OC) {
         event.getRegistry().register((Item)ForgeContent.blockItem(FLOPPY));
      }

      if (HAS_OC) {
         event.getRegistry().register((Item)ForgeContent.blockItem(GPU_SERVER));
      }

      event.getRegistry().register((Item)ForgeContent.blockItem(REDSTONE_IO));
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
               (Item)ForgeContent.blockItem(ANALOG_GAUGE),
               (Item)ForgeContent.blockItem(BAR_GAUGE)
            }
         );
      event.registerAll(Z11,PSY,RACK_BOARD,S370,BOARD,BITMAX,TIMAX,BUFFERED,RAM,RAM_PLUS);
      HardwareItems.register(event.getRegistry());
   }

   static Block panelBlock(Block var0) {
      return var0 == CRT ? MONITOR : var0;
   }
}
