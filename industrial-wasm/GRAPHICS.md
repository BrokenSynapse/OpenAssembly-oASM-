# Native graphics device 13

The guest allocates a scanout on the installed oASM GPU. A 680 Pi has 4 MiB of VRAM. Both Titans have 12 MiB. The headless Torr T30 has 24 MiB. Matching linked cards mirror VRAM. Device 13 operation 0 returns zero when absent.
One scanout is shared by the computer's cores. A guest OS mediates access and
must serialize concurrent multi-register operations, especially uploads.
Dimensions are pixels; the terminal retains its existing cell coordinates.

All calls use industrial_v1.submit/read through ioc_request. A return of zero
on a mutating call means it was refused. Format IDs are 1=indexed8,
2=little-endian RGB565, 3=B,G,R bytes, 4=B,G,R,X bytes (opaque).
XY and WH pack the horizontal quantity in the upper 16 bits.

| Op | Arguments | Result |
| -- | -- | -- |
| 0 | - | Installed native video bytes |
| 1 | WH, format | Allocate/replace surface; black initial scanout |
| 15 | - | Preferred dimensions, currently 1280 x 720 |
| 16 | - | Active dimensions |
| 17 | - | Active format ID |
| 2 | - | Pitch in bytes |
| 3 | destination byte offset | Set upload cursor |
| 4 | palette index, 0xRRGGBB | Set staged indexed color |
| 5 | - | Present staged pixels and palette |
| 6 | - | Release scanout and restore terminal presentation |
| 7 | guest byte address, length | Upload 1–4096 bytes and advance cursor |
| 8 | linear pixel index, packed pixel | Write one back-buffer pixel |
| 9 | - | Remaining budget after reserving both pages and palettes |
| 10 | - | Packed maximum dimensions |
| 11 | - | Supported formats, bit (format-1) |
| 12 | XY, WH | Validate and select a rectangle |
| 13 | packed color | Fill selected rectangle |
| 14 | destination XY | Copy selected rectangle within back page; overlaps supported |

Mode (0,0) chooses the preferred dimensions; format 0 chooses RGB565. Thus
gfx_default() allocates 1280 x 720, 2560-byte pitch, and leaves 505856 bytes
after both pages and palettes. Indexed8 also fits at 720p. BGR888 and BGRX8888
require smaller surfaces on this GPU. Release restores the connected terminal
using its negotiated cell grid and existing text size. Applications can query
the legacy GPU resolution in cells. Native dimensions never change that ABI.

Run `exec /cd/hdpixels.was` for a 720p gradient, fine checker detail and a
one-pixel border on all four sides. Press a key to restore the DevKit terminal.

Allocating reserves width × height × bytes-per-pixel twice, plus 2048 bytes for
two palettes. Writes use copy-on-write; presenting publishes an immutable page.
The next back page starts with the contents just presented. Fill and copy share
an output budget equal to installed video memory per execution epoch (4 MiB on the T4, up to the platform limit of 12 MiB). These are first-pass native device
limits; the implementation does not model a separate GPU clock or BTX card.

Both WASM worker paths stage graphics in epoch state. The case checkpoint
includes unpresented pixels, the displayed page, palettes and upload cursor.
Only committed output goes to the client. Initial chunk sync sends a full
scanout; subsequent updates send the changed byte span and changed palette.
A distant pair of changed pixels may include unchanged pixels between them.
The renderer preserves aspect ratio, converts indexed or packed colors to
opaque RGB and uploads affected rows. Multiple presents in one epoch can
coalesce. Current scanout publication follows server ticks. No above-20-FPS
or multiplayer throughput claim has been validated.

On a T4-equipped case, boot the updated DevKit disc and run
`exec /cd/pixels.was`. The sample draws a software XOR pattern. Press one key
to switch the whole palette to grayscale and a second to return to the terminal. The source
is /cd/pixels.c and guest headers are /cd/graphics.h and /cd/ioc.h (the host C
header name is industrial.h). The prebuilt sample uses the WASI SDK. The DevKit
subset compiler does not implement all attributes needed to compile that SDK.
OpenOS LTS requests native RGB565 text presentation via console register 18.
The 80 by 25 compatibility grid is rasterized to antialiased glyphs on a T4.
Stock OpenOS and hardware without native video retain the existing character
path. Native mouse events, multiple independent
outputs, BorgLink graphics bandwidth and a DOOM port remain unimplemented.

Device 13 implements flat-filled triangles in every surface format. Register 22 latches
two packed screen coordinates. Register 23 takes the third coordinate and a native
pixel color. Coordinates are signed 16-bit x (high half) and y (low half). Either winding
is accepted. Coverage uses pixel centres, screen clipping and a top-left edge rule.
Register 24 reports bounding-box sample positions per fresh epoch. Each clipped
bounding-box position consumes one sample and one pixel of write bandwidth.
A rejected draw returns zero and leaves the surface intact. Split large triangles
if their clipped bounds exceed a fresh budget. Applications sharing a GPU must
serialize the vertex latch and draw. Register 21 returns monotonic host milliseconds
modulo 2^32 for benchmarking. This timer includes time spent suspended.

