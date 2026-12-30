package dev.industrialoc;



final class GraphicsCard extends SiliconPart.Binned {
   final int vram;
   final int bandwidth;
   final int rasterSamples;
   final int linkLimit;
   final int additionalPercent;
   boolean displayOutput = true;

   GraphicsCard(int vram, int bandwidth, int rasterSamples, int limit, int additionalPercent) {
      this.vram = vram;
      this.bandwidth = bandwidth;
      this.rasterSamples = rasterSamples;
      this.linkLimit = limit;
      this.additionalPercent = additionalPercent;
   }
}
