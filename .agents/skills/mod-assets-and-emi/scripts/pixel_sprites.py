"""16x16 item sprites from a captioned reference sheet.

  slice  SHEET --cols 8 --rows 5 --names a,b,c... --out DIR
         Cuts a captioned grid into named reference crops (ref/<name>.png, 8x
         nearest preview) and prints a 6-colour palette guess for each cell.
  downscale SHEET --cols 8 --rows 5 --names names.txt --out DIR --review DIR/sheet.png
         Shrinks the sheet's own pixel-art icons to 16x16 (native pixels, rows/cols
         dropped, hard alpha). The normal path for "make these 16x16".
  render DEFS.py --out DIR [--sheet review.png]
         Renders hand-drawn char grids from DEFS.py (dict SPRITES) to 16x16
         PNGs with an automatic selective outline, then builds the review sheet.
  sheet  DIR --out review.png [--names a,b,...]
         Contact sheet of existing 16x16 PNGs at 8x, names under each tile.

DEFS.py format:
  PALETTE = {"B": (234,168,88), ...}            # shared chars ('.' = clear)
  SPRITES = {"top_bun": {"rows": [...16-char strings...], "pal": {...}}, ...}
  Fewer than 16 rows are centred vertically. Keep 1 px free on every side
  for the outline. "outline": False disables it; "rows" may be a function.
"""
import argparse
import importlib.util
import os
import sys

from PIL import Image, ImageDraw, ImageFont

OUTLINE_BASE = (34, 20, 16)


