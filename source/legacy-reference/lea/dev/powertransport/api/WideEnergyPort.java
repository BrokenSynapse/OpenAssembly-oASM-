package dev.powertransport.api;

import java.math.BigInteger;
import net.minecraft.util.EnumFacing;

public interface WideEnergyPort extends LongEnergyPort {
   BigInteger MAX_TRANSFER = BigInteger.ONE.shiftLeft(189).subtract(BigInteger.ONE);

   BigInteger receiveWide(EnumFacing var1, BigInteger var2, boolean var3);

   BigInteger extractWide(EnumFacing var1, BigInteger var2, boolean var3);
}
