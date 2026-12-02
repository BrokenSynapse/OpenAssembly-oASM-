package dev.industrialoc;
import static dev.industrialoc.IndustrialOC.*;
import li.cil.oc.api.Driver;
import net.minecraft.block.Block;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.common.network.NetworkRegistry;
final class OcPlatform {
    static net.minecraft.tileentity.TileEntity cable(){return new OcBusCable();}
    static void flush(net.minecraft.world.World world){IndustrialCase.flushInput(world);}
    static Block block(int kind){switch(kind){case 0:return new HardwareBlock(false);case 1:return new HardwareBlock(true);case 2:return new OpticalDriveBlock();default:return new MonitorBlock();}}
    static net.minecraft.tileentity.TileEntity floppy(){return new OcFloppyTray();}
    static net.minecraft.tileentity.TileEntity optical(){return new OpticalTray();}
    static net.minecraft.tileentity.TileEntity stack(){return new PairedDrive();}
    static void init(IndustrialOC mod){
        GameRegistry.registerTileEntity(OcBusCable.class,new ResourceLocation(ID,"bus_cable"));
        GameRegistry.registerTileEntity(PairedDrive.class,new ResourceLocation(ID,"drive_stack"));
        GameRegistry.registerTileEntity(OcFloppyTray.class,new ResourceLocation(ID,"floppy_drive"));
        GameRegistry.registerTileEntity(OpticalTray.class, new ResourceLocation(ID, "cdrom"));
        GameRegistry.registerTileEntity(IndustrialCase.class, new ResourceLocation(ID, "case"));
        GameRegistry.registerTileEntity(GpuServer.class, new ResourceLocation(ID, "gpu_server"));
        GameRegistry.registerTileEntity(IndustrialMonitor.class, new ResourceLocation(ID, "monitor"));
        Driver.add(new HardwareDrivers.PartDriver(EEPROM, "eeprom"));
        Driver.add(new IndustrialRackServer.BoardDriver());
        Driver.add(new HardwareDrivers.ProcessorDriver(BITMAX));
        Driver.add(new HardwareDrivers.ProcessorDriver(TIMAX));
        Driver.add(new HardwareDrivers.RamDriver(BUFFERED,8192));
        Driver.add(new HardwareDrivers.BusDriver(BUS));
        Driver.add(new HardwareDrivers.RamDriver(RAM, 2048));
        Driver.add(new HardwareDrivers.RamDriver(RAM_PLUS, 4096));
        Driver.add(new HardwareDrivers.RamDriver(VM_MEMORY, -1));
        for(net.minecraft.item.Item drive:new net.minecraft.item.Item[]{DRIVE,BROWN32,VELOCIREX,SIMTONGUE}) Driver.add(new HardwareDrivers.DriveDriver(drive));
        Driver.add(new HardwareDrivers.PartDriver(TORR, li.cil.oc.api.driver.item.Slot.Card));
        for(net.minecraft.item.Item card:new net.minecraft.item.Item[]{GPU,GPU_8800,TITAN,QUINTO,TITAN_S})Driver.add(new HardwareDrivers.PartDriver(card, li.cil.oc.api.driver.item.Slot.Card) {
            @Override public li.cil.oc.api.network.ManagedEnvironment createEnvironment(net.minecraft.item.ItemStack stack,
                    li.cil.oc.api.network.EnvironmentHost host) {
                return new IndustrialGraphics();
            }
        });
        NetworkRegistry.INSTANCE.registerGuiHandler(mod, new HardwareMenu.Handler());
    }

    static void companion() {
        li.cil.oc.api.Items.registerFloppy("OpenAssembly Companion", net.minecraft.item.EnumDyeColor.GRAY,
                () -> li.cil.oc.api.FileSystem.asReadOnly(li.cil.oc.api.FileSystem.fromClass(
                        IndustrialOC.class, ID, "industrial_pair")), true);
    }

}