def _font(size):
    for name in ("segoeui.ttf", "arial.ttf", "DejaVuSans.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            pass
    return ImageFont.load_default()


def _names(arg):
    if not arg:
        return None
    if os.path.isfile(arg):
        with open(arg, encoding="utf-8") as f:
            return [n.strip() for n in f.read().replace(",", "\n").split() if n.strip()]
    return [n.strip() for n in arg.split(",") if n.strip()]


# ---------------------------------------------------------------- slice
def cmd_slice(a):
    im = Image.open(a.sheet).convert("RGB")
    names = _names(a.names) or [f"cell_{i:02d}" for i in range(a.cols * a.rows)]
    cw, ch = im.width / a.cols, im.height / a.rows
    ref = os.path.join(a.out, "ref")
    os.makedirs(ref, exist_ok=True)
    for i, name in enumerate(names[: a.cols * a.rows]):
        cx, cy = i % a.cols, i // a.cols
        box = (int(cx * cw + a.pad), int(cy * ch + a.pad),
               int((cx + 1) * cw - a.pad), int(cy * ch + ch * (1 - a.caption) ))
        cell = im.crop(box)
        cell.save(os.path.join(ref, f"{name}.png"))
        bg = cell.getpixel((1, 1))  # cell corner = sheet background
        data = cell.get_flattened_data() if hasattr(cell, "get_flattened_data") else cell.getdata()
        fg = [p for p in data if sum(abs(p[k] - bg[k]) for k in range(3)) > 40]
        cols = []
        if fg:
            tmp = Image.new("RGB", (len(fg), 1))
            tmp.putdata(fg)
            q = tmp.quantize(colors=6, method=Image.Quantize.MEDIANCUT)
            pal = q.getpalette()
            cols = [tuple(pal[c * 3: c * 3 + 3]) for _, c in sorted(q.getcolors(), reverse=True)]
        print(f"{name:24s} " + " ".join("#%02x%02x%02x" % c for c in cols))
    print(f"{len(names)} crops -> {ref}")


# ---------------------------------------------------------------- downscale
def _cells(a):
    im = Image.open(a.sheet).convert("RGB")
    names = _names(a.names) or [f"cell_{i:02d}" for i in range(a.cols * a.rows)]
    cw, ch = im.width / a.cols, im.height / a.rows
    for i, name in enumerate(names[: a.cols * a.rows]):
        cx, cy = i % a.cols, i // a.cols
        box = (int(cx * cw + a.pad), int(cy * ch + a.pad),
               int((cx + 1) * cw - a.pad), int(cy * ch + ch * (1 - a.caption)))
        yield name, im.crop(box)


def _mask(cell, thr):
    """Foreground mask: pixels that differ from the cell background (sampled near the corners)."""
    """Background = neutral dark grey (sheet tiles and gaps). Keep only big foreground blobs."""
    w, h = cell.size
    px = cell.load()

    def is_bg(p):
        lum = (p[0] + p[1] + p[2]) / 3
        return max(p) - min(p) <= 10 + thr // 6 and lum < 80

    m = [[not is_bg(px[x, y]) for x in range(w)] for y in range(h)]
    # connected components (4-neighbour); drop specks smaller than 0.5 % of the largest blob
    seen = [[False] * w for _ in range(h)]
    comps = []
    for y in range(h):
        for x in range(w):
            if m[y][x] and not seen[y][x]:
                stack, comp = [(x, y)], []
                seen[y][x] = True
                while stack:
                    cx, cy = stack.pop()
                    comp.append((cx, cy))
                    for nx, ny in ((cx + 1, cy), (cx - 1, cy), (cx, cy + 1), (cx, cy - 1)):
                        if 0 <= nx < w and 0 <= ny < h and m[ny][nx] and not seen[ny][nx]:
                            seen[ny][nx] = True
                            stack.append((nx, ny))
                comps.append(comp)
    big = max((len(c) for c in comps), default=0)
    keep = [[False] * w for _ in range(h)]
    for comp in comps:
        if len(comp) >= max(12, big * 0.005):
            for x, y in comp:
                keep[y][x] = True
    return keep, None


def downscale_cell(cell, size=16, colors=16, thr=30, cover=0.5, outline=True, merge=34, vcarve=False, px_size=4.8):
    """Shrink one pixel-art icon to size x size: hard alpha, block-majority colours, no blur."""
    w, h = cell.size
    m, _ = _mask(cell, thr)
    ys = [y for y in range(h) if any(m[y])]
    xs = [x for x in range(w) if any(m[y][x] for y in range(h))]
    x0, x1, y0, y1 = min(xs), max(xs) + 1, min(ys), max(ys) + 1
    inner = size - 2 if outline else size
    side = max(x1 - x0, y1 - y0)
    # centre the object inside a square crop, sitting a little low like Minecraft items
    sx0 = x0 - (side - (x1 - x0)) / 2
    sy0 = y0 - (side - (y1 - y0)) / 2
    fg = [cell.getpixel((x, y)) for y in range(y0, y1) for x in range(x0, x1) if m[y][x]]
    tmp = Image.new("RGB", (len(fg), 1))
    tmp.putdata(fg)
    pq = tmp.quantize(colors=colors, method=Image.Quantize.MEDIANCUT)
    pal = pq.getpalette()[: colors * 3]
    q = cell.quantize(palette=pq, dither=Image.Dither.NONE).load()
    step = side / inner
    off = 1 if outline else 0
    # vcarve: sample rows at the source pixel pitch, then delete the most redundant rows
    # (keeps thin horizontal layers such as burger fillings that plain block sampling smears)
    ystep = px_size if vcarve else step
    nrows = int(round(side / ystep))
    sample = [[None] * inner for _ in range(nrows)]
    for ty in range(nrows):
        for tx in range(inner):
            ax, ay = sx0 + tx * step, sy0 + ty * ystep
            counts, n, tot = {}, 0, 0
            for yy in range(int(ay), int(ay + ystep + 0.999)):
                for xx in range(int(ax), int(ax + step + 0.999)):
                    tot += 1
                    if 0 <= xx < w and 0 <= yy < h and m[yy][xx]:
                        n += 1
                        c = q[xx, yy]
                        counts[c] = counts.get(c, 0) + 1
            if tot and n / tot >= cover:
                c = max(counts, key=counts.get)
                sample[ty][tx] = tuple(pal[c * 3: c * 3 + 3])
    if vcarve:
        while sample and all(c is None for c in sample[0]):
            sample.pop(0)
        while sample and all(c is None for c in sample[-1]):
            sample.pop()
        th = min(inner, max(1, int(round((y1 - y0) / step))))
        sample = _carve(sample, inner, th)
        pad = (inner - len(sample) + 1) // 2
        sample = [[None] * inner] * pad + sample + [[None] * inner] * (inner - len(sample) - pad)
    grid = [[None] * size for _ in range(size)]
    for ty in range(inner):
        for tx in range(inner):
            grid[ty + off][tx + off] = sample[ty][tx]
    _merge_close(grid, size, merge)
    _despeckle(grid, size)
    if outline:
        grid = _add_outline(grid, size)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for y in range(size):
        for x in range(size):
            if grid[y][x] is not None:
                img.putpixel((x, y), grid[y][x] + (255,))
    return img


def _mask_flood(cell, near=24, hole=10, min_hole=40):
    """Foreground mask for clean screenshots of finished art: background = the tile colours found on the
    cell border, flood-filled from the border. Very dark object pixels (nori, soy sauce) therefore stay,
    unless they sit in a real hole that matches the tile colour almost exactly (ring centres)."""
    import numpy as np
    arr = np.asarray(cell.convert("RGB")).astype(int)
    h, w, _ = arr.shape
    ring = np.concatenate([arr[0], arr[-1], arr[:, 0], arr[:, -1], arr[1], arr[-2], arr[:, 1], arr[:, -2]])
    keys, counts = np.unique(ring // 4, axis=0, return_counts=True)
    bgs = (keys[np.argsort(-counts)[:3]] * 4 + 2)
    dist = np.min(np.abs(arr[:, :, None, :] - bgs[None, None, :, :]).sum(3), axis=2)
    cand = dist < near
    bg = np.zeros((h, w), bool)
    stack = [(x, y) for x in range(w) for y in (0, h - 1)] + [(x, y) for y in range(h) for x in (0, w - 1)]
    while stack:
        x, y = stack.pop()
        if 0 <= x < w and 0 <= y < h and cand[y, x] and not bg[y, x]:
            bg[y, x] = True
            stack += [(x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)]
    # real holes: enclosed patches that are the tile colour itself
    holes = (dist < hole) & ~bg
    seen = np.zeros((h, w), bool)
    for y0, x0 in zip(*np.nonzero(holes)):
        if seen[y0, x0]:
            continue
        comp, stack = [], [(x0, y0)]
        seen[y0, x0] = True
        while stack:
            x, y = stack.pop()
            comp.append((x, y))
            for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if 0 <= nx < w and 0 <= ny < h and holes[ny, nx] and not seen[ny, nx]:
                    seen[ny, nx] = True
                    stack.append((nx, ny))
        if len(comp) >= min_hole:
            for x, y in comp:
                bg[y, x] = True
    return (~bg).tolist(), None


def _native(cell, px_size, thr, flood=False):
    """Read an upscaled pixel-art icon back at its native resolution (one sample per source pixel)."""
    import numpy as np
    arr = np.asarray(cell).astype(float)
    h, w, _ = arr.shape

    def phase(g):
        best = (0, 0.0)
        for ph in np.arange(0, px_size, 0.2):
            pos = np.arange(ph, len(g) - 1, px_size).astype(int)
            score = g[pos].mean()
            best = max(best, (score, ph))
        return best[1]

    phx = phase(np.abs(np.diff(arr, axis=1)).sum(2).sum(0))
    phy = phase(np.abs(np.diff(arr, axis=0)).sum(2).sum(1))
    mask, _ = _mask_flood(cell) if flood else _mask(cell, thr)
    rows = []
    y = phy + 1
    while y + px_size <= h:
        row = []
        x = phx + 1
        while x + px_size <= w:
            cx, cy = int(x + px_size / 2), int(y + px_size / 2)
            block = arr[cy - 1: cy + 1, cx - 1: cx + 1].reshape(-1, 3)
            fg = mask[cy][cx]
            row.append(tuple(int(v) for v in np.median(block, axis=0)) if fg else None)
            x += px_size
        rows.append(row)
        y += px_size
    # crop to the object
    ys = [i for i, r in enumerate(rows) if any(c is not None for c in r)]
    xs = [j for j in range(len(rows[0])) if any(r[j] is not None for r in rows)]
    return [r[xs[0]: xs[-1] + 1] for r in rows[ys[0]: ys[-1] + 1]]


def _carve(grid, tw, th):
    """Shrink by deleting whole rows/columns that are most like their neighbour: keeps thin layers crisp."""
    def dist(a, b):
        if a is None or b is None:
            return 0 if a is b else 400
        return sum(abs(a[k] - b[k]) for k in range(3))

    def line_cost(lines, i):
        costs = []
        for j in (i - 1, i + 1):
            if 0 <= j < len(lines):
                costs.append(sum(dist(p, q) for p, q in zip(lines[i], lines[j])))
        edge = 1.0 if 0 < i < len(lines) - 1 else 3.0  # keep the silhouette's first/last line
        return min(costs) * edge if costs else 0

    g = [r[:] for r in grid]
    while len(g) > th or len(g[0]) > tw:
        h, w = len(g), len(g[0])
        if w > tw and (h <= th or w / tw >= h / th):
            cols = [list(c) for c in zip(*g)]
            i = min(range(w), key=lambda k: line_cost(cols, k))
            del cols[i]
            g = [list(r) for r in zip(*cols)]
        else:
            i = min(range(h), key=lambda k: line_cost(g, k))
            del g[i]
    return g


def _bg_of(cell):
    w, h = cell.size
    cs = [cell.getpixel(p) for p in ((2, 2), (w - 3, 2), (2, h - 3), (w - 3, h - 3))]
    return tuple(sorted(c[k] for c in cs)[1] for k in range(3))


def _fix_halo(grid, bg, dark=0.5):
    """Edge pixels blended with the sheet background look half-visible.
    1) edge pixels close to the background are dropped (made transparent);
    2) remaining blended edge pixels become a clean outline: the inner neighbour darkened."""
    h, w = len(grid), len(grid[0])
    g = [r[:] for r in grid]

    def d(a, b):
        return sum(abs(a[k] - b[k]) for k in range(3))

    def edge(x, y):
        return any(not (0 <= nx < w and 0 <= ny < h) or g[ny][nx] is None
                   for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)))

    for _ in range(2):
        drop = [(x, y) for y in range(h) for x in range(w)
                if g[y][x] is not None and edge(x, y) and d(g[y][x], bg) < 75
                and max(g[y][x]) - min(g[y][x]) < 22]
        for x, y in drop:
            g[y][x] = None
    out = [r[:] for r in g]
    for y in range(h):
        for x in range(w):
            c = g[y][x]
            if c is None or not edge(x, y):
                continue
            inner = [g[y + dy][x + dx] for dy in (-1, 0, 1) for dx in (-1, 0, 1)
                     if (dx or dy) and 0 <= x + dx < w and 0 <= y + dy < h
                     and g[y + dy][x + dx] is not None and not edge(x + dx, y + dy)]
            if not inner:
                continue
            t = max(set(inner), key=inner.count)
            v = [t[k] - bg[k] for k in range(3)]
            vv = sum(a * a for a in v) or 1
            alpha = sum((c[k] - bg[k]) * v[k] for k in range(3)) / vv
            res = sum((c[k] - bg[k] - alpha * v[k]) ** 2 for k in range(3)) ** 0.5
            greyish = max(c) - min(c) < 22 and sum(c) / 3 < 130 and d(t, c) > 40
            if (alpha < 0.75 and res < 60) or greyish:
                out[y][x] = tuple(int(t[k] * dark) for k in range(3))
    return out


