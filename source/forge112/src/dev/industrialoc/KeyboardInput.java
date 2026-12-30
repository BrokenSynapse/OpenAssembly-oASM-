package dev.industrialoc;



import java.util.Arrays;
import java.util.BitSet;

final class KeyboardInput implements CharSequence {
   private final StringBuilder keys;
   private BitSet pasted;
   private BitSet starts;
   private int[] events;

   KeyboardInput(String text, byte[] flags, byte[] boundaries) {
      this(text, flags, boundaries, new int[0]);
   }

   KeyboardInput(String text, byte[] flags, byte[] boundaries, int[] saved) {
      this.keys = new StringBuilder(text);
      this.events = Arrays.copyOf(saved, Math.max(text.length(), 16));
      this.pasted = BitSet.valueOf(flags);
      this.starts = BitSet.valueOf(boundaries);
   }

   KeyboardInput() {
      this("", new byte[0], new byte[0]);
   }

   synchronized KeyboardInput copy() {
      return new KeyboardInput(this.keys.toString(), this.flags(), this.boundaries(), this.eventData());
   }

   synchronized int[] eventData() {
      return Arrays.copyOf(this.events, this.keys.length());
   }

   synchronized int event(int offset) {
      return this.events[offset];
   }

   synchronized void appendEvent(char fallback, int code) {
      this.append(String.valueOf(fallback), false);
      this.events[this.keys.length() - 1] = code;
   }

   synchronized byte[] flags() {
      return this.pasted.toByteArray();
   }

   synchronized byte[] boundaries() {
      return this.starts.toByteArray();
   }

   synchronized void append(String text, boolean clipboard) {
      int start = this.keys.length();
      this.keys.append(text);
      if (this.events.length < this.keys.length()) {
         this.events = Arrays.copyOf(this.events, Math.max(this.keys.length(), 2 * this.events.length));
      }

      Arrays.fill(this.events, start, this.keys.length(), 0);
      if (clipboard && !text.isEmpty()) {
         this.pasted.set(start, this.keys.length());
         this.starts.set(start);
      }
   }

   synchronized void consume(int count) {
      if (count != 0) {
         this.pasted = this.pasted.get(count, this.keys.length());
         this.starts = this.starts.get(count, this.keys.length());
         System.arraycopy(this.events, count, this.events, 0, this.keys.length() - count);
         this.keys.delete(0, count);
      }
   }

   synchronized int pasteLength(int offset) {
      int end;
      for (end = offset; end < this.keys.length() && this.pasted.get(end) && (end == offset || !this.starts.get(end)); end++) {
         char key = this.keys.charAt(end);
         if (key != '\n' && (key < ' ' || key > '~')) {
            break;
         }
      }

      return end - offset;
   }

   @Override
   public synchronized int length() {
      return this.keys.length();
   }

   @Override
   public synchronized char charAt(int i) {
      return this.keys.charAt(i);
   }

   @Override
   public synchronized CharSequence subSequence(int start, int end) {
      return this.keys.substring(start, end);
   }

   @Override
   public synchronized String toString() {
      return this.keys.toString();
   }
}
