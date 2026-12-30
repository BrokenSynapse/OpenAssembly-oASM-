"""Re-cut the approved MFM v3 stems. Run with the v3 folder, ffmpeg and a preview folder."""
from pathlib import Path
import sys, struct, subprocess, wave
import numpy as np

src, ff, preview = map(Path, sys.argv[1:])
out = Path(__file__).with_name("x30k")
out.mkdir(exist_ok=True)
preview.mkdir(parents=True, exist_ok=True)
sr = 32000
def ix(t): return round(t * sr)

def decode(p):
    data = subprocess.check_output([str(ff), "-v", "error", "-i", str(p),
                                   "-ar", str(sr), "-ac", "1", "-f", "f32le", "pipe:1"])
    return np.frombuffer(data, "<f4").astype(float)

def wav(name, x):
    assert max(abs(x)) < 1
    with wave.open(str(preview / (name + ".wav")), "wb") as file:
        file.setparams((1, 2, sr, len(x), "NONE", "none"))
        file.writeframes(np.rint(32767*x).astype("<i2").tobytes())

def limit(x):
    a = np.abs(x)
    return np.sign(x) * (np.minimum(a,.53) + .34*np.tanh(np.maximum(a-.53,0)/.34))

def ogg(name, x):
    path = out / ("x30k_" + name + ".ogg")
    subprocess.run([str(ff), "-v", "error", "-y", "-f", "f32le", "-ar", str(sr), "-ac", "1",
                    "-i", "pipe:0", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "6", str(path)],
                   input=limit(x).astype("<f4").tobytes(), check=True)
    decoded = decode(path)
    # Single-shot Vorbis files can have up to one block of decoder padding.
    assert abs(len(x) - len(decoded)) <= 1024 and max(abs(decoded)) < .98, (name,len(decoded),max(abs(decoded)))
    return decoded[:len(x)]

def colour(x, points):
    f = np.fft.rfftfreq(len(x), 1/sr)
    gain = np.interp(f, *zip(*points))
    return np.fft.irfft(np.fft.rfft(x) * 10**(gain/20), n=len(x))

def fade(x, attack=.002, tail=.015):
    x = x.copy()
    x[:ix(attack)] *= np.sin(np.linspace(0,np.pi/2,ix(attack)))**2
    x[-ix(tail):] *= np.cos(np.linspace(0,np.pi/2,ix(tail)))**2
    return x

def arm(x, b):
    # Different flexural resonances, with a slightly heavier return on A.
    if b:
        return colour(x, [(0,-7),(155,-2),(335,2),(1200,-1),(2380,3),(4950,1),(13000,-4)])
    return colour(x, [(0,-5),(122,3),(245,1),(810,1.6),(1600,0),(3100,-2),(10500,-5)])

def overlap(a,b):
    # A short low case resonance is excited when both carriages are moving.
    case = colour(a+b, [(0,-30),(77,-7),(148,3),(186,0),(295,-18),(800,-40)])
    envelope = np.sqrt(np.abs(a*b))
    return .76*a + .64*b + .33*case*np.minimum(1,8*envelope)

def stroke(x, t, duration, speed=1):
    start = ix(t)
    index = np.arange(ix(duration)) * speed
    return fade(np.interp(index, np.arange(len(x)-start), x[start:]))

def layer(x, t, y, gain=1):
    start = ix(t)
    x[start:start+len(y)] += gain*y

def neon(x):
    # Voicing for a sealed enclosure. No motor pitch change.
    return colour(x, [(0,-4),(130,1.4),(420,0),(550,0),(1100,-1),(2200,1),(4000,-2),(9000,-5),(15000,-8)])

