package dev.industrialoc;

import net.minecraft.core.Direction;

import dev.powertransport.api.WideEnergyPort;
import java.math.BigInteger;

interface WideRfInput extends WideEnergyPort {
   int acceptRf(Direction var1, int var2, boolean var3);

   default long receiveLong(Direction side, long amount, boolean simulate) {
      return amount <= 0L ? 0L : this.acceptRf(side, (int)Math.min(amount, 2147483647L), simulate);
   }

   default BigInteger receiveWide(Direction side, BigInteger amount, boolean simulate) {
      if (amount != null && amount.signum() > 0) {
         int offered = amount.bitLength() > 31 ? Integer.MAX_VALUE : amount.intValue();
         return BigInteger.valueOf(this.acceptRf(side, offered, simulate));
      } else {
         return BigInteger.ZERO;
      }
   }

   default long extractLong(Direction side, long amount, boolean simulate) {
      return 0L;
   }

   default BigInteger extractWide(Direction side, BigInteger amount, boolean simulate) {
      return BigInteger.ZERO;
   }
}
