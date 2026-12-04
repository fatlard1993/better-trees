#!/usr/bin/env python3
"""Generate Better Trees' mod menu icon: an oak on a small grass island,
seen three-quarter from above the way a Minecraft inventory block is drawn,
against a clean sky. Its crown is a vanilla oak blob with this mod's leaf
stairs on every edge: upside-down stairs round its underside, stairs and
outer-corner stairs step its shoulders and its top in, so the canopy tapers to
a dome instead of stopping dead in a green box.

The stair placement follows the mod's own rule (LeafStairsProcessor): an
edge leaf faces inward, turns into an outer corner where two sides are open,
and hangs upside down where it is roofed above and open below; a top-layer
arm with three open sides becomes a stair facing the leaf it rests against.
Each block is split into half-block cells and a stair is the cells its model
(leaf_stairs_geo) fills, so the steps are the real stair shape.

The scene is rendered isometrically with a depth buffer. Every face is a
vanilla texture laid at 1:1 (one texture pixel to one icon pixel) in world
coordinates, sheared to the view, never resampled or smoothed; faces are lit
top, left and right like the game's own block icons, and a dark rim keeps the
silhouette against the sky when the mod menu draws it at 32px.

Pure stdlib PNG reader and writer (zlib + struct) so it runs without Pillow,
the same script generated art approach as the rest of the suite.
Deterministic: re-running produces identical bytes. Source pixels are read
straight out of the vanilla Minecraft jar.

Usage: python3 generate_icon.py [path/to/minecraft.jar]
"""

import glob
import os
import struct
import sys
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "src/main/resources/assets/better-trees-justfatlard/icon.png")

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



def shade(px, factor):
    return (min(255, int(px[0] * factor)), min(255, int(px[1] * factor)),
            min(255, int(px[2] * factor)), px[3])


SIZE = 128
SKY = (0x8E, 0xB4, 0xEC, 0xFF)
RIM = (0x16, 0x17, 0x1C, 0xFF)
FOLIAGE = (0x59, 0xC8, 0x22)      # the inventory foliage tint, a touch lifted so it holds against the sky
GRASS = (0x91, 0xBD, 0x59)        # plains grass
TOP, LEFT, RIGHT, EDGE = 1.0, 0.7, 0.48, 1.3
SPECKLE, HOLE = 45, 70             # per cent: leaf texture contrast kept, see-through pixels' shade
B = 12                            # one block, in icon pixels; a stair steps by half of it
H = B // 2

# An oak with a full, round crown: discs of leaves stacked into a dome, in
# blocks around the trunk; the stairs then round every edge of it. A disc keeps the leaves whose centre lies inside
# its radius, the test the game's own foliage placers use (2.2 is a 3x3, 3.2
# a 5x5 with its corners off).
TRUNK = 4
CROWN = [(-1, 2.2), (0, 3.2), (1, 3.2), (2, 2.2)]   # (y from the top log, radius)
ISLAND = [(-1, 2)]                                  # (y, radius): a 5x5 of grass blocks under it
DROP = 3                                            # px the scene sits below centre, for headroom


def crown_blocks():
    leaves = set()
    for dy, r in CROWN:
        y = TRUNK - 1 + dy
        n = int(r)
        for x in range(-n, n + 1):
            for z in range(-n, n + 1):
                if (abs(x) + 0.5) ** 2 + (abs(z) + 0.5) ** 2 > r * r:
                    continue
                if x == 0 and z == 0 and y < TRUNK:
                    continue
                leaves.add((x, y, z))
    return leaves


NORTH, EAST, SOUTH, WEST = (0, -1), (1, 0), (0, 1), (-1, 0)
HORIZONTALS = (NORTH, EAST, SOUTH, WEST)


