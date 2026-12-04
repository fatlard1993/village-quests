#!/usr/bin/env python3
"""Generate Village Quests' mod menu icon: a whole villager, front on, holding
out a paper with a quest marker over its head, standing on grass under sky.

Pure stdlib PNG reader and writer (zlib + struct) so it runs without Pillow,
the same script generated art approach as the rest of the suite. Deterministic:
re-running produces identical bytes. Source pixels are read straight out of the
vanilla Minecraft jar and scaled nearest neighbour, never smoothed. The
villager is cast from vanilla's own villager model, one pixel to a model unit,
so its crossed arms are the real ones rather than a guess.

Usage: python3 generate_icon.py [path/to/minecraft.jar]
"""

import glob
import math
import os
import struct
import sys
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "src/main/resources/assets/village-quests-justfatlard/icon.png")

CLEAR = (0, 0, 0, 0)
_JAR = None


def minecraft_version():
    """The version this mod targets, so the icon is cut from the same jar the
    mod is built against rather than whatever happens to be cached."""
    path = os.path.join(HERE, "gradle.properties")
    if not os.path.exists(path):
        return None
    for line in open(path):
        key, sep, value = line.partition("=")
        if sep and key.strip() == "minecraft_version":
            return value.strip()
    return None


def find_jar():
    """Loom caches the remapped Minecraft jars after a build; that is where the
    vanilla art comes from. Override with an argument or $MINECRAFT_JAR."""
    global _JAR
    if _JAR:
        return _JAR
    if len(sys.argv) > 1:
        _JAR = sys.argv[1]
        return _JAR
    if os.environ.get("MINECRAFT_JAR"):
        _JAR = os.environ["MINECRAFT_JAR"]
        return _JAR
    cache = os.path.expanduser("~/.gradle/caches/fabric-loom")
    names = ("minecraft-merged.jar", "minecraft-client.jar")
    found = []
    version = minecraft_version()
    if version:
        for name in names:
            found += glob.glob(os.path.join(cache, version, name))
    if not found:
        for name in names:
            found += glob.glob(os.path.join(cache, "*", name))
    if not found:
        sys.exit("no cached Minecraft jar found: build the mod once, "
                 "or pass a jar path as the first argument")
    _JAR = max(found, key=os.path.getmtime)
    return _JAR


def vanilla(name):
    """Read assets/minecraft/textures/<name> out of the vanilla jar."""
    with zipfile.ZipFile(find_jar()) as jar:
        return decode_png(jar.read("assets/minecraft/textures/" + name))


def decode_png(data):
    """Minimal PNG reader: no interlacing, every colour type and bit depth
    vanilla actually ships. Returns rows of RGBA tuples."""
    pos = 8
    idat = b""
    width = height = depth = ctype = None
    palette = trns = None
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        tag = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if tag == b"IHDR":
            width, height, depth, ctype, _, _, interlace = struct.unpack(">IIBBBBB", body)
            assert interlace == 0, "interlaced PNG not supported"
        elif tag == b"PLTE":
            palette = body
        elif tag == b"tRNS":
            trns = body
        elif tag == b"IDAT":
            idat += body
        elif tag == b"IEND":
            break

    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ctype]
    stride = (width * channels * depth + 7) // 8
    step = max(1, (channels * depth) // 8)
    raw = zlib.decompress(idat)
    out = bytearray(stride * height)
    prev = bytearray(stride)
    p = 0
    for y in range(height):
        filt = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        if filt == 1:
            for i in range(step, stride):
                line[i] = (line[i] + line[i - step]) & 0xFF
        elif filt == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif filt == 3:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif filt == 4:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                b = prev[i]
                c = prev[i - step] if i >= step else 0
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        out[y * stride:(y + 1) * stride] = line
        prev = line

    pixels = []
    if depth < 8:
        per = 8 // depth
        mask = (1 << depth) - 1
        for y in range(height):
            base = y * stride
            row = []
            for x in range(width):
                i = x * channels
                value = (out[base + i // per] >> (8 - depth * (i % per + 1))) & mask
                if ctype == 3:
                    r, g, b = palette[value * 3:value * 3 + 3]
                    a = trns[value] if trns and value < len(trns) else 255
                    row.append((r, g, b, a))
                else:
                    v = value * 255 // mask
                    row.append((v, v, v, 255))
            pixels.append(row)
        return pixels

    for y in range(height):
        base = y * stride
        row = []
        for x in range(width):
            i = base + x * channels
            if ctype == 6:
                row.append(tuple(out[i:i + 4]))
            elif ctype == 2:
                row.append((out[i], out[i + 1], out[i + 2], 255))
            elif ctype == 4:
                row.append((out[i], out[i], out[i], out[i + 1]))
            elif ctype == 0:
                row.append((out[i], out[i], out[i], 255))
            else:
                r, g, b = palette[out[i] * 3:out[i] * 3 + 3]
                a = trns[out[i]] if trns and out[i] < len(trns) else 255
                row.append((r, g, b, a))
        pixels.append(row)
    return pixels


def write_png(path, pixels):
    """pixels: rows of RGBA tuples."""
    height = len(pixels)
    width = len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in pixels)

    def chunk(tag, body):
        c = tag + body
        return struct.pack(">I", len(body)) + c + struct.pack(">I", zlib.crc32(c))

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)
    print("wrote %s (%dx%d)" % (path, width, height))


def scale(pixels, n):
    """Nearest neighbour only: these are pixel textures, never smooth them."""
    return [[px for px in row for _ in range(n)] for row in pixels for _ in range(n)]


def paste(canvas, sprite, left, top):
    """Lay a sprite on the canvas, its transparent pixels left out."""
    for y, row in enumerate(sprite):
        for x, px in enumerate(row):
            if px[3] > 0 and 0 <= top + y < len(canvas) and 0 <= left + x < len(canvas[0]):
                canvas[top + y][left + x] = px


def solid(width, height, colour):
    return [[colour] * width for _ in range(height)]


def outline(canvas, colour):
    """A one pixel rim round everything opaque, so a shape holds its edge when
    the mod menu draws the icon at 32px."""
    h, w = len(canvas), len(canvas[0])
    out = [row[:] for row in canvas]
    for y in range(h):
        for x in range(w):
            if canvas[y][x][3]:
                continue
            if any(0 <= y + dy < h and 0 <= x + dx < w and canvas[y + dy][x + dx][3]
                   for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1))):
                out[y][x] = colour
    return out


