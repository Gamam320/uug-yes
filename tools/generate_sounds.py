#!/usr/bin/env python3
"""
Synthesizes an original beat for every ability (24) plus a few UI sounds, converts them to .ogg
and writes sounds.json. Called by generate_pack.py. Needs: numpy, scipy and ffmpeg on the PATH.

Real songs can't be bundled (copyright). To use your own audio instead, just overwrite any file in
resourcepack/assets/undergroundartists/sounds/ability/ with a MONO .ogg of the same name.
"""
import json, math, os, subprocess, tempfile
import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, fftconvolve, lfilter

SR = 44100
rng = np.random.default_rng(1234)


# ------------------------------------------------------------------ DSP basics
def tt(dur): return np.arange(int(dur * SR)) / SR
def midi(n): return 440.0 * 2 ** ((n - 69) / 12.0)
def noise(dur): return rng.uniform(-1, 1, int(dur * SR))

def hp(x, f):
    b, a = butter(2, f / (SR / 2), "high")
    return lfilter(b, a, x)

def lp(x, f):
    b, a = butter(2, min(f, SR / 2 - 200) / (SR / 2), "low")
    return lfilter(b, a, x)

def phase(freq_arr): return 2 * np.pi * np.cumsum(freq_arr) / SR

def adsr(n, a=0.005, r=0.05):
    env = np.ones(n)
    na, nr = max(1, int(a * SR)), max(1, int(r * SR))
    env[:na] = np.linspace(0, 1, na)
    env[-nr:] = np.minimum(env[-nr:], np.linspace(1, 0, nr))
    return env


# ------------------------------------------------------------------ instruments
def kick(dur=0.4, f0=165, f1=46, drive=1.6):
    t = tt(dur)
    f = f1 + (f0 - f1) * np.exp(-t * 26)
    x = np.sin(phase(f)) * np.exp(-t * 6.5)
    x[:300] += noise(300 / SR) * 0.35 * np.linspace(1, 0, 300)
    return np.tanh(x * drive)

def snare(dur=0.24):
    t = tt(dur)
    return hp(noise(dur), 1400) * np.exp(-t * 20) * 0.9 + np.sin(2 * np.pi * 188 * t) * np.exp(-t * 28) * 0.6

def clap(dur=0.28):
    t = tt(dur)
    x = np.zeros_like(t)
    for off in (0.0, 0.011, 0.022):
        s = int(off * SR)
        m = len(x) - s
        n = hp(rng.uniform(-1, 1, m), 900) * np.exp(-(np.arange(m) / SR) * 60)
        x[s:] += n * 0.7
    x += hp(noise(dur), 1100) * np.exp(-t * 16) * 0.5
    return x

def hat(open_=False):
    d = 0.3 if open_ else 0.06
    t = tt(d)
    return hp(noise(d), 7500) * np.exp(-t * (11 if open_ else 75))

def crash(dur=1.3):
    t = tt(dur)
    return hp(noise(dur), 3000) * np.exp(-t * 3.2) * 0.7

def bass808(freq, dur, glide=0.0, drive=2.4):
    t = tt(dur)
    f = freq * 2 ** ((glide * np.clip(t / max(dur, 0.01) * 1.4, 0, 1)) / 12.0)
    x = np.sin(phase(f)) * np.exp(-t * 2.4)
    x *= np.minimum(1, t / 0.006)
    return np.tanh(x * drive)

def saw_stack(freq, dur, voices=5, det=0.011, cutoff=3800):
    t = tt(dur)
    x = np.zeros_like(t)
    for v in range(voices):
        d = 1 + det * (v - (voices - 1) / 2)
        x += 2 * ((freq * d * t) % 1.0) - 1
    x = lp(x / voices, cutoff)
    return x * adsr(len(t), 0.004, 0.06) * np.exp(-t * 3.5)

def pluck(freq, dur):
    t = tt(dur)
    x = sum(np.sin(2 * np.pi * freq * k * t) / k * np.exp(-t * (5 + 2.5 * k)) for k in range(1, 7))
    return x * 0.8

def bell(freq, dur):
    t = tt(dur)
    mod = 2.4 * np.exp(-t * 4) * np.sin(2 * np.pi * freq * 2.01 * t)
    return np.sin(2 * np.pi * freq * t + mod) * np.exp(-t * 2.6)

