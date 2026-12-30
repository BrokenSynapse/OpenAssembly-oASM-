package dev.powertransport.api;
import java.math.BigInteger;
import net.minecraft.core.Direction;
public interface WideEnergyPort extends LongEnergyPort {
    BigInteger MAX_TRANSFER = BigInteger.ONE.shiftLeft(189).subtract(BigInteger.ONE);
    BigInteger receiveWide(Direction side, BigInteger amount, boolean simulate);
    BigInteger extractWide(Direction side, BigInteger amount, boolean simulate);
}
