"""Rig builder v3: padding between atlas slots (no filter bleed), origin anchoring, x offset."""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image

jsonl = Path(sys.argv[1])
page_path = Path(sys.argv[3])
out_dir = Path(sys.argv[4])
SCALE = float(sys.argv[5])
GROW = float(sys.argv[6]) if len(sys.argv) > 6 else 1.0
OFFSET_X = float(sys.argv[7]) if len(sys.argv) > 7 else 0.0
SKIP = tuple(sys.argv[8].split(',')) if len(sys.argv) > 8 and sys.argv[8] else ()
STRIDE = int(sys.argv[9]) if len(sys.argv) > 9 else 1
PAD = int(sys.argv[10]) if len(sys.argv) > 10 else 4
DENSITY = float(sys.argv[11]) if len(sys.argv) > 11 else 1.0
assert 0 < DENSITY <= 2
CLIP = sys.argv[12] if len(sys.argv) > 12 else None

out_dir.mkdir(parents=True, exist_ok=True)
for old in list(out_dir.glob('frames_*')) + list(out_dir.glob('skeleton.*')):
    old.unlink()

records = [json.loads(line) for line in jsonl.read_text(encoding='utf8').splitlines() if line.strip()]
if SKIP:
    for record in records:
        record['polygons'] = [p for p in record['polygons']
                              if not any(t in (p.get('name') or '') for t in SKIP)]
if STRIDE > 1:
    records = [r for r in records if r['frame'] % STRIDE == 0 or r['frame'] == r['count'] - 1]

xs, ys = [], []
for record in records:
    for polygon in record['polygons']:
        xs.extend(polygon['v'][0::2])
        ys.extend(polygon['v'][1::2])
x0, x1 = float(min(xs)), float(max(xs))
y0, y1 = float(min(ys)), float(max(ys))
full_w = max(1.0, x1 - x0)
full_h = max(1.0, y1 - y0)

scale = SCALE * GROW * DENSITY
content_w = max(1, int(np.ceil(full_w * scale)))
content_h = max(1, int(np.ceil(full_h * scale)))
canvas_w = content_w + 2 * PAD
canvas_h = content_h + 2 * PAD
fit = scale
centre_x = (x0 + x1) / 2.0
print(f'extent {full_w:.0f}x{full_h:.0f} scale {scale:.3f} canvas {canvas_w}x{canvas_h}')

page = np.asarray(Image.open(page_path).convert('RGBA'), dtype=np.float32)
page_h, page_w = page.shape[:2]


def render(record):
    canvas = np.zeros((canvas_h, canvas_w, 4), dtype=np.float32)
    for polygon in record['polygons']:
        v = polygon['v']; uvs = polygon['uv']; tris = polygon['t']
        if not v or not uvs or not tris:
            continue
        px = (np.array(v[0::2]) - centre_x) * fit + canvas_w / 2.0
        py = (y1 - np.array(v[1::2])) * fit + PAD
        u = np.array(uvs[0::2]) * page_w
        w = np.array(uvs[1::2]) * page_h
        for t in range(0, len(tris), 3):
            ids = [tris[t], tris[t + 1], tris[t + 2]]
            if max(ids) >= len(px) or max(ids) >= len(u):
                continue
            ax, ay = px[ids[0]], py[ids[0]]
            bx, by = px[ids[1]], py[ids[1]]
            cx2, cy2 = px[ids[2]], py[ids[2]]
            area = (bx - ax) * (cy2 - ay) - (cx2 - ax) * (by - ay)
            if abs(area) < 1e-9:
                continue
            xm = max(0, int(np.floor(min(ax, bx, cx2)))); xM = min(canvas_w - 1, int(np.ceil(max(ax, bx, cx2))))
            ym = max(0, int(np.floor(min(ay, by, cy2)))); yM = min(canvas_h - 1, int(np.ceil(max(ay, by, cy2))))
            if xM < xm or yM < ym:
                continue
            gx, gy = np.meshgrid(np.arange(xm, xM + 1) + 0.5, np.arange(ym, yM + 1) + 0.5)
            w0 = ((bx - gx) * (cy2 - gy) - (cx2 - gx) * (by - gy)) / area
            w1 = ((cx2 - gx) * (ay - gy) - (ax - gx) * (cy2 - gy)) / area
            w2 = 1.0 - w0 - w1
            mask = (w0 >= -0.002) & (w1 >= -0.002) & (w2 >= -0.002)
            if not mask.any():
                continue
            tu = w0 * u[ids[0]] + w1 * u[ids[1]] + w2 * u[ids[2]]
            tv = w0 * w[ids[0]] + w1 * w[ids[1]] + w2 * w[ids[2]]
            sx = np.clip(tu.astype(np.int32), 0, page_w - 1)
            sy = np.clip(tv.astype(np.int32), 0, page_h - 1)
            sampled = page[sy, sx]
            alpha = sampled[..., 3] / 255.0 * polygon.get('opacity', 1.0)
            good = mask & (alpha > 0.004)
            if not good.any():
                continue
            target = canvas[ym:yM + 1, xm:xM + 1]
            a = alpha[..., None]
            target[..., :3] = np.where(good[..., None], sampled[..., :3] * a + target[..., :3] * (1 - a), target[..., :3])
            target[..., 3] = np.where(good, alpha * 255.0 + target[..., 3] * (1 - alpha), target[..., 3])
    # The game's Spine SkeletonMeshRenderer uses premultiplied alpha.
    return np.clip(canvas, 0, 255).astype(np.uint8)


