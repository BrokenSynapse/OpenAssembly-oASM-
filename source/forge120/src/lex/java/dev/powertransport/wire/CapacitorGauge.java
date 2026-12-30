package dev.powertransport.wire;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import static dev.powertransport.wire.WireClient.*;

final class CapacitorGauge implements BlockEntityRenderer<CapacitorTile> {
    static final Vec3 CENTER=new Vec3(.5,.5,.5);
    public void render(CapacitorTile tile,float pt,PoseStack ps,MultiBufferSource buf,int light,int overlay){
        var world=tile.getLevel();var pos=tile.getBlockPos();var block=tile.getBlockState().getBlock();
        for(Direction d:Direction.values()){
            if(world.getBlockState(pos.relative(d)).is(block))continue;
            var right=d.getAxis().isVertical()?Direction.EAST:d.getCounterClockWise();
            var down=d.getAxis().isVertical()?(d==Direction.UP?Direction.SOUTH:Direction.NORTH):Direction.DOWN;
            int mask=CapacitorPanels.edges(world,pos,block,d,right,down);
            if(mask!=15)plane(ps,buf.getBuffer(texture("capacitor_panel_"+mask)),d,CENTER.add(unit(d).scale(.5004)),unit(right).scale(.5),unit(down).scale(-.5),0xffffff,LevelRenderer.getLightColor(world,pos.relative(d)),overlay,0);
        }
        for(var part:tile.gaugeParts){
            var d=part.face;var up=unit(part.direction);var cross=up.cross(unit(d));
            for(int i=0;i<3;i++){
                double hi=i==2?Math.min(part.to,part.fill):part.to;
                if(hi<=part.from)continue;
                double w=i==0?.092:i==1?.070:.056;
                var mat=i<2?surface:texture("capacitor_molten_fill"+(tile.tier()==0?"":"_"+(tile.tier()+1)));
                var c=CENTER.add(unit(d).scale(.501+i*.001)).add(up.scale((part.from+hi-1)/2));
                plane(ps,buf.getBuffer(mat),d,c,cross.scale(w),up.scale((hi-part.from)*.5),i==0?4869202:i==1?1578778:0xffffff,i==2?LightTexture.FULL_BRIGHT:LevelRenderer.getLightColor(world,pos.relative(d)),overlay,i==2?(world.getGameTime()%80+pt)/80f:0);
            }
        }
    }
}
