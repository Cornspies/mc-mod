#!/usr/bin/env python3
"""Generates the icons of our materials (DESIGN.md §6b.5): the three chips, solid rocket fuel, composite fuel and the airframe.

Run from the repository root:  python3 tools/resource_textures.py
"""
from pathlib import Path

from workbench_textures import write_png

ASSETS = Path('src/main/resources/assets/fusionfactions')

# Colors per material: outline, dark, mid, light, highlight, and an accent.
PALETTES = {
    'fuel': {'o': (40, 32, 28), 'h': (200, 200, 205), 'l': (170, 170, 175), 'm': (110, 110, 118), 'd': (70, 70, 78), 'x': (150, 150, 158),
             'y': (230, 140, 40)},
    'composite': {'o': (32, 22, 44), 'h': (208, 182, 234), 'l': (164, 132, 200), 'm': (116, 80, 152), 'd': (80, 54, 110), 'x': (60, 42, 82),
                  'y': (255, 196, 70), 'c': (186, 188, 198)},
    'airframe': {'o': (60, 66, 78), 'd': (130, 140, 155), 'm': (170, 180, 195), 'l': (205, 212, 224), 'h': (240, 244, 250), 'x': (110, 118, 132)},
}

# 16x16 pictures; '.' is transparent, the other letters are keys into a palette.
# A chip: a black die on a green board with gold pins, marked in its tier's color (blue, orange, red).
CHIP = [
    '................',
    '................',
    '...p.p.p.p.p....',
    '..oooooooooooo..',
    '..otttttttttto..',
    '.pobkkkkkkkkbop.',
    '..obkhkkkkkkbo..',
    '.pobkkkkkkkkbop.',
    '..obkkkkkkkkbo..',
    '.pobkkkkkkkkbop.',
    '..obbbbbbbttbo..',
    '..oooooooooooo..',
    '...p.p.p.p.p....',
    '................',
    '................',
    '................',
]

CHIP_TIERS = {'basic_chip': (70, 120, 255), 'advanced_chip': (240, 150, 30), 'military_chip': (230, 50, 40)}

# Tier II missiles' fuel: a bigger drum with a cap and two bands.
COMPOSITE_FUEL = [
    '................',
    '......occo......',
    '....oooooooo....',
    '...ohhhhhhllo...',
    '...oxxxxxxxxo...',
    '...oyyyyyyyyo...',
    '...ohmmmmmmdo...',
    '...olmmmmmmdo...',
    '...olmmmmmmdo...',
    '...olmmmmmmdo...',
    '...olmmmmmmdo...',
    '...oyyyyyyyyo...',
    '...oxxxxxxxxo...',
    '...oddddddddo...',
    '....oooooooo....',
    '................',
]

# A canister of solid propellant with a hazard label.
FUEL = [
    '................',
    '................',
    '.....oooooo.....',
    '....ohhhhllo....',
    '....oxxxxxxo....',
    '....ommmmmdo....',
    '....ommmmmdo....',
    '....oyyyyyyo....',
    '....oyyyyyyo....',
    '....ommmmmdo....',
    '....ommmmmdo....',
    '....ommmmmdo....',
    '....oxxxxxxo....',
    '....oddddddo....',
    '.....oooooo.....',
    '................',
]

# A ribbed section of fuselage.
AIRFRAME = [
    '................',
    '................',
    '................',
    '................',
    '..oooooooooooo..',
    '.ohhhhhhhhhhhho.',
    '.olxllxllxllxlo.',
    '.olxllxllxllxlo.',
    '.omxmmxmmxmmxmo.',
    '.odxddxddxddxdo.',
    '..oooooooooooo..',
    '................',
    '................',
    '................',
    '................',
    '................',
]

ITEMS = {
    'rocket_fuel': (FUEL, 'fuel'),
    'composite_fuel': (COMPOSITE_FUEL, 'composite'),
    'airframe': (AIRFRAME, 'airframe'),
}


def pixels(rows, palette):
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), rows
    return [[(0, 0, 0, 0) if c == '.' else palette[c] + (255,) for c in row] for row in rows]


def main():
    for name, (rows, palette) in ITEMS.items():
        write_png(ASSETS / f'textures/item/{name}.png', 16, 16, pixels(rows, PALETTES[palette]))
    for name, tier_color in CHIP_TIERS.items():
        chip = {'o': (20, 40, 24), 'b': (40, 110, 60), 'k': (28, 28, 32), 'h': (80, 80, 90), 'p': (220, 180, 70), 't': tier_color}
        write_png(ASSETS / f'textures/item/{name}.png', 16, 16, pixels(CHIP, chip))
    print('wrote material icons')


if __name__ == '__main__':
    main()
