"""Build the local Forge 47 vehicle defaults from the saved lab pack order."""
import gzip
import io
import json
import re
import sys
import zipfile
from pathlib import Path

world, output = map(Path, sys.argv[1:])
raw = gzip.decompress((world / "level.dat").read_bytes())
# NBT compound DataPacks, list of strings Enabled. Reject ambiguous metadata.
key = b"\x0a\x00\x09DataPacks\x09\x00\x07Enabled\x08"
if raw.count(key) != 1:
    raise ValueError("Cannot determine enabled pack order")
stream = io.BytesIO(raw.split(key)[1])
def number(n):
    return int.from_bytes(stream.read(n), "big")

allowed = re.compile(
    r"data/(?:[a-z0-9_.-]+/sbw/vehicles/.+|wok_body_health/player_damage/vehicles/.+"
    r"|wok_vehicle_armor/(?:armor/.+|tags/entity_types/reduced_pivot))\.json"
)
files = {}
sources = {}
for _ in range(number(4)):
    pack = stream.read(number(2)).decode()
    if not pack.startswith("file/"):
        continue
    root = world / "datapacks" / pack[5:]
    if not root.is_dir():
        raise ValueError(f"Inspect missing or archived pack {root}")
    for path in root.rglob("*.json"):
        name = path.relative_to(root).as_posix()
        if allowed.fullmatch(name):
            data = path.read_bytes()
            json.loads(data.decode("utf-8-sig"))
            files[name] = data
            sources.setdefault(name, []).append(pack)
if "data/wok_vehicle_armor/tags/entity_types/reduced_pivot.json" not in files:
    raise ValueError("Incomplete lab data")
mod = "wok_vehicle_defaults"
meta = f'''modLoader="lowcodefml"
loaderVersion="[47,48)"
license="All Rights Reserved"
[[mods]]
modId="{mod}"
version="1.0.0-local"
displayName="WOK步战载具平衡（本地）"
displayTest="IGNORE_ALL_VERSION"
'''
for provider in ("superbwarfare", "dragonrise_reforge", "fcp", "wok_vehicles",
                 "wok_vehicle_armor", "wok_body_health"):
    meta += f'''[[dependencies.{mod}]]
modId="{provider}"
mandatory=false
versionRange="[0,)"
ordering="AFTER"
side="BOTH"
'''
files["META-INF/mods.toml"] = meta.encode()
files["pack.mcmeta"] = b'{"pack":{"pack_format":15,"description":"WOK infantry vehicle defaults"}}'
with zipfile.ZipFile(output, "w") as jar:
    for name, data in sorted(files.items()):
        jar.writestr(zipfile.ZipInfo(name), data, zipfile.ZIP_DEFLATED)
print(json.dumps(sources, indent=2))
