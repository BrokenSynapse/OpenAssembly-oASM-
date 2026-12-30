package dev.powertransport.api;

import net.minecraft.util.EnumFacing;

public interface LongEnergyPort {
   long receiveLong(EnumFacing var1, long var2, boolean var4);

   long extractLong(EnumFacing var1, long var2, boolean var4);
}
