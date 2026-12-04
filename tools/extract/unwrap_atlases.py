"""Godot stores spine atlases as JSON with the atlas text inside "atlas_data"; unwrap them."""
import json
from pathlib import Path

EXTRACT = Path(r'D:\SlayTheSpire2_Mod_Extracts\KaguyaSrc\extract')
OUT = Path(r'D:\SlayTheSpire2_Mod_Extracts\KaguyaSrc\clean')
OUT.mkdir(parents=True, exist_ok=True)

written = 0
for path in EXTRACT.glob('*.spatlas'):
    raw = path.read_bytes()
    text = raw.decode('utf-8', errors='replace')
    try:
        data = json.loads(text)
    except json.JSONDecodeError:
        # Already plain atlas text.
        (OUT / (path.name + '.atlas')).write_text(text, encoding='utf-8')
        written += 1
        continue
    atlas_text = data.get('atlas_data')
    if not atlas_text:
        print('no atlas_data in', path.name)
        continue
    target = OUT / (path.name + '.atlas')
    target.write_text(atlas_text, encoding='utf-8')
    written += 1
    pages = [line for line in atlas_text.splitlines() if line.strip().endswith('.png')]
    print(path.name[:58], '-> pages', len(pages), 'regions',
          sum(1 for line in atlas_text.splitlines() if line and not line.startswith(('\t', ' ')) and not line.strip().endswith('.png')))

print('written', written)