def _mode_filter(grid, near=70):
    """Kill the ripple: a pixel that differs from 3+ of its 4 neighbours, which agree on a similar
    colour, takes that colour. Distinct details (seeds, grill marks, layers) differ more and stay."""
    h, w = len(grid), len(grid[0])
    out = [r[:] for r in grid]
    for y in range(h):
        for x in range(w):
            c = grid[y][x]
            if c is None:
                continue
            nb = [grid[ny][nx] for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1))
                  if 0 <= nx < w and 0 <= ny < h and grid[ny][nx] is not None]
            if len(nb) < 3:
                continue
            m = max(set(nb), key=nb.count)
            if m != c and nb.count(m) >= 3 and sum(abs(m[k] - c[k]) for k in range(3)) < near:
                out[y][x] = m
    return out


def _quantize_grid(grid, colors):
    """Snap all opaque pixels to an N-colour palette (k-means refined): removes the ripple of webp noise."""
    px = [c for r in grid for c in r if c is not None]
    if len(set(px)) <= colors:
        return grid
    tmp = Image.new("RGB", (len(px), 1))
    tmp.putdata(px)
    q = tmp.quantize(colors=colors, method=Image.Quantize.MEDIANCUT, kmeans=8)
    pal = q.getpalette()
    data = q.get_flattened_data() if hasattr(q, "get_flattened_data") else q.getdata()
    return _apply_idx(grid, list(data), pal)


