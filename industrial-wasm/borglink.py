"""Point-to-point indexed-color display interconnect for the standalone simulator."""
from collections import deque


class DisplayLink:
    """One transmitter and receiver. Each dirty scanline occupies one queue entry."""
    def __init__(self, width, height, *, borglink=False, source_tier=1, display_tier=1):
        if not 1 <= width <= 320 or not 1 <= height <= 100:
            raise ValueError("Unsupported framebuffer dimensions")
        if borglink and min(source_tier, display_tier) < 4:
            raise ValueError("BorgLink requires T4 interfaces at both endpoints")
        self.width = width
        self.height = height
        self.quota = 32768 if borglink else 2048
        self.source = bytearray(width * height)
        self.display = bytearray(width * height)
        self.queue = deque()
        self.dirty = {}

    def write(self, x, y, pixels):
        if not (0 <= y < self.height and 0 <= x <= self.width - len(pixels)):
            raise ValueError("Write outside framebuffer")
        start = y * self.width + x
        if self.source[start:start + len(pixels)] == pixels:
            return
        self.source[start:start + len(pixels)] = pixels
        end = x + len(pixels)
        if y in self.dirty:
            lo, hi = self.dirty[y]
            self.dirty[y] = (min(lo, x), max(hi, end))
        else:
            self.queue.append(y)
            self.dirty[y] = (x, end)

    def refresh(self):
        remaining = self.quota
        while self.queue and remaining:
            row = self.queue[0]
            lo, hi = self.dirty[row]
            end = min(hi, lo + remaining)
            offset = row * self.width
            self.display[offset+lo:offset+end] = memoryview(self.source)[offset+lo:offset+end]
            remaining -= end - lo
            if end == hi:
                self.queue.popleft()
                del self.dirty[row]
            else:
                self.dirty[row] = (end, hi)
        return self.quota - remaining