def arp_tone(freq, dur):
    t = tt(dur)
    x = np.sin(2 * np.pi * freq * t) + 0.35 * np.sin(2 * np.pi * freq * 2 * t) + 0.2 * np.sign(np.sin(2 * np.pi * freq * t))
    return x * np.exp(-t * 9) * 0.6

def pad(freqs, dur):
    t = tt(dur)
    x = np.zeros_like(t)
    for f in freqs:
        for d in (0.994, 1.0, 1.006):
            x += 2 * ((f * d * t) % 1.0) - 1
    x = lp(x / (3 * len(freqs)), 1400)
    env = np.minimum(1, t / (dur * 0.35)) * np.minimum(1, (dur - t) / 0.25)
    return x * env * 0.8

def trombone(freq, dur):
    t = tt(dur)
    f = freq * (1 + 0.012 * np.sin(2 * np.pi * 5.5 * t))
    x = lp(2 * ((phase(f) / (2 * np.pi)) % 1.0) - 1, 1100)
    return x * adsr(len(t), 0.03, 0.08)

def riser(dur):
    t = tt(dur)
    f = 180 * (12 ** (t / dur))
    return (np.sin(phase(f)) * 0.5 + hp(noise(dur), 2500) * 0.5) * (t / dur) ** 2

def sub_boom(dur=1.0):
    t = tt(dur)
    f = 70 * np.exp(-t * 2) + 30
    return np.tanh(np.sin(phase(f)) * np.exp(-t * 3) * 2.2)

def reverb(x, wet=0.2, decay=0.9):
    if wet <= 0:
        return x
    t = tt(decay)
    ir = lp(noise(decay) * np.exp(-t * 5.5), 5500)
    y = fftconvolve(x, ir)[: len(x)]
    y *= np.max(np.abs(x)) / (np.max(np.abs(y)) + 1e-9)
    return x * (1 - wet * 0.5) + y * wet

LEADS = {"saw": saw_stack, "bell": bell, "pluck": pluck, "arp": arp_tone}