def layered(*names):
    """Vanilla draws a villager as its base skin, then its biome's clothes,
    then its profession's, all on the same model. Stack them the same way."""
    layers = [vanilla("entity/villager/" + name) for name in names]
    skin = [row[:] for row in layers[0]]
    for layer in layers[1:]:
        for y, row in enumerate(layer):
            for x, px in enumerate(row):
                if px[3]:
                    skin[y][x] = px
    return skin


# Vanilla's VillagerModel: (part, parent, offset, x rotation, texture offset,
# box origin, box size, mirrored). Overlay layers (hat, jacket) are inflated by
# half a unit in game; flat on, that only nudges them toward the eye, so they
# sit a hair in front of what they cover instead.
VILLAGER = [
    ("head", None, (0, 0, 0), 0, (0, 0), (-4, -10, -4), (8, 10, 8), False),
    ("hat", "head", (0, 0, -0.05), 0, (32, 0), (-4, -10, -4), (8, 10, 8), False),
    ("hat_rim", "hat", (0, 0, 0), -math.pi / 2, (30, 47), (-8, -8, -6), (16, 16, 1), False),
    ("nose", "head", (0, -2, 0), 0, (24, 0), (-1, -1, -6), (2, 4, 2), False),
    ("body", None, (0, 0, 0), 0, (16, 20), (-4, 0, -3), (8, 12, 6), False),
    ("jacket", "body", (0, 0, -0.05), 0, (0, 38), (-4, 0, -3), (8, 20, 6), False),
    ("arms", None, (0, 3, -1), -0.75, (44, 22), (-8, -2, -2), (4, 8, 4), False),
    ("arms", None, (0, 3, -1), -0.75, (44, 22), (4, -2, -2), (4, 8, 4), True),
    ("arms", None, (0, 3, -1), -0.75, (40, 38), (-4, 2, -2), (8, 4, 4), False),
    ("right_leg", None, (-2, 12, 0), 0, (0, 22), (-2, 0, -2), (4, 12, 4), False),
    ("left_leg", None, (2, 12, 0), 0, (0, 22), (-2, 0, -2), (4, 12, 4), True),
]


def faces(cube):
    """The four faces of a box a camera turned about x can see: front, back,
    top and bottom, each as a corner, the two edges its texture runs along, and
    where box UV puts that texture. The sides stay edge on."""
    (u, v), (x0, y0, z0), (w, h, d), mirror = cube
    x1, y1, z1 = x0 + w, y0 + h, z0 + d
    out = [
        ((x0, y0, z0), (w, 0, 0), (0, h, 0), (u + d, v + d), (w, h)),           # north, front
        ((x1, y0, z1), (-w, 0, 0), (0, h, 0), (u + d + w + d, v + d), (w, h)),  # south, back
        ((x0, y0, z1), (w, 0, 0), (0, 0, -d), (u + d, v), (w, d)),              # top
        ((x0, y1, z0), (w, 0, 0), (0, 0, d), (u + d + w, v), (w, d)),           # bottom
    ]
    if mirror:
        out = [((o[0] + a[0], o[1] + a[1], o[2] + a[2]), (-a[0], -a[1], -a[2]), b, t, s)
               for o, a, b, t, s in out]
    return out


