"""Verify staged atlas pages, regions, animation timing and select streams before installation."""
from pathlib import Path
import hashlib
import json
import zlib
import numpy as np
from PIL import Image

root = Path(r'D:\SlayTheSpire2_Mod_Extracts\KaguyaPort\stage042')
battle = [f'characters/theSilent/{n}' for n in ('idle', 'idle_r18', 'idle_neko', 'idle_r18neko')]
merchant = ['merchant', 'merchant_r18', 'merchant_neko', 'merchant_r18_neko']
rest = ['rest', 'rest_r18']
signatures = {}
for folder in battle + merchant + rest:
    p = root / folder
    rig = json.loads((p/'skeleton.json').read_text())
    art = rig['skins']['default']['art']
    parsed = {}
    digest = hashlib.sha256()
    texture_bytes = 0
    for page in (p/'skeleton.atlas').read_text().strip().split('\n\n'):
        lines = page.splitlines()
        with Image.open(p/lines[0]) as image:
            a = np.asarray(image.convert('RGBA'))
        h,w = a.shape[:2]
        assert (w,h) == tuple(map(int, lines[1].split(':')[1].split(',')))
        assert w <= 1024 and h <= 1024
        assert np.all(a[..., :3] <= a[..., 3:4] + np.uint16(1)), folder
        digest.update(a.tobytes())
        texture_bytes += a.nbytes
        for n in range(5, len(lines), 7):
            name = lines[n]
            x,y = map(int, lines[n+2].split(':')[1].split(','))
            rw,rh = map(int, lines[n+3].split(':')[1].split(','))
            assert art[name]['width'] >= rw and art[name]['height'] >= rh
            assert 0 < x < x+rw < w and 0 < y < y+rh < h
            assert name not in parsed
            parsed[name] = hashlib.sha256(a[y:y+rh,x:x+rw].tobytes()).digest()
    assert parsed.keys() == art.keys()
    expected = {'Idle','Attack','Sovereign','Cast','Hit','Death','LowHealth','Shiv'} if folder in battle else ({'Relaxed'} if folder in merchant else {'Idle','Act2','Act3'})
    assert set(rig['animations']) == expected
    durations = {}
    for name, data in rig['animations'].items():
        keys = data['slots']['art']['attachment']
        t = [key['time'] for key in keys]
        assert t[0] == 0 and all(0 < y-x <= 1/24 + 1e-5 for x,y in zip(t,t[1:])), (folder,name,t)
        assert len({parsed[key['name']] for key in keys}) > 1, (folder,name)
        durations[name] = t[-1]
    if folder in merchant:
        assert abs(durations['Relaxed'] - 5.5) < 0.06
    signatures[folder] = digest.digest()
    print(folder, len(parsed), 'frames', round(texture_bytes/1024**2,1), 'MiB', durations, flush=True)
for folders in (battle, merchant):
    assert len({signatures[f] for f in folders}) == 4
for folder in ('select','select_nsfw'):
    p = root/folder
    mf = dict(line.split('=',1) for line in (p/'select.properties').read_text().splitlines())
    files = sorted(p.glob('select-*.raw'))
    assert len(files) == int(mf['frameCount'])
    for i, f in enumerate(files):
        assert f.name == f'select-{i:03}.raw'
        assert len(zlib.decompress(f.read_bytes())) == int(mf['frameWidth'])*int(mf['frameHeight'])*2
    print(folder, len(files), 'frames', mf['fps'], 'fps', flush=True)
