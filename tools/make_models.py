"""Writes the Vow Candle's block models and blockstate (run from the repo root: python3 tools/make_models.py).

Each candle has wax + wick; each burning candle a flame (two crossed planes, full brightness, tint 4..7).
'drop' (0..7) draws everything 2 pixels lower per step, so candles stand on chiseled/partial or lowered blocks.
"""
import json, os

A = 'src/main/resources/assets/vowkeeper_veiled'
SPOTS = [[(8, 8)], [(6, 8), (10, 7)], [(8, 6), (5.5, 10), (10.5, 10)], [(6, 6), (10, 6), (6, 10.5), (10, 10.5)],
         [(8.0, 2.8), (12.95, 6.39), (11.06, 12.21), (4.94, 12.21), (3.05, 6.39)]]
TEX = {"particle": "vowkeeper_veiled:block/vow_candle_wax", "wax": "vowkeeper_veiled:block/vow_candle_wax",
       "wick": "vowkeeper_veiled:block/vow_candle_wick", "flame": "vowkeeper_veiled:block/vow_candle_flame",
       "ritual": "vowkeeper_veiled:block/vow_candle_flame_ritual", "pentagram": "vowkeeper_veiled:block/pentagram"}


def faces(tex, tint, h, w, cull_down):
    f = {d: {"uv": [0, 16 - h, w, 16], "texture": tex} for d in ['north', 'south', 'east', 'west']}
    f['up'] = {"uv": [0, 0, w, w], "texture": tex}
    f['down'] = {"uv": [0, 0, w, w], "texture": tex}
    if cull_down:
        f['down']['cullface'] = 'down'
    if tint is not None:
        for v in f.values():
            v['tintindex'] = tint
    return f


def candle(i, cx, cz, y0, h, w, cull):
    r = w / 2
    wax = {"from": [cx - r, y0, cz - r], "to": [cx + r, y0 + h, cz + r], "faces": faces('#wax', i, h, w, cull)}
    wf = {d: {"uv": [0, 0, 1, 1], "texture": "#wick"} for d in ['north', 'south', 'east', 'west', 'up']}
    wick = {"from": [cx - 0.5, y0 + h, cz - 0.5], "to": [cx + 0.5, y0 + h + 1, cz + 0.5], "faces": wf}
    return [wax, wick]


def flame(i, cx, cz, y0, w, h, tex="#flame"):
    out = []
    for ang in (45, -45):
        out.append({"from": [cx - w / 2, y0, cz], "to": [cx + w / 2, y0 + h, cz], "shade": False, "light_emission": 15,
                    "rotation": {"origin": [cx, y0, cz], "axis": "y", "angle": ang},
                    "faces": {"north": {"uv": [3, 1, 12, 16], "texture": tex, "tintindex": 4 + i},
                              "south": {"uv": [3, 1, 12, 16], "texture": tex, "tintindex": 4 + i}}})
    if tex != "#flame":
        for e in out:
            for f in e["faces"].values():
                del f["tintindex"]
    return out


def write(name, els):
    json.dump({"ambientocclusion": False, "textures": TEX, "elements": els},
              open(f'{A}/models/block/{name}.json', 'w'), indent=1)


# remove models from earlier layouts
for f in os.listdir(f'{A}/models/block'):
    if f.startswith('vow_candle'):
        os.remove(f'{A}/models/block/{f}')

parts = []
for d in range(8):
    dy = -2 * d
    sfx = '' if d == 0 else f'_d{d}'
    for n in range(1, 5):
        els = []
        for i, (x, z) in enumerate(SPOTS[n - 1]):
            h = 6 if i % 2 == 0 else 5
            els += candle(i, x, z, 0 + dy, h, 2, d == 0)
        write(f'vow_candle_{n}{sfx}', els)
        parts.append({"when": {"candles": str(n), "on_altar": "false", "drop": str(d)}, "apply": {"model": f"vowkeeper_veiled:block/vow_candle_{n}{sfx}"}})
        for i, (x, z) in enumerate(SPOTS[n - 1]):
            top = (6 if i % 2 == 0 else 5) + 1
            write(f'vow_candle_flame_{n}_{i + 1}{sfx}', flame(i, x, z, top - 0.7 + dy, 3.2, 5.0))
            parts.append({"when": {"candles": str(n), "on_altar": "false", f"lit_{i + 1}": "true", "drop": str(d)},
                          "apply": {"model": f"vowkeeper_veiled:block/vow_candle_flame_{n}_{i + 1}{sfx}"}})
    # the pentagram: five blank candles on a faint drawn star; lit_1 = the ritual burns (five violet flames)
    els = [{"from": [0.5, 0.02 + dy, 0.5], "to": [15.5, 0.02 + dy, 15.5], "shade": False, "light_emission": 6,
            "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#pentagram"}}}]
    for i, (x, z) in enumerate(SPOTS[4]):
        c = candle(i, x, z, 0 + dy, 5, 2, False)
        if i == 4:
            for f in c[0]["faces"].values():
                f["tintindex"] = 8
        els += c
    write(f'vow_candle_5{sfx}', els)
    parts.append({"when": {"candles": "5", "drop": str(d)}, "apply": {"model": f"vowkeeper_veiled:block/vow_candle_5{sfx}"}})
    fl = []
    for i, (x, z) in enumerate(SPOTS[4]):
        fl += flame(0, x, z, 5.3 + dy, 3.2, 5.0, "#ritual")
    write(f'vow_candle_flame_5{sfx}', fl)
    parts.append({"when": {"candles": "5", "lit_1": "true", "drop": str(d)}, "apply": {"model": f"vowkeeper_veiled:block/vow_candle_flame_5{sfx}"}})
    write(f'vow_candle_altar{sfx}', candle(0, 8, 8, -1 + dy, 6, 3, False))
    parts.append({"when": {"on_altar": "true", "drop": str(d)}, "apply": {"model": f"vowkeeper_veiled:block/vow_candle_altar{sfx}"}})
    write(f'vow_candle_flame_altar{sfx}', flame(0, 8, 8, 5.3 + dy, 4.0, 6.2))
    parts.append({"when": {"on_altar": "true", "lit_1": "true", "drop": str(d)}, "apply": {"model": f"vowkeeper_veiled:block/vow_candle_flame_altar{sfx}"}})

json.dump({"multipart": parts}, open(f'{A}/blockstates/vow_candle.json', 'w'), indent=1)
print(len(parts), 'parts')