spin = decode(src / "01 Spin-up.wav")
hum = decode(src / "02 Continuous spin.wav")
down = decode(src / "07 Spin-down.wav")
assert len(spin) == len(hum) == len(down) == ix(8)
# The first part of the v3 latch can be separated exactly from the preceding v2 motor.
previous = decode(src.with_name("MFM-30000-v2") / "01 Spin-up.wav")
ball = stroke(spin-previous, 6.648, .244, .927)
layer(spin, 6.336, arm(ball,False), 1.02)
# Second calibration follows the brighter original latch, with partially overlapping travel.
raw = [sorted(src.glob(prefix+"*heads only.wav")) for prefix in ("05", "06")]
reads, writes = [[decode(p) for p in group] for group in raw]
layer(spin, 7.266, arm(stroke(reads[0],1.65,.254),True), .30)
level = .128 / np.std(neon(hum))
spin, hum, down = [limit(neon(x) * level) for x in (spin,hum,down)]
dominant = np.argmax(abs(np.fft.rfft(hum)))/8
print("Spindle", dominant, "Hz. Loop seam", abs(hum[-1]-hum[0]))
assert abs(dominant-500) < 1 and abs(hum[-1]-hum[0]) < .06
(out / "x30k.motor").write_bytes(struct.pack("<III",len(spin),len(spin)+len(hum),len(down)) +
    np.rint(32767*np.concatenate([spin,hum,down])).astype("<i2").tobytes())

loops = []
for kind, prefix, delay in (("read","03",.133), ("write","04",.213)):
    x = decode(next(src.glob(prefix+"*heads only.wav")))
    # Offset and gently drift B, then converge once per loop. The motor remains separate.
    t = np.arange(len(x))/len(x)
    lag = delay*(.5+.5*np.cos(2*np.pi*t)) + .002*np.sin(14*np.pi*t)
    b = np.interp((t*len(x) - sr*lag) % len(x), np.arange(len(x)), x, period=len(x))
    combined = overlap(arm(x,False),arm(b,True))
    combined *= .188 / np.std(combined)
    decoded = ogg(kind+"_transfer", combined)
    assert len(decoded) == len(hum)
    print(kind, "loop RMS", np.std(decoded), "seam", abs(decoded[-1]-decoded[0]))
    loops.append(decoded)

def seeks(kind, source, cues):
    cuts = []
    for i,(track,start,length) in enumerate(cues):
        a = stroke(source[track], start, length)
        if i < 4:
            hit = arm(a, i % 2)
        else:
            # Two different real seek bursts. Last variation lands nearly in sync.
            second, pos, dur = cues[(i+1) % 4]
            shift = [.072, .114, .046, .004][i-4]
            b = stroke(source[second],pos,min(dur,length-shift),1.018)
            bed = np.zeros_like(a)
            layer(bed,shift,b)
            hit = overlap(arm(a,False),arm(bed,True))
        hit = fade(hit * (.182 / np.std(hit)), .001, .009)
        cuts.append(ogg(kind+"_"+str(i+1), hit))
    return cuts

r = seeks("read", reads, [(0,1.646,.244),(1,.148,.241),(2,2.235,.232),(1,1.59,.282),
                          (2,5.68,.354),(0,5.94,.365),(1,3.79,.324),(0,6.544,.281)])
w = seeks("chatter", writes, [(0,.894,.226),(1,2.734,.205),(2,5.09,.255),(0,4.139,.28),
                              (1,7.03,.366),(2,1.651,.372),(0,2.295,.322),(1,.1,.281)])
for i,cut in enumerate((w[5],w[7],r[6])):
    ogg("remove_"+str(i+1),cut)

# Audition the encoded head samples against the very same motor that the client streams.
def scatter(group):
    layer8 = np.zeros_like(hum)
    for i,t in enumerate([.05,.49,1.09,1.54,2.13,2.44,2.79,3.17,3.53,4.3,5.15,5.61,6.07,6.79,7.28]):
        layer(layer8, t, group[[0,1,4,3,5,7,2,6,1,4,0,6,3,2,7][i]])
    return layer8

sections = [spin,hum]
for i,head in enumerate([*loops,scatter(r),scatter(w)]):
    sections.append(hum + fade(head,.06,.09) * (.83 if i < 2 else .95))
sections.append(down)
demo = limit(np.concatenate(sections)*.92)
wav("Magtech X30K",demo)
wav("X30K spin-up",spin)
(preview/"X30K labels.txt").write_text("".join(f"{8*i}\t{8*i+8}\t{n}\n" for i,n in enumerate(
    ["Spin-up and dual latches","Idle","Sequential read","Sequential write","Random read","Random write","Spin-down"])))
