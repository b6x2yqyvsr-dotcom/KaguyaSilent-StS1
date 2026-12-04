"""Render a dumped animation (JSONL) into full-screen 960x600 PNG frames for the select clip."""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image

jsonl = Path(sys.argv[1])
page_path = Path(sys.argv[2])
out_dir = Path(sys.argv[3])
out_w = int(sys.argv[4]) if len(sys.argv) > 4 else 960
out_h = int(sys.argv[5]) if len(sys.argv) > 5 else 600

out_dir.mkdir(parents=True, exist_ok=True)
for old in out_dir.glob('frame-*.png'):
    old.unlink()

records = [json.loads(line) for line in jsonl.read_text(encoding='utf8').splitlines() if line.strip()]
page = np.asarray(Image.open(page_path).convert('RGBA'), dtype=np.float32)
page_h, page_w = page.shape[:2]

min_x = min_y = float('inf')
max_x = max_y = float('-inf')
for record in records:
    for polygon in record['polygons']:
        v = polygon['v']
        if not v:
            continue
        xs = v[0::2]; ys = v[1::2]
        min_x = min(min_x, min(xs)); max_x = max(max_x, max(xs))
        min_y = min(min_y, min(ys)); max_y = max(max_y, max(ys))

width = max_x - min_x
height = max_y - min_y
scale = min((out_w - 2) / width, (out_h - 2) / height)
background = np.array([48, 51, 51], dtype=np.float32)
offset_x = (out_w - width * scale) / 2 - min_x * scale
offset_y = (out_h - height * scale) / 2
print(f'{len(records)} frames, bbox {width:.0f}x{height:.0f}, scale {scale:.4f}')

for index, record in enumerate(records):
    canvas = np.zeros((out_h, out_w, 4), dtype=np.float32)
    canvas[..., :3] = background
    for polygon in record['polygons']:
        v = polygon['v']; uvs = polygon['uv']; tris = polygon['t']
        if not v or not uvs or not tris:
            continue
        px = np.array(v[0::2]) * scale + offset_x
        py = (max_y - np.array(v[1::2])) * scale + offset_y
        u = np.array(uvs[0::2]) * page_w
        w = np.array(uvs[1::2]) * page_h
        for t in range(0, len(tris), 3):
            ids = [tris[t], tris[t + 1], tris[t + 2]]
            if max(ids) >= len(px) or max(ids) >= len(u):
                continue
            x0, y0 = px[ids[0]], py[ids[0]]
            x1, y1 = px[ids[1]], py[ids[1]]
            x2, y2 = px[ids[2]], py[ids[2]]
            area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
            if abs(area) < 1e-9:
                continue
            x_min = max(0, int(np.floor(min(x0, x1, x2))))
            x_max = min(out_w - 1, int(np.ceil(max(x0, x1, x2))))
            y_min = max(0, int(np.floor(min(y0, y1, y2))))
            y_max = min(out_h - 1, int(np.ceil(max(y0, y1, y2))))
            if x_max < x_min or y_max < y_min:
                continue
            xs, ys = np.meshgrid(np.arange(x_min, x_max + 1) + 0.5, np.arange(y_min, y_max + 1) + 0.5)
            w0 = ((x1 - xs) * (y2 - ys) - (x2 - xs) * (y1 - ys)) / area
            w1 = ((x2 - xs) * (y0 - ys) - (x0 - xs) * (y2 - ys)) / area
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
            keep = mask & (alpha > 0.004)
            if not keep.any():
                continue
            target = canvas[y_min:y_max + 1, x_min:x_max + 1]
            src_a = alpha[..., None]
            target[..., :3] = np.where(keep[..., None],
                                       sampled[..., :3] * src_a + target[..., :3] * (1 - src_a),
                                       target[..., :3])
            target[..., 3] = np.where(keep, 255.0, target[..., 3])
    Image.fromarray(canvas.astype(np.uint8), 'RGBA').convert('RGB').save(
        out_dir / f'frame-{index:03d}.png')
    if index % 20 == 0:
        print('frame', index)

print('rendered', len(records), 'frames into', out_dir)
