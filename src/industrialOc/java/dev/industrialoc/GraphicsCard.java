package dev.industrialoc;

import net.minecraft.item.Item;

/** Matching cards can share a scanout; each card mirrors the same video memory. */
final class GraphicsCard extends Item {
    final int vram,bandwidth,rasterSamples,linkLimit,additionalPercent;
    boolean displayOutput=true;
    GraphicsCard(int vram,int bandwidth,int rasterSamples,int limit,int additionalPercent){this.vram=vram;this.bandwidth=bandwidth;this.rasterSamples=rasterSamples;this.linkLimit=limit;this.additionalPercent=additionalPercent;}
    @Override @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    public void addInformation(net.minecraft.item.ItemStack stack,net.minecraft.world.World world,
            java.util.List<String> tooltip,net.minecraft.client.util.ITooltipFlag flag){
        if(this==IndustrialOC.GPU_8800){
            tooltip.add(net.minecraft.client.resources.I18n.format("industrialoc.8800.memory"));
            tooltip.add(net.minecraft.client.resources.I18n.format("industrialoc.8800.legend"));
            return;
        }
        tooltip.add(net.minecraft.client.resources.I18n.format(!displayOutput?"industrialoc.torr.memory":this==IndustrialOC.QUINTO?"industrialoc.quinto.memory":this==IndustrialOC.TITAN?"industrialoc.titan.memory":this==IndustrialOC.TITAN_S?"industrialoc.titans.memory":"industrialoc.680pi.memory"));
        if(this==IndustrialOC.TITAN){
            tooltip.add(net.minecraft.client.resources.I18n.format("industrialoc.titan.performance"));
        }
    }
}
