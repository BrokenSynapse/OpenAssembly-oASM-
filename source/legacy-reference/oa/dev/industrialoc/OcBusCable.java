package dev.industrialoc;

import li.cil.oc.api.Network;
import li.cil.oc.api.network.Visibility;
import li.cil.oc.api.prefab.TileEntityEnvironment;

public final class OcBusCable extends TileEntityEnvironment {
   public OcBusCable() {
      this.node = Network.newNode(this, Visibility.Network).create();
   }
}
