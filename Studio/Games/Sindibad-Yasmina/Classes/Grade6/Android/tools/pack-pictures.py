# /// script
# requires-python = ">=3.11"
# dependencies = ["pillow==12.0.0"]
# ///
"""Packs the app's pictures as WebP: `uv run Android/tools/pack-pictures.py`, after changing any source picture.

Sources: Shared/Art/runtime/png (the shared catalog) and Android/art/png (Android only; a picture there
replaces the shared one of the same name). PNGs are packed without losing
anything and every visible pixel is compared; the three JPG rooms are packed at quality 90. Identical pictures are
stored once: same.txt says which picture stands in for which. PackedPicturesTest fails when this has not been run."""
import hashlib, io, json, shutil
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from PIL import Image, ImageChops

ANDROID = Path(__file__).resolve().parent.parent
ROOTS = [ANDROID.parent / "Shared/Art/runtime/png", ANDROID / "art/png"]
OUT = ANDROID / "app/src/main/assets/pictures"
# In the shared catalog but never shown by this app (the controls are drawn in Kotlin).
UNUSED = {"objects/compass", "scenery/skyline", "scenery/whale"}


def pack(source: Path) -> bytes:
    image = Image.open(source)
    out = io.BytesIO()
    if source.suffix == ".jpg":
        image.convert("RGB").save(out, "WEBP", quality=90, method=6)
        return out.getvalue()
    image = image.convert("RGBA")
    image.save(out, "WEBP", lossless=True, quality=100, method=6)
    back = Image.open(io.BytesIO(out.getvalue())).convert("RGBA")
    clear = Image.new("RGBA", image.size)
    seen = [Image.composite(i, clear, i.getchannel("A").point(lambda a: 255 if a else 0)) for i in (image, back)]
    assert ImageChops.difference(*seen).getbbox(alpha_only=False) is None, f"{source} changed"
    return out.getvalue()


def main():
    sources = {}
    for root in ROOTS:
        for file in sorted(root.rglob("*")):
            name = file.relative_to(root).with_suffix("").as_posix()
            if file.suffix in (".png", ".jpg") and name not in UNUSED and not name.startswith("controls/"):
                sources[name] = file
    shas = {name: hashlib.sha256(file.read_bytes()).hexdigest() for name, file in sources.items()}
    first = {}
    for name, sha in shas.items():
        first.setdefault(sha, name)
    kept = sorted(first.values())
    with ThreadPoolExecutor() as pool:
        packed = dict(zip(kept, pool.map(lambda name: pack(sources[name]), kept)))
    shutil.rmtree(OUT, ignore_errors=True)
    for name, data in packed.items():
        target = OUT / f"{name}.webp"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
    same = {name: first[sha] for name, sha in shas.items() if first[sha] != name}
    (OUT / "same.txt").write_text("".join(f"{name}={other}\n" for name, other in sorted(same.items())))
    (ANDROID / "app/src/test/resources/pictures.json").write_text(json.dumps(dict(sorted(shas.items())), indent=1) + "\n")
    print(len(sources), "pictures,", len(kept), "files,", sum(map(len, packed.values())) // 1000, "KB")


if __name__ == "__main__":
    main()
