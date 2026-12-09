#!/usr/bin/env python3
"""framing_check.py IMAGE [L T R B]: the whole test picture must be visible in the cut icon.
The test picture has a magenta ring at its edge. A cut that crops the picture (the zoomed-in Squircle)
shows no ring at all; a correct cut shows the ring at the top, bottom, left and right of the icon."""
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert("RGB")
if len(sys.argv) >= 3 and sys.argv[2] == "auto":
    # Find the pinned icon on a full home-screen shot by its magenta ring (nothing else on a launcher is magenta).
    full = im.load(); W, H = im.size
    pts = [(x, y) for y in range(H) for x in range(W) if sum(abs(a - b) for a, b in zip(full[x, y], (255, 0, 255))) < 70]
    if len(pts) < 30:
        print("no magenta ring found on the home screen: the icon is cropped or not on this page"); sys.exit(6)
    x0 = min(x for x, y in pts); x1 = max(x for x, y in pts); y0 = min(y for x, y in pts); y1 = max(y for x, y in pts)
    bw, bh = x1 - x0 + 1, y1 - y0 + 1
    if min(bw, bh) < 20 or not (0.8 <= bw / bh <= 1.25):
        print(f"magenta pixels do not form one square icon ({bw}x{bh}px): not the pinned icon, or it is cropped"); sys.exit(7)
    print(f"icon found at ({x0},{y0})-({x1},{y1}), {x1-x0+1}x{y1-y0+1}px")
    im = im.crop((max(0, x0 - 2), max(0, y0 - 2), min(W, x1 + 3), min(H, y1 + 3)))
elif len(sys.argv) >= 7 and sys.argv[2] == "frac":
    W, H = im.size
    f = list(map(float, sys.argv[3:7]))
    im = im.crop((int(f[0] * W), int(f[1] * H), int(f[2] * W), int(f[3] * H)))
elif len(sys.argv) >= 6:
    im = im.crop(tuple(map(int, sys.argv[2:6])))
w, h = im.size
px = im.load()
def near(p, c, t=70): return sum(abs(a - b) for a, b in zip(p, c)) < t
mag, art = [], []
for y in range(h):
    for x in range(w):
        p = px[x, y]
        if near(p, (255, 0, 255)): mag.append((x, y)); art.append((x, y))
        elif near(p, (220, 40, 40)) or near(p, (40, 160, 60)) or near(p, (50, 70, 220)) or near(p, (240, 200, 30)): art.append((x, y))
if not art:
    print("no test picture found in", sys.argv[1]); sys.exit(3)
ax0 = min(x for x, y in art); ax1 = max(x for x, y in art); ay0 = min(y for x, y in art); ay1 = max(y for x, y in art)
aw = ax1 - ax0 + 1; ah = ay1 - ay0 + 1
print(f"{sys.argv[1]}: art box {aw}x{ah} at ({ax0},{ay0}), magenta pixels {len(mag)}")
if len(mag) < 0.01 * aw * ah:
    print("FRAMING FAIL: the magenta ring is missing, the picture is cropped"); sys.exit(4)
def has(cond): return any(cond(x, y) for x, y in mag)
mx = ax0 + aw // 2; my = ay0 + ah // 2; r = max(3, aw // 12)
ok = (has(lambda x, y: abs(x - mx) < r and y < ay0 + r + aw // 10)
      and has(lambda x, y: abs(x - mx) < r and y > ay1 - r - aw // 10)
      and has(lambda x, y: abs(y - my) < r and x < ax0 + r + aw // 10)
      and has(lambda x, y: abs(y - my) < r and x > ax1 - r - aw // 10))
print("ring on all four sides:", ok)
sys.exit(0 if ok else 5)