# Crop only transparent pixels. Store the original world position of each
# trimmed rectangle, so trim never recentres, scales, or shakes the artwork.
attachments, animations, sheets = {}, {}, []
page_size = 1024
sheet = np.zeros((page_size, page_size, 4), dtype=np.uint8)
x = y = row_height = used_width = 0

def save_sheet():
    h = y + row_height
    Image.fromarray(sheet[:h, :used_width], 'RGBA').save(
        out_dir / f'frames_{len(sheets):02d}.png', compress_level=3)
    sheets.append((used_width, h))

px0 = -centre_x * fit + canvas_w / 2.0
py0 = y1 * fit + PAD
for frame_index, record in enumerate(records):
    if CLIP is not None and record['anim'] != CLIP:
        continue
    frame = render(record)
    assert not (frame[[0, -1], :, 3].any() or frame[:, [0, -1], 3].any()), 'Raster touched canvas edge'
    yy, xx = np.nonzero(frame[..., 3])
    if len(xx):
        left, top, right, bottom = xx.min(), yy.min(), xx.max() + 1, yy.max() + 1
    else:
        left = top = 0
        right = bottom = 1
    w, h = int(right - left), int(bottom - top)
    tw, th = w + 2 * PAD, h + 2 * PAD
    assert max(tw, th) <= page_size
    if x + tw > page_size:
        x, y, row_height = 0, y + row_height, 0
    if y + th > page_size:
        # The previous row was already closed when advancing y.
        save_sheet()
        sheet.fill(0)
        x = y = row_height = used_width = 0
    dx, dy = x + PAD, y + PAD
    sheet[dy:dy+h, dx:dx+w] = frame[top:bottom, left:right]
    name = f'frame_{frame_index:03d}'
    attachments[name] = {'width': w / DENSITY, 'height': h / DENSITY,
                         'x': float((left + w / 2 - px0) / DENSITY + OFFSET_X),
                         'y': float((py0 - top - h / 2) / DENSITY),
                         '_page': len(sheets), '_x': dx, '_y': dy, '_w': w, '_h': h}
    animations.setdefault(record['anim'], []).append((record['time'], name))
    x += tw
    row_height = max(row_height, th)
    used_width = max(used_width, x)
save_sheet()

atlas_lines = []
for index, (sheet_w, sheet_h) in enumerate(sheets):
    if index > 0:
        atlas_lines.append('')
    atlas_lines.append(f'frames_{index:02d}.png')
    atlas_lines.append(f'size: {sheet_w}, {sheet_h}')
    atlas_lines.append('format: RGBA8888')
    atlas_lines.append('filter: Linear,Linear')
    atlas_lines.append('repeat: none')
    for name, info in attachments.items():
        if info['_page'] != index:
            continue
        atlas_lines.append(name)
        atlas_lines.append('  rotate: false')
        atlas_lines.append(f"  xy: {info['_x']}, {info['_y']}")
        atlas_lines.append(f"  size: {info['_w']}, {info['_h']}")
        atlas_lines.append(f"  orig: {info['_w']}, {info['_h']}")
        atlas_lines.append('  offset: 0, 0')
        atlas_lines.append('  index: -1')

for info in attachments.values():
    for key in ('_page', '_x', '_y', '_w', '_h'):
        info.pop(key, None)

mapping = {'overgrowth_loop': 'Idle', 'hive_loop': 'Act2', 'glory_loop': 'Act3',
           'idle_loop': 'Idle', 'low_health_loop': 'LowHealth', 'relaxed_loop': 'Relaxed',
           'attack': 'Attack', 'attack_sovereign': 'Sovereign', 'cast': 'Cast',
           'hurt': 'Hit', 'die': 'Death', 'shiv': 'Shiv'}
anim_json = {}
for anim, frames in animations.items():
    name = mapping.get(anim)
    if not name:
        continue
    entry = anim_json.setdefault(name, {'slots': {'art': {'attachment': []}}})
    for position, frame_name in frames:
        keys = entry['slots']['art']['attachment']
        key = {'time': round(position, 6), 'name': frame_name}
        if keys and keys[-1]['time'] == key['time']:
            keys[-1] = key
        else:
            keys.append(key)

skeleton = {
    'skeleton': {'spine': '3.4.02', 'width': canvas_w, 'height': canvas_h},
    'bones': [{'name': 'root'}],
    'slots': [{'name': 'art', 'bone': 'root', 'attachment': next(iter(attachments))}],
    'skins': {'default': {'art': attachments}},
    'animations': anim_json,
}
(out_dir / 'skeleton.atlas').write_text('\n'.join(atlas_lines) + '\n', encoding='utf8')
(out_dir / 'skeleton.json').write_text(json.dumps(skeleton), encoding='utf8')
print('built', frame_index, 'frames in', len(sheets), 'pages')
