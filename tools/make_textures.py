# Draws The Veiled's textures: the Votary's robe (a villager profession overlay), the Hooded Pilgrim (a full
# villager-model skin), three item icons and the mod icon. Run: python3 make_textures.py <resources dir>
# The textures are already in the zip; run this only if you want to change them.
import sys, os, random
from PIL import Image, ImageDraw

res = sys.argv[1]
base = os.path.join(res, "assets/vowkeeper_veiled")
for d in ["textures/entity/villager/profession", "textures/entity/zombie_villager/profession", "textures/entity", "textures/item"]:
    os.makedirs(os.path.join(base, d), exist_ok=True)

rnd = random.Random(7)

def box_faces(u, v, w, h, d):
    """the six faces of a Minecraft model box in its texture: name -> (x0, y0, x1, y1), exclusive ends"""
    return {
        "top": (u + d, v, u + d + w, v + d),
        "bottom": (u + d + w, v, u + d + 2 * w, v + d),
        "right": (u, v + d, u + d, v + d + h),
        "front": (u + d, v + d, u + d + w, v + d + h),
        "left": (u + d + w, v + d, u + 2 * d + w, v + d + h),
        "back": (u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h),
    }

def fill(im, rect, col, noise=0):
    x0, y0, x1, y1 = rect
    for y in range(y0, y1):
        for x in range(x0, x1):
            c = col
            if noise:
                k = rnd.randint(-noise, noise)
                c = (max(0, min(255, col[0] + k)), max(0, min(255, col[1] + k)), max(0, min(255, col[2] + k)), col[3])
            im.putpixel((x, y), c)

def px(im, x, y, col):
    if 0 <= x < im.width and 0 <= y < im.height:
        im.putpixel((x, y), col)

