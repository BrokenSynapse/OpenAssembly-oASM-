package dev.powertransport.api;

import java.math.BigInteger;
import net.minecraft.util.EnumFacing;

/** Exact energy transfers of up to three unsigned 63-bit words in one call. */
public interface WideEnergyPort extends LongEnergyPort {
    BigInteger MAX_TRANSFER = BigInteger.ONE.shiftLeft(189).subtract(BigInteger.ONE);

    /** Returns the accepted portion of a nonnegative request. Simulation does not mutate state. */
    BigInteger receiveWide(EnumFacing side, BigInteger amount, boolean simulate);

    /** Returns the extracted portion of a nonnegative request. Simulation does not mutate state. */
    BigInteger extractWide(EnumFacing side, BigInteger amount, boolean simulate);
}
