import subprocess, zlib, sys
from pathlib import Path
import numpy as np
from PIL import Image

root = Path(r'D:\SlayTheSpire2_Mod_Extracts')
src = root / 'KaguyaSrc'
stage = root / 'KaguyaPort' / 'stage042'
stage.mkdir(parents=True, exist_ok=True)
width, height, fps = 1440, 900, 18
for folder, skel, atlas, image in (
    ('select', 'c3db8096', '9cc38ccd', '8e3e5365'),
    ('select_nsfw', '05744860', '55239284', 'f9860821'),
):
    dest = stage / folder
    dest.mkdir(exist_ok=True)
    geom = stage / (folder + '.jsonl')
    images = stage / (folder + '_preview')
    subprocess.run(['node', 'dump_animation_frames.mjs', str(next((src/'extract').glob(f'*{skel}*.spskel'))),
                    str(next((src/'clean').glob(f'*{atlas}*.atlas'))), str(geom), str(fps), 'animation'], check=True)
    subprocess.run([sys.executable, 'render_clip_jsonl.py', str(geom),
                    str(next((src/'pages').glob(f'{image}*.png'))), str(images), str(width), str(height)], check=True)
    frames = sorted(images.glob('frame-*.png'))[:-1]  # terminal key duplicates the start for this loop
    assert len(frames) > 1
    for i, path in enumerate(frames):
        rgb = np.asarray(Image.open(path).convert('RGB'), dtype=np.uint16)
        values = ((rgb[...,0] >> 3) << 11) | ((rgb[...,1] >> 2) << 5) | (rgb[...,2] >> 3)
        (dest / f'select-{i:03}.raw').write_bytes(zlib.compress(values.astype('<u2').tobytes(), 3))
    (dest / 'select.properties').write_text(f'version=2\nframeWidth={width}\nframeHeight={height}\nframeCount={len(frames)}\nfps={fps}\n', encoding='ascii')
    print(folder, len(frames), 'frames', flush=True)
