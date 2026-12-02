package dev.industrialoc;

import li.cil.oc.api.Driver;
import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.registry.GameRegistry;

@Mod(modid = IndustrialOC.ID, name = "OpenAssembly (oASM)", version = "1.0.0", acceptedMinecraftVersions = "[1.12.2]",
        dependencies = "after:opencomputers;required-after:powertransportapi@[1.0.0,2.0.0);after:redstoneflux")
@Mod.EventBusSubscriber(modid = IndustrialOC.ID)
public final class IndustrialOC {
    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public static void flushConsoleInput(net.minecraftforge.fml.common.gameevent.TickEvent.WorldTickEvent event) {
        if(HAS_OC && event.phase==net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END && !event.world.isRemote)
            OcPlatform.flush(event.world);
    }

    static final String ID = "industrialoc";
    static final boolean HAS_OC=net.minecraftforge.fml.common.Loader.isModLoaded("opencomputers");
    static final Block CABLE=new BusCable().setRegistryName(ID,"bus_cable").setUnlocalizedName(ID+".bus_cable").setCreativeTab(CreativeTabs.REDSTONE);
    static final Block SPEAKER=new Block(net.minecraft.block.material.Material.WOOD).setHardness(1.5f).setRegistryName(ID,"speaker").setUnlocalizedName(ID+".speaker").setCreativeTab(CreativeTabs.REDSTONE);
    static final Block ADAPTER=new PeripheralAdapterBlock()
            .setRegistryName(ID,"peripheral_adapter").setUnlocalizedName(ID+".peripheral_adapter")
            .setHardness(2).setCreativeTab(CreativeTabs.REDSTONE);
    static final ServerRack RACK=new ServerRack();
    static final SatelliteRelay SIR=new SatelliteRelay();
    static final RedstoneIO REDSTONE_IO=new RedstoneIO();
    static final PanelIO CONTROL_PANEL=new PanelIO("control_panel",false,false);
    static final PanelIO WIDE_CONTROL_PANEL=new PanelIO("wide_control_panel",true,false);
    static final PanelIO CONTROL_CONSOLE=new PanelIO("control_console",false,true);
    static final PanelIO WIDE_CONTROL_CONSOLE=new PanelIO("wide_control_console",true,true);
    static final PanelIO SLIDER_PANEL=new PanelIO("slider_panel",false,false,"sliders");
    static final PanelIO SWITCH_PANEL=new PanelIO("switch_panel",false,false,"switches");
    static final PanelIO SLIDER_CONSOLE=new PanelIO("slider_console",false,true,"sliders");
    static final PanelIO SWITCH_CONSOLE=new PanelIO("switch_console",false,true,"switches");
    static final GaugeDisplay ANALOG_GAUGE=new GaugeDisplay(false);
    static final GaugeDisplay BAR_GAUGE=new GaugeDisplay(true);
    static final Block CASE=HAS_OC?OcPlatform.block(0):new NativeHardwareBlock(0);
    static final Block GPU_SERVER=HAS_OC?OcPlatform.block(1):null;
    static final Block FLOPPY=HAS_OC?new DriveBlock().setRegistryName(ID,"floppy_drive").setUnlocalizedName(ID+".floppy_drive").setHardness(2).setCreativeTab(CreativeTabs.REDSTONE):null;
    static final Block STACK=HAS_OC?new DriveBlock().setRegistryName(ID,"drive_stack").setHardness(2):null;
    static final Block CDROM=new DriveBlock();
    static final Block MONITOR=HAS_OC?OcPlatform.block(3):new NativeHardwareBlock(3);
    static final Item Z11=item("ubermacro_z11"), PSY=item("timax_psy_7915x");
    static final Item RACK_BOARD=item("rack_motherboard");
    static final Item S370 = item("socket370_board");
    static final Item BOARD = item("server_motherboard");
    static final Item INSTALL_CD = item("install_cd");
    static final Item BLANK_DISC = item("m_disc");
    static final Item SELENE_CD = item("openos_lts_cd");
    static final Item BD_DISC=item("bd_m_disc");
    static final Item CERBERUS_CD=item("cerberus_cd");
    static final Item BENCHMARK_CD=item("benchmark_cd");
    // Keep the old registry entry so saved inventories retain the retired disc.
    static final Item STITCH_CD = new Item().setRegistryName(ID, "stitch_cd")
            .setUnlocalizedName(ID + ".stitch_cd").setMaxStackSize(1);
    static final Item PYTHON_CD = item("python_cd");
    static final Item BURMESE_CD = item("burmese_cd");
    static final Item DEVKIT_CD = item("devkit_cd");
    static final Item LUA_CD = item("lua_cd");
    // Preserve the registry ID of discs already present in saved inventories.
    static final Item LEGACY_OPENOS_CD = item("openos_cd").setCreativeTab(null);
    static boolean isDisc(Item disc) { return disc == CERBERUS_CD || disc == BENCHMARK_CD || disc == PYTHON_CD || disc == BURMESE_CD || disc == BD_DISC || disc == DEVKIT_CD || disc == BLANK_DISC || disc == INSTALL_CD || disc == LUA_CD || disc == SELENE_CD || disc == LEGACY_OPENOS_CD; }
    static String media(net.minecraft.item.ItemStack stack) {
        if (stack.getItem() == PYTHON_CD) return "ioc-python";
        if (stack.getItem() == BURMESE_CD) return "ioc-burmese";
        if (stack.getItem() == CERBERUS_CD) return "ioc-cerberus";
        if (stack.getItem() == BENCHMARK_CD) return "ioc-benchmark";
        if (stack.getItem() == SELENE_CD) return "ioc-selene";
        if (stack.getItem() == DEVKIT_CD) return "ioc-devkit";
        if (stack.getItem() == LUA_CD) return "ioc-lua551";
        if (stack.getItem() == LEGACY_OPENOS_CD) return "openos";
        return stack.hasTagCompound() ? stack.getTagCompound().getString("IndustrialMedia") : "";
    }
    static final Item EEPROM = new AssemblyEeprom().setRegistryName(ID, "assembly_eeprom").setUnlocalizedName(ID + ".assembly_eeprom").setMaxStackSize(1).setCreativeTab(CreativeTabs.REDSTONE);
    static final Item BITMAX=item("bitmax_z5"), TIMAX=item("timax_s1540"), BUFFERED=item("buffered_dimm");
    @SubscribeEvent
    public static void migrateLegacyCpu(RegistryEvent.MissingMappings<Item> event) {
        for (RegistryEvent.MissingMappings.Mapping<Item> mapping : event.getMappings()) {
            if (new ResourceLocation(ID, "industrial_cpu").equals(mapping.key)) mapping.remap(BITMAX);
        }
    }
    static final Item BUS = item("industrial_bus");
    static final Item RAM = item("memory_t4");
    static final Item RAM_PLUS = item("memory_t45");
    static final Item DRIVE = drive("drive_t4",16,BootDrive.Model.BROWN);
    static final Item BROWN32 = drive("brown_32",32,BootDrive.Model.BROWN);
    static final Item VELOCIREX = drive("velocirex",12,BootDrive.Model.VELOCIREX);
    static final Item SIMTONGUE = drive("simtongue",8,BootDrive.Model.SSD);
    private static Item drive(String id,int mib,BootDrive.Model driveModel){
        return new BootDrive(mib,driveModel).setRegistryName(ID,id).setUnlocalizedName(ID+"."+id).setMaxStackSize(1).setCreativeTab(CreativeTabs.REDSTONE);
    }
    static final Item GPU = graphics("graphics_t4",PixelGpu.T4_BYTES,5<<20,1310720,2,50);
    static final Item GPU_8800 = graphics("ttx_8800",768<<10,(5<<20)/6,1310720/6,1,0);
    static final Item TITAN = graphics("ttx_titan_b",12<<20,39<<20,4915200,1,0);
    static final Item QUINTO = graphics("ttx_quinto_bg100",32<<20,78<<20,4669440,2,100);
    static final Item TITAN_S = graphics("ttx_titan_s",12<<20,15<<20,3932160,4,75);
    static final Item TORR = torr();
    private static Item torr(){
        GraphicsCard card=(GraphicsCard)graphics("ttx_torr_t30",24<<20,13369344,3538944,4,80);
        card.displayOutput=false;
        return card;
    }
    private static Item graphics(String name,int bytes,int bandwidth,int rasterSamples,int limit,int additionalPercent){
        return new GraphicsCard(bytes,bandwidth,rasterSamples,limit,additionalPercent).setRegistryName(ID,name).setUnlocalizedName(ID+"."+name).setMaxStackSize(1).setCreativeTab(CreativeTabs.REDSTONE);
    }
    static final Item VM_MEMORY = new Item() {
        @Override public void getSubItems(CreativeTabs tab, net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> items) {}
    }.setUnlocalizedName(ID + ".vm_memory").setRegistryName(ID, "vm_memory").setMaxStackSize(1);

