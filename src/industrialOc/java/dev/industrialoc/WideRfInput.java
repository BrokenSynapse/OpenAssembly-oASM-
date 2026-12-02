package dev.industrialoc;

import dev.powertransport.api.WideEnergyPort;
import java.math.BigInteger;
import net.minecraft.util.EnumFacing;

/** Adapts a bounded RF input to long and wide power transports. */
interface WideRfInput extends WideEnergyPort {
    int acceptRf(EnumFacing side, int amount, boolean simulate);

    @Override
    default long receiveLong(EnumFacing side, long amount, boolean simulate) {
        return amount <= 0 ? 0 : acceptRf(side, (int) Math.min(amount, Integer.MAX_VALUE), simulate);
    }

    @Override
    default BigInteger receiveWide(EnumFacing side, BigInteger amount, boolean simulate) {
        if (amount == null || amount.signum() <= 0) return BigInteger.ZERO;
        int offered = amount.bitLength() > 31 ? Integer.MAX_VALUE : amount.intValue();
        return BigInteger.valueOf(acceptRf(side, offered, simulate));
    }

    @Override
    default long extractLong(EnumFacing side, long amount, boolean simulate) { return 0; }

    @Override
    default BigInteger extractWide(EnumFacing side, BigInteger amount, boolean simulate) { return BigInteger.ZERO; }
}
