package dev.industrialoc;



class MediaView {
   static final MediaView NONE = new MediaView(false, false, null, new byte[0]);
   final MDisc usage;
   final byte[] bytes;
   final boolean drive;
   final boolean present;
   final boolean open;

   MediaView(boolean drive, boolean open, MDisc usage, byte[] bytes) {
      this.drive = drive;
      this.open = open;
      this.usage = usage;
      this.bytes = bytes;
      this.present = !open && usage != null;
   }

   int query(int op) {
      if (op == 10) {
         return !this.drive ? 0 : (this.open ? 2 : 1);
      } else if (!this.present) {
         return 0;
      } else {
         return op == 0 ? 1 : (op == 1 ? this.usage.logicalFree() : (op == 2 ? this.usage.recordable() : this.usage.capacity));
      }
   }
}
