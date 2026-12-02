package dev.powertransport.api;

import net.minecraft.util.EnumFacing;

/** Native energy transfers on the addressed face. Return an amount from zero to the requested amount. Simulation must leave state unchanged. */
public interface LongEnergyPort {
    long receiveLong(EnumFacing side, long amount, boolean simulate);

    long extractLong(EnumFacing side, long amount, boolean simulate);
}