def _apply_idx(grid, idx, pal):
    it = iter(idx)
    out = []
    for r in grid:
        row = []
        for c in r:
            if c is None:
                row.append(None)
            else:
                i = next(it)
                row.append(tuple(pal[i * 3: i * 3 + 3]))
        out.append(row)
    return out


def detect_px(path):
    """Size of one art pixel on an upscaled sheet (gradient comb search). 16x16 art at 5.53 px -> 5.53."""
    import numpy as np
    arr = np.asarray(Image.open(path).convert("RGB")).astype(float)
    scores = {}
    for g in (np.abs(np.diff(arr, axis=1)).sum(2).sum(0), np.abs(np.diff(arr, axis=0)).sum(2).sum(1)):
        for s in np.arange(2.0, 12.0, 0.01):
            sc = 0
            for ph in np.arange(0, s, 0.5):
                pos = np.arange(ph, len(g) - 1, s).astype(int)
                sc = max(sc, g[pos].mean() / g.mean())
            key = round(float(s), 2)
            scores[key] = scores.get(key, 0) + sc
    top = max(scores.values())
    # multiples of the true pitch score well too: take the smallest pitch that is nearly as good
    return min(s for s, sc in scores.items() if sc >= top * 0.9)


def _drop_tile_lines(nat):
    """Remove the sheet's tile-border lines that slip into a crop: separate 1-px-wide, dark, grey strips."""
    h, w = len(nat), len(nat[0])
    seen = [[False] * w for _ in range(h)]
    for y0 in range(h):
        for x0 in range(w):
            if nat[y0][x0] is None or seen[y0][x0]:
                continue
            comp, stack = [], [(x0, y0)]
            seen[y0][x0] = True
            while stack:
                x, y = stack.pop()
                comp.append((x, y))
                for dx in (-1, 0, 1):
                    for dy in (-1, 0, 1):
                        nx, ny = x + dx, y + dy
                        if 0 <= nx < w and 0 <= ny < h and nat[ny][nx] is not None and not seen[ny][nx]:
                            seen[ny][nx] = True
                            stack.append((nx, ny))
            xs = {x for x, _ in comp}
            ys = {y for _, y in comp}
            cs = [nat[y][x] for x, y in comp]
            grey = all(max(c) - min(c) < 14 and sum(c) / 3 < 90 for c in cs)
            if len(comp) >= 3 and (len(xs) == 1 or len(ys) == 1) and grey:
                for x, y in comp:
                    nat[y][x] = None
    ys = [i for i, r in enumerate(nat) if any(c is not None for c in r)]
    xs = [j for j in range(w) if any(r[j] is not None for r in nat)]
    return [r[xs[0]: xs[-1] + 1] for r in nat[ys[0]: ys[-1] + 1]]


