#!/usr/bin/env python3
"""Generates the 3D models of the radar, the interceptor, the rockets (DESIGN.md §6.9, §6b.6) and the power blocks.

- radar: a housing with a scope screen (the block), and a dish on a mast that the client turns while the radar is
  online (client.RadarDishRenderer draws block/radar_dish on its own). block/radar_inventory has both, for the item.
- interceptor: a base (the block), and a head that the client turns towards missiles (client.InterceptorRenderer): a yoke,
  the pod of four launch tubes that tilts in it, and the tip of a rocket for each loaded tube.
  block/interceptor_inventory has all of them, for the item.
- interceptor rocket: a small rocket, drawn by client.RocketRenderer.
- guided rocket: the rocket launcher's rocket (DESIGN.md §6b.6), dark with a glowing seeker in the nose, drawn by
  client.RocketRenderer too.
- solar panel: a 6 pixel high panel; FE cable: a core and one arm per connected side (multipart, see
  client.datagen.ModModelProvider), and an inventory model with two arms.

Block models can only use textures from the block atlas, so the parts are drawn with a copy of the weapon palette
(tools/weapon_models.py) at textures/block/machine_palette.png. The textured faces come from
tools/missile_textures.py.

Run from the repository root:  python3 tools/machine_models.py
"""
import json

from weapon_models import ASSETS, CYAN, DARK, LIGHT, METAL, ORANGE, box, write_palette

RED = 13
FACES = ('north', 'east', 'south', 'west', 'up', 'down')
SIDES = ('north', 'east', 'south', 'west')


def tex(name):
    return f'fusionfactions:block/{name}'


def glowing(elements):
    # Glowing parts are drawn at full brightness, without the side shading.
    for element in elements:
        if element.get('light_emission'):
            for face in element['faces'].values():
                face['shade'] = False
    return elements


def textured(frm, to, faces, cull=()):
    """A box whose faces are (texture slot, uv) pairs; faces left out use the palette's metal."""
    element = box(frm, to, METAL)
    for face, (slot, uv) in faces.items():
        element['faces'][face] = {'uv': list(uv), 'texture': f'#{slot}'}
    for face in cull:
        element['faces'][face]['cullface'] = face
    return element


def rotated(elements, angle, origin, axis='x'):
    for element in elements:
        element['rotation'] = {'origin': list(origin), 'axis': axis, 'angle': angle}
    return elements


# The radar housing is 8 pixels high; the mast stands on it.
def radar_base():
    side = ('side', (0, 8, 16, 16))
    return [textured((0, 0, 0), (16, 8, 16), {**{s: side for s in SIDES}, 'up': ('top', (0, 0, 16, 16)), 'down': ('bottom', (0, 0, 16, 16))},
                     cull=(*SIDES, 'down')),
            box((5, 8, 5), (11, 9, 11), DARK),
            box((6.5, 9, 6.5), (9.5, 10.5, 9.5), METAL)]


# The dish turns around the block's vertical middle line. It looks north (-z) when not turned, tilted up.
def radar_dish():
    turntable = [box((6, 10.5, 6), (10, 11.5, 10), DARK),
                 box((4.5, 11, 7.25), (5.5, 13.5, 8.75), METAL),
                 box((10.5, 11, 7.25), (11.5, 13.5, 8.75), METAL),
                 box((5.5, 11.5, 7.5), (10.5, 12, 8.5), DARK)]
    dish = [textured((2, 11, 8), (14, 16, 9), {'north': ('dish', (2, 5, 14, 10))}),
            box((2, 15.5, 7), (14, 16, 8), LIGHT),
            box((2, 11, 7), (14, 11.5, 8), LIGHT),
            box((1.5, 11, 7), (2, 16, 9), LIGHT),
            box((14, 11, 7), (14.5, 16, 9), LIGHT),
            box((7.6, 13.2, 4), (8.4, 13.8, 7), DARK),
            box((7.2, 12.8, 3), (8.8, 14.2, 4), METAL),
            box((7.5, 13.1, 2.8), (8.5, 13.9, 3), RED, glow=True)]
    return turntable + rotated(dish, -22.5, (8, 12, 8.5))


