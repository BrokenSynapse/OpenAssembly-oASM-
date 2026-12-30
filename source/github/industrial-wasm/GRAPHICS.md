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
| 15 | - | BIOS preferred dimensions for the active monitor |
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
| 10 | - | Packed maximum dimensions (1280 x 960) |
| 11 | - | Supported formats, bit (format-1) |
| 12 | XY, WH | Validate and select a rectangle |
| 13 | packed color | Fill selected rectangle |
| 14 | destination XY | Copy selected rectangle within back page; overlaps supported |

Mode (0,0) chooses the preferred dimensions; format 0 chooses RGB565. For example,
a 1280 x 720 RGB565 mode has a 2560-byte pitch and leaves 505856 bytes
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

### Redstone GPU RT

Choose 6 for the static render alone, 3 for the graphics suite, or 1 for
all tests. 7 or B boots the HDD. Scenes reports time to render one image.
Lower is faster. This test is separate from the GPU and combined scores.

The virtual GPU uses native Windows workers compiled from the same fixed
scene as the CPU kernel. Each request accepts only a warp width and tile ID.
Guest programs remain in the VM. A WASM fallback handles unavailable native
workers. Set REDBENCH_ZIG to the Zig executable for build-benchmark.py if
using a custom toolchain. Each of 540 tiles contains 16 by 15 pixels at 676 samples per pixel.
The full suite compares the final image with the CPU render. Elapsed time
includes host execution and scheduling. Use virtual milliseconds to compare
in-game hardware.

A warp covers consecutive sample indices within a tile. Each group issues the
union of the paths its rays visit, including the longest traversal at each
sprite intersection site. The kernel reports scalar issue slots per tile.
The block costs in redbench_ray.h estimate arithmetic and control work.
The model assumes a dependent fetch per 96 instructions and overlaps its
latency across resident warps. Linked cards share the work. The
scene is treated as resident and each tile uses 2400 bytes of bandwidth
for compute-buffer writes, reads and RGB565 output. Virtual time uses the
larger of compute time and transfer time. No dedicated RT hardware is assumed.

### Legacy Orbit RT operation

Device 13 operation 42 takes a starting pixel index and sphere count (1 to
16). Each sphere uses three consecutive compute words starting at word zero.
Pack x/y and z/radius into the high and low halves of two words in 8.8 fixed
point, with signed coordinates and unsigned radius. The third word contains
reflectivity in the high byte followed by RGB. Directions and camera are fixed.
Each dispatch traces at most 8192 pixels, with up to two reflection bounces
and two shadow rays. It returns pixels drawn, zero when the budget is exhausted,
or -1 for invalid parameters. Resume at the next pixel. Each pixel costs
180 scalar slots per sphere plus 192 for shading, adjusted for shader latency,
and 12 bytes per sphere plus a
two-byte framebuffer store. The target must be RGB565.

### RedBench 2.9

Boot the RedBench M-Disc and click a test or use Up, Down and Enter. The full
suite renders on one CPU thread, then one thread per physical core, then all
logical threads, then the GPU. CPU and memory probes follow the four renders.
The physical-core score is diagnostic. The combined score retains its original
CPU single and all-thread weights. Left and Right change result tabs,
M returns to the menu, R repeats the test and Enter hands off to the selected disk.
The menu uses the current terminal mode. Scene resolutions are fixed for comparison.

Each score uses 1,000 points for the following reference rates. Higher is better.

| Score | Weight | Workload | Reference |
| --- | ---: | --- | ---: |
| CPU single | 100% | Redstone on one lane, 676 samples per pixel | 10 virtual seconds |
| CPU cores | 100% | Same scene on one lane per physical core | 10 virtual seconds |
| CPU all threads | 100% | Same scene on all logical CPUs | 10 virtual seconds |
| GPU | 40% | Sunset Ridge, 480 by 270 | 40 guest FPS |
| GPU | 30% | Paired triangles, 65536 pixels per pair | 100 Mpixels/s |
| GPU | 15% | Local framebuffer copies, up to 64 per request | 1000 MiB/s |
| GPU | 15% | GPU xorshift32 | 200 million lanes/s |

Each render traces 540 tiles of 16 by 15 pixels from the center out.
Each pixel has a stratified 26 by 26 sample grid. Area-light shadows, floor
reflections, contact shadows and indirect color use fresh rays. The live label and corner marks
show the active pass and tile progress. Both are excluded from the image checksum. All passes
render the same 87,609,600 primary rays. No timing gate delays the result.

