"""Validate the recorded Fabric integration run. Read-only, no server or database access."""
import math
from pathlib import Path
import re
import sys

lines = Path(sys.argv[1]).read_text().splitlines()


def check(name, ok):
    if not ok:
        raise SystemExit("FAIL " + name)
    print("PASS", name)


def snapshot(label):
    i = next(i for i, line in enumerate(lines) if f"BAND cmd={label} " in line)
    return lines[i], lines[i+1]


def number(text, field):
    return int(re.search(rf"\b{field}=(\d+)", text)[1])


check("sales-off", all("sales=false" in s for s in lines if "BAND cmd=" in s))
check("missing-receipt", "receipts=[]" in snapshot("equip")[1] and "key= live=true" in snapshot("equip")[1])
owner = re.search("BAND id=([^ ]+)", snapshot("sql")[1])[1]
check("receipts", all(k in snapshot("sql")[1] for k in ["key=wing_04", "wing_02", "safari=false", "open=true"]))
check("ranking", any("ranking=rejected id="+owner in s for s in lines) and
      any("ranking=stored id=" in s and owner not in s for s in lines))
a, b = (snapshot(k) for k in ["overlap-start", "overlap-end"])
check("overlap", number(b[0], "total") > number(a[0], "total") and
      all("sequence=0," in s[1] and "eligible=false" in s[1] for s in [a, b]) and
      any("x=3, y=-60, z=0" in s and "live=false" in s and "receipts=[]" in s for s in lines))
t, e, f = (snapshot(k) for k in ["timeout", "expired", "refreshed"])
check("proof-expiry", number(e[0], "tick") >= number(e[1], "validUntil") == number(t[1], "validUntil")
      and "eligible=true" in t[1] and "eligible=false" in e[1] and "eligible=true" in f[1])
check("new-session", "eligible=false" in snapshot("login")[1] and "validUntil=0 " in snapshot("login")[1])
for effect, limit in [("SPAWN", 32), ("SHINY", 64)]:
    rolls = [re.search(r"d2=(\S+) base=(\S+) adjusted=(\S+)", s)
             for s in lines if "natural LOCAL_"+effect in s]
    check(effect, bool(rolls) and all(256 <= float(r[1]) <= limit**2 and
          math.isclose(float(r[3]), 1.1*float(r[2])) for r in rolls))

check("safari-loaded", any("bigbangsafari 0.1.4" in s for s in lines))
check("safari-target", "open=true safari=false" in a[1] and "open=true safari=false" in b[1])
check("reconnect-cursor", all("sequence=0," in snapshot(label)[1] for label in ["login", "rejoin"]))
check("roll-order", lines.index(b[0]) < next(i for i, s in enumerate(lines) if "natural LOCAL_SHINY " in s)
      < lines.index(snapshot("swap")[0]) < lines.index(snapshot("rejoin")[0])
      < next(i for i, s in enumerate(lines) if "natural LOCAL_SPAWN " in s))
check("withdrawn", all(v in snapshot("withdrawn")[1] for v in ["eligible=false", "receipts=[]", "rights=[]"]))
check("swap-lock", "key=wing_04" in snapshot("shiny")[1] and "eligible=true" in snapshot("shiny")[1]
      and "key=wing_02" in snapshot("swap")[1] and "eligible=false" in snapshot("swap")[1])
check("neighbor-disconnected", lines.index(b[0]) < next(i for i,s in enumerate(lines)
      if "AsaLua lost connection" in s) < next(i for i,s in enumerate(lines) if "natural LOCAL_SHINY " in s))
check("no-roll-after-revocation", not any("natural LOCAL_" in s for s in lines[lines.index(snapshot("withdrawn")[0]):]))
check("jade-owner", any("BAND entity=[bbe.wild.v1."+owner+".wing_02]" in s for s in lines))
last, user = snapshot("final")
check("past-cooldown", number(last, "tick") >= 20*number(user, "nextSecond") and
      "eligible=false" in user and "rights=[]" in user and number(user, "sequence") == 1)
check("withdrawal-cache", "receipts=[]" in snapshot("withdraw")[1] and "eligible=true" in snapshot("withdraw")[1])
