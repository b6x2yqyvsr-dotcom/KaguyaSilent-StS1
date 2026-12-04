"""Convert every spine page texture with its digest kept in the file name, and map variants."""
import io
import json
import re
import struct
from pathlib import Path

from PIL import Image

extract = Path(r'D:\SlayTheSpire2_Mod_Extracts\KaguyaSrc\extract')
pages = Path(r'D:\SlayTheSpire2_Mod_Extracts\KaguyaSrc\pages')
pages.mkdir(parents=True, exist_ok=True)

pattern = re.compile(r'path="res://\.godot/imported/([^"]+)"')

# 1. Convert page textures, keeping the digest.
converted = {}
for ctex in sorted(extract.glob('*.ctex')):
    data = ctex.read_bytes()
    position = data.find(b'RIFF')
    if position < 0 or data[position + 8:position + 12] != b'WEBP':
        continue
    length = struct.unpack_from('<I', data, position + 4)[0]
    webp = data[position:position + 8 + length]
    name = ctex.name
    match = re.search(r'-(?P<digest>[0-9a-f]{32})\.ctex$', name)
    if not match:
        continue
    digest = match.group('digest')
    try:
        image = Image.open(io.BytesIO(webp)).convert('RGBA')
    except Exception:
        continue
    target = pages / f'{digest}.png'
    image.save(target)
    converted[digest] = (target, image.size)

print('converted pages', len(converted))

# 2. Map each rig variant to its page via the .import records.
mapping = {}
for import_file in sorted(extract.glob('*.png.import')):
    text = import_file.read_text(encoding='utf8', errors='replace')
    match = pattern.search(text)
    if not match:
        continue
    digest = re.search(r'-([0-9a-f]{32})\.ctex$', match.group(1))
    if not digest:
        continue
    mapping[import_file.name] = digest.group(1)

for variant, digest in sorted(mapping.items()):
    size = converted.get(digest, (None, None))[1]
    print(f'{variant[:70]:72s} {digest[:12]} {size}')