# ----------------------------------------------------------------- the styles
# Positions are in beats (4 per bar). bass/lead entries: (beat, semitones above root, length in beats[, glide])
STYLES = {
    "che": dict(  # aggressive rage: hard kicks, distorted 808, saw stabs
        bpm=150, root=38, kick=[0, 0.75, 1.5, 2, 2.5, 3.25], snare=[1, 3], clap=[],
        hats=[0, .5, 1, 1.5, 2, 2.5, 3, 3.25, 3.5, 3.75], ohat=[3.5],
        bass=[(0, 0, .7, 0), (1.5, 0, .4, 0), (2, 3, .5, 0), (3.25, -2, .7, -2)], bass_drive=3.2,
        lead="saw", lead_oct=24, leadn=[(0, 0, .3), (.75, 3, .25), (2, 0, .3), (2.75, 7, .4)],
        pad=[0, 3, 7, 12], rev=0.06),
    "nine_vicious": dict(  # dark drill: sliding 808s, rolling hats, eerie bells
        bpm=142, root=37, kick=[0, 1.75, 2.5], snare=[2], clap=[],
        hats=[0, .5, 1, 1.5, 2, 2.5, 2.667, 2.833, 3, 3.5, 3.667, 3.833], ohat=[1.5],
        bass=[(0, 0, 1.5, -5), (1.75, 0, .6, 0), (2.5, -2, 1.4, 2)], bass_drive=2.2,
        lead="bell", lead_oct=36, leadn=[(0, 0, .8), (1, 3, .8), (2, 7, .8), (3, 3, .8)],
        pad=[0, 3, 7], rev=0.22),
    "pretti_fun": dict(  # hyperpop: bright sparkly arps, bouncy bass, glitch stutters
        bpm=160, root=48, kick=[0, 1, 2, 3], snare=[], clap=[1, 3],
        hats=[0.5, 1.5, 2.5, 3.5, 3.25, 3.75], ohat=[0.5, 2.5],
        bass=[(0, 0, .3, 0), (.75, 12, .2, 0), (1.5, 0, .3, 0), (2, 7, .3, 0), (3, 0, .3, 0)], bass_drive=1.5,
        lead="arp", lead_oct=24,
        leadn=[(i * 0.25, n, .22) for i, n in enumerate([0, 4, 7, 12, 16, 12, 7, 4, 0, 5, 9, 12, 17, 12, 9, 5])],
        pad=[0, 4, 7, 12], rev=0.18, stutter=True),
    "nettspend": dict(  # pluggnb: soft kick, shaker, dreamy plucks
        bpm=130, root=44, kick=[0, 2.5], snare=[], clap=[2],
        hats=[0, .5, 1, 1.5, 2, 2.5, 3, 3.5], ohat=[],
        bass=[(0, 0, 2.4, 0), (2.5, 5, 1.5, 0)], bass_drive=1.4,
        lead="pluck", lead_oct=24, leadn=[(0, 7, .5), (.75, 10, .5), (1.5, 12, .5), (2.5, 10, .5), (3.25, 7, .6)],
        pad=[0, 7, 10, 14], rev=0.38),
    "osamason": dict(  # rage: fast, heavy distortion, supersaw riffs
        bpm=160, root=36, kick=[0, 0.5, 1.5, 2, 3], snare=[], clap=[1, 3],
        hats=[0, .25, .5, .75, 1, 1.5, 2, 2.25, 2.5, 3, 3.25, 3.5, 3.75], ohat=[1.75],
        bass=[(0, 0, .5, 0), (.5, 0, .5, 0), (1.5, -1, .5, 0), (2, 0, .5, 0), (3, 3, .8, 0)], bass_drive=4.0,
        lead="saw", lead_oct=24, leadn=[(0, 0, .2), (.5, 0, .2), (1, 3, .25), (2, 0, .2), (2.5, 6, .2), (3, 7, .5)],
        pad=[0, 6, 7, 12], rev=0.05),
    "xaviersobased": dict(  # dreamy / spacey: pads and bells, light drums
        bpm=118, root=41, kick=[0, 2.25], snare=[2], clap=[],
        hats=[0, .5, 1, 1.5, 2, 2.5, 3, 3.5], ohat=[3.5],
        bass=[(0, 0, 2, 0), (2.25, 7, 1.7, 0)], bass_drive=1.3,
        lead="bell", lead_oct=36, leadn=[(0, 0, 1), (1, 4, 1), (2, 7, 1), (3, 11, 1)],
        pad=[0, 4, 7, 11], rev=0.5),
    "glokk40": dict(  # spaz: bouncy, fast hats, hopping plucks, stutters
        bpm=148, root=39, kick=[0, 1.5, 2.75, 3.5], snare=[1, 3], clap=[],
        hats=[0, .25, .5, 1, 1.25, 1.5, 1.75, 2, 2.25, 2.5, 3, 3.25, 3.5, 3.75], ohat=[0.75],
        bass=[(0, 0, .6, 0), (1.5, 0, .5, 3), (2.75, 3, .5, 0), (3.5, -2, .5, -2)], bass_drive=2.8,
        lead="pluck", lead_oct=24, leadn=[(0, 7, .2), (.5, 10, .2), (1, 7, .2), (2.25, 12, .2), (3, 10, .2), (3.25, 7, .3)],
        pad=[0, 3, 7], rev=0.1, stutter=True),
    "bleood": dict(  # dark and slow: sub bass, eerie bells, heartbeat
        bpm=100, root=35, kick=[0, 0.5, 2.5], snare=[2], clap=[],
        hats=[1, 3], ohat=[3.5],
        bass=[(0, 0, 2.2, 0), (2.5, -2, 1.5, 0)], bass_drive=1.8,
        lead="bell", lead_oct=36, leadn=[(0, 0, 1.5), (2, -2, 1.5), (3, 3, 1)],
        pad=[0, 3, 6, 10], rev=0.55),
}


def put(buf, snd, start, gain=1.0):
    s = int(start * SR)
    if s >= len(buf):
        return
    e = min(len(buf), s + len(snd))
    buf[s:e] += snd[: e - s] * gain


def stutter(buf, start, seg=0.09, reps=4):
    s = int(start * SR)
    n = int(seg * SR)
    chunk = buf[s:s + n].copy()
    for r in range(1, reps + 1):
        put(buf, chunk * (1 - r * 0.15), start + r * seg)