def exact_cell(cell, size=16, thr=30, px_size=5.53, merge=14):
    """For sheets that already show finished 16x16 art, upscaled: read every art pixel back 1:1
    (median of the pixel's centre), hard alpha, only screenshot noise merged. Nothing is resized
    unless the object is bigger than size (then rows/columns are carved)."""
    nat = _native(cell, px_size, thr, flood=True)
    nat = _drop_tile_lines(nat)
    h, w = len(nat), len(nat[0])
    if w > size or h > size:
        nat = _carve(nat, min(w, size), min(h, size))
        h, w = len(nat), len(nat[0])
    grid = [[None] * size for _ in range(size)]
    ox, oy = (size - w) // 2, (size - h + 1) // 2
    for y in range(h):
        for x in range(w):
            grid[oy + y][ox + x] = nat[y][x]
    if merge:
        _merge_close(grid, size, merge)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for y in range(size):
        for x in range(size):
            if grid[y][x] is not None:
                img.putpixel((x, y), tuple(grid[y][x]) + (255,))
    return img


def downscale_smooth(cell, size=16, thr=30, colors=14):
    """Default. Area-average the clean icon to size x size (premultiplied, so the sheet background
    never bleeds into edge colours), cut alpha hard at 50 %, then snap every pixel to a palette
    of the icon's own colours. Smooth shading, no ripple, no half-visible rim."""
    import numpy as np
    from PIL import ImageFilter
    m, _ = _mask(cell, thr)
    rgb = np.asarray(cell.convert("RGB"))
    mask = Image.fromarray((np.array(m) * 255).astype(np.uint8), "L")
    alpha = np.asarray(mask.filter(ImageFilter.MinFilter(3)))       # drop the 1 px webp rim
    core = np.asarray(mask.filter(ImageFilter.MinFilter(5))) > 0     # palette source: no rim at all
    ys, xs = np.nonzero(alpha)
    x0, x1, y0, y1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
    rgba = np.dstack([rgb, alpha])[y0:y1, x0:x1]
    obj = Image.fromarray(rgba.astype(np.uint8), "RGBA")
    side = max(obj.size)
    sq = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    sq.paste(obj, ((side - obj.width) // 2, (side - obj.height) // 2))
    small = np.asarray(sq.convert("RGBa").resize((size, size), Image.BOX).convert("RGBA")).copy()
    opaque = small[..., 3] >= 128
    fg = rgb[core] if core.any() else rgb[alpha > 0]
    tmp = Image.fromarray(fg.reshape(1, -1, 3).astype(np.uint8), "RGB")
    q = tmp.quantize(colors=colors, method=Image.Quantize.MEDIANCUT, kmeans=6)
    pal = np.array(q.getpalette()[: colors * 3]).reshape(-1, 3)
    flat = small[..., :3].reshape(-1, 3).astype(int)
    idx = ((flat[:, None, :] - pal[None, :, :]) ** 2).sum(2).argmin(1)
    out = np.zeros((size, size, 4), np.uint8)
    out[..., :3] = pal[idx].reshape(size, size, 3)
    out[..., 3] = np.where(opaque, 255, 0)
    out[~opaque] = 0
    return Image.fromarray(out, "RGBA")


def downscale_native(cell, size=16, thr=30, merge=36, px_size=4.8, fit="carve", colors=0, smooth=70):
    """Best for pixel-art sheets: read the icon back at its native pixels (about 20x20 here), then
    shrink to size x size by dropping whole rows/columns (fit=carve: the most redundant ones,
    fit=uniform: evenly spaced). Real source colours only, hard alpha, no new outline."""
    nat = _native(cell, px_size, thr)
    nat = _fix_halo(nat, _bg_of(cell))
    h, w = len(nat), len(nat[0])
    scale = min(1.0, size / max(w, h))
    tw, th = max(1, round(w * scale)), max(1, round(h * scale))
    if fit == "uniform":
        g = [[nat[int((y + 0.5) * h / th)][int((x + 0.5) * w / tw)] for x in range(tw)] for y in range(th)]
    else:
        g = _carve(nat, tw, th)
    grid = [[None] * size for _ in range(size)]
    ox, oy = (size - tw) // 2, (size - th + 1) // 2
    for y in range(th):
        for x in range(tw):
            grid[oy + y][ox + x] = g[y][x]
    if merge:
        _merge_close(grid, size, merge)
    if colors:
        grid = _quantize_grid(grid, colors)
    if smooth:
        grid = _mode_filter(grid, smooth)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for y in range(size):
        for x in range(size):
            if grid[y][x] is not None:
                img.putpixel((x, y), tuple(grid[y][x]) + (255,))
    return img


def _merge_close(grid, size, dist):
    """Fold near-identical colours into the more common one: fewer colours, no grain, hues kept."""
    counts = {}
    for row in grid:
        for c in row:
            if c is not None:
                counts[c] = counts.get(c, 0) + 1
    order = sorted(counts, key=counts.get, reverse=True)
    target = {}
    kept = []
    for c in order:
        near = [k for k in kept if sum(abs(k[i] - c[i]) for i in range(3)) < dist]
        target[c] = near[0] if near else c
        if not near:
            kept.append(c)
    for row in grid:
        for x, c in enumerate(row):
            if c is not None:
                row[x] = target[c]


def _despeckle(grid, size):
    """Replace lone pixels whose colour matches none of their 8 neighbours with the most common neighbour."""
    src = [r[:] for r in grid]
    for y in range(size):
        for x in range(size):
            c = src[y][x]
            if c is None:
                continue
            nb = [src[y + dy][x + dx] for dy in (-1, 0, 1) for dx in (-1, 0, 1)
                  if (dx or dy) and 0 <= x + dx < size and 0 <= y + dy < size]
            solid = [n for n in nb if n is not None]
            if len(solid) < 5 or c in solid:
                continue
            close = min(solid, key=lambda n: sum(abs(n[k] - c[k]) for k in range(3)))
            if sum(abs(close[k] - c[k]) for k in range(3)) < 90:
                grid[y][x] = max(set(solid), key=solid.count)


def _add_outline(grid, size):
    out = [r[:] for r in grid]
    for y in range(size):
        for x in range(size):
            if grid[y][x] is not None:
                continue
            nb = [grid[ny][nx] for nx, ny in ((x, y - 1), (x, y + 1), (x - 1, y), (x + 1, y))
                  if 0 <= nx < size and 0 <= ny < size and grid[ny][nx] is not None]
            if nb:
                out[y][x] = _outline_color(min(nb, key=sum))
    return out


def _similarity(a, b):
    """(shape overlap IoU, mean RGB-sum difference on the overlap) of two RGBA sprites."""
    import numpy as np
    x, y = np.asarray(a).astype(int), np.asarray(b).astype(int)
    ma, mb = x[..., 3] > 0, y[..., 3] > 0
    iou = (ma & mb).sum() / max(1, (ma | mb).sum())
    ov = ma & mb
    cd = np.abs(x[..., :3] - y[..., :3]).sum(2)[ov].mean() if ov.any() else 999
    return float(iou), float(cd)


def cmd_downscale(a):
    os.makedirs(a.out, exist_ok=True)
    a.px = detect_px(a.sheet) if a.px == "auto" else float(a.px)
    print(f"art pixel = {a.px} sheet px")
    items = []
    # never make a sprite twice: skip names already in the output folder or in any --check folder,
    # and report pictures identical to an existing sprite under another name
    check = [a.out] + list(a.check or [])
    existing = {}
    for d in check:
        for root, _, files in os.walk(d):  # recursive: one sub-folder per dish in the library
            for f in files:
                if f.lower().endswith(".png") and not f.startswith("_"):
                    existing.setdefault(f[:-4].lower(), os.path.join(root, f))
    pixels = {}
    for n, path in existing.items():
        try:
            im = Image.open(path).convert("RGBA")
            if im.size == (a.size, a.size):
                pixels[im.tobytes()] = n
        except OSError:
            pass
    skipped = []
    # --reuse new=old: the sheet repeats an item the library already has -> copy the old sprite in
    reuse = dict(r.split("=", 1) for r in (a.reuse or []))
    lib = {}
    for d in check:
        for root, _, files in os.walk(d):
            for f in files:
                if f.lower().endswith(".png") and not f.startswith("_") and root != os.path.abspath(a.out):
                    try:
                        im = Image.open(os.path.join(root, f)).convert("RGBA")
                    except OSError:
                        continue
                    if im.size == (a.size, a.size):
                        lib[os.path.join(root, f)] = im
    similar = []
    for name, cell in _cells(a):
        if name in reuse:
            old = existing.get(reuse[name].lower())
            if not old:
                raise SystemExit(f"--reuse {name}={reuse[name]}: no sprite named {reuse[name]} in the library")
            dest = os.path.join(a.out, os.path.basename(old))
            if os.path.abspath(old) != os.path.abspath(dest):
                import shutil
                shutil.copyfile(old, dest)
            skipped.append(f"{name} -> reused old {old}")
            items.append((os.path.basename(old)[:-4], Image.open(old).convert("RGBA")))
            continue
        if name.lower() in existing and not a.overwrite:
            skipped.append(f"{name} (exists: {existing[name.lower()]})")
            continue
        method = "uniform" if name in (_names(a.uniform_for) or []) else a.method
        if method == "exact":
            img = exact_cell(cell, a.size, a.thr, a.px)
        elif method == "smooth":
            img = downscale_smooth(cell, a.size, a.thr, a.colors)
        elif method in ("carve", "uniform"):
            img = downscale_native(cell, a.size, a.thr, a.merge, a.px, method, a.colors if a.method != "block" and a.colors_native else 0, a.smooth)
        else:
            img = downscale_cell(cell, a.size, a.colors, a.thr, a.cover, not a.no_outline, a.merge or 34)
        same = pixels.get(img.convert("RGBA").tobytes())
        if same and not a.overwrite:
            skipped.append(f"{name} (same picture as {same})")
            continue
        for path, im in lib.items():
            iou, cd = _similarity(img, im)
            if iou >= 0.8 and cd < 90:
                similar.append(f"{name} looks like {path} (shape {iou:.2f}, colour diff {cd:.0f})")
        img.save(os.path.join(a.out, f"{name}.png"))
        items.append((name, img))
    print(f"{len(items)} icons -> {a.out}")
    for s_ in skipped:
        print(f"skipped {s_}")
    for s_ in similar:
        print(f"CHECK: {s_}  (if it is the same item: delete it and rerun with --reuse {s_.split()[0]}=<old name>)")
    if a.review:
        build_sheet(items, a.review)


# ---------------------------------------------------------------- render
def _load_defs(path):
    spec = importlib.util.spec_from_file_location("sprite_defs", path)
    mod = importlib.util.module_from_spec(spec)
    sys.path.insert(0, os.path.dirname(os.path.abspath(path)))
    spec.loader.exec_module(mod)
    return getattr(mod, "PALETTE", {}), mod.SPRITES


def _outline_color(c):
    lum = 0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]
    k = 0.42 if lum > 120 else 0.55
    return tuple(int(c[i] * k * 0.7 + OUTLINE_BASE[i] * 0.3) for i in range(3))


def render_sprite(name, spec, palette):
    rows = spec["rows"]() if callable(spec["rows"]) else spec["rows"]
    pal = dict(palette)
    pal.update(spec.get("pal", {}))
    if len(rows) > 16:
        raise ValueError(f"{name}: {len(rows)} rows > 16")
    top = (16 - len(rows) + 1) // 2
    grid = [[None] * 16 for _ in range(16)]
    for y, row in enumerate(rows):
        if len(row) != 16:
            raise ValueError(f"{name}: row {y} has {len(row)} chars: {row!r}")
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            if ch not in pal:
                raise ValueError(f"{name}: unknown char {ch!r} in row {y}")
            grid[top + y][x] = pal[ch]
    if spec.get("outline", True):
        out = [r[:] for r in grid]
        for y in range(16):
            for x in range(16):
                if grid[y][x] is not None:
                    continue
                nb = [grid[ny][nx] for nx, ny in ((x, y - 1), (x, y + 1), (x - 1, y), (x + 1, y))
                      if 0 <= nx < 16 and 0 <= ny < 16 and grid[ny][nx] is not None]
                if nb:
                    darkest = min(nb, key=lambda c: c[0] + c[1] + c[2])
                    out[y][x] = _outline_color(darkest)
        grid = out
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            if grid[y][x] is not None:
                img.putpixel((x, y), tuple(grid[y][x]) + (255,))
    return img


def build_sheet(items, out, scale=8, per_row=8):
    tile, label = 16 * scale, 26
    cw, chh = tile + 16, tile + label + 12
    rows = (len(items) + per_row - 1) // per_row
    sheet = Image.new("RGB", (per_row * cw + 8, rows * chh + 8), (32, 34, 40))
    d = ImageDraw.Draw(sheet)
    font = _font(14)
    for i, (name, img) in enumerate(items):
        x0, y0 = 8 + (i % per_row) * cw, 8 + (i // per_row) * chh
        d.rectangle((x0, y0, x0 + cw - 8, y0 + chh - 8), fill=(48, 51, 60))
        big = img.resize((tile, tile), Image.NEAREST)
        sheet.paste(big, (x0 + 4, y0 + 4), big)
        tw = d.textlength(name, font=font)
        d.text((x0 + (cw - 8 - tw) / 2, y0 + tile + 8), name, fill=(235, 235, 235), font=font)
    sheet.save(out)
    print(f"review sheet -> {out}")


def cmd_render(a):
    palette, sprites = _load_defs(a.defs)
    os.makedirs(a.out, exist_ok=True)
    items = []
    for name, spec in sprites.items():
        img = render_sprite(name, spec, palette)
        dest = spec.get("dest", a.out)
        os.makedirs(dest, exist_ok=True)
        img.save(os.path.join(dest, f"{name}.png"))
        items.append((name, img))
    print(f"{len(items)} sprites -> {a.out}")
    if a.sheet:
        build_sheet(items, a.sheet)


def cmd_sheet(a):
    names = _names(a.names) or sorted(f[:-4] for f in os.listdir(a.dir) if f.endswith(".png"))
    items = [(n, Image.open(os.path.join(a.dir, n + ".png")).convert("RGBA")) for n in names]
    build_sheet(items, a.out)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = p.add_subparsers(dest="cmd", required=True)
    s = sub.add_parser("slice")
    s.add_argument("sheet")
    s.add_argument("--cols", type=int, required=True)
    s.add_argument("--rows", type=int, required=True)
    s.add_argument("--names", help="comma list or a text file")
    s.add_argument("--caption", type=float, default=0.22, help="fraction of cell height taken by the caption")
    s.add_argument("--pad", type=int, default=6)
    s.add_argument("--out", required=True)
    r = sub.add_parser("render")
    r.add_argument("defs")
    r.add_argument("--out", required=True)
    r.add_argument("--sheet")
    d = sub.add_parser("downscale")
    d.add_argument("sheet")
    d.add_argument("--cols", type=int, required=True)
    d.add_argument("--rows", type=int, required=True)
    d.add_argument("--names")
    d.add_argument("--caption", type=float, default=0.22)
    d.add_argument("--pad", type=int, default=6)
    d.add_argument("--size", type=int, default=16)
    d.add_argument("--colors", type=int, default=14, help="palette size per icon (fewer = flatter, less ripple)")
    d.add_argument("--merge", type=int, default=36, help="merge colours closer than this (RGB sum); 0 = off")
    d.add_argument("--thr", type=int, default=30, help="background distance threshold")
    d.add_argument("--cover", type=float, default=0.5, help="block coverage needed to be opaque")
    d.add_argument("--no-outline", action="store_true", help="fill all 16 px instead of 14 px + new outline")
    d.add_argument("--method", choices=("exact", "smooth", "carve", "uniform", "block"), default="smooth",
                   help="exact: the sheet already shows finished 16x16 art, cut it 1:1 (use with --px auto); "
                        "smooth (default): area-average + snap to the icon's own palette, hard alpha; "
                        "carve: native source pixels, drop the most redundant rows/cols to fit; "
                        "uniform: native pixels, drop evenly spaced rows/cols; "
                        "block: majority colour per block + new outline (for non-pixel-art references)")
    d.add_argument("--colors-native", action="store_true", help="also snap native output to --colors colours")
    d.add_argument("--smooth", type=int, default=70, help="ripple filter strength (RGB sum); 0 = off")
    d.add_argument("--uniform-for", help="comma list of names that look better with --method uniform")
    d.add_argument("--px", default="4.8", help="size of one art pixel on the sheet, or 'auto'")
    d.add_argument("--out", required=True)
    d.add_argument("--check", action="append", help="more folders (searched recursively) whose sprites count as existing, e.g. the whole "
                        "textures_for_Food library when --out is one dish sub-folder (repeatable)")
    d.add_argument("--overwrite", action="store_true", help="replace sprites that already exist")
    d.add_argument("--reuse", action="append", metavar="NEW=OLD",
                   help="sheet item NEW is the same as library sprite OLD: copy OLD into --out instead of cutting NEW")
    d.add_argument("--review")
    c = sub.add_parser("sheet")
    c.add_argument("dir")
    c.add_argument("--out", required=True)
    c.add_argument("--names")
    a = p.parse_args()
    {"slice": cmd_slice, "render": cmd_render, "sheet": cmd_sheet, "downscale": cmd_downscale}[a.cmd](a)


if __name__ == "__main__":
    main()
