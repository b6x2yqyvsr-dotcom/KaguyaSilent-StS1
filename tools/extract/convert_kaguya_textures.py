"""Convert the Kaguya atlas page textures (Godot .ctex) into PNGs for offline rendering."""
import struct
from pathlib import Path

from PIL import Image

EXTRACT = Path(r'D:\SlayTheSpire2_Mod_Extracts\KaguyaSrc\extract')
OUT = Path(r'D:\SlayTheSpire2_Mod_Extracts\KaguyaSrc\clean')
OUT.mkdir(parents=True, exist_ok=True)

converted = 0
for path in sorted(EXTRACT.glob('*.ctex')):
    data = path.read_bytes()
    position = data.find(b'RIFF')
    if position < 0 or data[position + 8:position + 12] != b'WEBP':
        continue
    length = struct.unpack_from('<I', data, position + 4)[0]
    webp = data[position:position + 8 + length]
    try:
        image = Image.open(__import__('io').BytesIO(webp)).convert('RGBA')
    except Exception as error:
        print('decode failed', path.name[:50], error)
        continue
    target = OUT / (path.name.split('.ctex')[0].split('-')[0].lstrip('.') + '.png')
    image.save(target)
    converted += 1
    if converted <= 12:
        print(path.name[:56], '->', target.name, image.size)

print('converted', converted)
