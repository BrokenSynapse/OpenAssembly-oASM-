package dev.industrialoc;



final class DisplayPage {
   private static final String[] FORMAT = new String[]{"", "8-bit RGB332", "16-bit RGB565", "24-bit RGB888"};
   final GpuPage gpu = new GpuPage();
   int row;
   boolean tuning;

   void reset() {
      this.row = 0;
      this.tuning = false;
      this.gpu.locked = false;
   }

   void change(RackBios bios, int direction) {
      if (row == 1) {
         gpu.row=0;
         gpu.locked=false;
         tuning=true;
      } else {
         Processor cpu=bios.menu.cpu;
         cpu.depth=1+Math.floorMod(cpu.depth-1+direction,3);
         BoardSettings.save(bios.blade);
         bios.status="Saved to motherboard. Applies at next boot.";
      }
   }

   boolean key(RackBios var1, int var2) {
      if (this.tuning) {
         if (var2 == 14) {
            if (this.gpu.locked) {
               this.gpu.locked = false;
            } else {
               this.tuning = false;
            }

            return true;
         } else {
            return this.gpu.key(var1, var2);
         }
      } else {
         if (var2 != 200 && var2 != 208) {
            if (var2 != 28 && var2 != 156 && var2 != 203 && var2 != 205) {
               return false;
            }

            this.change(var1, var2 == 203 ? -1 : 1);
         } else {
            this.row = Math.floorMod(this.row + (var2 == 200 ? -1 : 1), 2);
         }

         return true;
      }
   }

   void click(RackBios var1, int var2, int var3) {
      if (this.tuning) {
         if (var3 == 21) {
            if (this.gpu.locked) {
               this.gpu.locked = false;
            } else {
               this.tuning = false;
            }
         } else {
            this.gpu.click(var1, var2, var3);
         }
      } else {
         for (int var4 = 0; var4 < 2; var4++) {
            if (Math.abs(var3 - 6 - var4 * 4) <= 1 && var2 < 38) {
               this.row = var4;
               if (var4 == 1 || var2 >= 15 && var2 < 20 || var2 >= 33) {
                  this.change(var1, var2 < 20 ? -1 : 1);
               }

               return;
            }
         }
      }
   }

   void draw(RackBios bios, char[][] lines, String status) {
      BiosSetup.put(lines,3,1,38,"Graphics hardware");
      BiosSetup.put(lines,6,0,38,(row==0?"> ":"  ")+"Color depth   [<] "+FORMAT[bios.menu.cpu.depth]+"  [>]");
      BiosSetup.put(lines,10,0,38,(row==1?"> ":"  ")+"GPU clocks    [ Open ]");
      BiosSetup.put(lines,3,40,80,"Video memory");
      BiosSetup.put(lines,6,40,80,Resolution.capacity(bios.blade)/1024+" KiB");
      BiosSetup.put(lines,22,1,80,status);
      BiosSetup.put(lines,24,1,80,"Up/Down select    Left/Right change    Enter open or cycle    Tab next page");
   }
}