def stair_cells(leaves, logs):
    """The half-block cells each leaf fills once its edge is a stair, after
    the mod's LeafStairsProcessor: a straight stair faces inward from its one
    open side, an outer corner where two adjacent sides are open, upside down
    (half=top) where it is roofed and open underneath; an arm of the top layer
    open on three sides faces the leaf it rests on. One liberty for a clean
    silhouette: an edge leaf with leaves both above and below it stays whole
    rather than showing the notch its stair would leave under the roof."""
    solid = leaves | logs
    open_ = lambda x, y, z: (x, y, z) not in solid
    cells = set()
    for (x, y, z) in leaves:
        opens = [d for d in HORIZONTALS if open_(x + d[0], y, z + d[1])]
        above, below = open_(x, y + 1, z), open_(x, y - 1, z)
        stair = None
        if not above or not below:
            half = "top" if (not above and below) else "bottom"
            if len(opens) > 2:
                if above and not below:
                    inward = [d for d in HORIZONTALS if d not in opens] or [NORTH]
                    stair = (inward[0], [], half)
            elif opens and not (len(opens) == 2 and opens[0] == (-opens[1][0], -opens[1][1])):
                stair = ((-opens[0][0], -opens[0][1]), opens[1:], half)
        for i in (0, 1):
            for j in (0, 1):
                for k in (0, 1):
                    if stair:
                        facing, others, half = stair
                        slab = 0 if half == "bottom" else 1
                        if j != slab and not (side(i, k, facing) and
                                              all(side(i, k, (-o[0], -o[1])) for o in others)):
                            continue
                    cells.add((2 * x + i, 2 * y + j, 2 * z + k))
    return cells


def side(i, k, d):
    """Is half-cell (i, k) of a block on its d side?"""
    return (d[0] > 0 and i == 1) or (d[0] < 0 and i == 0) or \
           (d[1] > 0 and k == 1) or (d[1] < 0 and k == 0)


class Canvas:
    """A 128px square drawn in the isometric view of a Minecraft inventory
    block: x runs down to the right, z down to the left, y up, one unit to a
    screen pixel. Faces sample their texture at world coordinates, 1:1, so a
    surface made of many cells reads as one; a depth buffer sorts what hides
    what."""

    def __init__(self, ox, oy):
        self.ox, self.oy = ox, oy
        self.px = [[SKY] * SIZE for _ in range(SIZE)]
        self.depth = [[None] * SIZE for _ in range(SIZE)]

    def put(self, sx, sy, d, colour):
        if 0 <= sx < SIZE and 0 <= sy < SIZE and colour[3]:
            if self.depth[sy][sx] is None or d >= self.depth[sy][sx]:
                self.depth[sy][sx] = d
                self.px[sy][sx] = colour

    def box(self, x0, y0, z0, w, h, d, tex, faces=("top", "left", "right"), edges=()):
        """A box from (x0, y0, z0), w along x, h up, d along z; tex maps a
        face name to its texture. left faces +z, right faces +x. edges names
        the top face's outer edges ("x" for +x, "z" for +z) that catch the
        light, a one pixel highlight so each step of a crown reads."""
        x1, y1, z1 = x0 + w, y0 + h, z0 + d
        xs = [x - z for x in (x0, x1) for z in (z0, z1)]
        ys = [(x + z) / 2 - y for x in (x0, x1) for z in (z0, z1) for y in (y0, y1)]
        for sy in range(int(min(ys)) + self.oy - 1, int(max(ys)) + self.oy + 2):
            for sx in range(min(xs) + self.ox - 1, max(xs) + self.ox + 1):
                X = sx - self.ox + 0.5
                Y = sy - self.oy + 0.5
                s = 2 * (Y + y1)
                x, z = (s + X) / 2, (s - X) / 2
                if "top" in faces and x0 <= x < x1 and z0 <= z < z1:
                    lit = ("x" in edges and x >= x1 - 1) or ("z" in edges and z >= z1 - 1)
                    self.face(sx, sy, x + y1 + z, tex["top"], int(x), int(z), EDGE if lit else TOP)
                    continue
                z = x1 - X
                y = (x1 + z) / 2 - Y
                if "right" in faces and z0 <= z < z1 and y0 <= y < y1:
                    self.face(sx, sy, x1 + y + z, tex["right"], -int(z) - 1, -int(y) - 1, RIGHT)
                    continue
                x = X + z1
                y = (x + z1) / 2 - Y
                if "left" in faces and x0 <= x < x1 and y0 <= y < y1:
                    self.face(sx, sy, x + y + z1, tex["left"], int(x), -int(y) - 1, LEFT)

    def face(self, sx, sy, d, tex, u, v, light):
        self.put(sx, sy, d, shade(tex[v % len(tex)][u % len(tex[0])], light))

    def rimmed(self):
        out = [row[:] for row in self.px]
        for y in range(SIZE):
            for x in range(SIZE):
                if self.depth[y][x] is not None:
                    continue
                if any(0 <= y + dy < SIZE and 0 <= x + dx < SIZE
                       and self.depth[y + dy][x + dx] is not None
                       for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1))):
                    out[y][x] = RIM
        return out


