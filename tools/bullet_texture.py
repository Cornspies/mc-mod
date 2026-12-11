#!/usr/bin/env python3
"""Generates the bullet texture (DESIGN.md §4.2): a small pellet, like a paintball, in the guns' fusion cyan.

- entity/bullet.png (16x16): a round, shaded light blue ball with a soft edge, lit from the top left, with a small
  highlight. Its colors are the glowing cyan of the weapon models (tools/weapon_models.py), so the pellets match the
  guns. client.BulletRenderer draws it on a quad that always faces the camera, at full brightness, so it looks like a
  sphere from every side.

Run from the repository root:  python3 tools/bullet_texture.py
"""
import math

from weapon_models import PALETTE, CYAN, BRIGHT
from workbench_textures import ASSETS, write_png

SIZE = 16
RADIUS = 7.5      # in pixels; the ball fills the texture with half a pixel to spare
SAMPLES = 4       # per axis and pixel, for the soft edge

BODY = PALETTE[CYAN]          # the guns' fusion cyan, on the lit side
HIGHLIGHT = PALETTE[BRIGHT]   # the guns' bright cyan
RIM = (36, 150, 215)          # the same cyan, a little darker, at the edge turned away from the light
LIGHT = (-0.45, 0.55, 0.70)   # towards the top left and the viewer


def normalize(v):
    length = math.sqrt(sum(c * c for c in v))
    return tuple(c / length for c in v)


def shade(nx, ny):
    """Color of the ball where its surface normal points at (nx, ny, nz)."""
    nz = math.sqrt(max(0.0, 1.0 - nx * nx - ny * ny))
    lx, ly, lz = normalize(LIGHT)
    diffuse = max(0.0, nx * lx + ny * ly + nz * lz)
    # Mostly lit, so the ball reads as the same light cyan as the guns' glowing parts.
    t = 0.4 + 0.6 * diffuse
    color = [RIM[i] + (BODY[i] - RIM[i]) * t for i in range(3)]
    # A small, sharp highlight: the light reflected towards the viewer.
    hx, hy, hz = normalize((lx, ly, lz + 1.0))
    spec = max(0.0, nx * hx + ny * hy + nz * hz) ** 24
    return [c + (HIGHLIGHT[i] - c) * spec for i, c in enumerate(color)]


def pixel(px, py):
    covered = 0
    total = [0.0, 0.0, 0.0]
    for sy in range(SAMPLES):
        for sx in range(SAMPLES):
            x = (px + (sx + 0.5) / SAMPLES - SIZE / 2) / RADIUS
            y = (SIZE / 2 - (py + (sy + 0.5) / SAMPLES)) / RADIUS
            if x * x + y * y <= 1.0:
                covered += 1
                for i, c in enumerate(shade(x, y)):
                    total[i] += c
    if covered == 0:
        return (0, 0, 0, 0)
    r, g, b = (round(c / covered) for c in total)
    return (r, g, b, round(255 * covered / SAMPLES ** 2))


def main():
    pixels = [[pixel(x, y) for x in range(SIZE)] for y in range(SIZE)]
    write_png(ASSETS / 'entity/bullet.png', SIZE, SIZE, pixels)
    print('wrote', ASSETS / 'entity/bullet.png')


if __name__ == '__main__':
    main()
