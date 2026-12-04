import re
from pathlib import Path

extract = Path(r'D:\SlayTheSpire2_Mod_Extracts\KaguyaSrc\extract')
pattern = re.compile(r'path="res://\.godot/imported/([^"]+)"')
for path in sorted(extract.glob('*.skel.import')):
    text = path.read_text(encoding='utf8', errors='replace')
    match = pattern.search(text)
    if not match:
        continue
    target = match.group(1)
    if 'silent' not in target.lower():
        continue
    print(f'{path.name[:78]:80s} {target}')