Host interpreters take the next tile on the available logical CPU
with the least virtual time used. The longest lane determines the score.
The clock.hostWorkerThreads setting governs both tile and mixed workers.
New configurations default to the JVM's processor count minus one, clamped
to 1 through 64. Existing configurations retain the value in the pack.
The conversion from measured fuel to virtual time uses a stock Argon A3
(120 million CPU fuel per tick, 1,200 ticks per render, approximately 85.6
trillion measured kernel fuel). This calibration only converts score units.
The fixed render kernel uses the original 2.4 interpreter with 1 MiB of
private scratch space for timing consistency. Guest programs and saved
computers use the hardware-sized workers.
Clock changes and SMT sharing affect virtual time. Elapsed time measures
actual guest wall time including interpreter and scheduling costs. A single
A3 has one logical CPU so all CPU passes execute on one worker. The framebuffer
checksums must match for a multicore score. Iteration and RAM throughput
remain on Details. Compare scores within the same benchmark version.

Sunset Ridge uses a 480 by 270 RGB565 parallax scene in the GPU, Game 1T
and Mixed Multi passes. Two ridgelines share clipped columns. Clouds, the
distant shore, reflected sunlight and near pines move at independent rates.
The landscape uses the 2D fill engine. The Bandwidth tab shows addressable guest RAM, copy payload, arithmetic loop traffic,
a scalar load/store loop and a dependent load chain. Copies use WASM
memory.copy and report payload once. Both scalar loops count reads and writes.
On profiled disk guests the worker charges bulk operations against socket A's
controller. A copy consumes two bytes of traffic per payload byte and a fill
consumes one. The per-KiB fuel conversion uses the boot core's budget per tick
divided by controller KiB per tick. This is a local controller model without
page placement tracking. Both workers now charge register-like local.get,
local.set and local.tee at the arithmetic rate (45 fuel). Linear memory loads
and stores retain the full access rate (120). This changes CPU-limited guest
and mixed benchmark rates. The separate ray interpreter remains unchanged. The load chain
walks a full-period permutation of the same 256 KiB. These measures include guest
scheduling and have different units from the modeled memory controllers.

GPU bandwidth and raster sample limits are aggregate tick budgets. Linked cards
share the primary card's VRAM capacity. The utilization estimates assume 20 TPS
and count the bounding boxes of both triangles covering the raster test square.
Host and guest execution costs can limit sustained throughput below these budgets.

Disk guest GPU operation 41 submits a rectangle list. Arguments are a WASM
pointer and a byte count (at most 4096). Each record holds five little-endian
unsigned 16-bit values for x, y, width, height and RGB565 color. Use nonempty
rectangles inside the framebuffer. The return value gives bytes consumed.
Resume at the first unprocessed record after a tick when bandwidth runs out.
Invalid requests return -1. Each fill spends the same GPU bandwidth as op 13.

GPU uses a weighted mean of relative throughput. The combined score uses a
weighted harmonic mean of single (17.5%), multi (17.5%), GPU (35%), Game 1T
(15%) and Mixed Multi (15%). Each mixed reference is 1,000 points at 40 FPS.
A missing result or different first-frame simulation digests leaves Combined
blank. The 2.2 mixed and combined scores use a new workload and scale.

Full suite and Graphics suite run both mixed tests. They repeat Sunset Ridge
with the same 256 independent simulation regions, 262144 xorshift steps and
65536 indexed read-modify-writes per frame. Game 1T executes all regions on
one worker. Multi distributes them across persistent WASM workers up to the configured limit
and waits for every partition before drawing. The timing model assigns the
regions round-robin to logical CPUs using measured aggregate instruction fuel,
socket clocks and SMT sharing. Drawing remains serial. Guest FPS includes
worker synchronization, host execution time and game tick scheduling.
The top-left counter samples completed presents roughly every 300 ms.

Details distinguishes measured guest loop throughput (MiB/s including WASM
arithmetic) from modeled controller bandwidth (decimal MB/s). On catalog
boards, the mixed simulation replaces the generic RAM adjustment with a
per-frame service cost. The model uses active channel widths, transfer rate,
CAS and bank sizes. Local latency is 30 ns plus CAS at the catalog transfer rate, with
a 1.6x cross-socket multiplier. Game 1T assumes local placement. Multi assumes
25% shared traffic on dual sockets, with additional remote accesses for
uneven capacity. Cost is the larger of controller transfer time and dependent
access time across physical cores. These are estimates for the simulation,
not measurements of host RAM or a per-address trace of guest activity.
Boards without a profile retain the normal CPU adjustment.