# The interceptor's base is 7 pixels high, with a short pedestal for the head.
def interceptor_base():
    side = ('side', (0, 9, 16, 16))
    return [textured((0, 0, 0), (16, 7, 16), {**{s: side for s in SIDES}, 'up': ('top', (0, 0, 16, 16)), 'down': ('bottom', (0, 0, 16, 16))},
                     cull=(*SIDES, 'down')),
            box((5, 7, 5), (11, 9, 11), DARK)]


# The head turns around the block's vertical middle line; the pod tilts around a line along x through INTERCEPTOR_PIVOT
# (InterceptorBlockEntity.PIVOT_HEIGHT). Not turned, the pod points up, and it tilts towards +z.
INTERCEPTOR_PIVOT = (8, 13, 8)


def interceptor_yoke():
    return [box((4.5, 9, 4.5), (11.5, 9.8, 11.5), METAL),
            box((2, 9, 6.5), (14, 9.8, 9.5), DARK),
            box((2, 9.8, 6.5), (3.5, 14.6, 9.5), METAL),
            box((12.5, 9.8, 6.5), (14, 14.6, 9.5), METAL),
            box((1.6, 12.2, 7.2), (2, 13.8, 8.8), CYAN, glow=True),
            box((14, 12.2, 7.2), (14.4, 13.8, 8.8), CYAN, glow=True)]


def interceptor_pod():
    side = ('pod', (4, 4, 12, 12))
    return [textured((4, 12, 4), (12, 20, 12), {**{s: side for s in SIDES}, 'up': ('pod_top', (4, 4, 12, 12))}),
            box((6, 11, 6), (10, 12, 10), DARK)]


# The tip of the rocket in the first tube; the others are 4 pixels away in x and z.
def interceptor_tip():
    return [box((5.3, 19.5, 5.3), (6.7, 20.9, 6.7), RED),
            box((5.65, 20.9, 5.65), (6.35, 21.8, 6.35), RED, glow=True)]


def interceptor_inventory():
    tips = []
    for x in (0, 4):
        for z in (0, 4):
            for element in interceptor_tip():
                for corner in ('from', 'to'):
                    element[corner] = [element[corner][0] + x, element[corner][1], element[corner][2] + z]
                tips.append(element)
    return interceptor_base() + interceptor_yoke() + rotated(interceptor_pod() + tips, -30, INTERCEPTOR_PIVOT)


# Nose up (+y), centred on x and z 8, 12 pixels long; the renderer turns it along its flight.
def rocket():
    fins = [box((6.2, 1, 7.8), (7.2, 3.5, 8.2), DARK), box((8.8, 1, 7.8), (9.8, 3.5, 8.2), DARK),
            box((7.8, 1, 6.2), (8.2, 3.5, 7.2), DARK), box((7.8, 1, 8.8), (8.2, 3.5, 9.8), DARK)]
    return [box((7.4, 0, 7.4), (8.6, 1, 8.6), ORANGE, glow=True),
            box((7.2, 1, 7.2), (8.8, 9, 8.8), LIGHT),
            box((7.1, 6, 7.1), (8.9, 7, 8.9), CYAN, glow=True),
            box((7.4, 9, 7.4), (8.6, 11, 8.6), RED),
            box((7.7, 11, 7.7), (8.3, 12, 8.3), RED, glow=True),
            *fins]


# The rocket launcher's rocket: nose up (+y), centred on x and z 8, 16 pixels long. A dark body with a light warhead,
# a glowing seeker eye at the tip, four fins and the motor's glow at the back.
def guided_rocket():
    fins = [box((5.6, 1, 7.7), (7.0, 5, 8.3), DARK), box((9.0, 1, 7.7), (10.4, 5, 8.3), DARK),
            box((7.7, 1, 5.6), (8.3, 5, 7.0), DARK), box((7.7, 1, 9.0), (8.3, 5, 10.4), DARK)]
    return [box((7.3, 0, 7.3), (8.7, 1, 8.7), ORANGE, glow=True),
            box((7.0, 1, 7.0), (9.0, 11, 9.0), DARK),
            box((6.9, 4, 6.9), (9.1, 4.6, 9.1), ORANGE, glow=True),
            box((6.9, 9, 6.9), (9.1, 10, 9.1), METAL),
            box((7.1, 11, 7.1), (8.9, 14, 8.9), LIGHT),
            box((7.4, 14, 7.4), (8.6, 15.4, 8.6), LIGHT),
            box((7.7, 15.4, 7.7), (8.3, 16, 8.3), CYAN, glow=True),
            *fins]


