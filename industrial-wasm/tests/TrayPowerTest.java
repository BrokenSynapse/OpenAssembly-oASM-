package dev.industrialoc;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

public final class TrayPowerTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception {
        Bootstrap.register();
        java.lang.reflect.Field mods=net.minecraftforge.fml.common.Loader.class.getDeclaredField("namedMods");
        mods.setAccessible(true);mods.set(net.minecraftforge.fml.common.Loader.instance(),java.util.Collections.emptyMap());
        NativeGateTest.FixtureWorld world=new NativeGateTest.FixtureWorld(null){
            public net.minecraft.util.math.BlockPos getSpawnPoint(){return host;}
        };
        EntityPlayer player=new EntityPlayer(world,new GameProfile(UUID.randomUUID(),"DiscTest")){
            public boolean isSpectator(){return false;}
            public boolean isCreative(){return false;}
        };
        NativeTray tray=new NativeTray();
        DiscMenu menu=new DiscMenu(player,tray);
        player.inventory.setInventorySlotContents(9,new ItemStack(IndustrialOC.BLANK_DISC,3));
        check(!menu.transferStackInSlot(player,1).isEmpty());
        check(tray.disc.getCount()==1 && player.inventory.getStackInSlot(9).getCount()==2);
        check(menu.transferStackInSlot(player,1).isEmpty());
        check(!menu.transferStackInSlot(player,0).isEmpty() && tray.disc.isEmpty());
        player.inventory.setInventorySlotContents(9,new ItemStack(Items.STICK));
        check(menu.transferStackInSlot(player,1).isEmpty());
        menu.getSlot(0).putStack(new ItemStack(IndustrialOC.LUA_CD));
        check(menu.getSlot(0).decrStackSize(1).getItem()==IndustrialOC.LUA_CD && tray.disc.isEmpty());
        IndustrialCase host=new IndustrialCase();
        NBTTagCompound disk=new NBTTagCompound();disk.setInteger("DiskCores",1);disk.setBoolean("WasmSelected",true);
        disk.setUniqueId("CheckpointDrive",UUID.randomUUID());host.wasm.load(disk);
        host.setup();check(host.toggle().equals("Powered down"));
        for(int i=0;i<80;i++)host.updateHardware();
        check(!host.running() && !host.setupOpen());
        System.out.println("Manual and shift-click media, stacked media, wrong item and powered-off empty bay passed.");
    }
}
