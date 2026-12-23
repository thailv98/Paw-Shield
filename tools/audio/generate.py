#!/usr/bin/env python3
"""Composes and synthesises all of Paw Shield's music and sound effects from scratch.

Nothing is sampled, so the results are original. Needs numpy and ffmpeg (with libvorbis):

    python3 tools/audio/generate.py app/src/main/res/raw
"""
import subprocess
import sys
from pathlib import Path

import numpy as np

RATE = 44100
rng = np.random.default_rng(7)


# --- building blocks ---------------------------------------------------------------------------

def times(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def hz(note):
    return 440.0 * 2 ** ((note - 69) / 12)


def sweep(f0, f1, seconds, curve=1.0):
    """Phase of a tone gliding from f0 to f1."""
    t = np.linspace(0, 1, int(seconds * RATE)) ** curve
    return 2 * np.pi * np.cumsum(f0 * (f1 / f0) ** t) / RATE


def decay(seconds, rate, attack=0.004):
    t = times(seconds)
    release = np.minimum(1, (seconds - t) / 0.01)
    return np.minimum(1, t / attack) * np.exp(-rate * t) * release


def band(noise, low, high):
    """Brick-wall band-pass with soft edges, done in the frequency domain."""
    spectrum = np.fft.rfft(noise)
    f = np.fft.rfftfreq(len(noise), 1 / RATE)
    gain = 1 / (1 + (low / np.maximum(f, 1)) ** 4) / (1 + (f / high) ** 4)
    return np.fft.irfft(spectrum * gain, len(noise))


def noise(seconds, low, high):
    n = band(rng.standard_normal(int(seconds * RATE)), low, high)
    return n / np.abs(n).max()


def mix(*layers):
    """Adds (start seconds, samples) layers."""
    out = np.zeros(max(int(s * RATE) + len(x) for s, x in layers))
    for start, x in layers:
        i = int(start * RATE)
        out[i:i + len(x)] += x
    return out


def marimba(note, seconds=0.7, gain=1.0):
    t = times(seconds)
    f = hz(note)
    body = np.sin(2 * np.pi * f * t) * np.exp(-6 * t)
    bar = 0.35 * np.sin(2 * np.pi * f * 3.93 * t) * np.exp(-18 * t)
    knock = 0.12 * np.sin(2 * np.pi * f * 9.2 * t) * np.exp(-60 * t)
    return gain * (body + bar + knock) * decay(seconds, 0, 0.002)


def pluck(note, seconds=1.1, gain=1.0):
    """A soft nylon string: harmonics that die away faster the higher they are."""
    t = times(seconds)
    f = hz(note)
    tone = sum(np.sin(2 * np.pi * f * k * t) * np.exp(-(2.6 + 1.5 * k) * t) / k ** 1.4 for k in range(1, 7))
    return gain * 0.7 * tone * decay(seconds, 0, 0.003)


def bass(note, seconds, gain=1.0):
    t = times(seconds)
    f = hz(note)
    tone = np.sin(2 * np.pi * f * t) + 0.3 * np.sin(4 * np.pi * f * t) + 0.1 * np.sin(6 * np.pi * f * t)
    return gain * tone * np.exp(-2.2 * t) * decay(seconds, 0, 0.008)


def whistle(note, seconds, gain=1.0):
    t = times(seconds)
    vibrato = 0.006 * np.sin(2 * np.pi * 5.5 * t) * np.minimum(1, t / 0.25)
    phase = 2 * np.pi * np.cumsum(hz(note) * (1 + vibrato)) / RATE
    shape = np.minimum(1, t / 0.04) * np.minimum(1, (seconds - t) / 0.06)
    return gain * (np.sin(phase) + 0.12 * np.sin(2 * phase)) * shape


def shaker(gain=1.0):
    return gain * noise(0.07, 5000, 12000) * decay(0.07, 50)


def kick(gain=1.0):
    return gain * np.sin(sweep(120, 45, 0.22, 0.5)) * decay(0.22, 14)


def clap(gain=1.0):
    n = noise(0.14, 900, 4500) * decay(0.14, 32)
    return gain * mix((0, n * 0.5), (0.012, n))


# --- music -------------------------------------------------------------------------------------

CHORDS = {
    "C": (48, [60, 64, 67, 72]), "G": (43, [59, 62, 67, 71]), "Am": (45, [60, 64, 69, 72]),
    "F": (41, [60, 65, 69, 72]), "Dm": (50, [62, 65, 69, 74]), "Em": (40, [59, 64, 67, 71]),
    "D": (50, [62, 66, 69, 74]), "Bm": (47, [62, 66, 71, 74]),
}


class Song:
    def __init__(self, bpm, bars):
        self.beat = 60 / bpm
        self.length = int(bars * 4 * self.beat * RATE)
        self.left = np.zeros(self.length)
        self.right = np.zeros(self.length)

    def add(self, beat, sound, pan=0.0):
        """What rings past the end wraps around to the start, which makes the loop seamless."""
        start = int(beat * self.beat * RATE)
        index = (start + np.arange(len(sound))) % self.length
        np.add.at(self.left, index, sound * np.sqrt((1 - pan) / 2) * 1.414)
        np.add.at(self.right, index, sound * np.sqrt((1 + pan) / 2) * 1.414)

    def stereo(self):
        out = np.stack([self.left, self.right], axis=1)
        # A short echo, wrapped as well, gives some room.
        for delay, gain in ((0.11, 0.16), (0.19, 0.1), (0.31, 0.06)):
            out = out + gain * np.roll(out[:, ::-1], int(delay * RATE), axis=0)
        return out


def menu_music():
    """Sunny and unhurried: strummed strings with a whistled tune."""
    song = Song(96, 16)
    chords = ["C", "Am", "F", "G", "C", "Em", "F", "G", "Am", "Em", "F", "C", "Dm", "Em", "F", "G"]
    # (bar, beat, note, beats)
    tune = [
        (0, 0, 76, 1), (0, 1, 79, .5), (0, 1.5, 76, .5), (0, 2, 72, 1.5), (1, 0, 76, .75), (1, 1, 74, .5),
        (1, 1.5, 72, .5), (1, 2, 69, 1.5), (2, 0, 69, .5), (2, .5, 72, .5), (2, 1, 74, .5), (2, 1.5, 72, .5),
        (2, 2, 77, 1), (2, 3, 76, .75), (3, 0, 74, 2.5), (4, 0, 76, 1), (4, 1, 79, .5), (4, 1.5, 81, .5),
        (4, 2, 79, 1.5), (5, 0, 79, .75), (5, 1, 76, .5), (5, 1.5, 74, .5), (5, 2, 71, 1.5), (6, 0, 69, .5),
        (6, .5, 72, .5), (6, 1, 77, 1), (6, 2, 76, .5), (6, 2.5, 74, .5), (6, 3, 72, .5), (7, 0, 74, 2.5),
    ]
    answer = [
        (8, 0, 81), (8, .5, 76), (8, 1.5, 81), (8, 2, 84), (9, 0, 83), (9, .5, 79), (9, 1.5, 76), (9, 2, 79),
        (10, 0, 77), (10, .5, 81), (10, 1.5, 84), (10, 2, 81), (11, 0, 79), (11, .5, 76), (11, 1.5, 72), (11, 2, 76),
        (12, 0, 77), (12, .5, 74), (12, 1.5, 77), (12, 2, 81), (13, 0, 79), (13, .5, 76), (13, 1.5, 79), (13, 2, 83),
        (14, 0, 84), (14, 1, 81), (14, 2, 77), (14, 3, 81), (15, 0, 79), (15, 1, 74), (15, 2, 71), (15, 3, 74),
    ]
    for bar, name in enumerate(chords):
        root, notes = CHORDS[name]
        at = bar * 4
        song.add(at, bass(root, 1.1, .34))
        song.add(at + 2, bass(root + 7, 0.9, .24))
        for step, order in enumerate([0, 2, 1, 3, 2, 1, 3, 2]):
            song.add(at + step * .5, pluck(notes[order], gain=.17 if step % 2 else .22), pan=-.35)
        for step in range(8):
            song.add(at + step * .5 + (.02 if step % 2 else 0), shaker(.05 if step % 2 else .03), pan=.4)
    for bar, beat, note, beats in tune:
        song.add(bar * 4 + beat, whistle(note, beats * song.beat, .15), pan=.1)
    for bar, beat, note in answer:
        song.add(bar * 4 + beat, marimba(note, .8, .24), pan=.25)
    return song.stereo()


def game_music():
    """Light and bouncy, without a dominant tune, so that it does not tire during puzzles."""
    song = Song(112, 16)
    chords = ["G", "Em", "C", "D", "G", "Bm", "C", "D", "Em", "C", "G", "D", "Em", "C", "Am", "D"]
    pattern = [(0, 0), (.75, 2), (1.5, 1), (2, 3), (2.75, 2), (3.5, 1)]
    riffs = [
        [(0, 79), (.5, 83), (1.5, 81), (2, 79), (3, 74)], [(0, 76), (.5, 79), (1.5, 76), (2.5, 74)],
        [(0, 76), (1, 79), (1.5, 81), (2.5, 84)], [(0, 81), (.5, 78), (1.5, 74), (2, 78), (3, 81)],
    ]
    for bar, name in enumerate(chords):
        root, notes = CHORDS[name]
        at = bar * 4
        for beat, interval in ((0, 0), (1.5, 0), (2, 7), (3.5, 12 if bar % 2 else 7)):
            song.add(at + beat, bass(root + interval, .42, .33))
        for beat, index in pattern:
            song.add(at + beat, marimba(notes[index], .5, .19), pan=-.3)
        for beat in (.5, 1.5, 2.5, 3.5):
            for note in notes[:3]:
                song.add(at + beat, pluck(note + 12, .22, .05), pan=.35)
        song.add(at, kick(.3))
        song.add(at + 2, kick(.26))
        song.add(at + 1, clap(.05), pan=.1)
        song.add(at + 3, clap(.06), pan=.1)
        for step in range(8):
            song.add(at + step * .5, shaker(.045 if step % 2 else .025), pan=-.45)
        if 4 <= bar < 8 or bar >= 12:
            for beat, note in riffs[bar % 4]:
                song.add(at + beat, pluck(note, .9, .2), pan=.2)
    return song.stereo()


# --- sound effects -----------------------------------------------------------------------------

def draw():
    """Loops while a line is drawn: a soft pencil on paper."""
    n = noise(0.6, 1800, 6500)
    strokes = 0.6 + 0.4 * np.sin(2 * np.pi * 10 * times(0.6))
    fade = int(0.05 * RATE)
    n[:fade] = n[:fade] * np.linspace(0, 1, fade) + n[-fade:] * np.linspace(1, 0, fade)
    return (n * strokes)[:-fade] * 0.5


def buzz():
    """Loops while bees are about. Whole cycles only, so that it repeats without a click."""
    t = times(1.0)
    voices = sum(np.sin(2 * np.pi * f * t + 2.2 * np.sin(2 * np.pi * f * t) + 0.8 * np.sin(2 * np.pi * w * t))
                 for f, w in ((184, 5), (197, 7), (211, 6)))
    return voices * (0.8 + 0.2 * np.sin(2 * np.pi * 3 * t)) / 3 * 0.5


def release():
    return np.sin(sweep(260, 720, .16, .6)) * decay(.16, 9) * .7


def impact():
    thud = np.sin(sweep(190, 70, .2, .4)) * decay(.2, 20)
    return mix((0, thud), (0, .35 * noise(.08, 500, 3000) * decay(.08, 55)))


def bump():
    return mix((0, np.sin(sweep(520, 330, .08)) * decay(.08, 38)), (0, .2 * noise(.03, 1500, 6000) * decay(.03, 90)))


def sting():
    zap = np.sign(np.sin(sweep(1500, 320, .16))) * .35 * decay(.16, 14)
    return mix((0, band(zap, 200, 5000)), (0, .4 * noise(.05, 2000, 9000) * decay(.05, 60)))


def yelp():
    phase = np.concatenate([sweep(620, 1250, .07), sweep(620, 1250, .07)[-1] + sweep(1250, 560, .16)])
    tone = np.sin(phase) + .5 * np.sin(2 * phase) + .2 * np.sin(3 * phase)
    return tone * decay(len(phase) / RATE, 8, .01) * .6


def bark():
    def woof(f):
        phase = sweep(f, f * .55, .12, .7)
        voice = np.sin(phase) + .6 * np.sin(2 * phase) + .35 * np.sin(3 * phase)
        return (voice + .5 * noise(.12, 400, 2500)) * decay(.12, 14, .008) * .5
    return mix((0, woof(620)), (.17, woof(700)))


def splash():
    drops = [(.1 + .06 * i, np.sin(sweep(500 + 160 * i, 1100 + 170 * i, .06)) * decay(.06, 30) * .25) for i in range(4)]
    return mix((0, noise(.45, 400, 4200) * decay(.45, 9, .015) * .8), *drops)


def pop():
    return mix((0, np.sin(sweep(420, 1300, .07)) * decay(.07, 24)), (0, .3 * noise(.03, 1500, 8000) * decay(.03, 80)))


def star():
    return mix(*[(i * .045, marimba(n, .7, .5)) for i, n in enumerate((79, 84, 91))])


def tick():
    return marimba(88, .12, .7)


def click():
    return mix((0, marimba(76, .1, .6)), (.03, marimba(83, .12, .5)))


def denied():
    return mix((0, marimba(55, .16, .8)), (.11, marimba(51, .22, .8)))


def win():
    notes = [(0, 67), (.12, 72), (.24, 76), (.36, 79), (.54, 76), (.66, 84)]
    chord = [(.66, pluck(n, 1.3, .35)) for n in (60, 64, 67, 72)]
    return mix(*[(s, marimba(n, .9, .55)) for s, n in notes], *chord, (.66, clap(.2)), (0, kick(.5)), (.66, kick(.5)))


def lose():
    return mix((0, marimba(67, .5, .6)), (.22, marimba(63, .5, .6)), (.44, marimba(60, .5, .6)),
               (.7, np.sin(sweep(260, 130, .55)) * decay(.55, 3, .03) * .45))


def coin():
    """A bright two-note chime, for coins landing in the wallet."""
    ring = lambda f, g: np.sin(2 * np.pi * f * times(.35)) * decay(.35, 11) * g + np.sin(2 * np.pi * f * 2.76 * times(.35)) * decay(.35, 25) * g * .3
    return mix((0, ring(hz(88), .5)), (.07, ring(hz(95), .6)))


def reward():
    """Opening a gift or a chest: a rising sparkle that lands on a warm chord."""
    sparkle = [(i * .035, marimba(n, .4, .35)) for i, n in enumerate((72, 76, 79, 84, 88, 91))]
    chord = [(.24, pluck(n, 1.2, .3)) for n in (60, 67, 72, 76)]
    return mix(*sparkle, *chord, (.24, marimba(96, .8, .4)), (0, .25 * noise(.3, 3000, 9000) * decay(.3, 9, .05)))


# --- output ------------------------------------------------------------------------------------

def save(path, samples, peak, quality):
    samples = np.atleast_2d(samples.T).T
    samples = samples / np.abs(samples).max() * peak
    pcm = (samples * 32767).astype("<i2").tobytes()
    subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(RATE), "-ac", str(samples.shape[1]),
         "-i", "-", "-c:a", "libvorbis", "-q:a", str(quality), "-map_metadata", "-1", str(path)],
        input=pcm, check=True)


def main():
    target = Path(sys.argv[1])
    target.mkdir(parents=True, exist_ok=True)
    for make in (menu_music, game_music):
        save(target / f"{make.__name__}.ogg", make(), .8, 3)
    for make in (draw, buzz, release, impact, bump, sting, yelp, bark, splash, pop, star, tick, click, denied, win, lose, coin, reward):
        save(target / f"sfx_{make.__name__}.ogg", make(), .85, 4)


if __name__ == "__main__":
    main()
