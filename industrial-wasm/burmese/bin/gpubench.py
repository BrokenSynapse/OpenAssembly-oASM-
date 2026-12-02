"""Render a scrolling skyline on the T4. The amber digits show guest-present FPS."""
from _ioc import graphics, restore_terminal, epoch_barrier

WIDTH, HEIGHT = 1280, 720
DIGITS = ("abcdef", "bc", "abdeg", "abcdg", "bcfg", "acdfg", "acdefg",
          "abc", "abcdefg", "abcdfg")
SEGMENTS = ((4, 0, 16, 4), (20, 4, 4, 14), (20, 22, 4, 14),
            (4, 36, 16, 4), (0, 22, 4, 14), (0, 4, 4, 14), (4, 18, 16, 4))


def rectangle(x, y, w, h, color):
    if not graphics(12, x << 16 | y, w << 16 | h):
        raise RuntimeError("GPU rejected a scene rectangle")
    while not graphics(13, color):
        epoch_barrier()


def scene(frame, fps):
    rectangle(0, 0, WIDTH, HEIGHT, 0x116A)
    # Overlapping mountain ranges exercise hardware triangle coverage and VRAM writes.
    for layer in range(4):
        for i in range(6):
            x = i * 280 - (frame * (layer + 1) * 3 % 280)
            y = 80 + layer * 60
            pack = lambda px, py: ((px & 65535) << 16) | (py & 65535)
            graphics(22, pack(x - 130, 640), pack(x + 120, y))
            while not graphics(23, pack(x + 340, 640), 0x6333 - layer * 0x0821):
                epoch_barrier()
    for layer, color in enumerate((0x422F, 0x298A, 0x1084), 1):
        base = 170 + layer * 95
        for i in range(10):
            x = (i * 128 - frame * 7 * layer) % WIDTH
            y = base + (i * 71 + layer * 31) % 140
            rectangle(x, y, min(120, WIDTH - x), HEIGHT - y, color)
            if x + 12 < WIDTH:
                rectangle(x + 8, y + 12, 4, 6, 0xFE89)
    for i, digit in enumerate(str(round(fps))):
        for label, (x, y, w, h) in zip("abcdefg", SEGMENTS):
            if label in DIGITS[int(digit)]:
                rectangle(16 + i * 32 + x, 16 + y, w, h, 0xFE89)


def elapsed(start):
    return (graphics(21) - start) & 0xffffffff


def main():
    print(f"Linked GPUs: {graphics(18)}/{graphics(19)}   VRAM: {graphics(0) / 1048576:g} MiB")
    print(f"GPU clock: {graphics(25)}%   Bandwidth: {graphics(26)/1048576:g} MiB/epoch")
    if not graphics(24):
        print("Triangle acceleration unavailable. Check the GPU and OpenAssembly version.")
        return
    if not graphics(1, WIDTH << 16 | HEIGHT, 2):
        print("GPU could not open a 1280x720 RGB565 surface.")
        return
    try:
        start = sample = graphics(21)
        frames = count = 0
        fps = 0
        while frames < 120:
            scene(frames, fps)
            if not graphics(5):
                raise RuntimeError("GPU rejected frame presentation")
            epoch_barrier()
            frames += 1
            count += 1
            ms = elapsed(sample)
            if ms >= 500:
                fps = 1000 * count / ms
                sample = graphics(21)
                count = 0
            if elapsed(start) >= 10000:
                break
        ms = elapsed(start)
    finally:
        graphics(6)
        restore_terminal()
    if ms:
        print(f"{frames} frames in {ms} ms | Mean guest-present FPS: {1000 * frames / ms:.2f}")
    else:
        print("Timing unavailable. Update the OpenAssembly JAR.")


if __name__ == "__main__":
    main()