Neon Gates (800 by 450), Prism 3D (960 by 540, or 480 by 270 on low-VRAM cards) and Tidal Mesh (1280 by 720)
are reported separately. Prism rotates and projects a 400-triangle torus,
culls backfaces, shades and sorts the remaining faces on the guest CPU, then
uses the GPU triangle commands. All stages use RGB565 with two framebuffers.
The Scenes tab counts retries when a command exceeds the remaining epoch budget.
A presentation counts even if a later frame replaces it before client refresh.

Details compares 256-byte and 4096-byte uploads. Bandwidth adds a 64 KiB
transfer. These rates include dispatch and worker scheduling. Live disk guests
transfer raw bytes directly into the GPU backbuffer. Operation 7 retains
the original 4096-byte maximum. GPU op 45 accepts 1 to 65536 bytes, using
the same cursor and consuming the VRAM transfer budget. It returns the length
on success or zero on rejection. The graphics header tries the larger path
first for long writes and falls back to smaller packets. SMP uses the legacy
packet size with batched hex encoding. Local
copies do not cross the pipe for each payload. Frame timing excludes the old
15-scanline FPS overlay. Storage measures 1 KiB requests and 16 KiB sequential reads at queue depth one.
Disk guest devices 9 and 11 accept op 21 with byte offset A and guest address B.
The caller must reserve 16384 bytes. The reply is the number copied, short
at end of media and zero beyond it. Op 15 retains its 1024-byte limit.
Both use the mounted drive profile. The disk transfer rate scales with stripe
width. A nonsequential move across sectors has a service floor of 6.5 ms
for Brown, 3.8 ms for Velocirex or 90 microseconds for SSD. These are model
parameters. Service deadlines accumulate to avoid repeated OS sleep rounding.
M-Disc has its own cursor, 1.5 MiB/s sequential rate and 7 ms seek across
nonadjacent reads. W opts into scratch writes on supported layouts up to 16 MiB.
Storage, uploads and the higher-resolution stages do not affect the three scores.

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
uses six integer issue slots per lane and eight bytes per word. The buffer shares VRAM with
the framebuffers and persists with the guest.

### Shader compute

| GPU | Architecture | Lanes | Stock MHz | Warp | Resident warps | Memory latency (cycles) |
|---|---|---:|---:|---:|---:|---:|
| VGA console | Console | 8 | 200 | 8 | 4 | 100 |
| Integrated | Iris | 32 | 400 | 16 | 6 | 128 |
| 8800 TTX | Ember | 128 | 1350 | 32 | 8 | 320 |
| TTX 680 Pi | Vega Pi | 768 | 1024 | 32 | 12 | 280 |
| Titan S | Stratus | 2048 | 1200 | 32 | 16 | 244 |
| Titan B | Boreal | 3072 | 1400 | 32 | 20 | 180 |
| Quinto BG100 | Quinto | 5120 | 1500 | 16 | 24 | 160 |

Each lane issues one instruction per shader clock. The GPU core overclock
scales shader frequency. The memory clock scales bandwidth and effective
memory latency. Matching linked cards use the card's existing scaling factor.
Integer, floating-point and ray dispatches share issue slots. Raster drawing
has an independent budget. Both use the same VRAM transfer budget.

Device 13 op 43 reads a property selected by A. Indices 0 through 7 report
architecture ID (table order starting at 1), lanes per card, active MHz,
warp width, resident warps, nominal latency, aggregate million slots/s and
remaining thousands of slots this tick. A missing GPU returns zero.

Op 44 applies FP32 fused multiply-add to B words starting at A (A >= 2).
Words 0 and 1 hold the multiplier and addend. All operands are raw IEEE 754
binary32 bits. One warp consumes its full width in slots, even for a partial
group. Traffic is eight bytes per element plus eight for coefficients.
Ops 33 and 44 return one on success. Invalid or over-budget dispatches return
zero and leave data and budgets unchanged.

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

### Interactive camera sampling

With continuous input enabled, a guest that renders between simulation
ticks can call `ioc_request(13, 50, 0, 0x56494557)` before drawing a live
view. This marks the next 320×240 indexed presentation for interactive
pacing. A reply with high word `0x40fe` holds the signed horizontal mouse
delta in the low word. Ignore other replies for compatibility.

The call consumes only the accumulated local horizontal delta. Button
state, vertical movement and queued keyboard events remain available to
the ordinary input loop. Include the sampled turn in the next simulation
command once and avoid interpolating it a second time. Skip this call for
menus, replay and timedemo frames.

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
