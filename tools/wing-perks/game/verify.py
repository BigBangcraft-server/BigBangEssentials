"""Validate measured values and the per-player lifecycle on a real dedicated test server."""
from pathlib import Path
import re
import sys

lines = Path(sys.argv[1]).read_text(errors="replace").splitlines()
records = [s.split("CASE ", 1)[1] for s in lines if "CASE " in s]
if not any("PROBE rights=" in s and "sales=false" in s for s in lines):
    raise SystemExit("Missing receipt evidence")
if sum("AsaSol[/" in s and "logged in with entity" in s for s in lines) < 14:
    raise SystemExit("Missing actual reconnects")

def segments(name):
    for i, line in enumerate(records):
        if line.startswith(name + " tick="):
            yield records[i:i + 15]

def check(i, value):
    if not value:
        raise SystemExit(f"Missing evidence for wing_{i:02d}")

def measured(i, pattern, baseline, adjusted):
    for key, expected in [("", baseline), (f"wing_{i:02d}", adjusted)]:
        matches = [float(m.group(1)) for group in segments(str(12 if i == 13 and key == "" else i))
                   if f"key={key} " in group[0] and f"ready={str(bool(key)).lower()}" in group[0]
                   for s in group[1:5] if (m := re.search(pattern, s))]
        check(i, any(abs(n - expected) < .00001 for n in matches))

measured(1, r"hunger=([\d.]+)", .1, .09)
measured(3, r"fish=(\d+)", 103, 98)
measured(5, r"regen=([\d.]+)", 1, 1.1)
measured(7, r"inWater=true .*efficiency=([\d.]+)", 0, .06226649)
measured(8, r"rocket=(\d+)", 1, 2)
measured(9, r"egg raw=980 final=(\d+)", 980, 978)
measured(10, r"wheat=(\d+) broken=true", 0, 1)
measured(11, r"fall=([\d.]+)", 10, 9)
measured(12, r"catch=100.0 count=(\d+)", 1, 2)
measured(13, r"catch=([\d.]+) count=1", 100, 105)

for g in segments("15"):
    if "pvw=true players=1" in g:
        a,b,c = [int(x) for x in re.findall(r"xp(?: base)?=(\d+)", "\n".join(g[:7]))]
        check(15, b-a == 100 and c-b == (5 if "ready=true" in g[0] else 0))
check(15, sum("pvw=true players=1" == s for s in records) >= 2)
for i in [1,3,*range(5,16)]:
    key = f"key=wing_{i:02d} "
    groups = [g for g in segments("selected") if key in g[0]]
    def lifecycle(g):
        if len(g) < 10 or not g[1].startswith("restoring ") or key not in g[1]:
            return False
        if "ready=false" not in g[1] or "sequence=0," not in g[1]:
            return False
        if key not in g[2] or "ready=true" not in g[2]:
            return False
        if g[3:7] != ["instance=false","league=false","restored=true","ranking=rejected"]:
            return False
        if key not in g[7] or "ready=true" not in g[7] or g[8] != "event joined=true eligible=false":
            return False
        return all(x in g[9] for x in ["disabled tick=", "key= ", "ready=false", "walk=0.100", "mine=1.0 ", "water=0.0"])
    check(i, any(lifecycle(g) for g in groups))
    if i in (6,14):
        attribute = "mine=1.05" if i == 6 else "walk=0.105"
        check(i, any(key in g[0] and attribute in g[0] for g in segments("guard")))
    print(f"wing_{i:02d} PASS controlled server case + reconnect, instance, league, ranking, event and disable")

rockets = [s for s in records if s.startswith("rocket=")]
check(8, len(rockets) >= 4 and rockets[-2].startswith("rocket=2 ") and rockets[-1].startswith("rocket=1 "))
for marker, speed in [("shared","0.100"), ("recovered","0.105"), ("end","0.100")]:
    check(14, any(f"walk={speed}" in group[0] for group in segments(marker)))