Register 25 returns the applied GPU clock as a percentage of stock. Register 26
returns the fresh accelerator byte budget per epoch. At 100% clock the 680 Pi,
Titan S and Titan B provide 5, 15 and 39 MiB per epoch respectively. Their
raster budgets are 1.25, 3.75 and 4.6875 million binary sample positions per
epoch (one unit is 1,048,576 positions). Clock and link scaling apply to both.

The RedBench M-Disc contains a standalone SYSTEM.WAS executable.
Select the optical drive in BIOS. The single-core CPU pass measures xorshift32
iterations. The RAM pass reads and rewrites a 256 KiB working set. Storage
passes read up to the first 64 KiB of each attached HDD image and optical image
through device DMA. They skip missing images and never write to media.
The raster pass draws complementary triangles covering 65,536 pixels per pair.
VRAM bandwidth counts completed 512 KiB framebuffer copy payloads once per copy.
Uploads measure 4 KiB transfers from guest memory. The vector pass counts
completed xorshift32 lanes. The 1280x720 scene and mixed CPU/RAM/GPU pass
report guest presentations per elapsed second. Rates include worker, dispatch,
and checkpoint overhead. Client refresh, multicore throughput, networking,
physical disk durability and storage writes are outside these measurements.

The Torr T30 offers 24 MiB VDDR5, 12.75 MiB of stock bandwidth per epoch,
and 3,538,944 raster sample positions per epoch. Two, three and four cards
deliver 1.8, 2.6 and 3.4 times the single-card budgets, with mirrored memory.
A T30 group renders off-screen. The first display-capable card receives the
presented page, falling back to integrated CPU graphics. With no accelerator
or discrete graphics card, a populated CPU supplies basic graphics (4 MiB,
2 MiB/epoch bandwidth and 327,680 raster samples/epoch). Integrated display
controllers share a single scanout. Without an output controller the monitor
receives neither firmware text nor guest frames.
Device 13 registers 27, 28 and 29 report output route (0 none, 1 integrated,
2 discrete), installed integrated controllers and indirect presentation.
Registers 30 through 34 expose one uint32 compute buffer. Register 30 allocates
A words (zero releases it), 31 writes B at index A, 32 reads index A, 33 applies
xorshift32 to B words starting at A, and 34 returns the word count. Dispatch
is bounded by both raster and bandwidth budgets. The buffer shares VRAM with
the framebuffers and persists with the guest.

The Quinto BG100 has 32 MiB LBM2 and 95% of the Titan B stock raster rate and twice its memory bandwidth (78 MiB per epoch). Two matching Quintos double both budgets with 32 MiB usable. The Titan B operates singly.

### Compact text on a native pixel surface

Baseline guests can submit device 13 operation 35 to draw an ASCII glyph
run onto an RGB565 back page. Argument A is a guest byte address and B is
the packet length. The six-byte header is little-endian X and Y as
unsigned 16-bit coordinates, followed by glyph width and height as
unsigned bytes. Each remaining four-byte record is one printable ASCII
byte followed by 8-bit red, green and blue. Spaces and zero-coverage
glyph pixels leave the back page untouched. Partially covered glyph
pixels blend against black. Widths 4 through 16 and heights 6 through 28
are accepted. The packet and its rectangle must fit within one transfer
and the active surface. The request charges the run rectangle against the
graphics bandwidth budget and returns the number of glyphs accepted, or
zero if refused. Use operation 5 to publish the finished page.

Device 13 operation 36 attaches high-resolution ASCII to the native text
terminal. Argument A is a guest byte address and B is the packet length
(maximum 4096). The first bytes are the starting terminal row and the
reserved row count (18). Ten RGB triples follow in the order of ASCII
shades in " .:-=+*#%@". The remaining bytes are ASCII lines separated by
LF, up to 80 columns. The method returns one when attached, or zero if
the pixel terminal is unavailable or the packet is invalid. The art is
clipped to the reserved left panel, follows terminal scroll, and clears
when the full terminal is cleared. The normal character grid remains
the source of interactive terminal text.

### BIOS clock settings

The BIOS uses MHz for the GPU core, GPU memory, and DRAM. Stock settings
are a 250 MHz GPU core, 200 MHz first-generation GDDR-style video memory (400 MT/s),
and 200 MHz DDR2-400 DRAM (400 MT/s). The DRAM target is
defined at the board's stock front-side bus. Effective DRAM MHz scales
by current FSB divided by stock FSB. The GPU core controls raster budget,
GPU memory controls graphics transfer budget, and effective DRAM speed
affects CPU memory waits and the DIMM power requirement. Old percentage
settings migrate to MHz within the BIOS adjustment ranges. Settings from
the previous MHz model rebase once to retain their relative tuning.
