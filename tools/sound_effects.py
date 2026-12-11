#!/usr/bin/env python3
"""Synthesizes every sound effect of the mod and writes sounds.json (DESIGN.md §4.4).

All sounds are made here from oscillators, noise, filters and envelopes, so they are our own (MIT) and need no
attribution. Each sound is a function below; the EVENTS table at the end maps sound events to them, with the
number of variants (Minecraft picks one at random per play), the volume and the distance at which they fade out.

- weapons: the guns fire small blue pellets, so a shot is a futuristic pellet launch: a soft pneumatic pop, a sweeping
  "pew" that opens bright and electric and settles into a clean tone, a light thump, a short hiss and a faint energy
  shimmer, in a small room tail; no crack or boom. Each gun has its own numbers (GUNS).
- explosions: crack, sub-bass drop, saturated boom, a long rumble and debris crackle.
- tones (lock-on, warnings, radar): short soft-edged tones; the shooter's lock tones are sines, the target's
  warnings harsher squares, so the two never sound alike.
- loops (rocket in flight, and the shelved block loops): built circularly, every noise and modulation
  repeats exactly after the loop length, so they loop without a seam.

Needs numpy and ffmpeg with libvorbis. Writes mono Ogg Vorbis (positional sounds must be mono) to
assets/fusionfactions/sounds/ and assets/fusionfactions/sounds.json. Edit this script, not the files.

Sounds in SHELVED are kept for later but are not in the game: they are written to tools/shelved_sounds/ (outside
the mod's resources, so they aren't in the jar) and left out of sounds.json.

Run from the repository root:  python3 tools/sound_effects.py
"""
import json
import subprocess
import zlib
from pathlib import Path

import numpy as np

SR = 44100
ROOT = Path('src/main/resources/assets/fusionfactions')
SOUNDS = ROOT / 'sounds'


# --- building blocks ---------------------------------------------------------------------------------------------

def n(seconds):
    return int(round(seconds * SR))


def time(seconds):
    return np.arange(n(seconds)) / SR


def lp(fc, order=2):
    return lambda f: 1.0 / np.sqrt(1.0 + (f / fc) ** (2 * order))


def hp(fc, order=2):
    return lambda f: 1.0 / np.sqrt(1.0 + (fc / np.maximum(f, 1e-3)) ** (2 * order))


def bp(fc, q=1.0):
    return lambda f: 1.0 / np.sqrt(1.0 + (q * (f / fc - fc / np.maximum(f, 1e-3))) ** 2)


def filt(x, *responses):
    """Zero-phase filtering in the frequency domain. Circular, so filtered loops stay seamless. Filter sources
    before giving them an envelope, so attacks stay sharp."""
    spectrum = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1.0 / SR)
    for response in responses:
        spectrum = spectrum * response(f)
    return np.fft.irfft(spectrum, len(x))


def tv_filter(x, response_at, frame=2048, hop=256):
    """A filter that changes over time: response_at(t) gives the response for the frame around t seconds."""
    window = np.hanning(frame + 1)[:-1]
    padded = np.concatenate([np.zeros(frame), x, np.zeros(frame)])
    out = np.zeros_like(padded)
    norm = np.zeros_like(padded)
    f = np.fft.rfftfreq(frame, 1.0 / SR)
    for start in range(0, len(padded) - frame, hop):
        t = (start + frame / 2 - frame) / SR
        y = np.fft.irfft(np.fft.rfft(padded[start:start + frame] * window) * response_at(t)(f), frame) * window
        out[start:start + frame] += y
        norm[start:start + frame] += window ** 2
    return (out / np.maximum(norm, 1e-6))[frame:frame + len(x)]


