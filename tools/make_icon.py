"""Create-addon-style pixel icon: brass cogwheel + jet breaking the sound barrier. 64x64 -> 512x512."""
import math, sys
from PIL import Image

N = 64
OUT = sys.argv[1] if len(sys.argv) > 1 else "icon.png"
img = Image.new('RGBA', (N, N), (0, 0, 0, 0))
px = img.load()

def hexc(h, a=255):
    h = h.lstrip('#'); return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)

def blend(dst, src):
    sa = src[3] / 255.0
    if sa <= 0: return dst
    da = dst[3] / 255.0
    oa = sa + da * (1 - sa)
    if oa == 0: return (0, 0, 0, 0)
    return tuple(int((src[i] * sa + dst[i] * da * (1 - sa)) / oa) for i in range(3)) + (int(oa * 255),)

def put(x, y, c):
    if 0 <= x < N and 0 <= y < N:
        px[x, y] = blend(px[x, y], c)

# ---------- background: rounded square, banded sky ----------
sky = ['#13233f', '#182c4d', '#1d365b', '#23416a', '#2a4d79', '#325a87', '#3b6795', '#4574a2']
R = 9
def in_round(x, y, r=R, m=1):
    lo, hi = m, N - 1 - m
    cx = min(max(x, lo + r), hi - r); cy = min(max(y, lo + r), hi - r)
    return (x - cx) ** 2 + (y - cy) ** 2 <= r * r and lo <= x <= hi and lo <= y <= hi
for y in range(N):
    for x in range(N):
        if in_round(x, y):
            band = min(len(sky) - 1, (N - 1 - y + x // 6) * len(sky) // (N + 10))
            px[x, y] = hexc(sky[band])
# frame
for y in range(N):
    for x in range(N):
        if in_round(x, y) and not in_round(x, y, R - 1, 2):
            px[x, y] = hexc('#0b1526')
# a few pixel stars / clouds
for (x, y) in [(10, 12), (50, 9), (54, 22), (8, 30), (18, 6), (44, 14)]:
    put(x, y, hexc('#9fc3e6', 200))

# ---------- shock ring + vapour cone around the jet ----------
ang = math.radians(-35)                      # flight direction: up-right
fx, fy = math.cos(ang), math.sin(ang)
nose = (48.0, 21.0)
S = 1.95
# vapour cone: white wedge opening backwards from just behind the nose
for y in range(N):
    for x in range(N):
        if not in_round(x, y, R - 1, 2): continue
        vx, vy = x + 0.5 - nose[0], y + 0.5 - nose[1]
        along = -(vx * fx + vy * fy)          # distance behind the nose
        side = abs(-vx * fy + vy * fx)
        if 6 < along < 52:
            w = 3.5 + along * 0.5
            if side < w:
                edge = side / w
                a = int(190 * (1 - along / 52) * (0.25 + 0.75 * edge ** 3))
                if a > 12: put(x, y, (235, 245, 255, a))
# shock ring: ellipse across the flight path
rc = (nose[0] - fx * 18, nose[1] - fy * 18)
for y in range(N):
    for x in range(N):
        if not in_round(x, y, R - 1, 2): continue
        vx, vy = x + 0.5 - rc[0], y + 0.5 - rc[1]
        u = vx * fx + vy * fy                 # along flight
        v = -vx * fy + vy * fx                # across
        d = math.hypot(u / 4.0, v / 17.0)
        if 0.86 < d < 1.12:
            a = 255 if 0.93 < d < 1.05 else 140
            put(x, y, (255, 255, 255, a))

# ---------- jet (side view, pointing +x, then rotated) ----------
# polygons in local units (x forward, y down); scaled
hull = [(9, 0), (6, -1.2), (2, -1.6), (-6, -1.6), (-9, -1.2), (-10, 0), (-9, 1.3), (6, 1.3)]
wing = [(1, 0.2), (-5, 0.2), (-8.5, 4.2), (-6.2, 4.4)]
tail = [(-6.5, -1.4), (-9.5, -1.4), (-10.4, -5.2), (-8.6, -5.2)]
canopy = [(5.6, -1.1), (3.0, -2.7), (0.4, -2.6), (-0.6, -1.5)]
def rot(p):
    x, y = p
    x, y = x * S, y * S
    return (nose[0] - 9 * S * fx + x * fx - y * fy, nose[1] - 9 * S * fy + x * fy + y * fx)
def inside(poly, x, y):
    c = False; n = len(poly)
    for i in range(n):
        x1, y1 = poly[i]; x2, y2 = poly[(i + 1) % n]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1: c = not c
    return c
parts = [('wing', [rot(p) for p in wing]), ('tail', [rot(p) for p in tail]),
         ('hull', [rot(p) for p in hull]), ('canopy', [rot(p) for p in canopy])]
jet = {}
for y in range(N):
    for x in range(N):
        hits = 0; last = None
        for name, poly in parts:
            cnt = sum(inside(poly, x + sx, y + sy) for sx in (0.25, 0.75) for sy in (0.25, 0.75))
            if cnt >= 2: last = name
        if last: jet[(x, y)] = last
cols = {'hull': hexc('#c9ced3'), 'wing': hexc('#9aa1a8'), 'tail': hexc('#8b9299'), 'canopy': hexc('#58c7f3')}
for (x, y), part in jet.items():
    c = cols[part]
    # top edge highlight
    if part == 'hull' and (x, y - 1) not in jet: c = hexc('#eef1f4')
    px[x, y] = c
for (x, y) in list(jet):
    for nx, ny in [(x+1,y),(x-1,y),(x,y+1),(x,y-1)]:
        if (nx, ny) not in jet:
            px[nx, ny] = hexc('#1c232b')
# afterburner flame at the tail
tx, ty = rot((-10.6, 0))
for i, col in enumerate(['#fff3b0', '#fff3b0', '#ffc94a', '#ffc94a', '#ff8a1f', '#e2521a']):
    put(int(tx - fx * (i + 0.5)), int(ty - fy * (i + 0.5)), hexc(col))
    put(int(tx - fx * (i + 0.5) + 0.6), int(ty - fy * (i + 0.5) + 0.6), hexc(col, 180))

img.resize((512, 512), Image.NEAREST).save(OUT)
img.save(OUT.replace('.png', '_64.png'))
print('saved', OUT)