def render(name, level):
    st = STYLES[name]
    spb = 60.0 / st["bpm"]
    beats = {1: 4, 2: 6, 3: 8}[level]
    buf = np.zeros(int((beats * spb + 1.2) * SR))
    root = st["root"]
    for bar in range(math.ceil(beats / 4)):
        off = bar * 4
        def ok(b): return off + b < beats
        for b in st["kick"]:
            if ok(b): put(buf, kick(), (off + b) * spb, 1.0)
        for b in st["snare"]:
            if ok(b): put(buf, snare(), (off + b) * spb, 0.65)
        for b in st["clap"]:
            if ok(b): put(buf, clap(), (off + b) * spb, 0.6)
        for b in st["hats"]:
            if ok(b): put(buf, hat(), (off + b) * spb, 0.28 * (0.8 + 0.4 * rng.random()))
        for b in st["ohat"]:
            if ok(b): put(buf, hat(True), (off + b) * spb, 0.25)
        for ent in st["bass"]:
            b, semi, ln = ent[0], ent[1], ent[2]
            glide = ent[3] if len(ent) > 3 else 0
            if ok(b): put(buf, bass808(midi(root + semi), max(0.15, ln * spb), glide, st["bass_drive"]), (off + b) * spb, 0.85)
        if level >= 2:
            inst = LEADS[st["lead"]]
            for b, semi, ln in st["leadn"]:
                if ok(b):
                    put(buf, inst(midi(root + st["lead_oct"] + semi), max(0.12, ln * spb)), (off + b) * spb, 0.42)
        if st.get("stutter") and level >= 2 and ok(3.5):
            stutter(buf, (off + 3.5) * spb)
    if level >= 3:
        put(buf, crash(), 0, 0.6)
        put(buf, sub_boom(), 0, 0.7)
        put(buf, pad([midi(root + 24 + s) for s in st["pad"]], beats * spb + 0.4), 0, 0.5)
        if st["lead"] != "bell":
            put(buf, riser(min(1.2, beats * spb * 0.35)), beats * spb - min(1.2, beats * spb * 0.35), 0.45)
    buf = reverb(buf, st["rev"])
    return finalize(buf)


def finalize(x, tail_fade=0.18):
    # trim near-silence at the end, fade, normalise, soft clip
    thresh = 0.004 * np.max(np.abs(x))
    idx = np.where(np.abs(x) > thresh)[0]
    if len(idx):
        x = x[: min(len(x), idx[-1] + int(0.05 * SR))]
    n = min(len(x), int(tail_fade * SR))
    x[-n:] *= np.linspace(1, 0, n)
    x = x / (np.max(np.abs(x)) + 1e-9) * 1.25
    return np.tanh(x) * 0.9


# --------------------------------------------------------------------- UI sounds
def ui_flow():
    buf = np.zeros(int(2.2 * SR))
    put(buf, riser(0.7), 0, 0.7)
    put(buf, crash(), 0.7, 0.6)
    put(buf, sub_boom(), 0.7, 0.9)
    for i, n in enumerate([0, 7, 12, 16, 19]):
        put(buf, bell(midi(72 + n), 0.9), 0.7 + i * 0.07, 0.4)
    return finalize(reverb(buf, 0.25))

def ui_unlock():
    buf = np.zeros(int(1.6 * SR))
    for i, n in enumerate([0, 4, 7, 12, 16]):
        put(buf, bell(midi(76 + n), 0.8), i * 0.08, 0.5)
    return finalize(reverb(buf, 0.3))

def ui_roll():
    buf = np.zeros(int(2.0 * SR))
    for i in range(8):
        put(buf, snare(0.15), i * 0.09, 0.3 + i * 0.06)
    put(buf, kick(), 0.8, 1.0)
    put(buf, crash(0.8), 0.8, 0.5)
    for i, n in enumerate([0, 7, 12, 19]):
        put(buf, arp_tone(midi(72 + n), 0.5), 0.85 + i * 0.06, 0.5)
    return finalize(reverb(buf, 0.2))

def ui_cornball():
    # sad trombone, for the cornballs
    buf = np.zeros(int(3.0 * SR))
    for start, n, ln in ((0.0, 58, 0.45), (0.5, 57, 0.45), (1.0, 56, 0.45), (1.5, 55, 1.3)):
        put(buf, trombone(midi(n), ln), start, 0.7)
    return finalize(buf)