def noise(rng, seconds, slope=0.0, *responses):
    """Noise with a spectral slope (0 white, 1 pink, 2 brown), shaped by filters. Generated circularly."""
    m = n(seconds)
    spectrum = rng.standard_normal(m // 2 + 1) + 1j * rng.standard_normal(m // 2 + 1)
    f = np.fft.rfftfreq(m, 1.0 / SR)
    spectrum *= np.maximum(f, 1.0) ** (-slope / 2.0)
    spectrum[0] = 0.0
    if slope > 0:
        # Pink and brown noise would otherwise carry most of their energy below hearing, as slow swings.
        spectrum *= hp(30, 2)(f)
    for response in responses:
        spectrum = spectrum * response(f)
    x = np.fft.irfft(spectrum, m)
    return x / (np.std(x) + 1e-12)


def wobble(rng, seconds, rate):
    """A slow random modulation around 0 (roughly -1..1) that changes about `rate` times a second."""
    x = noise(rng, seconds, 0.0, lp(rate, 2))
    return x / (np.max(np.abs(x)) + 1e-12)


def phase(freq, m):
    return 2.0 * np.pi * np.cumsum(np.broadcast_to(np.asarray(freq, dtype=float), (m,))) / SR


def sine(freq, seconds, start_phase=0.0):
    m = n(seconds)
    return np.sin(phase(freq, m) + start_phase)


def wave(freq, seconds, kind='saw', max_freq=15000.0):
    """Band-limited saw, square or triangle (harmonics fade out below max_freq, so sweeps don't alias)."""
    m = n(seconds)
    ph = phase(freq, m)
    f0 = np.broadcast_to(np.asarray(freq, dtype=float), (m,))
    out = np.zeros(m)
    for k in range(1, 200):
        if kind != 'saw' and k % 2 == 0:
            continue
        weight = np.clip((max_freq - k * f0) / 2000.0, 0.0, 1.0)
        if not weight.any():
            break
        if kind == 'tri':
            amp = (1.0 if (k // 2) % 2 == 0 else -1.0) / (k * k)
        else:
            amp = 1.0 / k
        out += amp * weight * np.sin(k * ph)
    return out / (np.max(np.abs(out)) + 1e-12)


def glide(f0, f1, tau, seconds):
    """A frequency that moves from f0 towards f1 with time constant tau (the "pew" curve)."""
    return f1 + (f0 - f1) * np.exp(-time(seconds) / tau)


def env(seconds, attack=0.001, decay=0.1, hold=0.0):
    """Linear attack, then hold, then exponential decay."""
    t = time(seconds)
    a = np.clip(t / attack, 0.0, 1.0) if attack > 0 else 1.0
    d = np.where(t < attack + hold, 1.0, np.exp(-(t - attack - hold) / decay))
    return a * d


def gate(seconds, attack=0.005, release=0.01):
    """Flat, with soft raised-cosine edges."""
    t = time(seconds)
    a = 0.5 - 0.5 * np.cos(np.pi * np.clip(t / attack, 0.0, 1.0))
    r = 0.5 - 0.5 * np.cos(np.pi * np.clip((seconds - t) / release, 0.0, 1.0))
    return a * r


def metal(rng, freqs, decays, seconds):
    """A struck metal part: inharmonic partials, each with its own decay."""
    out = np.zeros(n(seconds))
    for i, (f, d) in enumerate(zip(freqs, decays)):
        out += sine(f * rng.uniform(0.98, 1.02), seconds, rng.uniform(0, 2 * np.pi)) * env(seconds, 0.0005, d) / (i + 1) ** 0.5
    return out


def click(rng, center=3000.0, decay=0.003, q=0.8, seconds=0.03):
    return noise(rng, seconds, 0.0, bp(center, q)) * env(seconds, 0.0002, decay)


def thump(f0, f1, decay, seconds=None, tau=0.03):
    seconds = seconds or decay * 6
    return sine(glide(f0, f1, tau, seconds), seconds) * env(seconds, 0.001, decay)


def tone(freq, seconds, kind='sine', attack=0.004, release=0.02, brightness=1.0):
    if kind == 'sine':
        x = sine(freq, seconds) + 0.18 * brightness * sine(3 * freq, seconds)
    else:
        x = wave(freq, seconds, kind, max_freq=freq * 9 * brightness)
    return x * gate(seconds, attack, release)


def fftconvolve(a, b):
    size = len(a) + len(b) - 1
    nfft = 1 << (size - 1).bit_length()
    return np.fft.irfft(np.fft.rfft(a, nfft) * np.fft.rfft(b, nfft), nfft)[:size]


def reverb(rng, x, rt60, mix, tone_hz=3000.0, predelay=0.012):
    """A plain outdoor-ish tail: the dry sound plus its convolution with decaying, darkened noise (without the
    lowest frequencies, which would make it boom)."""
    length = rt60 * 1.1
    ir = rng.standard_normal(n(length)) * np.exp(-6.9 * time(length) / rt60)
    ir = filt(ir, lp(tone_hz, 1), hp(150, 1))
    ir[:n(predelay)] = 0.0
    ir /= np.sqrt(np.sum(ir ** 2)) + 1e-12
    wet = fftconvolve(x, ir)
    dry = np.concatenate([x, np.zeros(len(wet) - len(x))])
    return dry + mix * wet


def sat(x, drive):
    """Soft clipping, for punch: normalizes, then tanh."""
    x = x / (np.max(np.abs(x)) + 1e-12)
    return np.tanh(drive * x) / np.tanh(drive)


class Track:
    """A buffer that layers are added into; a looping track wraps what runs past its end around to the start."""

    def __init__(self, seconds, loop=False):
        self.buf = np.zeros(n(seconds))
        self.loop = loop

    def add(self, signal, at=0.0, gain=1.0):
        start = n(at)
        if self.loop:
            idx = (start + np.arange(len(signal))) % len(self.buf)
            np.add.at(self.buf, idx, signal * gain)
        else:
            end = min(len(self.buf), start + len(signal))
            if end > start:
                self.buf[start:end] += signal[:end - start] * gain
        return self


def periodic(freq, seconds):
    """A sine at a frequency rounded so that it repeats exactly in `seconds` (for loops)."""
    cycles = max(1, round(freq * seconds))
    return np.sin(2 * np.pi * cycles * time(seconds) / seconds)


# --- weapons -----------------------------------------------------------------------------------------------------

# The guns fire small blue pellets (DESIGN.md §4.2), so a shot is a futuristic pellet launch, not a gunshot: a soft
# pneumatic pop as the pellet leaves the barrel, a sweeping "pew" that opens bright and electric and settles into a
# clean tone, a light low thump for weight, a short airy hiss and a faint energy shimmer, in a small, short room tail.
# No crack, boom or outdoor rumble (owner, 2026-11-07). The shotgun fires a cluster of pews; the sniper rifle adds the
# ring of a magnetic coil and a long, falling pew.
GUNS = {
    # length; pew (from Hz, to Hz, glide tau, decay, FM index); pop (centre Hz, decay); thump (from, to, decay);
    # air (hiss decay); shimmer (Hz, decay) or None; pellets (pews, spread in s, detune); ring (partials Hz, decays) or None;
    # layer gains (pew, pop, thump, air, shimmer, ring); tail (rt60, mix, tone); optional drive (soft clipping).
    # The peak levels in EVENTS keep each gun about as loud as its old gunshot.
    'pistol': dict(length=0.55, pew=(2300, 520, 0.022, 0.075, 2.5), pop=(1700, 0.010), thump=(150, 70, 0.030), air=0.030,
                   shimmer=(3600, 0.07), pellets=(1, 0.0, 0.0), ring=None,
                   gains=(1.0, 0.5, 0.55, 0.10, 0.08, 0.0), tail=(0.45, 0.22, 5000)),
    'auto_pistol': dict(length=0.45, pew=(2700, 640, 0.018, 0.058, 2.2), pop=(2000, 0.008), thump=(170, 80, 0.024), air=0.025,
                        shimmer=(4000, 0.055), pellets=(1, 0.0, 0.0), ring=None,
                        gains=(1.0, 0.5, 0.5, 0.10, 0.08, 0.0), tail=(0.38, 0.2, 5200)),
    'smg': dict(length=0.36, pew=(3100, 780, 0.014, 0.045, 2.0), pop=(2300, 0.006), thump=(190, 95, 0.019), air=0.020,
                shimmer=(4400, 0.045), pellets=(1, 0.0, 0.0), ring=None,
                gains=(1.0, 0.5, 0.45, 0.10, 0.07, 0.0), tail=(0.32, 0.18, 5500)),
    'shotgun': dict(length=0.9, pew=(2000, 380, 0.020, 0.070, 2.0), pop=(1000, 0.030), thump=(115, 48, 0.070), air=0.060,
                    shimmer=(3000, 0.09), pellets=(7, 0.016, 0.22), ring=None,
                    gains=(1.0, 0.8, 0.9, 0.18, 0.08, 0.0), tail=(0.6, 0.25, 4500), drive=1.7),
    'sniper_rifle': dict(length=1.6, pew=(3600, 150, 0.055, 0.22, 1.8), pop=(2400, 0.012), thump=(100, 38, 0.12), air=0.080,
                         shimmer=(5200, 0.25), pellets=(1, 0.0, 0.0), ring=((1840, 3020, 4410, 6150), (0.6, 0.45, 0.32, 0.2)),
                         gains=(1.0, 0.6, 0.9, 0.15, 0.10, 0.18), tail=(1.1, 0.3, 4000)),
    'gatling_gun': dict(length=0.2, pew=(2900, 1100, 0.009, 0.026, 1.5), pop=(2600, 0.004), thump=(230, 130, 0.012), air=0.012,
                        shimmer=None, pellets=(1, 0.0, 0.0), ring=None,
                        gains=(1.0, 0.45, 0.35, 0.08, 0.0, 0.0), tail=(0.15, 0.1, 6000)),
}


def pew(f0, f1, tau, decay, index, seconds, ratio=1.5):
    """A sine sweeping down from f0 towards f1: the pellet's "pew". Frequency modulated at first, so it opens with a
    bright, electric edge and settles into a clean tone. The modulation is kept low enough that no sideband passes
    18 kHz, so the sweep doesn't alias."""
    m = n(seconds)
    f = glide(f0, f1, tau, seconds)
    index = min(index, max(0.0, (18000.0 - f0) / (f0 * ratio) - 1.0))
    modulation = index * np.exp(-time(seconds) / tau) * np.sin(phase(f * ratio, m))
    return np.sin(phase(f, m) + modulation) * env(seconds, 0.0008, decay)


def pellet_shot(rng, p):
    d = rng.uniform(0.97, 1.03)
    s = p['length']
    f0, f1, tau, decay, index = p['pew']
    voices, spread, detune = p['pellets']
    pews = Track(s)
    for _ in range(voices):
        k = d * (1.0 + rng.uniform(-detune, detune)) if voices > 1 else d
        at = rng.uniform(0.0, spread) if voices > 1 else 0.0
        pews.add(pew(f0 * k, f1 * k, tau, decay, index, s), at, 1.0 / np.sqrt(voices))
    pop_f, pop_decay = p['pop']
    pop = noise(rng, s, 0.0, bp(pop_f * d, 0.9), lp(7000, 2)) * env(s, 0.0003, pop_decay)
    thump_from, thump_to, thump_decay = p['thump']
    low = thump(thump_from * d, thump_to * d, thump_decay, s)
    air = noise(rng, s, 0.0, hp(4500, 2)) * env(s, 0.002, p['air'])
    g_pew, g_pop, g_thump, g_air, g_shimmer, g_ring = p['gains']
    # Noise bursts are scaled to a peak of 1 like the tones, so the gains compare directly.
    dry = (g_pew * pews.buf + g_pop * pop / (np.max(np.abs(pop)) + 1e-12) + g_thump * low
           + g_air * air / (np.max(np.abs(air)) + 1e-12))
    if p['shimmer']:
        shimmer_f, shimmer_decay = p['shimmer']
        # Two close tones that beat against each other, like a coil discharging.
        shimmer = 0.5 * (sine(shimmer_f * d, s) + sine(shimmer_f * d * 1.013, s, rng.uniform(0, 2 * np.pi)))
        dry += g_shimmer * shimmer * env(s, 0.003, shimmer_decay)
    if p['ring']:
        partials, decays = p['ring']
        dry += g_ring * metal(rng, [f * d for f in partials], decays, s)
    if p.get('drive'):
        # Soft clipping evens out the peaks where many pews start together, so a burst is as loud as a single shot.
        dry = sat(dry, p['drive'])
    rt60, mix, tone_hz = p['tail']
    return Track(s).add(reverb(rng, dry, rt60, mix, tone_hz)).buf


def rocket_launcher_fire(rng):
    s = 1.8
    bang = sat(noise(rng, s, 0.0, hp(1000, 2)) * env(s, 0.0003, 0.01) + thump(90, 35, 0.15, s), 2.5)
    # The whoosh's band rises from 500 to 2800 Hz in 0.4 s, then falls back towards 1500 Hz.
    band = lambda t: bp(500 + 2300 * min(t / 0.4, 1.0) - 1300 * max(0.0, t - 0.4) / 1.4, 0.9)
    whoosh = tv_filter(noise(rng, s), band) * env(s, 0.03, 0.35, hold=0.25)
    backblast = noise(rng, s, 2.0, lp(900, 2)) * env(s, 0.005, 0.25)
    dry = 0.9 * bang + 0.8 * whoosh + 0.7 * backblast
    return Track(2.6).add(reverb(rng, dry, 1.2, 0.35, 2500)).buf


def gatling_spin(rng):
    """The gatling's barrels spinning up over 1 s (its default 20-tick spin-up), then a short tail. The game plays it
    only while the trigger is held (client.SpinSounds), pitched to the configured spin-up. client.SpinSounds also
    knows this whine's curve, length and tail, to start the spin-down at the right pitch: change its constants
    if this sound changes."""
    s = 1.3
    t = time(s)
    f = 70 + 520 * (1 - np.exp(-t / 0.45))
    whine = filt(wave(f, s), lp(2500, 2)) * 0.35 + sine(f * 4, s) * 0.12
    rate = 6 + 34 * np.clip(t / 1.0, 0, 1) ** 0.8
    ticks = np.floor(np.cumsum(rate) / SR)
    rattle = Track(s)
    for i in np.nonzero(np.diff(ticks))[0]:
        rattle.add(click(rng, rng.uniform(1600, 2600), 0.004), i / SR, rng.uniform(0.15, 0.3))
    fade = np.clip((s - t) / 0.25, 0, 1)
    return (whine + rattle.buf) * np.clip(t / 0.05, 0, 1) * fade


def gatling_spin_down(rng):
    """The barrels coasting to a stop when the trigger is released during the spin-up: the spin-up's whine, from full
    speed (540 Hz) gliding smoothly down, and its rattle slowing with it, both fading as the barrels slow. The game
    crossfades into it, pitched to the speed the barrels had reached (client.SpinSounds)."""
    s = 0.9
    t = time(s)
    # The barrels hold their speed for a moment, then slow quickly: the start overlaps the spin-up as the game fades it
    # out, so the two meet at the same pitch.
    speed = np.exp(-(t / 0.25) ** 1.5)
    f = 45 + 495 * speed
    whine = filt(wave(f, s), lp(2500, 2)) * 0.35 + sine(f * 4, s) * 0.12
    rate = 40 * speed
    ticks = np.floor(np.cumsum(rate) / SR)
    rattle = Track(s)
    for i in np.nonzero(np.diff(ticks))[0]:
        rattle.add(click(rng, rng.uniform(1600, 2600), 0.004), i / SR, rng.uniform(0.15, 0.3) * speed[i] ** 0.5)
    # Quieter as the barrels slow. It fades in over 0.1 s while the game fades the spin-up out over 0.15 s.
    fade_in = 0.5 - 0.5 * np.cos(np.pi * np.clip(t / 0.1, 0, 1))
    level = speed ** 0.6 * fade_in * np.clip((s - t) / 0.2, 0, 1)
    return (whine + rattle.buf) * level


def weapon_empty(rng):
    out = Track(0.15)
    for at, g in ((0.0, 1.0), (0.03, 0.7)):
        out.add(click(rng, 3500, 0.002, 0.6), at, g)
        out.add(sine(3800, 0.05) * env(0.05, 0.0005, 0.015), at, 0.35 * g)
    out.add(sine(glide(700, 250, 0.03, 0.08), 0.08) * env(0.08, 0.002, 0.04), 0.035, 0.25)
    return out.buf


def weapon_reload(rng):
    out = Track(0.2)
    out.add(click(rng, rng.uniform(2200, 2800), 0.003), 0.0, 1.0)
    out.add(thump(190, 150, 0.025, 0.12), 0.0, 0.8)
    out.add(metal(rng, (1700, 3100), (0.03, 0.02), 0.12), 0.0, 0.3)
    out.add(click(rng, 3000, 0.002), 0.045, 0.5)
    out.add(sine(glide(450, 1100, 0.03, 0.1), 0.1) * env(0.1, 0.005, 0.04), 0.06, 0.25)
    return out.buf


def weapon_reload_done(rng):
    out = Track(0.65)
    out.add(click(rng, 2400, 0.004), 0.0, 1.0)
    out.add(thump(160, 120, 0.05, 0.25), 0.0, 1.0)
    out.add(click(rng, 3200, 0.003), 0.05, 0.7)
    out.add(thump(220, 160, 0.03, 0.15), 0.05, 0.5)
    t = time(0.32)
    out.add(sine(300 + 1500 * (t / 0.32) ** 1.5, 0.32) * np.clip(t / 0.25, 0, 1) * gate(0.32, 0.01, 0.03), 0.08, 0.3)
    out.add(sine(1800, 0.25) * env(0.25, 0.001, 0.1) + 0.4 * sine(3600, 0.25) * env(0.25, 0.001, 0.05), 0.4, 0.35)
    return out.buf


def hit_marker(rng):
    out = Track(0.08)
    out.add(noise(rng, 0.08, 0.0, hp(3000, 2)) * env(0.08, 0.0002, 0.003), 0.0, 0.6)
    out.add(sine(2300, 0.08) * env(0.08, 0.0005, 0.02), 0.0, 0.5)
    out.add(sine(1500, 0.08) * env(0.08, 0.0005, 0.012), 0.0, 0.3)
    return out.buf


def headshot(rng):
    out = Track(0.45).add(hit_marker(rng))
    out.add(noise(rng, 0.1, 0.0, bp(1200, 1.0)) * env(0.1, 0.0005, 0.02), 0.0, 0.5)
    out.add(sine(2650, 0.45) * env(0.45, 0.001, 0.18), 0.005, 0.6)
    out.add(sine(2650 * 2.76, 0.45) * env(0.45, 0.001, 0.08), 0.005, 0.3)
    out.add(sine(1325, 0.45) * env(0.45, 0.001, 0.25), 0.005, 0.25)
    return out.buf


# --- explosions --------------------------------------------------------------------------------------------------

def explosion(rng, length, sub, boom, rumble, debris, drive, tail):
    """sub = (from, to, decay), boom = (lowpass, decay), rumble = (lowpass, decay, gain), debris = count,
    tail = (rt60, mix)."""
    crack = noise(rng, length, 0.0, hp(700, 2)) * env(length, 0.0005, 0.02)
    low = thump(sub[0], sub[1], sub[2], length, tau=0.15)
    body = noise(rng, length, 1.0, lp(boom[0], 2)) * env(length, 0.002, boom[1])
    roll = noise(rng, length, 2.0, lp(rumble[0], 2)) * (0.7 + 0.3 * wobble(rng, length, 3)) * env(length, 0.05, rumble[1])
    bits = Track(length)
    for _ in range(debris):
        at = rng.exponential(length * 0.25)
        if at < length - 0.05:
            bits.add(click(rng, rng.uniform(1500, 5000), rng.uniform(0.003, 0.008), 2.0), at, rng.uniform(0.2, 1.0) * np.exp(-at / length * 2))
    dry = sat(0.9 * crack + 1.0 * low + 1.0 * body, drive) + rumble[2] * roll / (np.max(np.abs(roll)) + 1e-12) + 0.25 * bits.buf
    return Track(length).add(reverb(rng, dry, tail[0], tail[1], 1500)).buf


def missile_explode(rng):
    return explosion(rng, 5.0, (55, 28, 0.6), (900, 1.2), (220, 1.4, 0.6), 60, 3.0, (2.5, 0.4))


def rocket_explode(rng):
    return explosion(rng, 2.2, (100, 40, 0.2), (2500, 0.25), (300, 0.5, 0.4), 20, 2.5, (1.2, 0.35))


def missile_shot_down(rng):
    burst = explosion(rng, 3.0, (120, 50, 0.15), (1800, 0.3), (300, 0.6, 0.35), 25, 2.5, (1.5, 0.35))
    out = Track(3.0).add(burst)
    out.add(filt(burst, lp(1500, 2)), 0.45, 0.35)
    out.add(filt(burst, lp(900, 2)), 1.1, 0.2)
    return out.buf


def missile_emp(rng):
    s = 3.0
    t = time(s)
    out = Track(s)
    out.add(thump(90, 32, 0.35, s, tau=0.2), 0.0, 1.0)
    spikes = (rng.random(n(s)) < 0.004).astype(float) * rng.uniform(0.3, 1.0, n(s))
    spiky = fftconvolve(spikes, np.exp(-time(0.004) / 0.0008))[:n(s)]
    out.add(noise(rng, s, 0.0, bp(3500, 0.8)) * spiky * env(s, 0.002, 0.5), 0.0, 0.9)
    out.add(filt(wave(glide(2400, 400, 0.04, 0.4), 0.4), lp(6000, 2)) * env(0.4, 0.001, 0.08), 0.0, 0.5)
    down = wave(900 * np.exp(-t / 0.6) + 45, s)
    down = tv_filter(down, lambda tt: lp(max(200.0, 4000.0 * np.exp(-tt / 0.7)), 2)) * env(s, 0.05, 1.0)
    out.add(down, 0.0, 0.45)
    hum = filt(wave(50 - 15 * t / s, s), lp(400, 2)) * env(s, 0.01, 1.5)
    out.add(hum, 0.0, 0.3)
    return Track(3.8).add(reverb(rng, out.buf, 1.8, 0.35, 2500)).buf


# --- missiles, rockets, interceptor ------------------------------------------------------------------------------

def missile_launch(rng):
    s = 6.0
    t = time(s)
    ignition = sat(noise(rng, s, 0.0, hp(900, 2)) * env(s, 0.0005, 0.015) + thump(70, 30, 0.3, s), 2.5)
    source = noise(rng, s, 2.0) + 0.25 * noise(rng, s)
    roar = tv_filter(source, lambda tt: lp(max(500.0, 3500.0 * np.exp(-max(tt - 0.3, 0.0) / 2.5)), 2))
    roar *= 1 + 0.25 * wobble(rng, s, 25)
    shape = np.clip(t / 0.25, 0, 1) * np.where(t < 2.5, 1.0, np.exp(-(t - 2.5) / 1.2))
    crackle = Track(s)
    for _ in range(120):
        at = rng.exponential(1.2)
        if at < s - 0.05:
            crackle.add(click(rng, rng.uniform(2000, 4000), 0.003, 2.0), at, rng.uniform(0.2, 0.6) * np.exp(-at / 1.5))
    dry = 0.9 * ignition + 0.8 * roar / np.max(np.abs(roar)) * shape + 0.4 * crackle.buf
    return Track(s).add(reverb(rng, dry, 2.5, 0.4, 2000)).buf


def missile_incoming(rng):
    s = 4.0
    t = time(s)
    f = 520 + 1380 * np.exp(-t / 2.2)
    whistle = sine(f * (1 + 0.006 * np.sin(2 * np.pi * 6 * t)), s) + 0.3 * sine(2 * f, s)
    whistle *= 0.2 + 0.8 * (t / s) ** 1.5
    roar = tv_filter(noise(rng, s, 2.0) + 0.3 * noise(rng, s), lambda tt: lp(400 + 4600 * (tt / s) ** 2, 2))
    roar = roar / np.max(np.abs(roar)) * (t / s) ** 2.5
    out = 0.45 * whistle + 0.8 * roar
    return out * np.clip((s - t) / 0.03, 0, 1)


def interceptor_launch(rng):
    s = 1.2
    pop = sat(noise(rng, s, 0.0, hp(1500, 2)) * env(s, 0.0003, 0.004) + thump(140, 60, 0.05, s), 2.0)
    whoosh = tv_filter(noise(rng, s), lambda tt: bp(900 + 3600 * min(tt / 0.35, 1.0), 1.2)) * env(s, 0.01, 0.35, hold=0.05)
    return Track(1.8).add(reverb(rng, 0.8 * pop + 0.7 * whoosh, 0.8, 0.3, 3000)).buf


def interceptor_aim(rng):
    """The turret waking up: a servo as the head swings around, then two quick beeps as it has its target."""
    s = 0.5
    t = time(s)
    servo = filt(wave(240 + 360 * np.sin(np.pi * np.clip(t / 0.45, 0, 1)), s), lp(2200, 2))
    servo = (servo + 0.15 * noise(rng, s, 0.0, bp(1800, 1.5))) * gate(s, 0.03, 0.12)
    out = Track(0.75).add(servo, 0.0, 0.5)
    for at in (0.44, 0.56):
        out.add(tone(1500, 0.06, 'square', 0.003, 0.015, 0.6), at, 0.45)
    return out.buf


def interceptor_hit(rng):
    return explosion(rng, 1.8, (130, 55, 0.12), (2600, 0.2), (350, 0.4, 0.3), 12, 2.5, (1.2, 0.35))


def interceptor_miss(rng):
    """A rocket that missed bursting by itself: a dry pop."""
    s = 0.6
    pop = sat(noise(rng, s, 0.0, hp(700, 2), lp(5000, 2)) * env(s, 0.0005, 0.03) + 0.7 * thump(160, 80, 0.04, s), 2.0)
    return Track(1.3).add(reverb(rng, pop, 0.9, 0.35, 2500)).buf


def rocket_fly(rng):
    s = 2.0
    body = noise(rng, s, 0.6, hp(120, 2), lp(4500, 2)) * (1 + 0.3 * wobble(rng, s, 30))
    hiss = noise(rng, s, 0.0, hp(5000, 2))
    rumble = noise(rng, s, 2.0, lp(200, 2))
    return body + 0.15 * hiss + 0.5 * rumble


# --- tones -------------------------------------------------------------------------------------------------------

def radar_alert(rng):
    out = Track(0.75)
    at = 0.0
    for freq, gap in ((988, 0.03), (740, 0.06), (988, 0.03), (740, 0.0)):
        out.add(tone(freq, 0.15, 'square', 0.005, 0.015, 0.6), at)
        at += 0.15 + gap
    return Track(1.1).add(reverb(rng, out.buf, 0.4, 0.15, 4000)).buf


def lock_seeking(rng):
    return tone(1050, 0.07, 'sine', 0.003, 0.02)


def lock_locked(rng):
    # Played every 2 ticks: 115 ms with soft edges, so the plays overlap into a steady tone.
    return tone(1650, 0.115, 'sine', 0.006, 0.006)


def warning_seeking(rng):
    out = Track(0.23)
    out.add(tone(560, 0.09, 'tri', 0.004, 0.02), 0.0)
    out.add(tone(560, 0.09, 'tri', 0.004, 0.02), 0.14)
    return out.buf


def warning_locked(rng):
    return tone(900, 0.14, 'square', 0.004, 0.02, 0.7)


def warning_incoming(rng):
    return tone(1350, 0.075, 'square', 0.003, 0.012, 0.7)


def designator_mark(rng):
    out = Track(0.2)
    out.add(sine(glide(3500, 1500, 0.02, 0.06), 0.06) * env(0.06, 0.001, 0.02), 0.0, 0.15)
    out.add(tone(1800, 0.045, 'tri', 0.003, 0.012), 0.0, 0.8)
    out.add(tone(2400, 0.06, 'tri', 0.003, 0.02), 0.07, 0.8)
    return out.buf


# --- blocks ------------------------------------------------------------------------------------------------------

def supply_crate_land(rng):
    s = 1.3
    out = Track(s)

    def impact(at, gain):
        out.add(thump(85, 40, 0.12, 0.6, tau=0.05), at, 1.0 * gain)
        out.add(noise(rng, 0.5, 2.0, lp(300, 2)) * env(0.5, 0.001, 0.1), at, 0.8 * gain)
        out.add(noise(rng, 0.3, 0.0, bp(900, 0.7)) * env(0.3, 0.0005, 0.045), at, 0.7 * gain)
        for _ in range(4):
            out.add(click(rng, rng.uniform(600, 2000), 0.006, 1.5), at + rng.uniform(0, 0.06), 0.4 * gain)

    impact(0.0, 1.0)
    out.add(metal(rng, (410, 1090, 2210, 3500), (0.35, 0.2, 0.12, 0.08), 0.8), 0.01, 0.35)
    impact(0.2, 0.35)
    out.add(noise(rng, 1.0, 0.0, lp(1200, 2)) * env(1.0, 0.02, 0.3), 0.05, 0.1)
    return Track(1.9).add(reverb(rng, out.buf, 0.6, 0.25, 3000)).buf


def silo_form_layer(rng):
    s = 1.0
    out = Track(s)
    out.add(thump(110, 55, 0.12, 0.6, tau=0.05), 0.0, 0.9)
    out.add(metal(rng, (180, 505, 1120, 2050), (0.3, 0.2, 0.12, 0.08), 0.8), 0.0, 0.5)
    out.add(click(rng, 2000, 0.004), 0.0, 0.6)
    hum = tv_filter(wave(110, 0.7) + 0.5 * sine(220, 0.7), lambda tt: lp(300 + 1200 * min(tt / 0.3, 1.0), 2))
    out.add(hum * env(0.7, 0.25, 0.25, hold=0.1), 0.08, 0.35)
    return Track(1.6).add(reverb(rng, out.buf, 0.9, 0.3, 3000)).buf


def silo_formed(rng):
    s = 2.8
    t = time(s)
    chord = np.zeros(n(s))
    for f in (110, 165, 220, 277.2, 330, 440):
        chord += sine(f * (1 + 0.02 * t), s, rng.uniform(0, 2 * np.pi))
    chord = tv_filter(chord, lambda tt: lp(400 + 5600 * min(tt / 1.8, 1.0) ** 2, 2))
    chord *= np.where(t < 1.8, (t / 1.8) ** 2, np.exp(-(t - 1.8) / 0.6))
    out = Track(s).add(chord, 0.0, 0.5)
    chime = Track(1.0)
    for f in (880, 1320, 1760):
        chime.add(sine(f, 1.0) * env(1.0, 0.001, 0.5) + 0.3 * sine(f * 2.76, 1.0) * env(1.0, 0.001, 0.15))
    out.add(chime.buf, 1.8, 0.3)
    out.add(thump(60, 35, 0.4, 1.0), 1.8, 0.8)
    return Track(4.4).add(reverb(rng, out.buf, 2.0, 0.4, 3500)).buf


def silo_unformed(rng):
    s = 1.8
    t = time(s)
    out = Track(s)
    out.add(thump(110, 55, 0.12, 0.6, tau=0.05), 0.0, 0.8)
    out.add(metal(rng, (180, 505, 1120), (0.3, 0.2, 0.12), 0.8), 0.0, 0.4)
    down = tv_filter(wave(55 + 385 * np.exp(-t / 0.35), s), lambda tt: lp(max(200.0, 3000.0 * np.exp(-tt / 0.4)), 2))
    out.add(down * env(s, 0.01, 0.6), 0.0, 0.5)
    out.add(sine(60, s) * env(s, 0.01, 0.8), 0.0, 0.25)
    return Track(2.6).add(reverb(rng, out.buf, 1.0, 0.3, 3000)).buf


def silo_alarm(rng):
    """One blast of the silo's klaxon; it sounds once a second while the silo counts down."""
    s = 0.7
    t = time(s)
    f = 300 + 90 * np.clip(t / 0.3, 0, 1)
    horn = wave(f, s, 'square', max_freq=4000) + 0.6 * wave(f * 1.006, s, 'saw', max_freq=4000)
    horn = filt(horn, lp(2600, 2), hp(180, 2)) * gate(s, 0.02, 0.06)
    return Track(1.3).add(reverb(rng, horn, 0.9, 0.35, 2500)).buf


def silo_doors(rng):
    """The silo's heavy doors: the locks let go, hydraulics push, and the doors come to rest."""
    s = 2.0
    t = time(s)
    out = Track(s)
    for at, gain in ((0.0, 1.0), (0.1, 0.6)):
        out.add(thump(120, 60, 0.06, 0.4, tau=0.04), at, 0.8 * gain)
        out.add(metal(rng, (240, 610, 1330, 2400), (0.18, 0.12, 0.08, 0.05), 0.5), at, 0.4 * gain)
    push = np.clip((t - 0.15) / 0.2, 0, 1) * np.clip((1.35 - t) / 0.12, 0, 1)
    out.add(filt(wave(62 + 26 * t, s), lp(500, 2)) * push, 0.0, 0.35)
    out.add(tv_filter(noise(rng, s, 0.5), lambda tt: bp(900 + 700 * min(tt / 1.2, 1.0), 1.0)) * push, 0.0, 0.12)
    out.add(metal(rng, (70, 190, 420, 900), (0.5, 0.3, 0.2, 0.1), 0.7) * (0.6 + 0.4 * wobble(rng, 0.7, 12)), 0.45, 0.12)
    out.add(thump(85, 45, 0.14, 0.6, tau=0.05), 1.35, 1.0)
    out.add(metal(rng, (160, 430, 980, 1900), (0.35, 0.22, 0.14, 0.08), 0.6), 1.35, 0.45)
    return Track(2.9).add(reverb(rng, out.buf, 1.1, 0.3, 2500)).buf


# --- machine loops (seamless) ------------------------------------------------------------------------------------

def crusher_loop(rng):
    s = 3.0
    out = Track(s, loop=True)
    out.add((0.5 * periodic(50, s) + 0.3 * periodic(100, s)) * (1 + 0.1 * periodic(2, s)), 0.0, 0.6)
    out.add(filt(np.sign(periodic(150, s)) * 1.0, lp(400, 2)), 0.0, 0.1)
    out.add(noise(rng, s, 0.0, bp(700, 0.6)) * (0.6 + 0.4 * wobble(rng, s, 8)), 0.0, 0.3)
    for _ in range(14):
        at = rng.uniform(0, s)
        g = rng.uniform(0.4, 1.0)
        out.add(noise(rng, 0.12, 0.0, bp(rng.uniform(400, 1600), 1.0)) * env(0.12, 0.001, 0.03), at, 0.8 * g)
        out.add(thump(90, 70, 0.04, 0.2), at, 0.4 * g)
    return out.buf


def mixer_loop(rng):
    s = 3.0
    out = Track(s, loop=True)
    swirl = 1 + 0.15 * periodic(1, s)
    out.add((0.3 * periodic(120, s) + 0.2 * filt(np.sign(periodic(120, s)) * 1.0, lp(600, 2))) * swirl, 0.0, 0.7)
    out.add(noise(rng, s, 1.5, bp(350, 0.7)) * (0.5 + 0.25 * (periodic(1, s) + 1)), 0.0, 0.5)
    for _ in range(40):
        dur = rng.uniform(0.04, 0.08)
        f0 = rng.uniform(350, 1100)
        bubble = sine(f0 * (1 + 0.8 * time(dur) / dur), dur) * env(dur, 0.002, 0.02)
        out.add(bubble, rng.uniform(0, s), rng.uniform(0.2, 0.5))
    return out.buf


def fabricator_loop(rng):
    """A soft electrical hum with a faint, dark cooling fan under it, swelling very slowly. No beeps or other events."""
    s = 4.0
    out = Track(s, loop=True)
    hum = filt(0.5 * periodic(100, s) + 0.25 * periodic(200, s) + 0.1 * periodic(300, s), lp(400, 2))
    out.add(hum * (1 + 0.08 * periodic(0.25, s)), 0.0, 0.5)
    out.add(noise(rng, s, 1.0, lp(1000, 2)) * (1 + 0.1 * periodic(0.5, s)), 0.0, 0.06)
    return out.buf


def assembler_loop(rng):
    """A mechanism stepping like clockwork, twice a second: a soft tick (alternately higher and lower, like tick and
    tock), then a short whirr of gears as the work moves on, over a quiet hum and a little low body. Everything stays
    dark (below about 1.5 kHz)."""
    s = 4.0
    t = time(s)
    out = Track(s, loop=True)
    out.add(filt(periodic(60, s), lp(200, 2)), 0.0, 0.12)
    out.add(noise(rng, s, 2.0, lp(120, 2)), 0.0, 0.15)
    purr = noise(rng, s, 1.0, bp(400, 0.7), lp(800, 2)) * (0.7 + 0.3 * (0.5 + 0.5 * periodic(22, s)) ** 2)
    whirr = np.zeros(n(s))
    # The steps start 0.1 s in, so the loop's seam falls in the quiet gap after a whirr: a click right at the start
    # of an Ogg file comes out of the encoder with a small jump there, which would click on every repeat.
    for k in range(8):
        at = 0.1 + k * 0.5
        # Each tick is scaled to a fixed peak: the peak of a short noise burst varies a lot from seed to seed, and
        # one tick louder than the others would stand out.
        tick = noise(rng, 0.05, 0.0, bp(900 if k % 2 == 0 else 650, 1.2), lp(1500, 2)) * env(0.05, 0.0005, 0.006)
        out.add(tick / np.max(np.abs(tick)), at, 0.9)
        x = (t - at - 0.06) / 0.3
        inside = (x >= 0) & (x < 1)
        whirr[inside] = np.sin(np.pi * x[inside]) ** 2
    out.add(purr * whirr, 0.0, 0.4)
    return out.buf


def generator_loop(rng):
    """The burner's low rumble and its soft roar, without beats or crackle."""
    s = 2.0
    out = Track(s, loop=True)
    out.add(noise(rng, s, 2.0, lp(150, 2)), 0.0, 0.4)
    out.add(noise(rng, s, 0.0, bp(800, 0.5)), 0.0, 0.08)
    return out.buf


def charging_station_loop(rng):
    s = 2.0
    out = Track(s, loop=True)
    out.add(0.3 * periodic(120, s) + 0.15 * periodic(240, s) + 0.07 * periodic(360, s))
    out.add(periodic(2000, s) * (0.5 + 0.5 * periodic(0.5, s)), 0.0, 0.06)
    for _ in range(4):
        out.add(noise(rng, 0.05, 0.0, hp(4000, 2)) * env(0.05, 0.0005, 0.003), rng.uniform(0, s), 0.15)
    return out.buf


# --- output ------------------------------------------------------------------------------------------------------

def finish(x, peak_db=-1.0, rms_db=None, loop=False):
    x = x - np.mean(x)
    if not loop:
        # Fade the end out, so a tail cut off by the sound's length doesn't stop abruptly.
        fade = min(len(x) // 5, n(0.15))
        x[-fade:] *= 0.5 + 0.5 * np.cos(np.linspace(0.0, np.pi, fade))
    if rms_db is not None:
        x = x * (10 ** (rms_db / 20) / (np.sqrt(np.mean(x ** 2)) + 1e-12))
        limit = 10 ** (peak_db / 20)
        if np.max(np.abs(x)) > limit:
            x = x * (limit / np.max(np.abs(x)))
        return x
    return x * (10 ** (peak_db / 20) / (np.max(np.abs(x)) + 1e-12))


def write_ogg(path, x):
    path.parent.mkdir(parents=True, exist_ok=True)
    pcm = (np.clip(x, -1.0, 1.0) * 32767).astype('<i2').tobytes()
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(SR), '-ac', '1', '-i', '-',
                    '-c:a', 'libvorbis', '-q:a', '5', '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact',
                    str(path)], input=pcm, check=True)


def gun(name):
    return lambda rng: pellet_shot(rng, GUNS[name])


# event: (file, generator, variants, peak dBFS, extra sounds.json fields, loop). Loops are normalized by loudness
# (RMS) instead of peak, since they play continuously.
EVENTS = {
    'weapon.pistol.fire': ('weapon/pistol_fire', gun('pistol'), 3, -1.0, {'attenuation_distance': 48}),
    'weapon.auto_pistol.fire': ('weapon/auto_pistol_fire', gun('auto_pistol'), 3, -0.8, {'attenuation_distance': 48}),
    'weapon.smg.fire': ('weapon/smg_fire', gun('smg'), 3, -1.8, {'attenuation_distance': 48}),
    'weapon.shotgun.fire': ('weapon/shotgun_fire', gun('shotgun'), 3, -0.5, {'attenuation_distance': 48}),
    'weapon.sniper_rifle.fire': ('weapon/sniper_rifle_fire', gun('sniper_rifle'), 3, -1.2, {'attenuation_distance': 96}),
    'weapon.gatling_gun.fire': ('weapon/gatling_gun_fire', gun('gatling_gun'), 3, -4.0, {'attenuation_distance': 48}),
    'weapon.gatling_gun.spin': ('weapon/gatling_gun_spin', gatling_spin, 1, -4.0, {'attenuation_distance': 32}),
    'weapon.gatling_gun.spin_down': ('weapon/gatling_gun_spin_down', gatling_spin_down, 1, -6.0, {'attenuation_distance': 32}),
    'weapon.rocket_launcher.fire': ('weapon/rocket_launcher_fire', rocket_launcher_fire, 2, -0.5, {'attenuation_distance': 64}),
    'weapon.rocket.explode': ('weapon/rocket_explode', rocket_explode, 2, -0.5, {}),
    'weapon.empty': ('weapon/empty', weapon_empty, 1, -8.0, {}),
    'weapon.reload': ('weapon/reload', weapon_reload, 3, -7.0, {}),
    'weapon.reload_done': ('weapon/reload_done', weapon_reload_done, 1, -6.0, {}),
    'weapon.hit': ('weapon/hit', hit_marker, 2, -5.0, {}),
    'weapon.headshot': ('weapon/headshot', headshot, 1, -4.0, {}),
    'rocket.fly': ('weapon/rocket_fly', rocket_fly, 1, -2.0, {'attenuation_distance': 32}, True),
    'lock.seeking': ('ui/lock_seeking', lock_seeking, 1, -6.0, {}),
    'lock.locked': ('ui/lock_locked', lock_locked, 1, -7.0, {}),
    'warning.seeking': ('ui/warning_seeking', warning_seeking, 1, -6.0, {}),
    'warning.locked': ('ui/warning_locked', warning_locked, 1, -7.0, {}),
    'warning.incoming': ('ui/warning_incoming', warning_incoming, 1, -7.0, {}),
    'missile.launch': ('missile/launch', missile_launch, 1, -0.5, {}),
    'missile.incoming': ('missile/incoming', missile_incoming, 1, -0.5, {}),
    'missile.explode': ('missile/explode', missile_explode, 3, -0.3, {}),
    'missile.emp': ('missile/emp', missile_emp, 1, -0.5, {}),
    'missile.shot_down': ('missile/shot_down', missile_shot_down, 2, -0.5, {}),
    'designator.mark': ('missile/designator_mark', designator_mark, 1, -8.0, {}),
    'radar.alert': ('missile/radar_alert', radar_alert, 1, -5.0, {}),
    'interceptor.aim': ('missile/interceptor_aim', interceptor_aim, 1, -5.0, {}),
    'interceptor.launch': ('missile/interceptor_launch', interceptor_launch, 2, -1.0, {}),
    'interceptor.hit': ('missile/interceptor_hit', interceptor_hit, 2, -1.0, {}),
    'interceptor.miss': ('missile/interceptor_miss', interceptor_miss, 2, -5.0, {}),
    'silo.form_layer': ('missile/silo_form_layer', silo_form_layer, 1, -3.0, {}),
    'silo.formed': ('missile/silo_formed', silo_formed, 1, -2.0, {}),
    'silo.unformed': ('missile/silo_unformed', silo_unformed, 1, -3.0, {}),
    'silo.alarm': ('missile/silo_alarm', silo_alarm, 1, -4.0, {}),
    'silo.doors': ('missile/silo_doors', silo_doors, 1, -2.0, {}),
    'supply_crate.land': ('block/supply_crate_land', supply_crate_land, 2, -1.0, {'attenuation_distance': 32}),
}

# The blocks' running sounds, taken out of the game for now (owner, 2026-10-18) but kept: they are still made, into
# SHELVED_DIR, and left out of sounds.json. To bring one back, move it to EVENTS, register its event in ModSounds and
# play it again (the block loops were in client.LoopingSounds).
SHELVED_DIR = Path('tools/shelved_sounds')
SHELVED = {
    'machine.crusher': ('block/crusher', crusher_loop, 1, -24.0, {'attenuation_distance': 12}, True),
    'machine.chemical_mixer': ('block/chemical_mixer', mixer_loop, 1, -25.0, {'attenuation_distance': 12}, True),
    'machine.circuit_fabricator': ('block/circuit_fabricator', fabricator_loop, 1, -27.0, {'attenuation_distance': 12}, True),
    'machine.assembler': ('block/assembler', assembler_loop, 1, -25.0, {'attenuation_distance': 12}, True),
    'combustion_generator.running': ('block/combustion_generator', generator_loop, 1, -23.0, {'attenuation_distance': 12}, True),
    'charging_station.running': ('block/charging_station', charging_station_loop, 1, -30.0, {'attenuation_distance': 8}, True),
}


def render(event, spec, directory):
    """Writes the event's sound files into directory and returns their sounds.json entries."""
    file, make, variants, level, extra = spec[:5]
    loop = len(spec) > 5 and spec[5]
    sounds = []
    for i in range(variants):
        rng = np.random.default_rng(zlib.crc32(f'{event}/{i}'.encode()))
        x = make(rng)
        x = finish(x, rms_db=level, loop=True) if loop else finish(x, peak_db=level)
        name = file if variants == 1 else f'{file}_{i + 1}'
        write_ogg(directory / f'{name}.ogg', x)
        sounds.append({'name': f'fusionfactions:{name}', **extra})
    return sounds


def main():
    definitions = {}
    for event, spec in sorted(EVENTS.items()):
        definitions[event] = {'subtitle': f'subtitles.fusionfactions.{event}', 'sounds': render(event, spec, SOUNDS)}
    for event, spec in sorted(SHELVED.items()):
        render(event, spec, SHELVED_DIR)
    with open(ROOT / 'sounds.json', 'w') as out:
        json.dump(definitions, out, indent=2)
        out.write('\n')
    print(f'wrote {sum(len(d["sounds"]) for d in definitions.values())} sounds for {len(definitions)} events '
          f'and {len(SHELVED)} shelved sounds to {SHELVED_DIR}')


if __name__ == '__main__':
    main()