def solar_panel():
    side = ('side', (0, 10, 16, 16))
    return [textured((0, 0, 0), (16, 6, 16), {**{s: side for s in SIDES}, 'up': ('top', (0, 0, 16, 16)), 'down': ('bottom', (0, 0, 16, 16))},
                     cull=(*SIDES, 'down'))]


# The cable's texture has a copper stripe in rows 7-8; long faces use rows 6-10 so the stripe runs along the cable.
def cable_core():
    return [textured((6, 6, 6), (10, 10, 10), {face: ('cable', (6, 6, 10, 10)) for face in FACES})]


def cable_arm():
    """The arm towards north (-z); the blockstate turns it for the other sides."""
    element = textured((6, 6, 0), (10, 10, 6), {'north': ('cable', (6, 6, 10, 10)), 'south': ('cable', (6, 6, 10, 10)),
                                                 'east': ('cable', (0, 6, 6, 10)), 'west': ('cable', (0, 6, 6, 10)),
                                                 'up': ('cable', (0, 6, 6, 10)), 'down': ('cable', (0, 6, 6, 10))}, cull=('north',))
    element['faces']['up']['rotation'] = 90
    element['faces']['down']['rotation'] = 90
    return [element]


def write(path, elements, textures, parent=None, display=None):
    model = {'textures': {'palette': tex('machine_palette'), **textures}, 'elements': glowing(elements)}
    if parent:
        model = {'parent': parent, **model}
    if display:
        model['display'] = display
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(model, indent=2) + '\n')


def main():
    write_palette(ASSETS / 'textures/block/machine_palette.png')
    models = ASSETS / 'models'
    radar = {'side': tex('radar_side'), 'top': tex('radar_top'), 'bottom': tex('radar_bottom'), 'dish': tex('radar_dish'),
             'particle': tex('radar_top')}
    write(models / 'block/radar.json', radar_base(), radar, 'minecraft:block/block')
    write(models / 'block/radar_dish.json', radar_dish(), radar)
    write(models / 'block/radar_inventory.json', radar_base() + radar_dish(), radar, 'minecraft:block/block')
    interceptor = {'side': tex('interceptor_side'), 'top': tex('interceptor_top'), 'bottom': tex('interceptor_bottom'), 'pod': tex('interceptor_pod'),
                   'pod_top': tex('interceptor_pod_top'), 'particle': tex('interceptor_top')}
    write(models / 'block/interceptor.json', interceptor_base(), interceptor, 'minecraft:block/block')
    write(models / 'block/interceptor_yoke.json', interceptor_yoke(), interceptor)
    write(models / 'block/interceptor_pod.json', interceptor_pod(), interceptor)
    write(models / 'block/interceptor_tip.json', interceptor_tip(), interceptor)
    # Taller than a block, so smaller in the inventory.
    write(models / 'block/interceptor_inventory.json', interceptor_inventory(), interceptor, 'minecraft:block/block',
          {'gui': {'rotation': [30, 225, 0], 'translation': [0, -1.5, 0], 'scale': [0.52, 0.52, 0.52]}})
    write(models / 'entity/interceptor_rocket.json', rocket(), {'particle': tex('machine_palette')})
    write(models / 'entity/guided_rocket.json', guided_rocket(), {'particle': tex('machine_palette')})
    write(models / 'block/solar_panel.json', solar_panel(), {'side': tex('solar_panel_side'), 'top': tex('solar_panel_top'),
                                                            'bottom': tex('solar_panel_bottom'), 'particle': tex('solar_panel_top')}, 'minecraft:block/block')
    cable = {'cable': tex('fe_cable'), 'particle': tex('fe_cable')}
    write(models / 'block/fe_cable_core.json', cable_core(), cable)
    write(models / 'block/fe_cable_side.json', cable_arm(), cable)
    south = cable_arm()
    for element in south:
        element['from'], element['to'] = [6, 6, 10], [10, 10, 16]
        element['faces']['south']['cullface'] = 'south'
        del element['faces']['north']['cullface']
    write(models / 'block/fe_cable_inventory.json', cable_core() + cable_arm() + south, cable, 'minecraft:block/block')
    print('wrote radar, interceptor, rocket, guided rocket, solar panel and cable models')


if __name__ == '__main__':
    main()
