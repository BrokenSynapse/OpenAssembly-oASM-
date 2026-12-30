package dev.industrialoc;

import dev.powertransport.api.WideEnergyPort;
import java.math.BigInteger;
import net.minecraft.util.EnumFacing;

interface WideRfInput extends WideEnergyPort {
   int acceptRf(EnumFacing var1, int var2, boolean var3);

   default long receiveLong(EnumFacing side, long amount, boolean simulate) {
      return amount <= 0L ? 0L : this.acceptRf(side, (int)Math.min(amount, 2147483647L), simulate);
   }

   default BigInteger receiveWide(EnumFacing side, BigInteger amount, boolean simulate) {
      if (amount != null && amount.signum() > 0) {
         int offered = amount.bitLength() > 31 ? Integer.MAX_VALUE : amount.intValue();
         return BigInteger.valueOf(this.acceptRf(side, offered, simulate));
      } else {
         return BigInteger.ZERO;
      }
   }

   default long extractLong(EnumFacing side, long amount, boolean simulate) {
      return 0L;
   }

   default BigInteger extractWide(EnumFacing side, BigInteger amount, boolean simulate) {
      return BigInteger.ZERO;
   }
}