# ----------------------------------------------------------------- file output
def write_ogg(x, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        wav = os.path.join(tmp, "x.wav")
        wavfile.write(wav, SR, (x * 32767).astype(np.int16))
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-ac", "1", "-ar", str(SR),
                        "-c:a", "libvorbis", "-q:a", "3", path], check=True)


HERE = os.path.dirname(os.path.abspath(__file__))
CUSTOM_EXT = (".mp3", ".wav", ".ogg", ".m4a", ".flac", ".opus")
DEFAULT_CLIPS = {"1": {"start": 0, "length": 2.5}, "2": {"start": 12, "length": 3.5}, "3": {"start": 24, "length": 5.0}}


def cut_clip(src, start, length, out):
    """Cut [start, start+length] out of any audio file into a mono ogg with short fades."""
    os.makedirs(os.path.dirname(out), exist_ok=True)
    tmp = out + ".tmp.ogg"
    af = f"afade=t=in:d=0.02,afade=t=out:st={max(0.0, length - 0.4):.2f}:d=0.4,loudnorm=I=-16:TP=-1.5"
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-ss", str(start), "-t", str(length), "-i", src, "-af", af,
                    "-ac", "1", "-ar", str(SR), "-c:a", "libvorbis", "-q:a", "4", tmp], check=True)
    probe = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", tmp],
                           capture_output=True, text=True).stdout.strip()
    try:
        dur = float(probe)
    except ValueError:
        dur = 0.0
    if dur < min(0.5, length * 0.5):   # start time was past the end of the song, nothing was cut
        os.remove(tmp)
        return False
    os.replace(tmp, out)
    return True


def apply_custom(ns_dir, root=None):
    """If custom_sounds/<artist>.(mp3|wav|ogg|m4a|flac) exists, its clips replace the synthesized beats."""
    root = root or os.path.join(HERE, "..", "custom_sounds")
    if not os.path.isdir(root):
        return
    cfg = {}
    cfg_path = os.path.join(root, "clips.json")
    if os.path.exists(cfg_path):
        with open(cfg_path) as f:
            cfg = json.load(f)
    for key in STYLES:
        src = next((os.path.join(root, key + ext) for ext in CUSTOM_EXT if os.path.exists(os.path.join(root, key + ext))), None)
        if not src:
            continue
        spec = {lvl: dict(DEFAULT_CLIPS[lvl]) for lvl in DEFAULT_CLIPS}
        spec.update({lvl: dict(v) for lvl, v in cfg.get("default", {}).items()})
        for lvl, v in cfg.get(key, {}).items():
            spec[lvl] = dict(spec.get(lvl, {}), **v)
        for lvl in ("1", "2", "3"):
            out = os.path.join(ns_dir, "sounds", "ability", f"{key}_{lvl}.ogg")
            ok = cut_clip(src, spec[lvl]["start"], spec[lvl]["length"], out)
            print(f"custom {key} ability {lvl}: " + ("clip from " + os.path.basename(src) if ok else "start time is past the end of the file, kept the synthesized beat"))


def generate(ns_dir):
    events = {}
    for key in STYLES:
        for level in (1, 2, 3):
            ev = f"ability.{key}_{level}"
            write_ogg(render(key, level), os.path.join(ns_dir, "sounds", "ability", f"{key}_{level}.ogg"))
            events[ev] = {"sounds": [{"name": f"undergroundartists:ability/{key}_{level}"}]}
    for name, fn in (("flow", ui_flow), ("unlock", ui_unlock), ("roll", ui_roll), ("cornball", ui_cornball)):
        write_ogg(fn(), os.path.join(ns_dir, "sounds", "ui", f"{name}.ogg"))
        events[f"ui.{name}"] = {"sounds": [{"name": f"undergroundartists:ui/{name}"}]}
    apply_custom(ns_dir)
    with open(os.path.join(ns_dir, "sounds.json"), "w") as f:
        json.dump(events, f, indent=2)
    print(f"Generated {len(events)} sound events")


if __name__ == "__main__":
    here = os.path.dirname(os.path.abspath(__file__))
    generate(os.path.join(here, "..", "resourcepack", "assets", "undergroundartists"))
