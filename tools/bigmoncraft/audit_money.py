"""Offline check of posted prices and deterministic recipes. Pass Minecraft and Cobblemon jars."""
import csv
import json
import sys
import zipfile
from collections import defaultdict
from decimal import Decimal
from fractions import Fraction
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PROFILE = ROOT / "common/src/main/resources/bigmon-money.json"
BASELINE = ROOT / "docs/modules/adminshop/bigmon/antes.csv"
BLOCKED = {"enchanting", "music", "spawneggs", "spawners", "others", "z_everythingelse"}


def ingredients(recipe):
    if "pattern" in recipe:
        return [recipe["key"][k] for row in recipe["pattern"] for k in row if k != " "]
    if "ingredients" in recipe:
        return recipe["ingredients"]
    return [recipe["ingredient"]] if "ingredient" in recipe else []


def check(jars):
    with BASELINE.open() as src:
        rows = list(csv.DictReader(src))
    forbidden = {r["item"] for r in rows if r["categoria"] in BLOCKED}
    profile = json.loads(PROFILE.read_text(), parse_float=Decimal)
    costs, payouts, seen = {}, {}, set()
    caps = json.loads(PROFILE.with_name("bigmon-daily-sales.json").read_text())
    assert caps.keys() <= profile["products"].keys()
    for sku, p in profile["products"].items():
        assert p.get("limit", -1) == -1, sku
        if sku in caps:
            assert p["sellEnabled"] and type(caps[sku]) is int and caps[sku] > 0, sku
        item = p["itemId"]
        assert item not in forbidden | seen, item
        seen.add(item)
        assert p["store"] == "money" and p["category"] in profile["stores"]["money"]["categories"]
        assert not {"command", "item"} & p.keys()
        for direction, prices in (("buy", costs), ("sell", payouts)):
            assert p[direction + "Enabled"] == (direction in p["price"])
            if p[direction + "Enabled"]:
                value = Fraction(p["price"][direction])
                assert value > 0 and (value * 100).denominator == 1
                prices[item] = value

    tags = defaultdict(list)
    recipes = []
    for jar in jars:
        with zipfile.ZipFile(jar) as data:
            for name in data.namelist():
                if not name.startswith("data/") or not name.endswith(".json"):
                    continue
                if "/tags/item/" in name:
                    key = name[5:-5].replace("/tags/item/", ":")
                    tags[key].extend(json.loads(data.read(name))["values"])
                elif "/recipe/" in name:
                    r = json.loads(data.read(name))
                    result = r.get("result")
                    if isinstance(result, dict) and "id" in result and ingredients(r):
                        recipes.append((result["id"], result.get("count", 1), ingredients(r)))

    def items(x, visited=frozenset()):
        if isinstance(x, list):
            return set().union(*(items(i, visited) for i in x))
        if isinstance(x, dict):
            if "tag" in x:
                return items("#" + x["tag"], visited)
            return items(x.get("item", x.get("id", [])), visited)
        if x.startswith("#"):
            return set() if x in visited else items(tags[x[1:]], visited | {x})
        return {x}

    routes = [(out, qty, [items(i) for i in inputs]) for out, qty, inputs in recipes]
    for _ in range(100):
        changed = False
        for out, qty, groups in routes:
            if all(g & costs.keys() for g in groups):
                cost = sum(min(costs[k] for k in g & costs.keys()) for g in groups) / qty
                if out not in costs or cost < costs[out]:
                    costs[out] = cost
                    changed = True
        if not changed:
            break
    else:
        raise ValueError("Recipe prices did not converge")
    for item in costs.keys() & payouts.keys():
        assert costs[item] > payouts[item], (item, costs[item], payouts[item])
    print(len(rows), "legacy offers,", len(seen), "items,", len(routes), "recipe candidates,",
          len(costs), "reachable,", len(costs.keys() & payouts.keys()), "resale paths checked")


if __name__ == "__main__":
    if len(sys.argv) < 3:
        sys.exit("Pass the Minecraft 1.21.1 common and Cobblemon 1.8.4 jars")
    check(sys.argv[1:])
