package dev.industrialoc;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

/** Factory bin in permille. Stored with the physical part, including packed boards. */
final class SiliconPart extends Item {
    static final String BIN = "IOCFactoryBin";
    @Override public void onCreated(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote) bin(stack);
    }
    @Override public void addInformation(ItemStack stack,World world,java.util.List<String> lines,net.minecraft.client.util.ITooltipFlag flag){
        if(this==IndustrialOC.Z11){
            lines.add("100 MHz FSB | 2 CPU sockets | 16 DIMMs");
            lines.add("3 GPU or expansion slots + 2 expansion-only slots | 8 drives");
        }else if(this==IndustrialOC.PSY){
            lines.add("200 MHz (100 MHz x 2.0) | 8 cores / 32 threads | SMT4");
        }else if(this==IndustrialOC.TIMAX){
            lines.add("266 MHz (133 MHz x 2.0) | 2 cores / 4 threads | SMT2");
        }else if(this==IndustrialOC.BITMAX){
            lines.add("297 MHz (66 MHz x 4.5) | 1 core / 1 thread");
        }
    }
    static int bin(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        if (!tag.hasKey(BIN, 3)) tag.setInteger(BIN, ThreadLocalRandom.current().nextInt(750, 1251));
        return Math.max(750, Math.min(1250, tag.getInteger(BIN)));
    }
    static double cpuLoad(int base,double speed,int bin){
        if(speed<=1)return base*speed;
        // Most bins reach 1.4-2x at twice stock RF. The top two bins are outliers.
        double headroom=bin>=1249?16+(bin-1249)*4:0.4+0.6*(bin-750)/498.0;
        return base*(1+Math.pow((speed-1)/headroom,2));
    }
}
