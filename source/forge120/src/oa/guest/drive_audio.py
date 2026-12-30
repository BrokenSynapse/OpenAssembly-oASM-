"""Usage: python drive_audio.py brown.wav rex.wav ffmpeg cd.wav. Both motors run at the recording speed."""
from pathlib import Path
import struct, subprocess, sys, wave
import numpy as np

def decode(path):
    return np.frombuffer(subprocess.check_output([sys.argv[3], "-v", "error", "-i", str(path),
                         "-ar", "32000", "-ac", "1", "-f", "f32le", "pipe:1"]), "<f4")

def resample(samples):
    # Band-limit before reducing the sample rate, preserving playback duration.
    raw = subprocess.check_output([sys.argv[3], "-v", "error", "-f", "f32le", "-ar", "48000", "-ac", "1",
                                    "-i", "pipe:0", "-ar", "32000", "-f", "f32le", "pipe:1"],
                                   input=samples.astype('<f4').tobytes())
    return np.frombuffer(raw, "<f4").astype(float)

def render(name, path, up_range, hold_range, down_range, target, expected):
  with wave.open(path) as recording:
    assert recording.getframerate() == 48000 and recording.getsampwidth() == 2
    def extract(t, seconds):
        recording.setpos(round(48000*t))
        raw = recording.readframes(round(48000*seconds))
        return np.frombuffer(raw, "<i2").reshape(-1, recording.getnchannels()).mean(axis=1) / 32768.
    def motor(t, seconds):
        raw = extract(t, seconds)
        # Resample from the original 48 kHz to the motor stream's 32 kHz.
        return resample(raw)
    up = motor(*up_range)
    hold = motor(*hold_range)
    down = motor(*down_range)
    pcm = extract(165, 30) if name == 'brown' else None

  # Align the recording at both ends of the loop, making the wrap an
  # ordinary pair of adjacent samples from the same take.
  n = 5600
  def best(signal, target):
      return max(range(740), key=lambda i: np.dot(signal[i:i+n],target))
  def blend(left, right):
      w = np.sin(np.linspace(0, np.pi/2,n))**2
      return left*(1-w) + right*w
  start = best(hold, up[-n:])
  hold = hold[start:]
  s = np.concatenate([up[:-n], blend(up[-n:],hold[:n]), hold[n:]])
  loop = len(up) + np.argmin(abs(np.diff(s[len(up)-1:len(up)+512])))
  end = len(s)-740-n
  end += best(s[end:], s[loop-n:loop])
  s = np.concatenate([s[:end],blend(s[end:end+n],s[loop-n:loop])])
  s[:1024] *= np.sin(np.linspace(0,np.pi/2,1024))**2
  down[-8200:] *= np.cos(np.linspace(0,np.pi/2,8200))**2
  s *= target / np.std(s[loop:])
  down *= target / np.std(down[:6400])
  audio = np.concatenate([s,down])
  # Leave headroom for loud parking transients.
  over = np.abs(audio) > .5
  audio[over] = np.sign(audio[over]) * (.5 + .36*np.tanh((abs(audio[over])-.5)/.36))
  peak = np.argmax(abs(np.fft.rfft(s[loop:]*np.hanning(len(s)-loop),320000))) / 10
  assert abs(peak-expected)<1 and abs(s[-1]-s[loop]) < .01
  Path(__file__).with_name(name+".motor").write_bytes(struct.pack("<III",loop,len(s),len(down))+
      np.rint(audio*32767).astype("<i2").tobytes())
  print(name,peak,"Hz, seam",abs(s[-1]-s[loop]),"RMS",np.std(s[loop:]))
  return pcm

render('rex',sys.argv[2],(.70,4.92),(13.78,2.21),(16.06,6.59),.128,250.8)
pcm = render('brown',sys.argv[1],(1.49,3.2),(8.64,2.95),(205.34,2.74),.116,86.7)
# Keep the natural actuator cadence. The motor mixer supplies the continuous
# spindle tone separately, so remove the original motor and its harmonics.
hz = np.fft.rfftfreq(len(pcm), 1 / 48000)
gain = 1 / (1 + (105 / np.maximum(1, hz)) ** 6 + (hz / 5600) ** 8)
for harmonic in range(1, 17):
    gain *= 1 - .994 * np.exp(-.5 * ((hz - 86.7 * harmonic) / (10 + harmonic)) ** 2)
pcm = np.fft.irfft(np.fft.rfft(pcm) * gain, len(pcm))
pcm = resample(pcm)
fade = 3200
angle = np.linspace(0, np.pi/2, fade)
pcm[:fade] = pcm[:fade] * np.sin(angle) + pcm[-fade:] * np.cos(angle)
pcm = pcm[:-fade]
pcm *= min(.72 / np.max(abs(pcm)), .058 / np.std(pcm))
out = Path(__file__).with_name("brown_transfer.ogg")
subprocess.run([sys.argv[3], "-v", "error", "-y", "-f", "f32le", "-ar", "32000", "-ac", "1",
               "-i", "pipe:0", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "5", str(out)],
               input=pcm.astype("<f4").tobytes(), check=True)
x = decode(out)
assert np.max(abs(x)) < .85 and abs(x[0]-x[-1]) < .08
print("EA Brown", len(x)/32000, "seconds, RMS", np.std(x), "peak", max(abs(x)), "seam", abs(x[0]-x[-1]))

# The optical spin cue in the original pack ends at 1.12x, so continue
# its stable final second at the same speed until the disc parks.
with wave.open(sys.argv[4]) as w:
    assert w.getframerate() == 48000 and w.getsampwidth() == 2
    w.setpos(4*48000 + 28800)
    raw = np.frombuffer(w.readframes(60000), "<i2").reshape(-1, w.getnchannels()).mean(axis=1)
pcm = np.interp(np.arange(0, len(raw)-1, 1.5*1.12), np.arange(len(raw)), raw)
pcm -= pcm.mean()
fade = 4800
extra = max(range(900),key=lambda n: np.dot(pcm[:fade], pcm[-fade-900+n:-900+n]))
pcm = pcm[:len(pcm)-900+extra]
w = np.sin(np.linspace(0,np.pi/2,fade))**2
pcm[:fade] = pcm[:fade]*w + pcm[-fade:]*(1-w)
pcm = pcm[:-fade]
pcm *= .085/np.std(pcm)
out = Path(__file__).with_name('cd_idle.ogg')
subprocess.run([sys.argv[3], "-v", "error", "-y", "-f", "f32le", "-ar", "32000", "-ac", "1",
               "-i", "pipe:0", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "5", str(out)],
               input=pcm.astype("<f4").tobytes(), check=True)
x = decode(out)
assert np.max(abs(x)) < .85 and abs(x[0]-x[-1]) < .08
print("Optical", len(x)/32000, "seconds, RMS", np.std(x), "peak", max(abs(x)), "seam", abs(x[0]-x[-1]))