def front_view(skin):
    """The villager seen straight from the front, one pixel to a model unit:
    a ray from each pixel's centre toward the villager, keeping the nearest
    opaque texel it meets. Returns the sprite and where the model's origin
    (the neck) lands in it."""
    poses = {}
    for part, parent, offset, rot, *_ in VILLAGER:
        poses[part] = (parent, offset, rot)

    def place(part, p):
        while part:
            parent, (ox, oy, oz), rot = poses[part]
            x, y, z = p
            c, s = math.cos(rot), math.sin(rot)
            p = (x + ox, y * c - z * s + oy, y * s + z * c + oz)
            part = parent
        return p

    quads = []
    for part, _, _, _, uv, origin, size, mirror in VILLAGER:
        for o, a, b, tex, (tw, th) in faces((uv, origin, size, mirror)):
            p0 = place(part, o)
            pa = place(part, (o[0] + a[0], o[1] + a[1], o[2] + a[2]))
            pb = place(part, (o[0] + b[0], o[1] + b[1], o[2] + b[2]))
            ea = tuple(pa[i] - p0[i] for i in range(3))
            eb = tuple(pb[i] - p0[i] for i in range(3))
            if abs(ea[0] * eb[1] - ea[1] * eb[0]) > 1e-6:
                quads.append((p0, ea, eb, tex, tw, th))

    left, top, right, bottom = -9, -11, 9, 25
    sprite = [[CLEAR] * (right - left) for _ in range(bottom - top)]
    for py in range(top, bottom):
        for px in range(left, right):
            X, Y = px + 0.5, py + 0.5
            best = None
            for p0, ea, eb, (tu, tv), tw, th in quads:
                det = ea[0] * eb[1] - ea[1] * eb[0]
                dx, dy = X - p0[0], Y - p0[1]
                s = (dx * eb[1] - dy * eb[0]) / det
                t = (ea[0] * dy - ea[1] * dx) / det
                if not (0 <= s < 1 and 0 <= t < 1):
                    continue
                z = p0[2] + s * ea[2] + t * eb[2]
                texel = skin[tv + int(t * th)][tu + int(s * tw)]
                if texel[3] and (best is None or z < best[0]):
                    best = (z, texel)
            if best:
                sprite[py - top][px - left] = best[1][:3] + (255,)
    return sprite, (-left, -top)


SKY = (0x78, 0xA7, 0xFF, 0xFF)
RIM = (0x14, 0x0E, 0x06, 0xFF)
GOLD = (0xFF, 0xD8, 0x2E, 0xFF)
GOLD_DARK = (0xC8, 0x8A, 0x10, 0xFF)


def marker(n):
    """The quest marker: a bold "!", n pixels to a dot, lit on its left and
    shaded on its right like a block face, and rimmed so it holds against sky."""
    glyph = ["ab", "ab", "ab", "ab", "ab", "ab", "..", "ab", "ab"]
    shades = {"a": GOLD, "b": GOLD_DARK, ".": CLEAR}
    sprite = [[shades[c] for c in row] for row in glyph]
    return outline(scale(sprite, n), RIM)


def villager_figure(n, skin_layers, item=None, item_n=2, item_at=(0, 0)):
    """The villager at n pixels to a unit, rimmed, with an item held over its
    crossed arms the way vanilla shows what a villager is offering."""
    sprite, (ox, oy) = front_view(layered(*skin_layers))
    figure = scale(sprite, n)
    if item:
        held = scale(vanilla("item/" + item), item_n)
        paste(figure, outline(held, RIM), (ox + item_at[0]) * n - len(held[0]) // 2,
              (oy + item_at[1]) * n - len(held) // 2)
    return outline(figure, RIM), (ox * n, oy * n)


def grass(canvas, top):
    side = scale(vanilla("block/grass_block_side.png"), 2)
    ground = [[CLEAR] * 128 for _ in range(128)]
    for x in range(0, 128, 32):
        paste(ground, side, x, top)
    paste(canvas, outline(ground, RIM), 0, 0)


def build_icon():
    canvas = solid(128, 128, SKY)
    grass(canvas, 116)
    # Three pixels to a unit is as big as a whole villager goes: its feet in
    # the grass, its head a fifth of the way down. It holds out a paper, the
    # way a quest's message is handed over, where vanilla shows what a villager
    # is offering.
    figure, (ox, oy) = villager_figure(3, ("villager.png", "type/plains.png"),
                                       "paper.png", 2, (0, 6))
    paste(canvas, figure, 48 - ox, 125 - len(figure))
    # The marker up beside its head, as tall as the head and chest together.
    paste(canvas, marker(6), 86, 4)
    return canvas


if __name__ == "__main__":
    icon = build_icon()
    assert len(icon) == 128 and len(icon[0]) == 128, "mod menu icons are 128x128"
    write_png(OUT, icon)
