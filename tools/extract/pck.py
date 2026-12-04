import struct, sys, os, json

def parse(path):
    size = os.path.getsize(path)
    with open(path, "rb") as f:
        magic = f.read(4)
        if magic != b"GDPC":
            raise SystemExit("not a godot pck")
        ver, maj, mi, pa = struct.unpack("<IIII", f.read(16))
        flags = struct.unpack("<I", f.read(4))[0]
        file_base = struct.unpack("<Q", f.read(8))[0]
        dir_off = struct.unpack("<Q", f.read(8))[0]
        f.seek(dir_off)
        blob = f.read()

    count = struct.unpack("<I", blob[:4])[0]
    entries = []
    i = 4
    for _ in range(count):
        if i + 4 > len(blob):
            break
        plen = struct.unpack("<I", blob[i:i+4])[0]
        i += 4
        raw = blob[i:i+plen]
        i += plen
        name = raw.rstrip(b"\x00").decode("utf-8", "replace")
        off, esize = struct.unpack("<QQ", blob[i:i+16])
        i += 16 + 16 + 4
        entries.append((name, off, esize))
    return dict(ver=ver, godot=(maj, mi, pa), flags=flags, file_base=file_base,
                dir_off=dir_off, count=count, entries=entries)

def extract(path, outdir, only=None):
    r = parse(path)
    os.makedirs(outdir, exist_ok=True)
    n = 0
    base = r.get("file_base", 0)
    with open(path, "rb") as f:
        for name, off, size in r["entries"]:
            if only and only not in name:
                continue
            f.seek(off + base)
            data = f.read(size)
            safe = name.replace(":", "_").replace("/", "_")
            with open(os.path.join(outdir, safe), "wb") as g:
                g.write(data)
            n += 1
    return r, n

if __name__ == "__main__":
    cmd = sys.argv[1]
    pck = sys.argv[2]
    if cmd == "list":
        r = parse(pck)
        print("godot %d.%d.%d  entries=%d  dir_off=%d" % (r["godot"] + (r["count"], r["dir_off"])))
        ext = {}
        for name, off, size in r["entries"]:
            e = ".".join(name.split(".")[-2:]).lower() if "." in name else "(none)"
            ext[e] = ext.get(e, 0) + 1
        for k, v in sorted(ext.items(), key=lambda x: -x[1])[:10]:
            print("  %-24s %d" % (k, v))
        print("--- first 15 ---")
        for name, off, size in r["entries"][:15]:
            print("  %-95s %9d" % (name[:95], size))
        print("--- card-ish ---")
        shown = 0
        for name, off, size in r["entries"]:
            low = name.lower()
            if ("card" in low or "art" in low) and low.endswith(".ctex"):
                print("  %-95s %9d" % (name[:95], size))
                shown += 1
                if shown >= 15:
                    break
    elif cmd == "extract":
        outdir = sys.argv[3]
        only = sys.argv[4] if len(sys.argv) > 4 else None
        r, n = extract(pck, outdir, only)
        print("extracted %d / %d files to %s" % (n, r["count"], outdir))
