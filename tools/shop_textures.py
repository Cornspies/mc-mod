#!/usr/bin/env python3
"""Generates the textures of the shops (DESIGN.md §6c.7).

- shop terminal (front, side, top): a display that client/ShopTerminalRenderer writes the shop's title on, a coin slot, a tray
  and a keypad
- the shop's screen: a list on the left, a display for the chosen offer on the right, and the player's inventory
- its symbols: a coin, and a pencil for changing the shop

Run from the repository root:  python3 tools/shop_textures.py
"""
from missile_textures import CORNER_BOLTS, EDGE, HIGHLIGHT, HOLE, SCREEN_BG, SCREEN_EDGE, SHADOW, SHINE, bolts, fill, inset, plate, put
from workbench_textures import ASSETS, BG, DARK_EDGE, LIGHT_EDGE, SLOT_BG, SLOT_DARK, icon_pixels, write_png

GOLD, GOLD_LIGHT, GOLD_DARK = (240, 180, 50), (255, 226, 120), (160, 104, 24)
CYAN = (70, 210, 250)

# The screen, on a sheet of 512x256. These match client/ShopScreen and shop/ShopMenu.
GUI_W, GUI_H = 314, 207
LIST = (7, 31, 137, 202)  # x0, y0, x1, y1 of the frames
DISPLAY = (143, 16, 307, 74)
INVENTORY_X, INVENTORY_Y = 144, 124  # top-left of the slot frames (the menu's slot positions minus 1)

COIN = ['..####..',
        '.#++++#.',
        '#+o##++#',
        '#+#++++#',
        '#+#++++#',
        '#+o##++#',
        '.#++++#.',
        '..####..']

PENCIL = ['.....##.',
          '....#rr#',
          '...#ygr#',
          '..#yyg#.',
          '.#yyy#..',
          '#wyy#...',
          '#ww#....',
          '###.....']


def terminal(kind):
    px = plate()
    if kind == 'front':
        # The display's inside is x 2-13, y 3-8: client/ShopTerminalRenderer writes there.
        inset(px, 1, 2, 14, 9, SCREEN_BG)
        for x in range(2, 14):
            put(px, x, 3, SCREEN_EDGE)
        # A coin slot, the tray for what was bought, and a keypad.
        fill(px, 2, 11, 3, 13, GOLD_DARK)
        put(px, 2, 11, GOLD_LIGHT)
        put(px, 3, 11, GOLD)
        put(px, 2, 12, HOLE)
        put(px, 3, 12, HOLE)
        inset(px, 5, 11, 9, 13, HOLE)
        for y in (11, 13):
            for x in (11, 13):
                put(px, x, y, SHINE)
        put(px, 13, 13, CYAN)
    elif kind == 'side':
        for x in range(1, 15):
            put(px, x, 3, SHADOW)
            put(px, x, 4, GOLD_DARK)
        for y in (8, 10, 12):
            fill(px, 4, y, 11, y, HOLE)
            fill(px, 4, y + 1, 11, y + 1, HIGHLIGHT)
    elif kind == 'top':
        inset(px, 4, 4, 11, 11)
        fill(px, 6, 7, 9, 8, EDGE)
        bolts(px, *CORNER_BOLTS)
    return px


def gui():
    img = [[(0, 0, 0, 0)] * 512 for _ in range(256)]

    def px(x, y, color):
        img[y][x] = color + (255,)

    def area(x0, y0, x1, y1, color):
        for y in range(y0, y1):
            for x in range(x0, x1):
                px(x, y, color)

    def sunken(x0, y0, x1, y1, inner, edge=None):
        area(x0, y0, x1, y0 + 1, SLOT_DARK)
        area(x0, y0, x0 + 1, y1, SLOT_DARK)
        area(x0 + 1, y1 - 1, x1, y1, LIGHT_EDGE)
        area(x1 - 1, y0 + 1, x1, y1, LIGHT_EDGE)
        if edge:
            area(x0 + 1, y0 + 1, x1 - 1, y1 - 1, edge)
            area(x0 + 2, y0 + 2, x1 - 2, y1 - 2, inner)
        else:
            area(x0 + 1, y0 + 1, x1 - 1, y1 - 1, inner)

    # Vanilla's panel with its rounded bevel.
    w, h = GUI_W, GUI_H
    area(1, 1, w - 1, h - 1, BG)
    area(2, 0, w - 3, 1, (0, 0, 0))
    area(2, h - 1, w - 3, h, (0, 0, 0))
    area(0, 2, 1, h - 3, (0, 0, 0))
    area(w - 1, 2, w, h - 3, (0, 0, 0))
    for x, y in ((1, 1), (w - 2, h - 2), (w - 3, 1), (1, h - 3), (w - 2, 2), (2, h - 2)):
        px(x, y, (0, 0, 0))
    area(2, 1, w - 3, 3, LIGHT_EDGE)
    area(1, 2, 3, h - 3, LIGHT_EDGE)
    area(3, h - 3, w - 2, h - 1, DARK_EDGE)
    area(w - 3, 3, w - 1, h - 2, DARK_EDGE)
    for x, y in ((w - 3, 2), (2, h - 3)):
        px(x, y, BG)
    px(3, 3, LIGHT_EDGE)

    sunken(*LIST, SCREEN_BG)
    sunken(*DISPLAY, SCREEN_BG, SCREEN_EDGE)
    for row in range(4):
        for column in range(9):
            x, y = INVENTORY_X + 18 * column, INVENTORY_Y + 18 * row + (4 if row == 3 else 0)
            sunken(x, y, x + 18, y + 18, SLOT_BG)
            px(x + 17, y, SLOT_BG)
            px(x, y + 17, SLOT_BG)
    return img


def main():
    for kind in ('front', 'side', 'top'):
        write_png(ASSETS / f'block/shop_terminal_{kind}.png', 16, 16, terminal(kind))
    write_png(ASSETS / 'gui/container/shop.png', 512, 256, gui())
    sprites = ASSETS / 'gui/sprites/container/shop'
    write_png(sprites / 'coin.png', 8, 8, icon_pixels(COIN, {'#': GOLD_DARK + (255,), '+': GOLD + (255,), 'o': GOLD_LIGHT + (255,)}))
    write_png(sprites / 'edit.png', 8, 8, icon_pixels(PENCIL, {'#': (40, 40, 40, 255), 'y': (245, 200, 70, 255), 'g': (190, 195, 205, 255),
                                                              'r': (225, 100, 100, 255), 'w': (240, 215, 170, 255)}))
    print('wrote the shop textures')


if __name__ == '__main__':
    main()