def figure(robe, robe_dark, robe_light, trim, face, overlay, pilgrim):
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    # head (8x10x8 at 0,0): the hood's inside; the front is the faceless void
    head = box_faces(0, 0, 8, 10, 8)
    for k, r in head.items():
        fill(im, r, robe_dark if k != "top" else robe, 6)
    fill(im, head["front"], face, 0)
    x0, y0, x1, y1 = head["front"]
    for x in range(x0, x1):
        px(im, x, y0, robe_dark)
    # a faint mist low in the void
    for x in range(x0 + 2, x1 - 2):
        px(im, x, y1 - 2, (face[0] + 10, face[1] + 12, face[2] + 18, 255))
    # nose (2x4x2 at 24,0): black, so no nose shows
    for r in box_faces(24, 0, 2, 4, 2).values():
        fill(im, r, face, 0)
    # hat (8x10x8 at 32,0): the hood itself, open at the front
    hat = box_faces(32, 0, 8, 10, 8)
    for k, r in hat.items():
        if k in ("front", "bottom"):
            continue
        fill(im, r, robe, 9)
    fx0, fy0, fx1, fy1 = hat["front"]
    for x in range(fx0, fx1):
        for y in range(fy0, fy0 + 2):
            px(im, x, y, robe)
    for y in range(fy0, fy1):
        px(im, fx0, y, robe)
        px(im, fx1 - 1, y, robe)
    # trim along the hood's edge
    for x in range(fx0, fx1):
        px(im, x, fy0 + 1, trim)
    for y in range(fy0 + 1, fy1):
        px(im, fx0, y, trim)
        px(im, fx1 - 1, y, trim)
    # side faces of the hood: trim at the front edge
    for side in ("right", "left"):
        sx0, sy0, sx1, sy1 = hat[side]
        edge = sx1 - 1 if side == "right" else sx0
        for y in range(sy0, sy1):
            px(im, edge, y, trim)
    if pilgrim:
        # a taller, pointed look: a darker crease up the top and back, a torn edge
        tx0, ty0, tx1, ty1 = hat["top"]
        for y in range(ty0, ty1):
            px(im, (tx0 + tx1) // 2, y, robe_dark)
        bx0, by0, bx1, by1 = hat["back"]
        for y in range(by0, by1):
            px(im, (bx0 + bx1) // 2, y, robe_dark)
        for x in range(fx0, fx1, 3):
            px(im, x, fy1 - 1, (0, 0, 0, 0))
    else:
        # gold embroidery on the hood
        for (x, y) in [(33, 11), (35, 13), (34, 15), (49, 11), (51, 13), (50, 15), (56, 9), (58, 11), (61, 13)]:
            px(im, x, y, trim)
    # body (8x12x6 at 16,20)
    body = box_faces(16, 20, 8, 12, 6)
    for r in body.values():
        fill(im, r, robe, 8)
    bx0, by0, bx1, by1 = body["front"]
    if pilgrim:
        # frayed cords across the chest
        rope = (110, 101, 90, 255)
        for i in range(8):
            px(im, bx0 + i, by0 + 2 + i, rope)
            px(im, bx0 + i, by0 + 3 + i, (82, 75, 66, 255))
        for y in range(by0 + 6, by1):
            px(im, bx0 + 2, y, rope)
    else:
        for y in range(by0, by1):
            px(im, (bx0 + bx1) // 2, y, trim)
    # jacket (8x20x6 at 0,38): the long robe
    jacket = box_faces(0, 38, 8, 20, 6)
    for r in jacket.values():
        fill(im, r, robe, 9)
    for k in ("front", "back", "left", "right"):
        x0, y0, x1, y1 = jacket[k]
        if pilgrim:
            # ragged hem and rain sheen
            for x in range(x0, x1):
                cut = rnd.choice([0, 0, 1, 2, 3])
                for y in range(y1 - cut, y1):
                    px(im, x, y, (0, 0, 0, 0))
                if rnd.random() < 0.5:
                    px(im, x, rnd.randint(y0, y1 - 4), robe_light)
            for x in range(x0, x1):
                px(im, x, y0 + 1, (82, 75, 66, 255))  # rope belt
        else:
            for x in range(x0, x1):
                px(im, x, y1 - 1, trim)
                px(im, x, y1 - 2, robe_dark)
            for x in range(x0, x1, 2):
                px(im, x, y1 - 4, trim)
    jx0, jy0, jx1, jy1 = jacket["front"]
    if pilgrim:
        for i in range(10):
            px(im, jx0 + 1 + (i % 5), jy0 + 4 + i, (110, 101, 90, 255))
    else:
        for y in range(jy0, jy1 - 2):
            px(im, (jx0 + jx1) // 2, y, trim)
    # arms: the sleeves (4x8x4 at 44,22) and the crossed forearms (8x4x4 at 40,38)
    for r in box_faces(44, 22, 4, 8, 4).values():
        fill(im, r, robe, 8)
    arms = box_faces(40, 38, 8, 4, 4)
    for r in arms.values():
        fill(im, r, robe, 8)
    ax0, ay0, ax1, ay1 = arms["front"]
    if pilgrim:
        glove, knuckle = (32, 28, 25, 255), (54, 47, 42, 255)
        for x in range(ax0 + 2, ax1 - 2):
            for y in range(ay0, ay1):
                px(im, x, y, glove)
        px(im, ax0 + 3, ay0 + 1, knuckle)
        px(im, ax1 - 4, ay0 + 1, knuckle)
    else:
        for x in range(ax0, ax1):
            px(im, x, ay0, trim)
            px(im, x, ay1 - 1, trim)
        for x in range(ax0 + 3, ax1 - 3):
            for y in range(ay0 + 1, ay1 - 1):
                px(im, x, y, robe_dark)  # hands hidden in the sleeves
    for r in box_faces(44, 22, 4, 8, 4).values():
        x0, y0, x1, y1 = r
    # legs (4x12x4 at 0,22)
    for r in box_faces(0, 22, 4, 12, 4).values():
        fill(im, r, robe_dark, 5)
    return im

# the Votary: midnight-blue silk, gold trim (profession overlay; the villager's hat is replaced by the hood)
votary = figure(robe=(28, 42, 74, 255), robe_dark=(18, 28, 54, 255), robe_light=(40, 58, 98, 255), trim=(201, 162, 74, 255),
                face=(2, 2, 6, 255), overlay=True, pilgrim=False)
votary.save(os.path.join(base, "textures/entity/villager/profession/votary.png"))
votary.save(os.path.join(base, "textures/entity/zombie_villager/profession/votary.png"))
mc = '{\n  "villager": {\n    "hat": "full"\n  }\n}\n'
for d in ["textures/entity/villager/profession", "textures/entity/zombie_villager/profession"]:
    open(os.path.join(base, d, "votary.png.mcmeta"), "w").write(mc)

# the Hooded Pilgrim: a black, rain-soaked robe, frayed cords, dark gloves
pilgrim = figure(robe=(16, 16, 19, 255), robe_dark=(9, 9, 11, 255), robe_light=(58, 64, 72, 255), trim=(42, 42, 48, 255),
                 face=(0, 0, 0, 255), overlay=False, pilgrim=True)
pilgrim.save(os.path.join(base, "textures/entity/pilgrim.png"))

# Vesper, the Veiled Trader: violet velvet, bone-white lace, a black lace veil, silver chains with charms, and a crown
# of seven candles on her hood (their flames are particles in the game)
def vesper_skin():
    vr = random.Random(11)
    violet, violet_dark, violet_light = (74, 30, 104, 255), (44, 16, 64, 255), (120, 66, 160, 255)
    bone, silver, gold, amethyst = (236, 226, 204, 255), (190, 196, 210, 255), (214, 176, 84, 255), (178, 120, 236, 255)
    im = figure(robe=violet, robe_dark=violet_dark, robe_light=violet_light, trim=bone, face=(0, 0, 0, 255), overlay=False, pilgrim=False)
    # the veil: black lace over the faceless void, a scalloped hem
    head = box_faces(0, 0, 8, 10, 8)
    x0, y0, x1, y1 = head["front"]
    for y in range(y0, y1):
        for x in range(x0, x1):
            if (x + y) % 3 == 0:
                px(im, x, y, (28, 14, 36, 255))
    for x in range(x0, x1, 2):
        px(im, x, y1 - 1, (52, 26, 66, 255))
    # the crown of candles on the hood: wax stubs around the top, drips down the sides
    hat = box_faces(32, 0, 8, 10, 8)
    tx0, ty0, tx1, ty1 = hat["top"]
    ring = [(tx0, ty0), (tx0 + 3, ty0), (tx1 - 1, ty0), (tx1 - 1, ty0 + 4), (tx1 - 1, ty1 - 1), (tx0 + 3, ty1 - 1), (tx0, ty1 - 1)]
    for (x, y) in ring:
        px(im, x, y, bone)
    for side in ("front", "back", "left", "right"):
        sx0, sy0, sx1, sy1 = hat[side]
        for x in range(sx0, sx1, 3):
            px(im, x, sy0, bone)
            px(im, x, sy0 + 1, (220, 210, 190, 255))
            if vr.random() < 0.6:
                px(im, x, sy0 + 2, (200, 190, 170, 255))
    # silver chains across the chest with charms: a key, a bell, a moon
    body = box_faces(16, 20, 8, 12, 6)
    bx0, by0, bx1, by1 = body["front"]
    for i in range(8):
        px(im, bx0 + i, by0 + 2 + i // 2, silver)
        px(im, bx1 - 1 - i, by0 + 5 + i // 2, silver)
    px(im, bx0 + 2, by0 + 4, gold)
    px(im, bx0 + 5, by0 + 7, amethyst)
    px(im, bx0 + 3, by0 + 9, silver)
    # the long robe: bone lace at the hem, a violet sheen, amethyst beads down the front
    jacket = box_faces(0, 38, 8, 20, 6)
    for k in ("front", "back", "left", "right"):
        jx0, jy0, jx1, jy1 = jacket[k]
        for x in range(jx0, jx1):
            px(im, x, jy1 - 1, bone)
            if x % 2 == 0:
                px(im, x, jy1 - 2, bone)
            if vr.random() < 0.35:
                px(im, x, vr.randint(jy0 + 2, jy1 - 5), violet_light)
    jx0, jy0, jx1, jy1 = jacket["front"]
    for y in range(jy0 + 2, jy1 - 3, 3):
        px(im, (jx0 + jx1) // 2, y, amethyst)
    # pale, gloved hands holding a little lantern of wonders
    arms = box_faces(40, 38, 8, 4, 4)
    ax0, ay0, ax1, ay1 = arms["front"]
    for x in range(ax0 + 2, ax1 - 2):
        for y in range(ay0, ay1):
            px(im, x, y, (214, 206, 220, 255))
    px(im, (ax0 + ax1) // 2, ay0 + 1, gold)
    px(im, (ax0 + ax1) // 2 - 1, ay0 + 2, (255, 214, 120, 255))
    return im

_state = rnd.getstate()
vesper_skin().save(os.path.join(base, "textures/entity/vesper.png"))
rnd.setstate(_state)  # so the textures after it stay the same

# ------------------------------------------------------------------ items (16x16)

def icon(rows, pal):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in pal:
                im.putpixel((x, y), pal[ch])
    return im

# the Vow Candle icon in two layers: the wax (layer0, pale grey, tinted by the vow's colour) and
# the wick, flame and gold band (layer1, never tinted)
candle_wax = [
    "................",
    "................",
    "................",
    "................",
    "................",
    "......wWw.......",
    "......wWw.......",
    "......wWs.......",
    "................",
    "......wWs.......",
    "......wWs.......",
    "......wWs.......",
    "......wWs.......",
    "................",
    "................",
    "................",
]
icon(candle_wax, {"w": (222, 222, 222, 255), "W": (255, 255, 255, 255), "s": (178, 178, 178, 255)}
     ).save(os.path.join(base, "textures/item/vow_candle.png"))
candle_top = [
    "................",
    ".......Y........",
    "......YOY.......",
    "......YOY.......",
    ".......k........",
    "................",
    "................",
    "................",
    "......GGG.......",
    "................",
    "................",
    "................",
    ".....d...d......",
    "....dGGGGGd.....",
    "....dddddddd....",
    "................",
]
icon(candle_top, {"Y": (255, 222, 120, 255), "O": (255, 150, 60, 255), "k": (40, 30, 24, 255),
                  "G": (230, 186, 92, 255), "d": (60, 44, 34, 255)}
     ).save(os.path.join(base, "textures/item/vow_candle_flame.png"))
# split it: the wick and gold band stay as they are (layer1), the flame becomes grey so the vow's colour tints it (layer2)
_src = Image.open(os.path.join(base, "textures/item/vow_candle_flame.png")).convert("RGBA")
_wick = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); _fl = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for _y in range(16):
    for _x in range(16):
        _p = _src.getpixel((_x, _y))
        if _p[3] == 0:
            continue
        if _y <= 3:
            _g = 255 if _p[1] > 180 else 205
            _fl.putpixel((_x, _y), (_g, _g, _g, 255))
        else:
            _wick.putpixel((_x, _y), _p)
_wick.save(os.path.join(base, "textures/item/vow_candle_wick.png"))
_fl.save(os.path.join(base, "textures/item/vow_candle_flame.png"))

# the burning flame of placed candles: 8 frames of a wavering teardrop, grey so the tint colours it, played as an
# animated texture (and drawn at full brightness by the model)
import math
_frames = 8
_fimg = Image.new("RGBA", (16, 16 * _frames), (255, 255, 255, 0))  # see-through but white, so distant mipmaps stay bright
for _f in range(_frames):
    _sway = math.sin(_f / _frames * 2 * math.pi) * 1.2
    _h = 12 + (1 if _f % 3 == 0 else 0) - (1 if _f % 4 == 2 else 0)
    for _y in range(16):
        _t = (15 - _y) / _h
        if _t < 0 or _t > 1:
            continue
        _w = 4.2 * math.sin(math.pi * min(1, (_t * 0.85 + 0.08))) * (1 - _t * 0.55)
        _cx = 7.5 + _sway * _t * _t
        for _x in range(16):
            _d = abs(_x - _cx) / max(0.6, _w)
            if _d > 1:
                continue
            _core = 1 - _d
            _b = 0.86 + 0.14 * _core
            _v = int(255 * min(1, _b))
            _a = 255 if _d < 0.92 else 0  # solid inside its outline: drawn as a cut-out, never blended with what's behind
            _fimg.putpixel((_x, 16 * _f + _y), (_v, _v, _v, max(0, min(255, _a))))
os.makedirs(os.path.join(base, "textures/block"), exist_ok=True)
_fimg.save(os.path.join(base, "textures/block/vow_candle_flame.png"))
with open(os.path.join(base, "textures/block/vow_candle_flame.png.mcmeta"), "w") as _m:
    _m.write('{\n  "animation": {\n    "frametime": 2,\n    "interpolate": true\n  }\n}\n')

# block textures for placed candles: pale wax (tinted per candle) and a dark wick
os.makedirs(os.path.join(base, "textures/block"), exist_ok=True)
wax_block = Image.new("RGBA", (16, 16))
for y in range(16):
    for x in range(16):
        v = 236 - (x % 4 == 3) * 30 + (x % 4 == 1) * 18 - (y // 6) * 4 + rnd.randint(-5, 5)
        v = max(0, min(255, v))
        wax_block.putpixel((x, y), (v, v, v, 255))
for x in range(16):  # drips at the top edge
    if rnd.random() < 0.4:
        wax_block.putpixel((x, 0), (255, 255, 255, 255))
wax_block.save(os.path.join(base, "textures/block/vow_candle_wax.png"))
wick = Image.new("RGBA", (16, 16), (46, 34, 26, 255))
for y in range(4):
    for x in range(16):
        wick.putpixel((x, y), (20, 14, 10, 255))
wick.save(os.path.join(base, "textures/block/vow_candle_wick.png"))

wax = [
    "................",
    "................",
    ".....dPPPd......",
    "....dPPPPPd.....",
    "...dPPpppPPd....",
    "..dPPpGGGpPPd...",
    "..PPpG.G.GpPP...",
    "..PPpGGGGGpPP...",
    "..PPp.G.G.pPP...",
    "..PPpG.G.GpPP...",
    "..dPPpGGGpPPd...",
    "...dPPpppPPd.d..",
    "....dPPPPPd.dPd.",
    ".....dPPPd...d..",
    "................",
    "................",
]
icon(wax, {"P": (110, 40, 70, 255), "p": (86, 28, 54, 255), "d": (60, 18, 38, 255), "G": (230, 186, 92, 255)}
     ).save(os.path.join(base, "textures/item/veiled_wax.png"))

scroll = [
    "................",
    "..bbbbbbbbbbb...",
    ".bPPPPPPPPPPPb..",
    "..bpppppppppb...",
    "...PllllllllP...",
    "...PPPPPPPPPP...",
    "...PllllllP.P...",
    "...PPPPPPPPPP...",
    "...PlllllllPP...",
    "...PPPPPPPPPP...",
    "...PllllPPPPP...",
    "..GGGGGGGGGGGG..",
    "..bpppppppppb...",
    ".bPPPPPPPPPPPb..",
    "..bbbbbbbbbbb...",
    "................",
]
icon(scroll, {"P": (240, 230, 204, 255), "p": (214, 200, 168, 255), "b": (150, 120, 84, 255), "l": (120, 100, 80, 255),
              "G": (201, 162, 74, 255)}).save(os.path.join(base, "textures/item/litany_scroll.png"))

# ------------------------------------------------------------------ mod icon (128x128): a faceless hood on a dark disc
ic = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
dr = ImageDraw.Draw(ic)
dr.ellipse((2, 2, 125, 125), fill=(15, 11, 20, 255), outline=(201, 162, 74, 255), width=4)
dr.polygon([(64, 14), (30, 44), (24, 84), (14, 116), (114, 116), (104, 84), (98, 44)], fill=(28, 42, 74, 255))
dr.polygon([(64, 22), (40, 46), (38, 74), (90, 74), (88, 46)], outline=(201, 162, 74, 255), width=3)
dr.ellipse((44, 40, 84, 88), fill=(0, 0, 0, 255))
for (x, y) in [(36, 100), (88, 96), (70, 108), (50, 92)]:
    dr.ellipse((x, y, x + 3, y + 3), fill=(255, 216, 106, 255))
ic.save(os.path.join(base, "icon.png"))
print("textures written to", base)