    @Mod.Instance(ID)
    public static IndustrialOC instance;

    private static Item item(String name) {
        Item hardware = name.equals("ubermacro_z11") || name.equals("timax_psy_7915x") || name.equals("rack_motherboard") || name.equals("server_motherboard") || name.equals("bitmax_z5") || name.equals("timax_s1540") || name.equals("socket370_board") ? new SiliconPart() : new Item();
        return hardware.setRegistryName(ID, name).setUnlocalizedName(ID + "." + name)
                .setMaxStackSize(1).setCreativeTab(CreativeTabs.REDSTONE);
    }

    @Mod.EventHandler
    public void initialize(FMLPreInitializationEvent event) {
        net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(RackTile.class,new ResourceLocation(ID,"server_rack"));
        net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(RackPowerTap.class,new ResourceLocation(ID,"rack_power_tap"));
        net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(SatelliteRelay.Port.class,new ResourceLocation(ID,"satellite_relay"));
        net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(RedstoneIO.Port.class,new ResourceLocation(ID,"redstone_io"));
        net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(PanelIO.Port.class,new ResourceLocation(ID,"panel_io"));
        net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(GaugeDisplay.Port.class,new ResourceLocation(ID,"gauge_display"));
        RackInteractions.NET.registerMessage(RackDisplayKey.Handler.class,RackDisplayKey.class,2,net.minecraftforge.fml.relauncher.Side.SERVER);
        RackInteractions.NET.registerMessage(RackBiosFrame.Handler.class,RackBiosFrame.class,1,net.minecraftforge.fml.relauncher.Side.CLIENT);
        RackInteractions.NET.registerMessage(RackInteractions.Handler.class,RackInteractions.Aim.class,0,net.minecraftforge.fml.relauncher.Side.SERVER);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(RackInteractions.class);
        RackInteractions.NET.registerMessage(FireWireSpans.Handler.class,FireWireSpans.class,3,net.minecraftforge.fml.relauncher.Side.CLIENT);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(FireWireSpans.class);
        RackInteractions.NET.registerMessage(RackDisplayPointer.Handler.class,RackDisplayPointer.class,4,net.minecraftforge.fml.relauncher.Side.SERVER);
        AudioWire.init();
        IocClock.configure(event.getSuggestedConfigurationFile());
        if(HAS_OC) OcPlatform.init(this);
        else NativeHardwareBlock.init(this);
        if(event.getSide().isClient()) {
            try {
                Class<?> client=Class.forName(HAS_OC?"dev.industrialoc.IndustrialClient":"dev.industrialoc.NativeClient");
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(client);
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(Class.forName("dev.industrialoc.DiscPresentation"));
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(Class.forName("dev.industrialoc.FireWireRenderer"));
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(Class.forName("dev.industrialoc.ClientRecordDeck"));
            } catch(ClassNotFoundException error){throw new IllegalStateException(error);}
        }
    }
    @Mod.EventHandler public void registerCompanion(FMLInitializationEvent event){if(HAS_OC)OcPlatform.companion();}
    @SubscribeEvent
    public static void allowPhysicalReset(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntityPlayer().isSneaking() && event.getItemStack().getItem()==net.minecraft.init.Items.PAPER
                && event.getWorld().getBlockState(event.getPos()).getBlock()==CDROM
                && event.getUseBlock()!=net.minecraftforge.fml.common.eventhandler.Event.Result.DENY)
            event.setUseBlock(net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW);
        if (event.getEntityPlayer().isSneaking() && event.getItemStack().getItem() == net.minecraft.init.Items.REDSTONE
                && event.getWorld().getBlockState(event.getPos()).getBlock() == CASE
                && event.getUseBlock() != net.minecraftforge.fml.common.eventhandler.Event.Result.DENY)
            event.setUseBlock(net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW);
    }

    @SubscribeEvent
    public static void blocks(RegistryEvent.Register<Block> event) {
        if(HAS_OC)event.getRegistry().registerAll(FLOPPY,STACK);
        event.getRegistry().registerAll(ADAPTER,CABLE,SPEAKER,RACK,SIR,SatelliteRelay.PART,SatelliteRelay.MAST_PART,REDSTONE_IO);
        event.getRegistry().registerAll(CONTROL_PANEL,WIDE_CONTROL_PANEL,CONTROL_CONSOLE,WIDE_CONTROL_CONSOLE,
                SLIDER_PANEL,SWITCH_PANEL,SLIDER_CONSOLE,SWITCH_CONSOLE,
                PanelIO.FLAT_WING,PanelIO.CONSOLE_WING,ANALOG_GAUGE,BAR_GAUGE);
        event.getRegistry().register(CDROM.setRegistryName(ID, "cdrom").setUnlocalizedName(ID + ".cdrom").setHardness(2).setCreativeTab(CreativeTabs.REDSTONE));
        event.getRegistry().register(CASE.setRegistryName(ID, "case").setUnlocalizedName(ID + ".case").setCreativeTab(CreativeTabs.REDSTONE));
        if(HAS_OC) event.getRegistry().register(GPU_SERVER.setRegistryName(ID, "gpu_server").setUnlocalizedName(ID + ".gpu_server").setCreativeTab(CreativeTabs.REDSTONE));
        event.getRegistry().register(MONITOR.setRegistryName(ID, "monitor").setUnlocalizedName(ID + ".monitor")
                .setHardness(2).setCreativeTab(CreativeTabs.REDSTONE));
    }

    @SubscribeEvent
    public static void items(RegistryEvent.Register<Item> event) {
        event.getRegistry().registerAll(new SatelliteRelayItem(SIR),new ItemBlock(RACK).setRegistryName(RACK.getRegistryName()),ServerRack.ONE,ServerRack.TWO,ServerRack.FOUR,ServerRack.SWITCH,ServerRack.PATCH,ServerRack.VGA,ServerRack.PERIPHERAL,Z11,PSY,RACK_BOARD,BITMAX,TIMAX,BUFFERED,S370, BOARD, CERBERUS_CD, BENCHMARK_CD, PYTHON_CD, BURMESE_CD, STITCH_CD, BD_DISC, DEVKIT_CD, BLANK_DISC, INSTALL_CD, LUA_CD, SELENE_CD, LEGACY_OPENOS_CD, EEPROM, BUS, RAM, RAM_PLUS, DRIVE, BROWN32, VELOCIREX, SIMTONGUE, GPU, GPU_8800, TITAN, QUINTO, TITAN_S, TORR, VM_MEMORY,
                new ItemBlock(CABLE).setRegistryName(CABLE.getRegistryName()),new ItemBlock(SPEAKER).setRegistryName(SPEAKER.getRegistryName()),
                new ItemBlock(ADAPTER).setRegistryName(ADAPTER.getRegistryName()),
                new ItemBlock(CDROM).setRegistryName(CDROM.getRegistryName()),
                new ItemBlock(CASE).setRegistryName(CASE.getRegistryName()),
                new ItemBlock(MONITOR).setRegistryName(MONITOR.getRegistryName()));
        if(HAS_OC)event.getRegistry().register(new ItemBlock(FLOPPY).setRegistryName(FLOPPY.getRegistryName()));
        if(HAS_OC)event.getRegistry().register(new ItemBlock(GPU_SERVER).setRegistryName(GPU_SERVER.getRegistryName()));
        event.getRegistry().register(new ItemBlock(REDSTONE_IO).setRegistryName(REDSTONE_IO.getRegistryName()));
        event.getRegistry().registerAll(new PanelIO.Item(CONTROL_PANEL),new PanelIO.Item(WIDE_CONTROL_PANEL),
                new PanelIO.Item(CONTROL_CONSOLE),new PanelIO.Item(WIDE_CONTROL_CONSOLE),
                new PanelIO.Item(SLIDER_PANEL),new PanelIO.Item(SWITCH_PANEL),
                new PanelIO.Item(SLIDER_CONSOLE),new PanelIO.Item(SWITCH_CONSOLE),
                new ItemBlock(ANALOG_GAUGE).setRegistryName(ANALOG_GAUGE.getRegistryName()),
                new ItemBlock(BAR_GAUGE).setRegistryName(BAR_GAUGE.getRegistryName()));
    }
}
