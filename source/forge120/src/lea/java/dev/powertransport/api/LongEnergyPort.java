package dev.powertransport.api;
import net.minecraft.core.Direction;
public interface LongEnergyPort {
    long receiveLong(Direction side, long amount, boolean simulate);
    long extractLong(Direction side, long amount, boolean simulate);
}
