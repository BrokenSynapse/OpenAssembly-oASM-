package dev.industrialoc;



import li.cil.oc.api.Network;
import li.cil.oc.api.network.Visibility;
import li.cil.oc.api.prefab.TileEntityEnvironment;

public final class OcBusCable extends TileEntityEnvironment {
   public OcBusCable(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(OcBusCable.class),bp,state);
      this.node = Network.newNode(this, Visibility.Network).create();
   }
}
