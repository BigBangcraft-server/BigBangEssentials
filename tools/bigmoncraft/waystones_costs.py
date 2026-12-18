#!/usr/bin/env python3
"""Prepare Waystones 21.1.48 XP-level costs without changing other TOML settings."""
import argparse
from pathlib import Path
import re
import tomllib

REQUIREMENTS = [
    "[is_not_interdimensional] scaled_add_level_cost(distance, 0.01)",
    "[is_interdimensional] add_level_cost(15)",
    "min_level_cost(1)",
    "max_level_cost(30)",
    "[source_is_inventory_button] add_cooldown(inventory_button, 300)",
]


def prepare(source):
    before = tomllib.loads(source)
    if before.get("teleports", {}).get("enableCosts") is not True:
        raise ValueError("Waystones precisa ter teleports.enableCosts=true")
    pattern = r"(?ms)^warpRequirements\s*=\s*\[.*?^\]"
    replacement = "warpRequirements = [\n" + "\n".join(f'    "{entry}",' for entry in REQUIREMENTS) + "\n]"
    updated, count = re.subn(pattern, lambda _: replacement, source)
    if count != 1:
        raise ValueError("Esperada exatamente uma lista warpRequirements multilinha")
    after = tomllib.loads(updated)
    if after["teleports"]["warpRequirements"] != REQUIREMENTS:
        raise ValueError("Lista de requisitos inesperada")
    # Verify the transformation preserves every unrelated setting.
    before["teleports"].pop("warpRequirements")
    after["teleports"].pop("warpRequirements")
    if before != after:
        raise ValueError("A atualização alteraria outra configuração")
    return updated


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    if args.source.resolve() == args.destination.resolve() or args.destination.exists():
        parser.error("Use um novo arquivo de saída, diferente da configuração original")
    args.destination.write_text(prepare(args.source.read_text()), encoding="utf-8")


if __name__ == "__main__":
    main()