def tinted(pixels, rgb, hole=None):
    """Multiply by a colour the way the game tints its greyscale foliage; a
    leaf texture's see-through pixels become the shadow inside the crown."""
    return [[(px[0] * rgb[0] // 255, px[1] * rgb[1] // 255, px[2] * rgb[2] // 255, 255)
             if px[3] else (hole or px) for px in row] for row in pixels]


def leaves():
    """oak_leaves, tinted, with its see-through pixels filled a shade darker
    and its speckle softened toward its own mean: at full strength the
    texture's noise drowns the light and shade that show each stair step."""
    leaf = vanilla("block/oak_leaves.png")
    solid = [p[0] for row in leaf for p in row if p[3]]
    mean = sum(solid) // len(solid)
    soft = lambda g: mean + (g - mean) * SPECKLE // 100
    grey = [[(soft(p[0]),) * 3 + (255,) if p[3] else (mean * HOLE // 100,) * 3 + (255,)
             for p in row] for row in leaf]
    return tinted(grey, FOLIAGE)


def textures():
    t = {}
    t["leaves"] = dict.fromkeys(("top", "left", "right"), leaves())
    log, ring = vanilla("block/oak_log.png"), vanilla("block/oak_log_top.png")
    t["log"] = {"top": ring, "left": log, "right": log}
    side_ = vanilla("block/grass_block_side.png")   # its green fringe comes coloured
    t["grass"] = {"top": tinted(vanilla("block/grass_block_top.png"), GRASS), "left": side_, "right": side_}
    return t


def scene():
    """Every box in the picture, in world units, with its texture name."""
    boxes = []
    for y, r in ISLAND:
        boxes.append(((-r * B, y * B, -r * B, (2 * r + 1) * B, B, (2 * r + 1) * B),
                      "grass", ("top", "left", "right"), ()))
    logs = {(0, y, 0) for y in range(TRUNK)}
    boxes.append(((0, 0, 0, B, TRUNK * B, B), "log", ("top", "left", "right"), ()))
    cells = stair_cells(crown_blocks(), logs)
    for (cx, cy, cz) in sorted(cells):
        faces = tuple(f for f, n in (("top", (cx, cy + 1, cz)), ("right", (cx + 1, cy, cz)),
                                     ("left", (cx, cy, cz + 1))) if n not in cells)
        edges = tuple(e for e, n in (("x", (cx + 1, cy, cz)), ("z", (cx, cy, cz + 1)))
                      if "top" in faces and n not in cells)
        boxes.append(((cx * H, cy * H, cz * H, H, H, H), "leaves", faces, edges))
    return boxes


def build_icon():
    t = textures()
    boxes = scene()
    xs, ys = [], []
    for (x0, y0, z0, w, h, d), _, _, _ in boxes:
        for x in (x0, x0 + w):
            for z in (z0, z0 + d):
                xs.append(x - z)
                for y in (y0, y0 + h):
                    ys.append((x + z) / 2 - y)
    ox = SIZE // 2 - (min(xs) + max(xs)) // 2
    oy = int(SIZE / 2 - (min(ys) + max(ys)) / 2) + DROP
    c = Canvas(ox, oy)
    for (box, name, faces, edges) in boxes:
        c.box(*box, t[name], faces, edges)
    return c.rimmed()


if __name__ == "__main__":
    write_png(OUT, build_icon())
